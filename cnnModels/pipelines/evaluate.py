"""Оценка точности и согласованности FP32/FP16/INT8/DRQ на ImageNette.

Запуск (после convert_models.py):
    .venv/bin/python evaluate.py [--limit 500]

Результат:
    out/evaluation.json
    out/evaluation.md
"""
from __future__ import annotations

import argparse
import json
from collections import defaultdict
from pathlib import Path

import numpy as np
import tensorflow as tf
import keras

ROOT = Path(__file__).resolve().parent
DATA_DIR = ROOT / "data"
OUT_DIR = ROOT / "out"
ASSETS_DIR = ROOT.parent / "models"

IMAGE_SIZE = 224
FAMILIES = ("mobilenet_v3_small", "mobilenet_v3_large", "mobilenet_v2", "resnet50_v2")
PRECISIONS = ("fp32", "fp16", "int8", "drq")


def preprocess(image: np.ndarray) -> np.ndarray:
    return image.astype(np.float32) / 127.5 - 1.0


def class_mapping() -> tuple[dict[str, int], list[int]]:
    with (DATA_DIR / "imagenet_class_index.json").open() as source:
        class_index = json.load(source)
    wnid_to_index = {value[0]: int(index) for index, value in class_index.items()}
    val_dir = DATA_DIR / "imagenette2-160" / "val"
    wnids = sorted(path.name for path in val_dir.iterdir() if path.is_dir())
    indices = [wnid_to_index[wnid] for wnid in wnids]
    return wnid_to_index, indices


def load_val(limit: int) -> list[tuple[Path, str]]:
    entries: list[tuple[Path, str]] = []
    val_dir = DATA_DIR / "imagenette2-160" / "val"
    for wnid_dir in sorted(val_dir.iterdir()):
        if not wnid_dir.is_dir():
            continue
        for image_path in sorted(wnid_dir.glob("*.JPEG")):
            entries.append((image_path, wnid_dir.name))
    if len(entries) > limit:
        step = len(entries) / limit
        entries = [entries[int(i * step)] for i in range(limit)]
    return entries


class Model:
    def __init__(self, path: Path):
        self.path = path
        self.interpreter = tf.lite.Interpreter(
            model_path=str(path),
            experimental_op_resolver_type=(
                tf.lite.experimental.OpResolverType.BUILTIN_WITHOUT_DEFAULT_DELEGATES
            ),
        )
        self.interpreter.allocate_tensors()
        self.input_detail = self.interpreter.get_input_details()[0]
        self.output_detail = self.interpreter.get_output_details()[0]

    def predict(self, image: np.ndarray) -> np.ndarray:
        self.interpreter.set_tensor(
            self.input_detail["index"], preprocess(image)[None, ...].astype(np.float32)
        )
        self.interpreter.invoke()
        return self.interpreter.get_tensor(self.output_detail["index"])[0]


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--limit", type=int, default=500)
    args = parser.parse_args()

    wnid_to_index, class_indices = class_mapping()
    entries = load_val(args.limit)
    print(f"evaluation images: {len(entries)}")

    report: dict[str, object] = {"images": len(entries), "families": {}}

    for family in FAMILIES:
        models = {
            precision: Model(ASSETS_DIR / f"{family}_{precision}.tflite")
            for precision in PRECISIONS
        }

        predictions: dict[str, list[int]] = defaultdict(list)
        correct = defaultdict(int)
        reference_predictions: list[int] = []

        for number, (image_path, wnid) in enumerate(entries, start=1):
            image = keras.utils.img_to_array(
                keras.utils.load_img(
                    image_path,
                    target_size=(IMAGE_SIZE, IMAGE_SIZE),
                    keep_aspect_ratio=True,
                    interpolation="bilinear",
                )
            )
            true_index = wnid_to_index[wnid]
            local_scores = {}
            for precision, model in models.items():
                scores = model.predict(image)
                # Из 1000 классов сравниваем только 10 классов ImageNette.
                local = scores[class_indices]
                local_index = int(np.argmax(local))
                prediction = class_indices[local_index]
                local_scores[precision] = (prediction, float(local[local_index]))
                predictions[precision].append(prediction)
                if prediction == true_index:
                    correct[precision] += 1
            if "fp32" in local_scores:
                reference_predictions.append(local_scores["fp32"][0])
            if number % 100 == 0:
                print(f"  {number}/{len(entries)}")

        family_report = {}
        for precision in PRECISIONS:
            agreement = (
                float(
                    np.mean(
                        np.array(predictions[precision]) == np.array(reference_predictions)
                    )
                )
                if precision != "fp32"
                else 1.0
            )
            family_report[precision] = {
                "top1_imagenette": correct[precision] / len(entries),
                "agreement_with_fp32": agreement,
            }
        report["families"][family] = family_report
        print(f"{family}: {json.dumps(family_report, indent=2)}")

    (OUT_DIR / "evaluation.json").write_text(json.dumps(report, indent=2))

    lines = ["# Точность на ImageNette (10 классов)", ""]
    lines.append(f"Изображений: {len(entries)}")
    for family, family_report in report["families"].items():
        lines.append(f"\n## {family}\n")
        lines.append("| Вариант | Top-1 (10 классов) | Совпадение с FP32 |")
        lines.append("|---|---|---|")
        for precision, metrics in family_report.items():
            lines.append(
                f"| {precision.upper()} | {metrics['top1_imagenette'] * 100:.2f}% | "
                f"{metrics['agreement_with_fp32'] * 100:.2f}% |"
            )
    (OUT_DIR / "evaluation.md").write_text("\n".join(lines) + "\n")
    print((OUT_DIR / "evaluation.md").read_text())


if __name__ == "__main__":
    main()
