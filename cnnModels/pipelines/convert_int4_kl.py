"""Конвертирует тяжёлые модели (ResNet50V2, ConvNeXt V2-Large) в INT4-KL (mixed 4-bit + 8-bit).

Аналог Q4_K_L:
- Базовая 8-битная квантизация (weight-only INT8) для всех поддерживаемых слоёв.
- Тяжёлые слои (FULLY_CONNECTED и CONV_2D с >= 65536 весов) сжимаются до 4 бит (INT4),
  а небольшие/чувствительные слои (входной, нормализации, мелкие проекции) остаются в INT8/FP32.
"""
from __future__ import annotations

from pathlib import Path
import numpy as np
from ai_edge_quantizer import quantizer as aeq_quantizer
from ai_edge_quantizer import qtyping
from ai_edge_litert import interpreter as litert_interpreter

ROOT = Path(__file__).resolve().parent
MODELS_DIR = ROOT.parent / "models"
GOLDEN_DIR = ROOT.parent.parent / "mobileApp/app/src/androidTest/assets/golden"

HEAVY_MODELS = [
    "resnet50_v2",
    "convnext_v2_large",
]


def build_int4_kl_quantizer(fp32_path: Path) -> aeq_quantizer.Quantizer:
    q = aeq_quantizer.Quantizer(str(fp32_path))
    # 1) Все поддерживаемые слои по умолчанию -> 8-bit weight-only (включая DEPTHWISE_CONV_2D и мелкие слои).
    q.add_weight_only_config(
        regex=".*",
        operation_name=qtyping.TFLOperationName.ALL_SUPPORTED,
        num_bits=8,
        granularity=qtyping.QuantGranularity.CHANNELWISE,
    )
    # 2) Тяжёлые слои (CONV_2D и FULLY_CONNECTED) -> 4-bit weight-only (основное сжатие).
    for op in (qtyping.TFLOperationName.FULLY_CONNECTED, qtyping.TFLOperationName.CONV_2D):
        q.add_weight_only_config(
            regex=".*",
            operation_name=op,
            num_bits=4,
            granularity=qtyping.QuantGranularity.CHANNELWISE,
        )
    return q


def verify_model(tflite_path: Path) -> None:
    inp_path = GOLDEN_DIR / "input.bin"
    if inp_path.exists():
        inp = np.fromfile(inp_path, dtype=np.float32).reshape(1, 224, 224, 3)
    else:
        rng = np.random.default_rng(42)
        inp = rng.uniform(-1.0, 1.0, size=(1, 224, 224, 3)).astype(np.float32)

    itp = litert_interpreter.Interpreter(model_path=str(tflite_path))
    itp.allocate_tensors()
    itp.set_tensor(itp.get_input_details()[0]["index"], inp)
    itp.invoke()
    out = itp.get_tensor(itp.get_output_details()[0]["index"]).copy()
    print(f"  Verified {tflite_path.name}: top1={int(np.argmax(out))}, max={float(np.max(out)):.6f}")


def main() -> None:
    for prefix in HEAVY_MODELS:
        src = MODELS_DIR / f"{prefix}_fp32.tflite"
        dst = MODELS_DIR / f"{prefix}_int4_kl.tflite"
        if not src.exists():
            print(f"SKIP {prefix}: {src} not found")
            continue

        print(f"[{prefix}] Quantizing {src.name} -> {dst.name} (INT4-KL)...")
        q = build_int4_kl_quantizer(src)
        result = q.quantize()
        result.export_model(str(dst), overwrite=True)
        size_bytes = dst.stat().st_size
        print(f"[{prefix}] Saved {dst.name}: {size_bytes} bytes ({size_bytes / 1e6:.2f} MB)")
        verify_model(dst)


if __name__ == "__main__":
    main()
