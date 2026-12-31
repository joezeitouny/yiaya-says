#!/usr/bin/env python3
"""Fetch Yiayia Says Phase-0 model artifacts with sha256 provenance.

Downloads are cached in models/cache/ and hard-linked/copied into models/.
Every fetch appends a row to models/PROVENANCE.csv (url, revision, bytes, sha256).
Re-running is idempotent: cached files with matching sha256 are skipped.
"""
import csv
import hashlib
import os
import sys
import urllib.request
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
MODELS = REPO / "models"
CACHE = MODELS / "cache"
PROVENANCE = MODELS / "PROVENANCE.csv"

HF = "https://huggingface.co"

# (local_name, hf_repo, hf_path, revision)
ARTIFACTS = [
    # STT: whisper-base Greek fine-tune (q8_0 ggml, MIT) — mandododo, FUTO-tuned
    ("whisper-base-greek-q8.bin",
     "mandododo/whisper-base-greek-futo", "Greek-74-v4.bin", "main"),
    # STT: whisper-base.en English-only (q8_0 ggml, MIT) — official ggerganov
    # export of openai/whisper-base.en. The Translate screen mic uses it when the
    # direction is EN→EL (the Greek fine-tune above cannot transcribe English).
    ("whisper-base-en-q8.bin",
     "ggerganov/whisper.cpp", "ggml-base.en-q8_0.bin", "main"),
    # MT en->el: Opus-MT int8 ONNX ( Marian, CC-BY 4.0 upstream)
    ("opus-mt-en-el-int8-encoder.onnx",
     "OpenVoiceOS-Model-Exports/opus-mt-en-el-onnx", "int8/encoder_model.onnx", "main"),
    # NOTE: decoder_model_merged.onnx (235 MB) and decoder_with_past_model.onnx
    # are NOT usable standalone — the with-past graph demands precomputed
    # cross-attention K/V that can't be bootstrapped from the encoder output.
    # decoder_model.onnx takes encoder_hidden_states directly: the standard
    # mobile Marian pattern. Re-scores the full decoder seq each step (fine
    # for utterance-length sentences).
    ("opus-mt-en-el-int8-decoder.onnx",
     "OpenVoiceOS-Model-Exports/opus-mt-en-el-onnx", "int8/decoder_model.onnx", "main"),
    ("opus-mt-en-el-generation-config.json",
     "OpenVoiceOS-Model-Exports/opus-mt-en-el-onnx", "int8/generation_config.json", "main"),
    ("opus-mt-en-el-tokenizer-config.json",
     "OpenVoiceOS-Model-Exports/opus-mt-en-el-onnx", "int8/tokenizer_config.json", "main"),
    ("opus-mt-en-el-source.spm",
     "OpenVoiceOS-Model-Exports/opus-mt-en-el-onnx", "int8/source.spm", "main"),
    ("opus-mt-en-el-target.spm",
     "OpenVoiceOS-Model-Exports/opus-mt-en-el-onnx", "int8/target.spm", "main"),
    ("opus-mt-en-el-vocab.json",
     "OpenVoiceOS-Model-Exports/opus-mt-en-el-onnx", "int8/vocab.json", "main"),
    # MT el->en: Opus-MT tc-big int8 ONNX — the only official Helsinki-NLP
    # Greek->English Marian model (plain opus-mt-el-en does not exist).
    # tc-big: d_model 1024, 6+6 layers, eos=25697, pad=decoder_start=58828,
    # max_position_embeddings=1024. Same exporter/pattern as en-el above.
    ("opus-mt-el-en-int8-encoder.onnx",
     "OpenVoiceOS-Model-Exports/opus-mt-tc-big-el-en-onnx", "int8/encoder_model.onnx", "main"),
    ("opus-mt-el-en-int8-decoder.onnx",
     "OpenVoiceOS-Model-Exports/opus-mt-tc-big-el-en-onnx", "int8/decoder_model.onnx", "main"),
    ("opus-mt-el-en-generation-config.json",
     "OpenVoiceOS-Model-Exports/opus-mt-tc-big-el-en-onnx", "int8/generation_config.json", "main"),
    ("opus-mt-el-en-tokenizer-config.json",
     "OpenVoiceOS-Model-Exports/opus-mt-tc-big-el-en-onnx", "int8/tokenizer_config.json", "main"),
    ("opus-mt-el-en-special_tokens_map.json",
     "OpenVoiceOS-Model-Exports/opus-mt-tc-big-el-en-onnx", "int8/special_tokens_map.json", "main"),
    ("opus-mt-el-en-source.spm",
     "OpenVoiceOS-Model-Exports/opus-mt-tc-big-el-en-onnx", "int8/source.spm", "main"),
    ("opus-mt-el-en-vocab.json",
     "OpenVoiceOS-Model-Exports/opus-mt-tc-big-el-en-onnx", "int8/vocab.json", "main"),
]

