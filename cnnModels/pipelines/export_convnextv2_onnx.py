"""Экспортирует ConvNeXt V2-Large (timm) в ONNX без Erf и int64 ReduceMean (под TFLITE_BUILTINS)."""
from __future__ import annotations

from pathlib import Path

import numpy as np
import onnx
import onnxruntime as ort
import timm
import torch
import torch.nn as nn

ROOT = Path(__file__).resolve().parent
ONNX_PATH = ROOT / "out" / "onnx" / "convnext_v2_large.onnx"
GOLDEN_IN = ROOT.parent.parent / "mobileApp/app/src/androidTest/assets/golden/input.bin"
MODEL_NAME = "convnextv2_large.fcmae_ft_in22k_in1k"
IMAGE_SIZE = 224


class TFLiteFriendlyGELU(nn.Module):
    def forward(self, x: torch.Tensor) -> torch.Tensor:
        return 0.5 * x * (1.0 + torch.tanh(0.7978845608028654 * (x + 0.044715 * x * x * x)))


class TFLiteFriendlyGRN(nn.Module):
    def __init__(self, orig: nn.Module) -> None:
        super().__init__()
        self.weight = orig.weight
        self.bias = orig.bias
        self.eps = orig.eps
        self.channels = orig.weight.shape[-1]

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        gx = torch.sqrt(torch.sum(x * x, dim=(1, 2), keepdim=True) + 1e-12)
        mean_gx = torch.sum(gx, dim=-1, keepdim=True) * (1.0 / float(self.channels))
        nx = gx / (mean_gx + self.eps)
        return self.weight * (x * nx) + self.bias + x


def patch_for_tflite(module: nn.Module) -> int:
    replaced = 0
    for name, child in list(module.named_children()):
        cname = child.__class__.__name__
        if "GELU" in cname:
            setattr(module, name, TFLiteFriendlyGELU())
            replaced += 1
        elif cname == "GlobalResponseNorm":
            setattr(module, name, TFLiteFriendlyGRN(child))
            replaced += 1
        else:
            replaced += patch_for_tflite(child)
    return replaced


class ConvNeXtV2MobileWrapper(nn.Module):
    def __init__(self, backbone: nn.Module) -> None:
        super().__init__()
        self.backbone = backbone
        self.register_buffer("mean", torch.tensor([0.485, 0.456, 0.406], dtype=torch.float32).view(1, 1, 1, 3))
        self.register_buffer("std", torch.tensor([0.229, 0.224, 0.225], dtype=torch.float32).view(1, 1, 1, 3))

    def forward(self, x_nhwc: torch.Tensor) -> torch.Tensor:
        x_01 = (x_nhwc + 1.0) * 0.5
        x_norm = (x_01 - self.mean) / self.std
        x_nchw = x_norm.permute(0, 3, 1, 2).contiguous()
        logits = self.backbone(x_nchw)
        return torch.softmax(logits, dim=-1)


def main() -> None:
    ONNX_PATH.parent.mkdir(parents=True, exist_ok=True)
    backbone = timm.create_model(MODEL_NAME, pretrained=True).eval()
    count = patch_for_tflite(backbone)
    print(f"Patched {count} GELU/GRN modules")
    wrapper = ConvNeXtV2MobileWrapper(backbone).eval()

    inp = np.fromfile(GOLDEN_IN, dtype=np.float32).reshape(1, IMAGE_SIZE, IMAGE_SIZE, 3)
    with torch.no_grad():
        torch_out = wrapper(torch.from_numpy(inp)).numpy()
    print("PyTorch top-1:", int(np.argmax(torch_out)), "prob:", float(np.max(torch_out)))

    dummy = torch.zeros(1, IMAGE_SIZE, IMAGE_SIZE, 3, dtype=torch.float32)
    torch.onnx.export(
        wrapper,
        dummy,
        str(ONNX_PATH),
        input_names=["input"],
        output_names=["probabilities"],
        opset_version=18,
        do_constant_folding=True,
        dynamo=False,
    )
    del wrapper, backbone

    model = onnx.load(str(ONNX_PATH), load_external_data=False)
    erfs = [n.name for n in model.graph.node if n.op_type == "Erf"]
    print("Erf nodes in ONNX:", len(erfs))
    assert len(erfs) == 0, f"Unexpected Erf nodes: {erfs}"

    sess = ort.InferenceSession(str(ONNX_PATH), providers=["CPUExecutionProvider"])
    onnx_out = sess.run(None, {"input": inp})[0]
    print("ONNX vs PyTorch max|diff|:", float(np.max(np.abs(torch_out - onnx_out))))


if __name__ == "__main__":
    main()
