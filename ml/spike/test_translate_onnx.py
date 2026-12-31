#!/usr/bin/env python3
"""Phase-0 spike: verify Opus-MT en->el translation (int8 + fp32) on desktop CPU.

CRITICAL tokenization detail (learned the hard way): Marian's vocab.json is NOT
aligned with the SentencePiece piece indices. The spm model only SEGMENTS text
into piece strings; final token ids come from the vocab.json piece->id map
(pieces missing from vocab.json become <unk>=1). Decoder output ids are indexed
into the same vocab.json. See transformers MarianTokenizer._convert_token_to_id.

Pipeline here:
  encode: spm.encode(text, out_type=str) -> [vocab.get(piece, 1)] + [eos=0]
  decode: ids -> [inv_vocab[id]] -> manual detokenize (▁ -> space)
Optionally cross-checked against transformers MarianTokenizer when available.
"""
import json
import sys
import time
from pathlib import Path

import numpy as np
import onnxruntime as ort
import sentencepiece as spm

MODELS = Path(__file__).resolve().parents[2] / "models"
HFNAME = MODELS / "hfname"

TEST_SENTENCES = [
    "Good morning!",
    "One frappe, please.",
    "Where is the toilet?",
    "I would like two coffees, please.",
    "Thank you very much.",
    "I don't understand.",
    "My name is Joe and I am learning Greek.",
    "I would like to order a coffee, please.",
]


class MarianVocab:
    """vocab.json-based tokenizer for Marian ONNX models."""

    def __init__(self, spm_path: Path, vocab_path: Path):
        self.sp = spm.SentencePieceProcessor()
        self.sp.Load(str(spm_path))
        self.vocab = json.loads(vocab_path.read_text())
        self.inv = {i: p for p, i in self.vocab.items()}
        self.unk_id = self.vocab["<unk>"]
        self.eos_id = self.vocab["</s>"]
        self.pad_id = self.vocab["<pad>"]

    def encode(self, text: str) -> list[int]:
        pieces = self.sp.encode(text, out_type=str)
        ids = [self.vocab.get(p, self.unk_id) for p in pieces]
        return ids + [self.eos_id]

    def decode(self, ids: list[int]) -> str:
        out = []
        for i in ids:
            p = self.inv.get(i)
            if p is None:
                continue
            if p == "</s>":
                break
            if p.startswith("▁"):
                out.append(" " + p[1:])
            else:
                out.append(p)
        return "".join(out).strip()


def load_sessions(prefix: str):
    enc = ort.InferenceSession(str(MODELS / f"{prefix}-encoder.onnx"),
                               providers=["CPUExecutionProvider"])
    dec = ort.InferenceSession(str(MODELS / f"{prefix}-decoder.onnx"),
                               providers=["CPUExecutionProvider"])
    return enc, dec


def translate(enc, dec, tv: MarianVocab, sent: str, max_new: int = 64):
    ids = np.array([tv.encode(sent)], dtype=np.int64)
    mask = np.ones_like(ids)
    hidden = enc.run(None, {"input_ids": ids, "attention_mask": mask})[0]

    dec_ids = np.array([[tv.pad_id]], dtype=np.int64)  # decoder_start_token_id
    out = []
    for _ in range(max_new):
        logits = dec.run(None, {
            "input_ids": dec_ids,
            "encoder_hidden_states": hidden,
            "encoder_attention_mask": mask,
        })[0]
        nxt = int(np.argmax(logits[0, -1]))
        if nxt == tv.eos_id:
            break
        out.append(nxt)
        dec_ids = np.concatenate([dec_ids, np.array([[nxt]])], axis=1)
    return tv.decode(out)


def crosscheck_encoder(tv: MarianVocab, sent: str) -> str:
    """Compare our ids with transformers MarianTokenizer (if importable)."""
    try:
        from transformers import MarianTokenizer
        tok = MarianTokenizer.from_pretrained(str(HFNAME), src_lang="en", tgt_lang="el")
        ref = tok(sent)["input_ids"]
        mine = tv.encode(sent)
        return "MATCH" if mine == ref else f"MISMATCH ref={ref} mine={mine}"
    except Exception as e:  # noqa: BLE001
        return f"skipped ({type(e).__name__})"


def run(prefix: str, tv: MarianVocab) -> None:
    enc, dec = load_sessions(prefix)
    print(f"\n=== {prefix} ===")
    print("encoder cross-check vs MarianTokenizer:", crosscheck_encoder(tv, TEST_SENTENCES[0]))
    print(f"{'EN':45s} | {'EL':50s} | ms")
    print("-" * 110)
    lat = []
    for sent in TEST_SENTENCES:
        t0 = time.perf_counter()
        el = translate(enc, dec, tv, sent)
        ms = (time.perf_counter() - t0) * 1000
        lat.append(ms)
        print(f"{sent:45s} | {el:50s} | {ms:6.0f}")
    print("-" * 110)
    print(f"latency: min={min(lat):.0f} mean={sum(lat)/len(lat):.0f} max={max(lat):.0f} ms")


def main() -> int:
    tv = MarianVocab(MODELS / "opus-mt-en-el-source.spm", MODELS / "opus-mt-en-el-vocab.json")
    run("fp32", tv)
    if (MODELS / "opus-mt-en-el-int8-encoder.onnx").exists():
        run("opus-mt-en-el-int8", tv)
    return 0


if __name__ == "__main__":
    sys.exit(main())