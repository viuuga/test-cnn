"""Конвертирует один вариант ConvNeXt V2-Large (fp32/fp16/drq/int8) из SavedModel в TFLite
и генерирует golden .bin для минимизации потребления ОЗУ (отдельный процесс на вариант).
"""
from __future__ import annotations

import argparse
from pathlib import Path

import numpy as np
import tensorflow as tf
import keras
from tensorflow.lite.python.interpreter import OpResolverType

ROOT = Path(__file__).resolve().parent
DATA_DIR = ROOT / "data"
SAVED_DIR = ROOT / "out" / "saved_model" / "convnext_v2_large"
ASSETS_DIR = ROOT.parent / "models"
GOLDEN_DIR = ROOT.parent.parent / "mobileApp/app/src/androidTest/assets/golden"
PREFIX = "convnext_v2_large"
IMAGE_SIZE = 224


def make_calibrator(limit: int = 10):
    paths = sorted((DATA_DIR / "imagenette2-160" / "train").rglob("*.JPEG"))
    step = max(1, len(paths) // limit)
    selected = paths[::step][:limit]

    def gen():
        for p in selected:
            image = keras.utils.load_img(
                p,
                target_size=(IMAGE_SIZE, IMAGE_SIZE),
                keep_aspect_ratio=True,
                interpolation="bilinear",
            )
            arr = keras.utils.img_to_array(image).astype(np.float32) / 127.5 - 1.0
            yield [arr[None, ...]]

    return gen


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--precision", required=True, choices=["fp32", "fp16", "drq", "int8"])
    args = parser.parse_args()
    prec = args.precision

    ASSETS_DIR.mkdir(parents=True, exist_ok=True)
    GOLDEN_DIR.mkdir(parents=True, exist_ok=True)

    print(f"[{prec}] Loading SavedModel from {SAVED_DIR}...")
    converter = tf.lite.TFLiteConverter.from_saved_model(str(SAVED_DIR))
    if prec == "fp16":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.target_spec.supported_types = [tf.float16]
    elif prec == "drq":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
    elif prec == "int8":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.representative_dataset = make_calibrator(10)
        converter.target_spec.supported_ops = [
            tf.lite.OpsSet.TFLITE_BUILTINS_INT8,
            tf.lite.OpsSet.TFLITE_BUILTINS,
        ]
        converter.inference_input_type = tf.float32
        converter.inference_output_type = tf.float32

    tflite_bytes = converter.convert()
    dst_file = ASSETS_DIR / f"{PREFIX}_{prec}.tflite"
    dst_file.write_bytes(tflite_bytes)
    del tflite_bytes, converter
    print(f"[{prec}] Saved {dst_file} ({dst_file.stat().st_size / 1e6:.2f} MB)")

    inp = np.fromfile(GOLDEN_DIR / "input.bin", dtype=np.float32).reshape(1, IMAGE_SIZE, IMAGE_SIZE, 3)
    itp = tf.lite.Interpreter(
        model_path=str(dst_file),
        experimental_op_resolver_type=OpResolverType.BUILTIN_WITHOUT_DEFAULT_DELEGATES,
    )
    itp.allocate_tensors()
    itp.set_tensor(itp.get_input_details()[0]["index"], inp)
    itp.invoke()
    out = itp.get_tensor(itp.get_output_details()[0]["index"]).copy()
    (GOLDEN_DIR / f"{PREFIX}_{prec}.bin").write_bytes(out.astype(np.float32).tobytes())
    print(f"[{prec}] Verified TFLite! top1={int(np.argmax(out))} prob={float(np.max(out)):.6f}")


if __name__ == "__main__":
    main()
