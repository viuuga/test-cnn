"""Создаёт TFLite-модели для онлайн-дообучения личных русских классификаторов.

Поддерживаются базовые модели MobileNetV3-Small, MobileNetV3-Large, MobileNetV2,
ResNet50V2. Базовая модель заморожена. На устройстве обучается только
personal_head. Модель имеет сигнатуры train/infer/reset/export_head/restore_head.

Обучение не изменяет исходную inference-модель. Приложение создаёт отдельную
PersonalModel: копия original.tflite + training.tflite + сохранённые веса head.
Выходная размерность фиксирована (MAX_ON_DEVICE_CLASSES), чтобы TFLite не менял
выходной класс динамически.
"""
from __future__ import annotations

import argparse
import shutil
from pathlib import Path

import tensorflow as tf
import keras

ROOT = Path(__file__).resolve().parent
OUT_DIR = ROOT / "out" / "on_device_training"
ASSETS = ROOT.parent / "models"

IMAGE_SIZE = 224
MAX_ON_DEVICE_CLASSES = 32

FAMILIES = {
    "mobilenet_v3_small": "mobilenet_v3_small",
    "mobilenet_v3_large": "mobilenet_v3_large",
    "mobilenet_v2": "mobilenet_v2",
    "resnet50_v2": "resnet50_v2",
}


def build_base(family: str) -> keras.Model:
    input_shape = (IMAGE_SIZE, IMAGE_SIZE, 3)
    if family == "mobilenet_v3_small":
        return keras.applications.MobileNetV3Small(
            weights="imagenet", include_top=False, pooling="avg", include_preprocessing=False, input_shape=input_shape
        )
    if family == "mobilenet_v3_large":
        return keras.applications.MobileNetV3Large(
            weights="imagenet", include_top=False, pooling="avg", include_preprocessing=False, input_shape=input_shape
        )
    if family == "mobilenet_v2":
        return keras.applications.MobileNetV2(weights="imagenet", include_top=False, pooling="avg", input_shape=input_shape)
    if family == "resnet50_v2":
        return keras.applications.ResNet50V2(weights="imagenet", include_top=False, pooling="avg", input_shape=input_shape)
    raise ValueError(family)


