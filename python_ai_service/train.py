#!/usr/bin/env python3
# ============================================================
# python_ai_service/train.py — ViT Training Pipeline
#
# Usage:
#   cd python_ai_service
#   python train.py --data-dir data/PlantVillage --epochs 30 --arch timm
#   python train.py --synthetic-smoke-test
# ============================================================

import os
import sys
import json
import time
import argparse
import random

import numpy as np
import torch
import torch.nn as nn
from torch.utils.data import DataLoader, Subset, TensorDataset
from torchvision import datasets, transforms
from tqdm import tqdm

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from config import (
    DATA_DIR,
    CHECKPOINT_DIR,
    OUTPUT_DIR,
    IMAGE_SIZE,
    TRAIN_RATIO,
    VAL_RATIO,
    TEST_RATIO,
    RANDOM_SEED,
    BATCH_SIZE,
    LEARNING_RATE,
    NUM_EPOCHS,
    WEIGHT_DECAY,
    SCHEDULER_STEP,
    SCHEDULER_GAMMA,
    NUM_CLASSES,
)
from models.vit_model import VisionTransformer, save_checkpoint


def set_seed(seed: int = RANDOM_SEED) -> None:
    """Set random seeds for reproducible dataset splits and training."""
    random.seed(seed)
    np.random.seed(seed)
    torch.manual_seed(seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(seed)


def get_transforms(img_size: int = IMAGE_SIZE):
    """Return training (augmented) and validation/test transforms."""
    train_tf = transforms.Compose([
        transforms.RandomResizedCrop(img_size, scale=(0.8, 1.0)),
        transforms.RandomHorizontalFlip(),
        transforms.RandomVerticalFlip(p=0.2),
        transforms.RandomRotation(15),
        transforms.ColorJitter(brightness=0.2, contrast=0.2, saturation=0.2),
        transforms.ToTensor(),
        transforms.Normalize(mean=[0.485, 0.456, 0.406],
                             std=[0.229, 0.224, 0.225]),
    ])
    eval_tf = transforms.Compose([
        transforms.Resize((img_size, img_size)),
        transforms.ToTensor(),
        transforms.Normalize(mean=[0.485, 0.456, 0.406],
                             std=[0.229, 0.224, 0.225]),
    ])
    return train_tf, eval_tf


def build_dataloaders(
    data_dir: str,
    batch_size: int = BATCH_SIZE,
    num_workers: int = 2,
    seed: int = RANDOM_SEED,
):
    """
    Load an ImageFolder dataset and split deterministically into
    train (70%), val (15%), and test (15%) DataLoaders.
    """
    if not os.path.isdir(data_dir):
        raise FileNotFoundError(
            f"Dataset directory not found: {data_dir}. "
            "Place PlantVillage class folders inside python_ai_service/data/PlantVillage "
            "or pass --data-dir <path>."
        )

    train_tf, eval_tf = get_transforms()
    full_train = datasets.ImageFolder(data_dir, transform=train_tf)
    full_eval = datasets.ImageFolder(data_dir, transform=eval_tf)

    if len(full_train) == 0:
        raise ValueError(f"No images found in dataset directory: {data_dir}")

    n_total = len(full_train)
    indices = np.random.default_rng(seed).permutation(n_total).tolist()

    n_train = int(n_total * TRAIN_RATIO)
    n_val = int(n_total * VAL_RATIO)

    train_idx = indices[:n_train]
    val_idx = indices[n_train:n_train + n_val]
    test_idx = indices[n_train + n_val:]

    pin_memory = torch.cuda.is_available()
    train_loader = DataLoader(
        Subset(full_train, train_idx),
        batch_size=batch_size,
        shuffle=True,
        num_workers=num_workers,
        pin_memory=pin_memory,
    )
    val_loader = DataLoader(
        Subset(full_eval, val_idx),
        batch_size=batch_size,
        shuffle=False,
        num_workers=num_workers,
        pin_memory=pin_memory,
    )
    test_loader = DataLoader(
        Subset(full_eval, test_idx),
        batch_size=batch_size,
        shuffle=False,
        num_workers=num_workers,
        pin_memory=pin_memory,
    )
    return train_loader, val_loader, test_loader, full_train.classes


def build_model(arch: str = "timm", num_classes: int = NUM_CLASSES, pretrained: bool = True):
    """Instantiate either timm ViT-B/16 or the custom VisionTransformer."""
    if arch == "timm":
        import timm
        return timm.create_model(
            "vit_base_patch16_224",
            pretrained=pretrained,
            num_classes=num_classes,
        )
    if arch == "custom":
        return VisionTransformer(num_classes=num_classes)
    raise ValueError(f"Unsupported architecture '{arch}'. Choose 'timm' or 'custom'.")


def train_one_epoch(
    model: nn.Module,
    loader: DataLoader,
    criterion: nn.Module,
    optimizer: torch.optim.Optimizer,
    device: torch.device,
    scaler=None,
) -> tuple[float, float]:
    """Run one training epoch and return (average_loss, accuracy_percent)."""
    model.train()
    running_loss = 0.0
    correct = 0
    total = 0

    for images, labels in tqdm(loader, desc="Train", leave=False):
        images = images.to(device, non_blocking=True)
        labels = labels.to(device, non_blocking=True)

        optimizer.zero_grad(set_to_none=True)

        if scaler is not None and device.type == "cuda":
            with torch.amp.autocast("cuda"):
                logits = model(images)
                loss = criterion(logits, labels)
            scaler.scale(loss).backward()
            scaler.step(optimizer)
            scaler.update()
        else:
            logits = model(images)
            loss = criterion(logits, labels)
            loss.backward()
            optimizer.step()

        batch_size = labels.size(0)
        running_loss += loss.item() * batch_size
        preds = logits.argmax(dim=1)
        correct += (preds == labels).sum().item()
        total += batch_size

    avg_loss = running_loss / max(total, 1)
    acc = 100.0 * correct / max(total, 1)
    return avg_loss, acc


@torch.no_grad()
def validate(
    model: nn.Module,
    loader: DataLoader,
    criterion: nn.Module,
    device: torch.device,
) -> tuple[float, float]:
    """Evaluate model on a validation/test DataLoader."""
    model.eval()
    running_loss = 0.0
    correct = 0
    total = 0

    for images, labels in tqdm(loader, desc="Val", leave=False):
        images = images.to(device, non_blocking=True)
        labels = labels.to(device, non_blocking=True)

        logits = model(images)
        loss = criterion(logits, labels)

        batch_size = labels.size(0)
        running_loss += loss.item() * batch_size
        preds = logits.argmax(dim=1)
        correct += (preds == labels).sum().item()
        total += batch_size

    avg_loss = running_loss / max(total, 1)
    acc = 100.0 * correct / max(total, 1)
    return avg_loss, acc


def run_synthetic_smoke_test(arch: str = "custom") -> None:
    """Verify train_one_epoch and validate using tiny synthetic tensors."""
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    x = torch.randn(8, 3, IMAGE_SIZE, IMAGE_SIZE)
    y = torch.randint(0, NUM_CLASSES, (8,))
    loader = DataLoader(TensorDataset(x, y), batch_size=4, shuffle=True)

    model = build_model(arch=arch, num_classes=NUM_CLASSES, pretrained=False).to(device)
    criterion = nn.CrossEntropyLoss()
    optimizer = torch.optim.AdamW(model.parameters(), lr=LEARNING_RATE, weight_decay=WEIGHT_DECAY)

    train_loss, train_acc = train_one_epoch(model, loader, criterion, optimizer, device)
    val_loss, val_acc = validate(model, loader, criterion, device)
    print(
        f"[SmokeTest] arch={arch} train_loss={train_loss:.4f} train_acc={train_acc:.2f}% "
        f"val_loss={val_loss:.4f} val_acc={val_acc:.2f}%"
    )


def main():
    parser = argparse.ArgumentParser(description="Train ViT-B/16 on PlantVillage dataset")
    parser.add_argument("--data-dir", default=DATA_DIR, help="Path to PlantVillage ImageFolder directory")
    parser.add_argument("--epochs", type=int, default=NUM_EPOCHS, help="Number of training epochs")
    parser.add_argument("--batch-size", type=int, default=BATCH_SIZE, help="Mini-batch size")
    parser.add_argument("--lr", type=float, default=LEARNING_RATE, help="Initial learning rate")
    parser.add_argument("--arch", choices=["timm", "custom"], default="timm", help="ViT implementation")
    parser.add_argument("--no-pretrained", action="store_true", help="Disable ImageNet pretraining for timm")
    parser.add_argument("--num-workers", type=int, default=2, help="DataLoader worker processes")
    parser.add_argument("--checkpoint-dir", default=CHECKPOINT_DIR, help="Directory to save checkpoints")
    parser.add_argument("--output-dir", default=OUTPUT_DIR, help="Directory to save training metrics")
    parser.add_argument("--synthetic-smoke-test", action="store_true",
                        help="Run a quick synthetic tensor smoke test without needing PlantVillage")
    args = parser.parse_args()

    set_seed(RANDOM_SEED)

    if args.synthetic_smoke_test:
        run_synthetic_smoke_test(arch=args.arch)
        return

    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    print(f"[Train] Device: {device} | Arch: {args.arch} | Data: {args.data_dir}")

    train_loader, val_loader, _, classes = build_dataloaders(
        args.data_dir,
        batch_size=args.batch_size,
        num_workers=args.num_workers,
    )
    num_classes = len(classes)
    print(f"[Train] Classes: {num_classes} | Train batches: {len(train_loader)} | Val batches: {len(val_loader)}")

    model = build_model(
        arch=args.arch,
        num_classes=num_classes,
        pretrained=not args.no_pretrained,
    ).to(device)

    criterion = nn.CrossEntropyLoss()
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=WEIGHT_DECAY)
    scheduler = torch.optim.lr_scheduler.StepLR(
        optimizer, step_size=SCHEDULER_STEP, gamma=SCHEDULER_GAMMA
    )
    scaler = torch.amp.GradScaler("cuda") if device.type == "cuda" else None

    os.makedirs(args.checkpoint_dir, exist_ok=True)
    os.makedirs(args.output_dir, exist_ok=True)
    best_ckpt_path = os.path.join(args.checkpoint_dir, "best_model.pth")

    best_val_acc = -1.0
    history = []

    for epoch in range(1, args.epochs + 1):
        t0 = time.time()
        train_loss, train_acc = train_one_epoch(
            model, train_loader, criterion, optimizer, device, scaler=scaler
        )
        val_loss, val_acc = validate(model, val_loader, criterion, device)
        scheduler.step()

        elapsed = time.time() - t0
        print(
            f"Epoch {epoch:02d}/{args.epochs:02d} ({elapsed:.1f}s) | "
            f"train_loss={train_loss:.4f} train_acc={train_acc:.2f}% | "
            f"val_loss={val_loss:.4f} val_acc={val_acc:.2f}%"
        )

        history.append({
            "epoch": epoch,
            "train_loss": round(train_loss, 4),
            "train_acc": round(train_acc, 2),
            "val_loss": round(val_loss, 4),
            "val_acc": round(val_acc, 2),
        })

        if val_acc > best_val_acc:
            best_val_acc = val_acc
            save_checkpoint(model, optimizer, epoch, val_acc, best_ckpt_path)

    history_path = os.path.join(args.output_dir, "training_history.json")
    with open(history_path, "w", encoding="utf-8") as f:
        json.dump({"best_val_acc": best_val_acc, "history": history}, f, indent=2)
    print(f"[Train] Complete. Best val_acc={best_val_acc:.2f}% | History → {history_path}")


if __name__ == "__main__":
    main()
