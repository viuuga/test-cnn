"""Экспорт MobileNetV3-Small/Large, MobileNetV2, ResNet50V2 в TFLite (FP32/FP16/INT8/DRQ).

Запуск:
    .venv/bin/python convert_models.py

Результат:
    cnnModels/models/*.tflite
    mobileApp/app/src/androidTest/assets/golden/*.bin   (эталонные входы/выходы)
    out/manifest.json                          (размеры, input/output)
"""
from __future__ import annotations

import json
import shutil
from pathlib import Path

import numpy as np
import tensorflow as tf
import keras

ROOT = Path(__file__).resolve().parent
DATA_DIR = ROOT / "data"
OUT_DIR = ROOT / "out"
ASSETS_DIR = ROOT.parent / "models"
GOLDEN_DIR = ROOT.parent.parent / "mobileApp/app/src/androidTest/assets/golden"
SAVED_DIR = OUT_DIR / "saved_model"

IMAGE_SIZE = 224
CALIBRATION_IMAGES = 200
PRECISIONS = ("fp32", "fp16", "int8", "drq")

FAMILIES = {
    "mobilenet_v3_small": lambda: keras.applications.MobileNetV3Small(
        weights="imagenet",
        include_top=True,
        include_preprocessing=False,
        input_shape=(IMAGE_SIZE, IMAGE_SIZE, 3),
    ),
    "mobilenet_v3_large": lambda: keras.applications.MobileNetV3Large(
        weights="imagenet",
        include_top=True,
        include_preprocessing=False,
        input_shape=(IMAGE_SIZE, IMAGE_SIZE, 3),
    ),
    "mobilenet_v2": lambda: keras.applications.MobileNetV2(
        weights="imagenet", include_top=True, input_shape=(IMAGE_SIZE, IMAGE_SIZE, 3)
    ),
    # ResNet50V2 использует Keras preprocess mode="tf": RGB / 127.5 - 1,
    # то же масштабирование, что Preprocessor в Android.
    "resnet50_v2": lambda: keras.applications.ResNet50V2(
        weights="imagenet", include_top=True, input_shape=(IMAGE_SIZE, IMAGE_SIZE, 3)
    ),
}


def preprocess(image: np.ndarray) -> np.ndarray:
    """RGB 0..255 -> RGB [-1, 1], как Keras MobileNetV2/V3 и ResNet50V2."""
    return image.astype(np.float32) / 127.5 - 1.0


def calibration_images(limit: int) -> list[Path]:
    paths = sorted((DATA_DIR / "imagenette2-160" / "train").rglob("*.JPEG"))
    if len(paths) < limit:
        raise RuntimeError(f"Мало изображений для калибровки: {len(paths)} < {limit}")
    step = max(1, len(paths) // limit)
    return paths[::step][:limit]


def load_image(path: Path) -> np.ndarray:
    # Та же геометрия, что в приложении: центр-кроп до квадрата, затем resize.
    image = keras.utils.load_img(
        path,
        target_size=(IMAGE_SIZE, IMAGE_SIZE),
        keep_aspect_ratio=True,
        interpolation="bilinear",
    )
    array = keras.utils.img_to_array(image)
    return preprocess(array)[None, ...]


def export_saved_model(model: keras.Model, target: Path) -> None:
    if target.exists():
        shutil.rmtree(target)
    # Keras 3: обычный tf.saved_model.save оставляет resource-переменные и ломает
    # INT8-калибровку (READ_VARIABLE). model.export() экспортирует inference-граф.
    model.export(target, verbose=False)


def convert(saved_model: Path, precision: str, calibrate) -> bytes:
    converter = tf.lite.TFLiteConverter.from_saved_model(str(saved_model))
    if precision == "fp16":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.target_spec.supported_types = [tf.float16]
    elif precision == "int8":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.representative_dataset = calibrate
        converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS_INT8]
        converter.inference_input_type = tf.float32
        converter.inference_output_type = tf.float32
    elif precision == "drq":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
    elif precision != "fp32":
        raise ValueError(precision)
    return converter.convert()


