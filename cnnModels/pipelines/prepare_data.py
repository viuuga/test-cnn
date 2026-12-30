"""Загрузка ImageNette и словаря классов ImageNet для калибровки/оценки.

Запуск:
    python prepare_data.py
"""
from __future__ import annotations

import json
import tarfile
import urllib.request
from pathlib import Path

DATA_DIR = Path(__file__).resolve().parent / "data"
IMAGENETTE_URL = "https://s3.amazonaws.com/fast-ai-imageclas/imagenette2-160.tgz"
LABELS_URL = "https://storage.googleapis.com/download.tensorflow.org/data/imagenet_class_index.json"


def download(url: str, destination: Path) -> None:
    if destination.exists():
        print(f"skip {destination.name}")
        return
    print(f"download {url}")
    with urllib.request.urlopen(url) as response, destination.open("wb") as output:
        output.write(response.read())


def main() -> None:
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    archive = DATA_DIR / "imagenette2-160.tgz"
    download(IMAGENETTE_URL, archive)
    dataset_dir = DATA_DIR / "imagenette2-160"
    if not dataset_dir.exists():
        print("extract imagenette")
        with tarfile.open(archive) as tar:
            tar.extractall(DATA_DIR)
    download(LABELS_URL, DATA_DIR / "imagenet_class_index.json")

    with (DATA_DIR / "imagenet_class_index.json").open() as source:
        class_index = json.load(source)
    labels_path = Path(__file__).resolve().parent.parent.parent / "mobileApp/app/src/main/assets/labels/imagenet_labels.txt"
    labels_path.parent.mkdir(parents=True, exist_ok=True)
    labels = [class_index[str(index)][1] for index in range(1000)]
    labels_path.write_text("\n".join(labels) + "\n")
    print(f"labels: {labels_path} ({len(labels)})")

    wnids = {value[0] for value in class_index.values()}
    dataset_wnids = {path.name for path in (dataset_dir / "val").iterdir() if path.is_dir()}
    missing = dataset_wnids - wnids
    print(f"imagenette classes: {sorted(dataset_wnids)}")
    print(f"missing in imagenet index: {missing}")


if __name__ == "__main__":
    main()
