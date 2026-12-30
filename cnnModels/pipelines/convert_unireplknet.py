"""Conversion pipeline for UniRepLKNet ImageNet-1k (224x224) models -> TFLite.

Usage:
    .venv/bin/python convert_unireplknet.py                 # convert all 6 models
    .venv/bin/python convert_unireplknet.py unireplknet_a   # convert one model
"""
from __future__ import annotations

import argparse
import gc
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
REPOS_DIR = ROOT / "out" / "repos"
UNIREPLKNET_DIR = REPOS_DIR / "UniRepLKNet"
MODELS_DIR = ROOT.parent / "models"
OUT_DIR = ROOT / "out"
ONNX_DIR = OUT_DIR / "onnx"
SAVED_MODEL_DIR = OUT_DIR / "saved_model"
DATA_DIR = ROOT / "data" / "imagenette2-160" / "train"

IMAGE_SIZE = 224
CALIB_LIMIT = 50

SPECS: list[tuple[str, str, str]] = [
    ("unireplknet_a", "unireplknet_a", "UniRepLKNet-A"),
    ("unireplknet_f", "unireplknet_f", "UniRepLKNet-F"),
    ("unireplknet_p", "unireplknet_p", "UniRepLKNet-P"),
    ("unireplknet_n", "unireplknet_n", "UniRepLKNet-N"),
    ("unireplknet_t", "unireplknet_t", "UniRepLKNet-T"),
    ("unireplknet_s", "unireplknet_s", "UniRepLKNet-S"),
]
PRECISIONS = ["fp32", "fp16", "int8", "drq"]


def step_export_onnx(prefix: str, fn_name: str) -> Path:
    import torch
    import torch.nn as nn

    if str(UNIREPLKNET_DIR) not in sys.path:
        sys.path.insert(0, str(UNIREPLKNET_DIR))
    import unireplknet  # type: ignore

    ONNX_DIR.mkdir(parents=True, exist_ok=True)
    onnx_path = ONNX_DIR / f"{prefix}.onnx"

    class MobileWrapper(nn.Module):
        def __init__(self, core: nn.Module):
            super().__init__()
            self.core = core
            mean = torch.tensor([0.485, 0.456, 0.406], dtype=torch.float32)
            std = torch.tensor([0.229, 0.224, 0.225], dtype=torch.float32)
            self.register_buffer("scale", (0.5 / std).view(1, 3, 1, 1))
            self.register_buffer("shift", ((0.5 - mean) / std).view(1, 3, 1, 1))

        def forward(self, x_nchw: torch.Tensor) -> torch.Tensor:
            x = x_nchw * self.scale + self.shift
            logits = self.core(x)
            return torch.softmax(logits, dim=-1)

    print(f"[{prefix}] Loading {fn_name}(in_1k_pretrained=True)...", flush=True)
    builder = getattr(unireplknet, fn_name)
    core = builder(in_1k_pretrained=True)
    core.eval()
    core.reparameterize_unireplknet()

    for m in core.modules():
        if isinstance(m, nn.GELU):
            m.approximate = "tanh"

    def _safe_grn_forward(self_grn, x):
        gx = torch.sqrt(torch.sum(x * x, dim=(1, 2), keepdim=True) + 1e-12)
        nx = gx / (gx.mean(dim=-1, keepdim=True) + 1e-6)
        if self_grn.use_bias:
            return (self_grn.gamma * nx + 1) * x + self_grn.beta
        return (self_grn.gamma * nx + 1) * x

    unireplknet.GRNwithNHWC.forward = _safe_grn_forward

    wrapped = MobileWrapper(core).eval()
    dummy = torch.zeros(1, 3, IMAGE_SIZE, IMAGE_SIZE, dtype=torch.float32)
    with torch.no_grad():
        out = wrapped(dummy)
        assert out.shape == (1, 1000), f"Unexpected output shape: {out.shape}"

    print(f"[{prefix}] Exporting ONNX -> {onnx_path}", flush=True)
    torch.onnx.export(
        wrapped,
        (dummy,),
        str(onnx_path),
        input_names=["input"],
        output_names=["probabilities"],
        opset_version=13,
        do_constant_folding=True,
        dynamo=False,
    )
    print(f"[{prefix}] ONNX saved ({onnx_path.stat().st_size / 1e6:.2f} MB)", flush=True)
    del wrapped, core
    gc.collect()
    return onnx_path


