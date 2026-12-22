#!/usr/bin/env python3
# ============================================================
# python_ai_service/app.py — Flask REST API (Spring Boot Integration)
#
# Endpoints:
#   GET  /health             — health check
#   POST /api/predict        — ViT inference only
#   POST /api/advise         — RAG advice only
#   POST /api/end-to-end     — Full pipeline (image_base64 → disease + treatment)
#   POST /chat, /api/chat    — Conversational RAG Q&A
#
# Usage:
#   cd python_ai_service
#   python app.py
# ============================================================

import os, sys, io, base64
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import torch
import torch.nn.functional as F
from flask import Flask, request, jsonify
from flask_cors import CORS
from PIL import Image

from config            import CHECKPOINT_DIR, CLASS_NAMES, NUM_CLASSES, WEB_HOST, WEB_PORT, DEBUG
from models.rag_module import RAGAdvisoryModule
from utils.preprocessing import preprocess_image

app = Flask(__name__)
CORS(app)  # Allow Spring Boot (port 8080) to call this service

DEVICE = torch.device("cuda" if torch.cuda.is_available() else "cpu")
_model = None
_rag   = None


# ── Model detection (same logic as inference.py) ──────────────

def _is_timm_checkpoint(state_dict: dict) -> bool:
    all_keys = " ".join(state_dict.keys())
    return "mlp.fc1" in all_keys or "patch_embed.proj.weight" in all_keys


def _load_model():
    ckpt_path = os.path.join(CHECKPOINT_DIR, "best_model.pth")
    if not os.path.exists(ckpt_path):
        print(f"[API] WARNING: No checkpoint at {ckpt_path}. Returning untrained model.")
        from models.vit_model import VisionTransformer
        return VisionTransformer().to(DEVICE).eval()

    saved      = torch.load(ckpt_path, map_location=DEVICE, weights_only=False)
    state_dict = saved["model"]

    if _is_timm_checkpoint(state_dict):
        print("[API] Detected timm ViT checkpoint — loading timm model …")
        import timm
        model = timm.create_model("vit_base_patch16_224",
                                  pretrained=False, num_classes=NUM_CLASSES)
    else:
        print("[API] Detected custom ViT checkpoint — loading custom model …")
        from models.vit_model import VisionTransformer
        model = VisionTransformer()

    model.load_state_dict(state_dict)
    model.to(DEVICE).eval()
    print(f"[API] Model ready — epoch={saved.get('epoch','?')}  "
          f"val_acc={saved.get('val_acc', 0.0):.2f}%")
    return model


def get_model():
    global _model
    if _model is None:
        _model = _load_model()
    return _model


def get_rag():
    global _rag
    if _rag is None:
        _rag = RAGAdvisoryModule()
    return _rag


def decode_base64_image(b64_string: str) -> Image.Image:
    """Decode a base64 string (with or without data: prefix) to PIL Image."""
    if "," in b64_string:
        b64_string = b64_string.split(",", 1)[1]
    img_bytes = base64.b64decode(b64_string)
    return Image.open(io.BytesIO(img_bytes)).convert("RGB")


# ── Routes ────────────────────────────────────────────────────

@app.route("/health", methods=["GET"])
def health():
    return jsonify({
        "status"      : "ok",
        "device"      : str(DEVICE),
        "model_loaded": _model is not None,
        "rag_loaded"  : _rag   is not None,
    })


@app.route("/api/predict", methods=["POST"])
def predict():
    """
    Accepts:  { "image_base64": "<base64 string>" }
    Returns:  { "status", "predicted_class", "confidence", "top_predictions" }
    """
    data = request.get_json(force=True)
    if not data or "image_base64" not in data:
        return jsonify({"status": "error", "message": "Missing image_base64"}), 400

    try:
        pil_img = decode_base64_image(data["image_base64"])
        tensor  = preprocess_image(pil_img).to(DEVICE)

        with torch.no_grad():
            probs = F.softmax(get_model()(tensor), dim=1)[0]

        top_probs, top_idx = probs.topk(5)
        top_predictions = [
            {"class": CLASS_NAMES[i.item()], "confidence": round(p.item() * 100, 2)}
            for p, i in zip(top_probs, top_idx)
        ]

        return jsonify({
            "status"         : "success",
            "predicted_class": top_predictions[0]["class"],
            "confidence"     : top_predictions[0]["confidence"],
            "top_predictions": top_predictions,
        })

    except Exception as e:
        import traceback; traceback.print_exc()
        return jsonify({"status": "error", "message": str(e)}), 500


