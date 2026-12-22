#!/usr/bin/env python3
"""
Thin entrypoint wrapper for `python web/app.py` compatibility.
All routes (including /chat, /health, /api/predict, /api/advise, /api/end-to-end)
live in ../app.py.
"""

import os
import sys

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from app import app, get_model, get_rag, DEVICE, WEB_HOST, WEB_PORT, DEBUG  # noqa: E402


if __name__ == "__main__":
    print(f"[API] Device  : {DEVICE}")
    print("[API] Loading model …")
    get_model()
    print("[API] Loading RAG …")
    get_rag()
    print(f"\n[API] Plant Disease Advisor API → http://{WEB_HOST}:{WEB_PORT}")
    app.run(host=WEB_HOST, port=WEB_PORT, debug=DEBUG, use_reloader=False)
