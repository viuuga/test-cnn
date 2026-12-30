"""Дообучение или обучение с нуля на компьютере с сохранением Keras + TFLite.

Структура датасета:
    data_dir/
      train/
        класс_1/
          a.jpg
        класс_2/
          b.jpg
      val/
        класс_1/...
        класс_2/...

Имена папок могут быть русскими; они сохраняются в labels_ru.txt.
Пример дообучения:
    python finetune.py --data-dir data/my_dataset --model mobilenet_v3_small --mode fine-tune --epochs 10

Пример чистого ResNet50V2 с нуля:
    python finetune.py --data-dir data/my_dataset --model resnet50_v2 --mode scratch --epochs 30 --learning-rate 0.001
"""
from __future__ import annotations

import argparse
import json
import shutil
from pathlib import Path

import tensorflow as tf
import keras

ROOT = Path(__file__).resolve().parent
IMAGE_SIZE = 224


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Дообучение Keras-классификатора и экспорт в TFLite")
    parser.add_argument("--data-dir", type=Path, required=True, help="Корень датасета с train/ и val/")
    parser.add_argument("--output-dir", type=Path, default=ROOT / "out" / "fine_tuned")
    parser.add_argument("--model", choices=["mobilenet_v3_small", "mobilenet_v3_large", "mobilenet_v2", "resnet50_v2"], default="mobilenet_v3_small")
    parser.add_argument("--mode", choices=["fine-tune", "scratch"], default="fine-tune")
    parser.add_argument("--epochs", type=int, default=10)
    parser.add_argument("--batch-size", type=int, default=16)
    parser.add_argument("--learning-rate", type=float, default=None)
    parser.add_argument("--unfreeze-last-blocks", type=int, default=0, help="Сколько последних слоёв base model разморозить")
    parser.add_argument("--seed", type=int, default=42)
    return parser.parse_args()


def make_datasets(data_dir: Path, batch_size: int, seed: int):
    train_dir = data_dir / "train"
    val_dir = data_dir / "val"
    if not train_dir.exists() or not val_dir.exists():
        raise SystemExit(f"Нужны папки {train_dir} и {val_dir}")

    train_ds = keras.utils.image_dataset_from_directory(
        train_dir,
        image_size=(IMAGE_SIZE, IMAGE_SIZE),
        batch_size=batch_size,
        shuffle=True,
        seed=seed,
        interpolation="bilinear",
        crop_to_aspect_ratio=True,
    )
    val_ds = keras.utils.image_dataset_from_directory(
        val_dir,
        image_size=(IMAGE_SIZE, IMAGE_SIZE),
        batch_size=batch_size,
        shuffle=False,
        interpolation="bilinear",
        crop_to_aspect_ratio=True,
    )
    class_names = list(train_ds.class_names)
    if class_names != list(val_ds.class_names):
        raise SystemExit("Классы train и val должны совпадать")
    return train_ds, val_ds, class_names


def build_model(name: str, mode: str, num_classes: int, unfreeze_last_blocks: int) -> keras.Model:
    weights = None if mode == "scratch" else "imagenet"
    input_shape = (IMAGE_SIZE, IMAGE_SIZE, 3)

    if name == "mobilenet_v3_small":
        base = keras.applications.MobileNetV3Small(
            weights=weights, include_top=False, pooling="avg", include_preprocessing=False, input_shape=input_shape
        )
    elif name == "mobilenet_v3_large":
        base = keras.applications.MobileNetV3Large(
            weights=weights, include_top=False, pooling="avg", include_preprocessing=False, input_shape=input_shape
        )
    elif name == "mobilenet_v2":
        base = keras.applications.MobileNetV2(weights=weights, include_top=False, pooling="avg", input_shape=input_shape)
    elif name == "resnet50_v2":
        base = keras.applications.ResNet50V2(weights=weights, include_top=False, pooling="avg", input_shape=input_shape)
    else:
        raise ValueError(name)

    base.trainable = mode == "scratch"
    if mode != "scratch" and unfreeze_last_blocks > 0:
        for layer in base.layers[-unfreeze_last_blocks:]:
            layer.trainable = True

    inputs = keras.Input(shape=input_shape, name="image")
    # Единый preprocessing приложения: 0..255 -> [-1,1].
    x = keras.layers.Rescaling(1.0 / 127.5, offset=-1.0)(inputs)
    x = base(x, training=mode == "scratch")
    x = keras.layers.Dropout(0.2)(x)
    outputs = keras.layers.Dense(num_classes, activation="softmax", name="classifier")(x)
    model = keras.Model(inputs, outputs, name=f"{name}_{mode}")
    return model


def export_tflite(model: keras.Model, saved_model_dir: Path, tflite_path: Path) -> None:
    if saved_model_dir.exists():
        shutil.rmtree(saved_model_dir)
    model.export(str(saved_model_dir), verbose=False)
    converter = tf.lite.TFLiteConverter.from_saved_model(str(saved_model_dir))
    tflite_path.write_bytes(converter.convert())


def main() -> None:
    args = parse_args()
    tf.keras.utils.set_random_seed(args.seed)

    train_ds, val_ds, class_names = make_datasets(args.data_dir, args.batch_size, args.seed)
    num_classes = len(class_names)
    if num_classes < 2:
        raise SystemExit("Нужно минимум два класса")

    train_ds = train_ds.map(lambda x, y: (x, y)).prefetch(tf.data.AUTOTUNE)
    val_ds = val_ds.map(lambda x, y: (x, y)).prefetch(tf.data.AUTOTUNE)

    model = build_model(args.model, args.mode, num_classes, args.unfreeze_last_blocks)
    learning_rate = args.learning_rate if args.learning_rate is not None else (0.001 if args.mode == "scratch" else 1e-4)
    model.compile(optimizer=keras.optimizers.Adam(learning_rate=learning_rate), loss="sparse_categorical_crossentropy", metrics=["accuracy"])

    output_dir = args.output_dir
    output_dir.mkdir(parents=True, exist_ok=True)
    callbacks = [
        keras.callbacks.ModelCheckpoint(output_dir / "best.keras", monitor="val_accuracy", save_best_only=True),
        keras.callbacks.EarlyStopping(monitor="val_accuracy", patience=3, restore_best_weights=True),
    ]

    print(f"Классы ({num_classes}): {class_names}")
    print(f"Режим: {args.mode}; модель: {args.model}; learning_rate={learning_rate}; epochs={args.epochs}")
    history = model.fit(train_ds, validation_data=val_ds, epochs=args.epochs, callbacks=callbacks)

    keras_path = output_dir / "final.keras"
    model.save(keras_path)
    (output_dir / "labels.txt").write_text("\n".join(class_names) + "\n", encoding="utf-8")
    (output_dir / "class_names.json").write_text(json.dumps(class_names, ensure_ascii=False, indent=2), encoding="utf-8")
    (output_dir / "history.json").write_text(json.dumps(history.history, ensure_ascii=False, indent=2), encoding="utf-8")
    export_tflite(model, output_dir / "saved_model", output_dir / "model.tflite")

    print(f"Keras: {keras_path}")
    print(f"TFLite: {output_dir / 'model.tflite'}")
    print(f"Классы: {output_dir / 'labels.txt'} (имена папок; русские имена сохраняются, если классы по-русски)")


if __name__ == "__main__":
    main()