def make_interpreter(model_bytes: bytes) -> tf.lite.Interpreter:
    # XNNPACK не умеет готовить часть INT8-графов; для проверки/эталонов
    # используем встроенные ядра без дефолтных делегатов.
    return tf.lite.Interpreter(
        model_content=model_bytes,
        experimental_op_resolver_type=(
            tf.lite.experimental.OpResolverType.BUILTIN_WITHOUT_DEFAULT_DELEGATES
        ),
    )


def interpreter_info(model_bytes: bytes) -> dict:
    interpreter = make_interpreter(model_bytes)
    interpreter.allocate_tensors()
    input_detail = interpreter.get_input_details()[0]
    output_detail = interpreter.get_output_details()[0]
    return {
        "input_shape": [int(x) for x in input_detail["shape"]],
        "input_dtype": str(input_detail["dtype"].__name__),
        "output_shape": [int(x) for x in output_detail["shape"]],
        "output_dtype": str(output_detail["dtype"].__name__),
    }


def run_interpreter(model_bytes: bytes, inputs: np.ndarray) -> np.ndarray:
    interpreter = make_interpreter(model_bytes)
    interpreter.allocate_tensors()
    input_detail = interpreter.get_input_details()[0]
    output_detail = interpreter.get_output_details()[0]
    interpreter.set_tensor(input_detail["index"], inputs.astype(np.float32))
    interpreter.invoke()
    return interpreter.get_tensor(output_detail["index"])


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    ASSETS_DIR.mkdir(parents=True, exist_ok=True)
    GOLDEN_DIR.mkdir(parents=True, exist_ok=True)

    calibration = [load_image(path) for path in calibration_images(CALIBRATION_IMAGES)]

    def representative_dataset():
        for array in calibration:
            yield [array]

    # Один и тот же эталонный вход для всех моделей и для instrumented-тестов.
    reference_input = calibration[0].astype(np.float32)
    reference_input.tofile(GOLDEN_DIR / "input.bin")

    manifest: dict[str, object] = {"input_size": IMAGE_SIZE, "models": {}}

    for family, factory in FAMILIES.items():
        print(f"\n=== {family} ===")
        model = factory()
        model.trainable = False

        saved = SAVED_DIR / family
        print(f"export SavedModel -> {saved}")
        export_saved_model(model, saved)

        outputs = {}
        for precision in PRECISIONS:
            print(f"convert {precision} ...")
            model_bytes = convert(saved, precision, representative_dataset)
            asset = ASSETS_DIR / f"{family}_{precision}.tflite"
            asset.write_bytes(model_bytes)

            info = interpreter_info(model_bytes)
            output = run_interpreter(model_bytes, reference_input)
            np.asarray(output, dtype=np.float32).tofile(
                GOLDEN_DIR / f"{family}_{precision}.bin"
            )
            outputs[precision] = output[0]

            manifest["models"][f"{family}_{precision}"] = {
                "file": asset.name,
                "size_bytes": asset.stat().st_size,
                **info,
                "top1_index": int(np.argmax(output[0])),
                "top1_score": float(np.max(output[0])),
            }
            print(
                f"  {asset.name}: {asset.stat().st_size / 1e6:.2f} MB, "
                f"in={info['input_shape']} out={info['output_shape']}, "
                f"top1={int(np.argmax(output[0]))} ({float(np.max(output[0])):.3f})"
            )

        for precision in PRECISIONS[1:]:
            diff = float(np.max(np.abs(outputs[precision] - outputs["fp32"])))
            same = int(np.argmax(outputs[precision])) == int(np.argmax(outputs["fp32"]))
            print(f"  {precision} vs fp32: max|diff|={diff:.6f}, same top1={same}")

    (OUT_DIR / "manifest.json").write_text(json.dumps(manifest, indent=2))
    print(f"\nmanifest: {OUT_DIR / 'manifest.json'}")


if __name__ == "__main__":
    main()
