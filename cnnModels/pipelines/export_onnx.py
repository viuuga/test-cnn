"""Экспорт уже сконвертированных SavedModel в ONNX (опционально).

ONNX не используется приложением: на телефоне работает LiteRT/TFLite.
Скрипт нужен, чтобы в отчёте была и вторая ветка конвертации.

Запуск (после convert_models.py):
    .venv/bin/python export_onnx.py
"""
from __future__ import annotations

import argparse
import subprocess
import sys
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parent
SAVED_DIR = ROOT / "out" / "saved_model"
ONNX_DIR = ROOT / "out" / "onnx"
GOLDEN_DIR = ROOT.parent.parent / "mobileApp/app/src/androidTest/assets/golden"
FAMILIES = ("mobilenet_v3_small", "mobilenet_v3_large", "mobilenet_v2", "resnet50_v2")


def export(family: str, opset: int) -> Path:
    saved = SAVED_DIR / family
    if not saved.exists():
        raise SystemExit(
            f"Нет SavedModel: {saved}. Сначала запустите convert_models.py"
        )
    output = ONNX_DIR / f"{family}.onnx"
    command = [
        sys.executable,
        "-m",
        "tf2onnx.convert",
        "--saved-model",
        str(saved),
        "--output",
        str(output),
        "--opset",
        str(opset),
    ]
    print("$", " ".join(command))
    subprocess.run(command, check=True)
    print(f"ONNX: {output} ({output.stat().st_size / 1e6:.2f} MB)")
    return output


def verify(family: str, onnx_path: Path) -> None:
    try:
        import onnxruntime as ort
    except ImportError:
        print("onnxruntime не установлен, проверка пропущена")
        return

    input_path = GOLDEN_DIR / "input.bin"
    golden_path = GOLDEN_DIR / f"{family}_fp32.bin"
    if not input_path.exists() or not golden_path.exists():
        print("Нет golden-файлов, проверка пропущена")
        return

    source = np.fromfile(input_path, dtype=np.float32).reshape(1, 224, 224, 3)
    golden = np.fromfile(golden_path, dtype=np.float32)
    session = ort.InferenceSession(str(onnx_path), providers=["CPUExecutionProvider"])
    input_name = session.get_inputs()[0].name
    output = session.run(None, {input_name: source})[0][0]
    max_diff = float(np.max(np.abs(output - golden)))
    print(
        f"{family}: ONNX vs TFLite FP32 max|diff|={max_diff:.3e}, "
        f"top1={int(np.argmax(output))} (TFLite={int(np.argmax(golden))})"
    )
    if max_diff > 1e-4:
        raise SystemExit(f"{family}: ONNX расходится с TFLite сильнее допуска")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--opset", type=int, default=18)
    args = parser.parse_args()

    ONNX_DIR.mkdir(parents=True, exist_ok=True)
    for family in FAMILIES:
        onnx_path = export(family, args.opset)
        verify(family, onnx_path)
    print(f"\nГотово: {ONNX_DIR}")


if __name__ == "__main__":
    main()
