#!/usr/bin/env python3
"""Spike: verify Opus-MT tc-big el->en (int8) translation on desktop CPU.

Same tokenization contract as test_translate_onnx.py (en->el): the spm model
only SEGMENTS text into piece strings; ids come from the vocab.json piece->id
map (missing pieces -> <unk>). Decoder output ids index the same vocab.json.

el->en specifics (verified against the HF repo before this spike):
  eos=</s>=25697, unk=<unk>=30496, pad=<pad>=58828 == decoder_start_token_id,
  vocab.json has exactly 58829 entries (== config vocab_size, so the argmax
  loop over [0, vocab_size) is safe), tokenizer model_max_length=512.
"""
import json
import sys
import time
from pathlib import Path

import numpy as np
import onnxruntime as ort
import sentencepiece as spm

MODELS = Path(__file__).resolve().parents[2] / "models"

TEST_SENTENCES = [
    "Γεια σου! Πώς είσαι;",
    "Ένας καφές, παρακαλώ.",
    "Πού είναι τουαλέτα;",
    "Θέλω δύο καφέδες, παρακαλώ.",
    "Δεν καταλαβαίνω.",
    "Το όνομά μου είναι Joe και μαθαίνω ελληνικά.",
    "Θα ήθελα να παραγγείλω έναν καφέ, παρακαλώ.",
    "Ευχαριστώ πολύ.",
]

# Multi-sentence paragraph: exercises quality on longer context (the app will
# chunk paragraphs, but this checks the model handles paragraph-length input).
TEST_PARAGRAPH = (
    "Καλημέρα! Ονομάζομαι Ελένη και μένω στην Αθήνα. "
    "Μου αρέσει πολύ να μαθαίνω γλώσσες και να ταξιδεύω. "
    "Φέτος πήγα στην Κρήτη και γνώρισα πολύ κόσμο. "
    "Θέλω να μάθω αγγλικά για τη δουλειά μου."
)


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


def load_sessions():
    enc = ort.InferenceSession(str(MODELS / "opus-mt-el-en-int8-encoder.onnx"),
                               providers=["CPUExecutionProvider"])
    dec = ort.InferenceSession(str(MODELS / "opus-mt-el-en-int8-decoder.onnx"),
                               providers=["CPUExecutionProvider"])
    print("encoder inputs:", [(i.name, i.shape) for i in enc.get_inputs()])
    print("encoder outputs:", [(o.name, o.shape) for o in enc.get_outputs()])
    print("decoder inputs:", [(i.name, i.shape) for i in dec.get_inputs()])
    print("decoder outputs:", [(o.name, o.shape) for o in dec.get_outputs()])
    return enc, dec


def translate(enc, dec, tv: MarianVocab, sent: str, max_new: int = 96):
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


def main() -> int:
    tv = MarianVocab(MODELS / "opus-mt-el-en-source.spm", MODELS / "opus-mt-el-en-vocab.json")
    enc, dec = load_sessions()
    print(f"\n{'EL':50s} | {'EN':50s} | ms")
    print("-" * 115)
    lat = []
    for sent in TEST_SENTENCES:
        t0 = time.perf_counter()
        en = translate(enc, dec, tv, sent)
        ms = (time.perf_counter() - t0) * 1000
        lat.append(ms)
        print(f"{sent:50s} | {en:50s} | {ms:6.0f}")
    print("-" * 115)
    t0 = time.perf_counter()
    en = translate(enc, dec, tv, TEST_PARAGRAPH, max_new=192)
    ms = (time.perf_counter() - t0) * 1000
    print(f"PARAGRAPH ({len(tv.encode(TEST_PARAGRAPH))} src tokens) | {ms:.0f} ms")
    print(f"  -> {en}")
    print("-" * 115)
    print(f"latency: min={min(lat):.0f} mean={sum(lat)/len(lat):.0f} max={max(lat):.0f} ms")
    return 0


if __name__ == "__main__":
    sys.exit(main())