#!/usr/bin/env bash
# Populate the app's on-device model assets from models/ so the APK can bundle them.
# Run AFTER ml/fetch_models.py. The ~608MB of model files are gitignored and copied
# here at build-prep time; the Kotlin (MarianTranslator/WhisperStt) loads them by
# these exact names.
#
# Since the Play Asset Delivery switch (2026-12-30) the six large weight files
# live in the install-time asset pack (app-src/models/) instead of the base app
# assets: the base APK stays far under Play's download limit, and install-time
# pack assets are served through the standard AssetManager, so no app code
# changed. Small files (vocab/spm/tessdata) stay in the base assets.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MODELS="$ROOT/models"
ASSETS="$ROOT/app-src/app/src/main/assets"
PACK_ASSETS="$ROOT/app-src/models/src/main/assets"
mkdir -p "$ASSETS" "$PACK_ASSETS"
# --- Asset pack (install-time): the six large weights, ~608MB total ---
# EN→EL (tc-small, ~111MB int8)
cp -v "$MODELS/opus-mt-en-el-int8-encoder.onnx"  "$PACK_ASSETS/"
cp -v "$MODELS/opus-mt-en-el-int8-decoder.onnx"  "$PACK_ASSETS/"
# EL→EN (tc-big, ~360MB int8)
cp -v "$MODELS/opus-mt-el-en-int8-encoder.onnx"  "$PACK_ASSETS/"
cp -v "$MODELS/opus-mt-el-en-int8-decoder.onnx"  "$PACK_ASSETS/"
# Whisper STT models (~82MB each). Greek fine-tune = Greek input (voice drills,
# EL→EN); English base.en = EN→EL dictation on the Translate screen.
cp -v "$MODELS/whisper-base-greek-q8.bin"        "$PACK_ASSETS/"
cp -v "$MODELS/whisper-base-en-q8.bin"           "$PACK_ASSETS/"
# --- Base app assets: small files read directly from the base APK ---
# MT vocabularies + SentencePiece models (a few MB each).
cp -v "$MODELS/opus-mt-en-el-vocab.json"         "$ASSETS/"
cp -v "$MODELS/spm-source-export.json"           "$ASSETS/"
cp -v "$MODELS/opus-mt-el-en-vocab.json"         "$ASSETS/"
cp -v "$MODELS/spm-el-source-export.json"        "$ASSETS/"
# Tesseract OCR language data (the AAR contributes eng.traineddata; the library
# extracts every assets/tessdata/*.traineddata from the merged app assets).
mkdir -p "$ASSETS/tessdata"
cp -v "$MODELS/ell.traineddata"                  "$ASSETS/tessdata/"
echo "App model assets ready: weights in $PACK_ASSETS, small files in $ASSETS"