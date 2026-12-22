#!/usr/bin/env python3
# ============================================================
# python_ai_service/evaluate.py — ViT Evaluation & Metrics
#
# Usage:
#   cd python_ai_service
#   python evaluate.py --data-dir data/PlantVillage
#   python evaluate.py --test-images-dir TEST-IMAGES
#   python evaluate.py --synthetic-smoke-test
# ============================================================

import os
import sys
import json
import argparse

import numpy as np
import torch
import torch.nn.functional as F
from torch.utils.data import DataLoader, Subset, TensorDataset
from torchvision import datasets, transforms
from sklearn.metrics import (
    accuracy_score,
    precision_recall_fscore_support,
    classification_report,
)
from tqdm import tqdm

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from config import (
    DATA_DIR,
    CHECKPOINT_DIR,
    OUTPUT_DIR,
    IMAGE_SIZE,
    TRAIN_RATIO,
    VAL_RATIO,
    RANDOM_SEED,
    BATCH_SIZE,
    CLASS_NAMES,
    NUM_CLASSES,
)
from models.vit_model import VisionTransformer
from utils.preprocessing import preprocess_image


def _is_timm_checkpoint(state_dict: dict) -> bool:
    all_keys = " ".join(state_dict.keys())
    return "mlp.fc1" in all_keys or "patch_embed.proj.weight" in all_keys


def load_trained_model(checkpoint_path: str, device: torch.device, num_classes: int = NUM_CLASSES):
    """Load best_model.pth, auto-detecting timm vs custom VisionTransformer."""
    if not os.path.exists(checkpoint_path):
        raise FileNotFoundError(f"Checkpoint not found: {checkpoint_path}")

    saved = torch.load(checkpoint_path, map_location=device, weights_only=False)
    state_dict = saved["model"]

    if _is_timm_checkpoint(state_dict):
        import timm
        model = timm.create_model("vit_base_patch16_224", pretrained=False, num_classes=num_classes)
        arch = "timm"
    else:
        model = VisionTransformer(num_classes=num_classes)
        arch = "custom"

    model.load_state_dict(state_dict)
    model.to(device).eval()
    print(
        f"[Eval] Loaded {arch} checkpoint: {checkpoint_path} "
        f"(epoch={saved.get('epoch', '?')}, val_acc={saved.get('val_acc', 0.0):.2f}%)"
    )
    return model


@torch.no_grad()
def evaluate_loader(model, loader: DataLoader, device: torch.device, class_names: list[str]) -> dict:
    """Compute accuracy, precision, recall, F1, and per-class report on a DataLoader."""
    all_preds = []
    all_labels = []

    for images, labels in tqdm(loader, desc="Evaluating", leave=False):
        images = images.to(device, non_blocking=True)
        logits = model(images)
        preds = logits.argmax(dim=1).cpu().numpy()
        all_preds.extend(preds.tolist())
        all_labels.extend(labels.numpy().tolist())

    acc = accuracy_score(all_labels, all_preds)
    macro_p, macro_r, macro_f1, _ = precision_recall_fscore_support(
        all_labels, all_preds, average="macro", zero_division=0
    )
    weighted_p, weighted_r, weighted_f1, _ = precision_recall_fscore_support(
        all_labels, all_preds, average="weighted", zero_division=0
    )

    present_labels = sorted(set(all_labels) | set(all_preds))
    present_names = [
        class_names[i] if i < len(class_names) else f"class_{i}"
        for i in present_labels
    ]
    report = classification_report(
        all_labels,
        all_preds,
        labels=present_labels,
        target_names=present_names,
        zero_division=0,
        output_dict=True,
    )

    return {
        "num_samples": len(all_labels),
        "accuracy": round(float(acc), 4),
        "accuracy_percent": round(float(acc) * 100.0, 2),
        "macro_precision": round(float(macro_p), 4),
        "macro_recall": round(float(macro_r), 4),
        "macro_f1": round(float(macro_f1), 4),
        "weighted_precision": round(float(weighted_p), 4),
        "weighted_recall": round(float(weighted_r), 4),
        "weighted_f1": round(float(weighted_f1), 4),
        "classification_report": report,
    }


@torch.no_grad()
def predict_image_directory(model, image_dir: str, device: torch.device, class_names: list[str]) -> list[dict]:
    """Run inference on all image files inside a directory (e.g., TEST-IMAGES)."""
    if not os.path.isdir(image_dir):
        raise FileNotFoundError(f"Test images directory not found: {image_dir}")

    exts = (".jpg", ".jpeg", ".png", ".bmp", ".webp")
    files = sorted(
        f for f in os.listdir(image_dir)
        if os.path.isfile(os.path.join(image_dir, f)) and f.lower().endswith(exts)
    )
    if not files:
        raise ValueError(f"No image files found in {image_dir}")

    results = []
    for fname in files:
        fpath = os.path.join(image_dir, fname)
        tensor = preprocess_image(fpath).to(device)
        probs = F.softmax(model(tensor), dim=1)[0]
        top_prob, top_idx = probs.max(dim=0)
        pred_label = class_names[top_idx.item()] if top_idx.item() < len(class_names) else f"class_{top_idx.item()}"
        results.append({
            "file": fname,
            "predicted_class": pred_label,
            "confidence_percent": round(float(top_prob.item()) * 100.0, 2),
        })
    return results