# Non-HuggingFace artifacts: (local_name, url). Same cache + provenance handling.
URL_ARTIFACTS = [
    # OCR: Tesseract Greek language data (tessdata_best, Apache-2.0). Bundled
    # into the APK under assets/tessdata/; the Tesseract AAR contributes eng.
    ("ell.traineddata",
     "https://github.com/tesseract-ocr/tessdata_best/raw/main/ell.traineddata"),
]


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def load_provenance() -> dict:
    if not PROVENANCE.exists():
        return {}
    with open(PROVENANCE, newline="") as f:
        return {row["file"]: row for row in csv.DictReader(f)}


def fetch_and_record(name: str, url: str, cached: Path, dest: Path,
                     prov: dict, rows: list) -> list:
    """Download [url] -> [dest] (via cache) if needed; record provenance. Idempotent."""
    if dest.exists() and name in prov:
        digest = sha256(dest)
        if digest == prov[name]["sha256"]:
            print(f"[skip] {name} already verified ({dest.stat().st_size:,} bytes)")
            return rows
        print(f"[redo] {name} hash mismatch — re-downloading")

    print(f"[fetch] {name} <- {url}")
    tmp = cached.with_suffix(cached.suffix + ".part")
    req = urllib.request.Request(url, headers={"User-Agent": "YiayiaSays-fetch/0.1"})
    with urllib.request.urlopen(req) as r, open(tmp, "wb") as f:
        while True:
            chunk = r.read(1 << 20)
            if not chunk:
                break
            f.write(chunk)
    digest = sha256(tmp)
    tmp.replace(cached)
    if dest.exists():
        dest.unlink()
    os.link(cached, dest)

    rows = [r for r in rows if r["file"] != name]
    rows.append({
        "file": name, "url": url, "revision": "main",
        "bytes": str(dest.stat().st_size), "sha256": digest,
    })
    print(f"[ok]    {name} {dest.stat().st_size:,} bytes sha256={digest[:16]}…")
    return rows


def main() -> int:
    CACHE.mkdir(parents=True, exist_ok=True)
    prov = load_provenance()
    rows = list(prov.values())

    for name, repo, path, rev in ARTIFACTS:
        dest = MODELS / name
        url = f"{HF}/{repo}/resolve/{rev}/{path}"
        cached = CACHE / f"{repo.replace('/', '__')}__{path.replace('/', '__')}"
        rows = fetch_and_record(name, url, cached, dest, prov, rows)

    for name, url in URL_ARTIFACTS:
        dest = MODELS / name
        cached = CACHE / f"url__{name}"
        rows = fetch_and_record(name, url, cached, dest, prov, rows)

    with open(PROVENANCE, "w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=["file", "url", "revision", "bytes", "sha256"])
        w.writeheader()
        w.writerows(rows)
    print(f"\nProvenance written to {PROVENANCE} ({len(rows)} artifacts)")
    return 0


if __name__ == "__main__":
    sys.exit(main())