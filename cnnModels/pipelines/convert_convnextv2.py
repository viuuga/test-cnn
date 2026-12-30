"""Экспорт ConvNeXt V2-Large (timm) в ONNX и TFLite (FP32/FP16/INT8/DRQ) через SavedModel.

Вход модели совпадает с Preprocessor.kt: NHWC [1, 224, 224, 3] в диапазоне [-1, 1].
Внутри графа выполняется пересчёт из [-1, 1] в ImageNet mean/std и softmax по 1000 классам.
GELU заменяется на tanh-аппроксимацию, а mean в GRN — на sum * (1/C), чтобы все операции
были нативными TFLITE_BUILTINS без tf.Erf и int64 tf.Mean.
"""
from __future__ import annotations

import shutil
import subprocess
import sys
from pathlib import Path

import numpy as np
import onnxruntime as ort
import tensorflow as tf
import timm
import torch
import torch.nn as nn
import keras

ROOT = Path(__file__).resolve().parent
DATA_DIR = ROOT / "data"
OUT_DIR = ROOT / "out"
ASSETS_DIR = ROOT.parent / "models"
GOLDEN_DIR = ROOT.parent.parent / "mobileApp/app/src/androidTest/assets/golden"
ONNX_DIR = OUT_DIR / "onnx"
SAVED_DIR = OUT_DIR / "saved_model" / "convnext_v2_large"

IMAGE_SIZE = 224
CALIBRATION_IMAGES = 20
MODEL_NAME = "convnextv2_large.fcmae_ft_in22k_in1k"
PREFIX = "convnext_v2_large"


class TFLiteFriendlyGRN(nn.Module):
    """GlobalResponseNorm без ReduceMean с int64 осью (sum * 1/C)."""

    def __init__(self, orig: nn.Module) -> None:
        super().__init__()
        self.weight = orig.weight
        self.bias = orig.bias
        self.eps = orig.eps
        self.channels = orig.weight.shape[-1]

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        # timm GlobalResponseNorm (channels_last=True в ConvNeXt V2): x [B, H, W, C]
        gx = torch.sqrt(torch.sum(x * x, dim=(1, 2), keepdim=True) + 1e-12)
        mean_gx = torch.sum(gx, dim=-1, keepdim=True) * (1.0 / float(self.channels))
        nx = gx / (mean_gx + self.eps)
        return self.weight * (x * nx) + self.bias + x


def patch_for_tflite(module: nn.Module) -> None:
    for name, child in list(module.named_children()):
        if isinstance(child, nn.GELU):
            setattr(module, name, nn.GELU(approximate="tanh"))
        elif child.__class__.__name__ == "GlobalResponseNorm":
            setattr(module, name, TFLiteFriendlyGRN(child))
        else:
            patch_for_tflite(child)


class ConvNeXtV2MobileWrapper(nn.Module):
    """Оборачивает timm ConvNeXt V2 под вход NHWC [-1, 1] и выход softmax [1, 1000]."""

    def __init__(self, backbone: nn.Module) -> None:
        super().__init__()
        self.backbone = backbone
        mean = torch.tensor([0.485, 0.456, 0.406], dtype=torch.float32).view(1, 1, 1, 3)
        std = torch.tensor([0.229, 0.224, 0.225], dtype=torch.float32).view(1, 1, 1, 3)
        self.register_buffer("mean", mean)
        self.register_buffer("std", std)

    def forward(self, x_nhwc: torch.Tensor) -> torch.Tensor:
        x_01 = (x_nhwc + 1.0) * 0.5
        x_norm = (x_01 - self.mean) / self.std
        x_nchw = x_norm.permute(0, 3, 1, 2).contiguous()
        logits = self.backbone(x_nchw)
        return torch.softmax(logits, dim=-1)