def build_test_loader(data_dir: str, batch_size: int = BATCH_SIZE, num_workers: int = 2, seed: int = RANDOM_SEED):
    """Build deterministic 15% test split matching train.py."""
    if not os.path.isdir(data_dir):
        raise FileNotFoundError(
            f"Dataset directory not found: {data_dir}. "
            "Place PlantVillage class folders inside python_ai_service/data/PlantVillage "
            "or pass --data-dir <path>."
        )

    eval_tf = transforms.Compose([
        transforms.Resize((IMAGE_SIZE, IMAGE_SIZE)),
        transforms.ToTensor(),
        transforms.Normalize(mean=[0.485, 0.456, 0.406],
                             std=[0.229, 0.224, 0.225]),
    ])
    dataset = datasets.ImageFolder(data_dir, transform=eval_tf)
    if len(dataset) == 0:
        raise ValueError(f"No images found in dataset directory: {data_dir}")

    n_total = len(dataset)
    indices = np.random.default_rng(seed).permutation(n_total).tolist()
    n_train = int(n_total * TRAIN_RATIO)
    n_val = int(n_total * VAL_RATIO)
    test_idx = indices[n_train + n_val:]
    if not test_idx:
        test_idx = indices

    loader = DataLoader(
        Subset(dataset, test_idx),
        batch_size=batch_size,
        shuffle=False,
        num_workers=num_workers,
        pin_memory=torch.cuda.is_available(),
    )
    return loader, dataset.classes


def run_synthetic_smoke_test(checkpoint_path: str, device: torch.device) -> None:
    """Verify checkpoint loading and metric computation on synthetic tensors."""
    model = load_trained_model(checkpoint_path, device, num_classes=NUM_CLASSES)
    x = torch.randn(6, 3, IMAGE_SIZE, IMAGE_SIZE)
    y = torch.tensor([0, 1, 2, 3, 4, 5], dtype=torch.long)
    loader = DataLoader(TensorDataset(x, y), batch_size=3, shuffle=False)
    metrics = evaluate_loader(model, loader, device, CLASS_NAMES)
    print(
        f"[SmokeTest] samples={metrics['num_samples']} "
        f"acc={metrics['accuracy_percent']:.2f}% macro_f1={metrics['macro_f1']:.4f} "
        f"weighted_f1={metrics['weighted_f1']:.4f}"
    )


def main():
    parser = argparse.ArgumentParser(description="Evaluate ViT-B/16 checkpoint")
    parser.add_argument("--checkpoint", default=os.path.join(CHECKPOINT_DIR, "best_model.pth"),
                        help="Path to best_model.pth")
    parser.add_argument("--data-dir", default=DATA_DIR, help="Path to PlantVillage ImageFolder directory")
    parser.add_argument("--test-images-dir", default=None,
                        help="Optional directory of unlabelled images (e.g., TEST-IMAGES) for batch prediction")
    parser.add_argument("--batch-size", type=int, default=BATCH_SIZE)
    parser.add_argument("--num-workers", type=int, default=2)
    parser.add_argument("--output-dir", default=OUTPUT_DIR)
    parser.add_argument("--synthetic-smoke-test", action="store_true",
                        help="Verify checkpoint loading and evaluation metrics on synthetic tensors")
    args = parser.parse_args()

    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    print(f"[Eval] Device: {device}")

    if args.synthetic_smoke_test:
        run_synthetic_smoke_test(args.checkpoint, device)
        return

    os.makedirs(args.output_dir, exist_ok=True)
    model = load_trained_model(args.checkpoint, device, num_classes=NUM_CLASSES)

    if args.test_images_dir:
        predictions = predict_image_directory(model, args.test_images_dir, device, CLASS_NAMES)
        out_path = os.path.join(args.output_dir, "test_images_predictions.json")
        with open(out_path, "w", encoding="utf-8") as f:
            json.dump(predictions, f, indent=2)
        for item in predictions:
            print(f"  {item['file']} → {item['predicted_class']} ({item['confidence_percent']:.2f}%)")
        print(f"[Eval] Saved {len(predictions)} predictions → {out_path}")
        return

    test_loader, classes = build_test_loader(
        args.data_dir, batch_size=args.batch_size, num_workers=args.num_workers
    )
    metrics = evaluate_loader(model, test_loader, device, classes)

    out_path = os.path.join(args.output_dir, "evaluation_metrics.json")
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(metrics, f, indent=2)

    print(
        f"[Eval] Samples={metrics['num_samples']} | "
        f"Accuracy={metrics['accuracy_percent']:.2f}% | "
        f"Macro F1={metrics['macro_f1']:.4f} | "
        f"Weighted F1={metrics['weighted_f1']:.4f}"
    )
    print(f"[Eval] Metrics saved → {out_path}")


if __name__ == "__main__":
    main()