class OnDeviceTransferModel(tf.Module):
    def __init__(self, family: str) -> None:
        super().__init__()
        base = build_base(family)
        base.trainable = False

        inputs = keras.Input(shape=(IMAGE_SIZE, IMAGE_SIZE, 3), name="image")
        features = base(inputs, training=False)
        self.head = keras.layers.Dense(MAX_ON_DEVICE_CLASSES, activation="softmax", name="personal_head")
        outputs = self.head(features)
        self.model = keras.Model(inputs, outputs, name=f"on_device_transfer_{family}")

        # Начальные веса храним в графе, чтобы инициализировать TFLite resource variables без FlexRestore.
        self._initial_weights = [tf.convert_to_tensor(w).numpy().copy() for w in self.model.weights]

        # Размер выходного слоя personal_head зависит от базовой модели (576/960/1280/2048).
        feature_size = int(self.head.kernel.shape[0])
        self.feature_size = feature_size

        # restore_head принимает kernel ФИКСИРОВАННОЙ формы [featureSize, MAX_ON_DEVICE_CLASSES].
        # Раньше вход был [None, MAX_ON_DEVICE_CLASSES]: TFLite фиксировал его как [1, 32],
        # вставлял RESHAPE -> num_input_elements=32 != num_output_elements=featureSize*32
        # (на LiteRT без XNNPACK «Node number 3 (RESHAPE) failed to prepare»).
        # Фиксированная форма совпадает с формой personal_head.kernel; отдельный RESHAPE не нужен.
        self.restore_head = tf.function(
            self._restore_head,
            input_signature=[
                tf.TensorSpec([feature_size, MAX_ON_DEVICE_CLASSES], tf.float32, name="kernel"),
                tf.TensorSpec([MAX_ON_DEVICE_CLASSES], tf.float32, name="bias"),
            ],
        )

    def _restore_head(self, kernel: tf.Tensor, bias: tf.Tensor):
        self.head.kernel.assign(kernel)
        self.head.bias.assign(bias)
        return {"ok": tf.constant(0.0)}

    @tf.function(input_signature=[tf.TensorSpec([], tf.float32, name="unused")])
    def reset(self, unused):
        for var, initial in zip(self.model.weights, self._initial_weights):
            var.assign(initial)
        return {"ok": tf.constant(0.0)}

    @tf.function(
        input_signature=[
            tf.TensorSpec([None, IMAGE_SIZE, IMAGE_SIZE, 3], tf.float32, name="x"),
            tf.TensorSpec([None, MAX_ON_DEVICE_CLASSES], tf.float32, name="y"),
        ]
    )
    def train(self, x: tf.Tensor, y: tf.Tensor):
        with tf.GradientTape() as tape:
            prediction = self.model(x, training=True)
            loss = tf.keras.losses.categorical_crossentropy(y, prediction)
            loss = tf.reduce_mean(loss)
        # Базовая модель заморожена; обучаемые переменные остаются только у personal_head.
        trainable = list(self.model.trainable_variables)
        gradients = tape.gradient(loss, trainable)
        # Простой SGD без optimizer slots/iteration: на TFLite нужны только веса модели.
        for var, gradient in zip(trainable, gradients):
            if gradient is not None:
                var.assign_sub(0.01 * tf.cast(gradient, var.dtype))
        return {"loss": loss}

    @tf.function(input_signature=[tf.TensorSpec([None, IMAGE_SIZE, IMAGE_SIZE, 3], tf.float32, name="x")])
    def infer(self, x: tf.Tensor):
        probabilities = self.model(x, training=False)
        return {"output": probabilities, "probabilities": probabilities}

    @tf.function(input_signature=[tf.TensorSpec([], tf.float32, name="unused")])
    def export_head(self, unused):
        return {"kernel": self.head.kernel, "bias": self.head.bias}



def convert_family(family: str, asset_dir: Path, out_dir: Path) -> Path:
    prefix = FAMILIES[family]
    model = OnDeviceTransferModel(family)
    saved_model = out_dir / family / "saved_model"
    if saved_model.exists():
        shutil.rmtree(saved_model)
    saved_model.parent.mkdir(parents=True, exist_ok=True)

    tf.saved_model.save(
        model,
        str(saved_model),
        signatures={
            "train": model.train.get_concrete_function(),
            "infer": model.infer.get_concrete_function(),
            "reset": model.reset.get_concrete_function(),
            "export_head": model.export_head.get_concrete_function(),
            "restore_head": model.restore_head.get_concrete_function(),
        },
    )

    converter = tf.lite.TFLiteConverter.from_saved_model(str(saved_model))
    converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS]
    converter.experimental_enable_resource_variables = True
    tflite = converter.convert()

    asset_dir.mkdir(parents=True, exist_ok=True)
    asset = asset_dir / f"{prefix}_on_device.tflite"
    asset.write_bytes(tflite)
    out = out_dir / f"{prefix}_on_device.tflite"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_bytes(tflite)
    print(asset)
    print(f"size_bytes={len(tflite)} max_classes={MAX_ON_DEVICE_CLASSES}")
    return asset


def main() -> None:
    parser = argparse.ArgumentParser(description="Генерация TFLite-моделей онлайн-дообучения")
    parser.add_argument("--family", choices=sorted(FAMILIES), default="mobilenet_v3_small")
    parser.add_argument("--all", action="store_true", help="Создать модели для всех семейств")
    args = parser.parse_args()

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    ASSETS.mkdir(parents=True, exist_ok=True)
    families = sorted(FAMILIES) if args.all else [args.family]
    for family in families:
        convert_family(family, ASSETS, OUT_DIR)


if __name__ == "__main__":
    main()