def step_onnx2tf(prefix: str) -> Path:
    import onnx2tf

    onnx_path = ONNX_DIR / f"{prefix}.onnx"
    sm_dir = SAVED_MODEL_DIR / prefix
    if sm_dir.exists():
        shutil.rmtree(sm_dir)
    sm_dir.mkdir(parents=True, exist_ok=True)

    print(f"[{prefix}] Running onnx2tf -> {sm_dir}", flush=True)
    onnx2tf.convert(
        input_onnx_file_path=str(onnx_path),
        output_folder_path=str(sm_dir),
        copy_onnx_input_output_names_to_tflite=True,
        tflite_backend="tf_converter",
        disable_strict_mode=True,
        non_verbose=True,
    )
    print(f"[{prefix}] SavedModel ready: {sm_dir}", flush=True)
    return sm_dir


def _representative_dataset():
    import numpy as np
    from PIL import Image

    if not DATA_DIR.exists():
        for _ in range(10):
            yield [np.zeros((1, IMAGE_SIZE, IMAGE_SIZE, 3), dtype=np.float32)]
        return

    paths = sorted(p for p in DATA_DIR.rglob("*") if p.suffix.lower() in {".jpeg", ".jpg", ".png"})
    step = max(1, len(paths) // CALIB_LIMIT)
    selected = paths[::step][:CALIB_LIMIT]
    for p in selected:
        img = Image.open(p).convert("RGB")
        w, h = img.size
        side = min(w, h)
        left = (w - side) // 2
        top = (h - side) // 2
        img = img.crop((left, top, left + side, top + side)).resize((IMAGE_SIZE, IMAGE_SIZE), Image.Resampling.BILINEAR)
        arr = np.asarray(img, dtype=np.float32) / 127.5 - 1.0
        yield [arr[None, ...]]


def step_convert_tflite(prefix: str, precision: str) -> Path:
    import tensorflow as tf

    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    sm_dir = SAVED_MODEL_DIR / prefix
    out_path = MODELS_DIR / f"{prefix}_{precision}.tflite"

    converter = tf.lite.TFLiteConverter.from_saved_model(str(sm_dir))
    if precision == "fp32":
        pass
    elif precision == "fp16":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.target_spec.supported_types = [tf.float16]
    elif precision == "drq":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
    elif precision == "int8":
        converter.optimizations = [tf.lite.Optimize.DEFAULT]
        converter.representative_dataset = _representative_dataset
        converter.target_spec.supported_ops = [
            tf.lite.OpsSet.TFLITE_BUILTINS_INT8,
            tf.lite.OpsSet.TFLITE_BUILTINS,
        ]
        converter.inference_input_type = tf.float32
        converter.inference_output_type = tf.float32
    else:
        raise ValueError(f"Unknown precision: {precision}")

    tflite_model = converter.convert()
    out_path.write_bytes(tflite_model)
    print(f"[{prefix}] Saved {out_path.name} ({out_path.stat().st_size} bytes)", flush=True)
    del tflite_model, converter
    gc.collect()

    import numpy as np
    from ai_edge_litert import interpreter as litert_interpreter
    itp = litert_interpreter.Interpreter(model_path=str(out_path))
    itp.allocate_tensors()
    itp.set_tensor(itp.get_input_details()[0]["index"], np.zeros((1, IMAGE_SIZE, IMAGE_SIZE, 3), dtype=np.float32))
    itp.invoke()
    out = itp.get_tensor(itp.get_output_details()[0]["index"])
    print(f"[{prefix}] Verified {out_path.name}: shape={out.shape}, sum={float(out.sum()):.4f}", flush=True)
    return out_path


def run_sub(args: list[str]) -> None:
    cmd = [sys.executable, str(Path(__file__).resolve()), *args]
    subprocess.run(cmd, check=True)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--step", choices=["export", "onnx2tf", "tflite"], default=None)
    parser.add_argument("target", nargs="?", default=None)
    parser.add_argument("precision", nargs="?", default=None)
    args = parser.parse_args()

    spec_map = {prefix: (prefix, fn_name, name) for prefix, fn_name, name in SPECS}

    if args.step == "export":
        prefix, fn_name, _ = spec_map[args.target]
        step_export_onnx(prefix, fn_name)
        return
    if args.step == "onnx2tf":
        step_onnx2tf(args.target)
        return
    if args.step == "tflite":
        step_convert_tflite(args.target, args.precision)
        return

    targets = [spec_map[args.target]] if args.target else SPECS
    for prefix, fn_name, name in targets:
        print(f"\n=== Converting {name} [{prefix}] ===", flush=True)
        run_sub(["--step", "export", prefix])
        run_sub(["--step", "onnx2tf", prefix])
        for prec in PRECISIONS:
            run_sub(["--step", "tflite", prefix, prec])
        sm_dir = SAVED_MODEL_DIR / prefix
        if sm_dir.exists():
            shutil.rmtree(sm_dir)


if __name__ == "__main__":
    main()
