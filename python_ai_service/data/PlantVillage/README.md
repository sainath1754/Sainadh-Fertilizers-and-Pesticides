# PlantVillage Dataset Directory

Place the **PlantVillage** dataset (38 class folders matching `CLASS_NAMES` in `python_ai_service/config.py`) inside this directory:

```text
python_ai_service/data/PlantVillage/
├── Apple___Apple_scab/
├── Apple___Black_rot/
├── ...
└── Tomato___healthy/
```

Once populated, you can train and evaluate the ViT-B/16 model with:

```bash
cd python_ai_service
python train.py --data-dir data/PlantVillage --epochs 30 --arch timm
python evaluate.py --data-dir data/PlantVillage
```