@app.route("/api/advise", methods=["POST"])
def advise():
    """
    Accepts:  { "disease_label": "Tomato___Early_blight" }
    Returns:  { "status", "disease", "crop", "recommendation", "retrieved_docs" }
    """
    data = request.get_json(force=True)
    if not data or "disease_label" not in data:
        return jsonify({"status": "error", "message": "Missing disease_label"}), 400

    try:
        result = get_rag().generate_recommendation(data["disease_label"])
        return jsonify({"status": "success", **result})
    except Exception as e:
        return jsonify({"status": "error", "message": str(e)}), 500


@app.route("/api/end-to-end", methods=["POST"])
def end_to_end():
    """
    Full pipeline — called by Spring Boot PlantDiseaseAdvisorController.

    Accepts:
        {
          "image_base64": "<base64 encoded image>",
          "user_id"     : 123   (optional)
        }

    Returns:
        {
          "status"         : "success",
          "disease"        : "Early blight",
          "crop"           : "Tomato",
          "confidence"     : 0.947,          ← 0–1 range
          "treatment"      : "Apply ...",
          "sources"        : ["agronomic_knowledge.json"],
          "top_predictions": [{"class": "...", "confidence": 94.7}, ...]
        }
    """
    data = request.get_json(force=True)
    if not data or "image_base64" not in data:
        return jsonify({"status": "error", "message": "Missing image_base64"}), 400

    user_id = data.get("user_id", "anonymous")

    try:
        # ── 1. Decode base64 image ─────────────────────────
        pil_img = decode_base64_image(data["image_base64"])

        # ── 2. ViT Inference ───────────────────────────────
        tensor = preprocess_image(pil_img).to(DEVICE)
        with torch.no_grad():
            probs = F.softmax(get_model()(tensor), dim=1)[0]

        top_probs, top_idx = probs.topk(5)
        top_predictions = [
            {"class": CLASS_NAMES[i.item()], "confidence": round(p.item() * 100, 2)}
            for p, i in zip(top_probs, top_idx)
        ]
        predicted_class  = top_predictions[0]["class"]
        confidence_score = top_predictions[0]["confidence"]

        # ── 3. RAG pipeline ────────────────────────────────
        rag_result = get_rag().generate_recommendation(predicted_class)

        # ── 4. Extract sources ─────────────────────────────
        raw_sources = [
            doc.get("source", "agronomic_knowledge.json")
            for doc in rag_result.get("retrieved_docs", [])
        ]
        # Map "built-in" → readable label; file name → "ICAR/FAO Knowledge Base"
        sources = list({
            "ICAR/FAO Knowledge Base" if s in ("built-in", "agronomic_knowledge.json")
            else s
            for s in raw_sources
        }) or ["ICAR/FAO Knowledge Base"]

        print(f"[API] user_id={user_id} → {predicted_class} ({confidence_score:.1f}%)")

        return jsonify({
            "status"         : "success",
            "disease"        : rag_result["disease"],
            "crop"           : rag_result["crop"],
            "confidence"     : round(confidence_score / 100.0, 4),
            "treatment"      : rag_result["recommendation"],
            "sources"        : sources,
            "top_predictions": top_predictions,
        })

    except Exception as e:
        import traceback; traceback.print_exc()
        return jsonify({"status": "error", "message": str(e)}), 500


@app.route("/chat", methods=["POST"])
@app.route("/api/chat", methods=["POST"])
def chat():
    """
    Conversational RAG Q&A endpoint.
    Accepts: { "message": "...", "crop": "...", "disease": "..." }
             (also accepts "question" or "query" as aliases for "message")
    Returns: { "status", "reply", "sources", "retrieved_docs" }
    """
    data = request.get_json(force=True, silent=True) or {}
    message = (
        data.get("message")
        or data.get("question")
        or data.get("query")
        or ""
    ).strip()

    if not message:
        return jsonify({"status": "error", "message": "Missing message"}), 400

    crop = (data.get("crop") or "").strip()
    disease = (data.get("disease") or "").strip()

    try:
        result = get_rag().answer_question(message, crop=crop, disease=disease)
        return jsonify({"status": "success", **result})
    except Exception as e:
        import traceback; traceback.print_exc()
        return jsonify({"status": "error", "message": str(e)}), 500


# ── Startup ───────────────────────────────────────────────────

if __name__ == "__main__":
    print(f"[API] Device  : {DEVICE}")
    print("[API] Loading model …")
    get_model()
    print("[API] Loading RAG …")
    get_rag()
    print(f"\n[API] Plant Disease Advisor API → http://{WEB_HOST}:{WEB_PORT}")
    print("[API] Spring Boot endpoint  : POST /api/end-to-end")
    app.run(host=WEB_HOST, port=WEB_PORT, debug=DEBUG, use_reloader=False)