def calibration_images(limit: int) -> list[Path]:
    paths = sorted((DATA_DIR / "imagenette2-160" / "train").rglob("*.JPEG"))
    if len(paths) < limit:
        raise RuntimeError(f"Мало изображений для калибровки: {len(paths)} < {limit}")
    step = max(1, len(paths) // limit)
    return paths[::step][:limit]


def load_image(path: Path) -> np.ndarray:
    image = keras.utils.load_img(
        path,
        target_size=(IMAGE_SIZE, IMAGE_SIZE),
        keep_aspect_ratio=True,
        interpolation="bilinear",
    )
    array = keras.utils.img_to_array(image).astype(np.float32) / 127.5 - 1.0
    return array[None, ...]


def make_representative_dataset(paths: list[Path]):
    samples = [load_image(p) for p in paths]

    def gen():
        for s in samples:
            yield [s]

    return gen


def run_tflite(model_path: Path, input_data: np.ndarray) -> np.ndarray:
    from tensorflow.lite.python.interpreter import OpResolverType

    interpreter = tf.lite.Interpreter(
        model_path=str(model_path),
        experimental_op_resolver_type=OpResolverType.BUILTIN_WITHOUT_DEFAULT_DELEGATES,
    )
    interpreter.allocate_tensors()
    in_det = interpreter.get_input_details()[0]
    out_det = interpreter.get_output_details()[0]
    interpreter.set_tensor(in_det["index"], input_data)
    interpreter.invoke()
    return interpreter.get_tensor(out_det["index"]).copy()


def convert_variant(saved_dir: Path, precision: str, calibrate) -> bytes:
    converter = tf.lite.TFLiteConverter.from_saved_model(str(saved_dir))
    if precision == "fp16":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.target_spec.supported_types = [tf.float16]
    elif precision == "int8":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.representative_dataset = calibrate
        converter.target_spec.supported_ops = [
            tf.lite.OpsSet.TFLITE_BUILTINS_INT8,
            tf.lite.OpsSet.TFLITE_BUILTINS,
        ]
        converter.inference_input_type = tf.float32
        converter.inference_output_type = tf.float32
    elif precision == "drq":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
    return converter.convert()


def main() -> None:
    ONNX_DIR.mkdir(parents=True, exist_ok=True)
    ASSETS_DIR.mkdir(parents=True, exist_ok=True)
    GOLDEN_DIR.mkdir(parents=True, exist_ok=True)

    golden_input = np.fromfile(GOLDEN_DIR / "input.bin", dtype=np.float32).reshape(1, IMAGE_SIZE, IMAGE_SIZE, 3)

    print(f"Loading {MODEL_NAME}...")
    backbone = timm.create_model(MODEL_NAME, pretrained=True).eval()
    patch_for_tflite(backbone)
    wrapper = ConvNeXtV2MobileWrapper(backbone).eval()

    with torch.no_grad():
        torch_out = wrapper(torch.from_numpy(golden_input)).numpy()
    print("PyTorch (patched) top-1:", int(np.argmax(torch_out)), "prob:", float(np.max(torch_out)))

    onnx_path = ONNX_DIR / f"{PREFIX}.onnx"
    print(f"Exporting ONNX to {onnx_path}...")
    dummy = torch.zeros(1, IMAGE_SIZE, IMAGE_SIZE, 3, dtype=torch.float32)
    torch.onnx.export(
        wrapper,
        dummy,
        str(onnx_path),
        input_names=["input"],
        output_names=["probabilities"],
        opset_version=18,
        do_constant_folding=True,
        dynamo=False,
    )

    sess = ort.InferenceSession(str(onnx_path), providers=["CPUExecutionProvider"])
    onnx_out = sess.run(None, {"input": golden_input})[0]
    print("ONNX vs PyTorch max|diff|:", float(np.max(np.abs(torch_out - onnx_out))))

    if SAVED_DIR.exists():
        shutil.rmtree(SAVED_DIR)
    print(f"Converting ONNX -> SavedModel via onnx2tf (-tb tf_converter -dsm) in {SAVED_DIR}...")
    onnx2tf_bin = Path(sys.executable).parent / "onnx2tf"
    subprocess.run(
        [
            str(onnx2tf_bin),
            "-i", str(onnx_path),
            "-o", str(SAVED_DIR),
            "-kat", "input",
            "-tb", "tf_converter",
            "-dsm",
        ],
        check=True,
    )

    calibrate = make_representative_dataset(calibration_images(CALIBRATION_IMAGES))

    fp32_out = None
    for precision in ("fp32", "fp16", "drq", "int8"):
        print(f"Converting TFLite {precision}...")
        tflite_bytes = convert_variant(SAVED_DIR, precision, calibrate)
        dst_file = ASSETS_DIR / f"{PREFIX}_{precision}.tflite"
        dst_file.write_bytes(tflite_bytes)

        tflite_out = run_tflite(dst_file, golden_input)
        (GOLDEN_DIR / f"{PREFIX}_{precision}.bin").write_bytes(tflite_out.astype(np.float32).tobytes())

        if fp32_out is None:
            fp32_out = tflite_out
            diff = float(np.max(np.abs(onnx_out - tflite_out)))
            print(f"  {precision}: {dst_file.stat().st_size/1e6:.2f} MB | vs ONNX max|diff|={diff:.2e} | top1={int(np.argmax(tflite_out))}")
        else:
            diff = float(np.max(np.abs(fp32_out - tflite_out)))
            print(f"  {precision}: {dst_file.stat().st_size/1e6:.2f} MB | vs FP32 max|diff|={diff:.2e} | top1={int(np.argmax(tflite_out))}")


if __name__ == "__main__":
    main()
