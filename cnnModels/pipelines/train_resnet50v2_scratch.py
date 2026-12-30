"""Эксперимент: чистая ResNet50V2 (weights=None) с нуля на локальном датасете.

Датасет должен содержать train/ и val/ с папками классов. Имена классов могут быть русскими.
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent


def main() -> None:
    # Не пытаемся парсить аргументы здесь: передаём их finetune.py.
    script = ROOT / "finetune.py"
    args = sys.argv[1:]
    command = [
        sys.executable,
        str(script),
        "--model",
        "resnet50_v2",
        "--mode",
        "scratch",
        "--output-dir",
        str(ROOT / "out" / "resnet50v2_scratch"),
        *args,
    ]
    import subprocess

    subprocess.run(command, check=True)


if __name__ == "__main__":
    main()
