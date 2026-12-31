"""Reference pure-Python unigram SentencePiece tokenizer.

Mirrors sentencepiece's `EncodeOptimized` (unigram_model.cc) so it can be
(a) validated against the real library and (b) used as the spec for the
on-device Kotlin port. Only the SOURCE (en) unigram model is relevant here;
the target spm is a BPE-style detokenizer handled elsewhere.

Pipeline (matches Marian / transformers):
  1. normalize: NFKC, split on whitespace, re-join with U+2581 (▁) word prefix
  2. unigram Viterbi over a piece trie (maximize sum of piece log-probs)
  3. (downstream) piece string -> vocab.json id   [not here]

Reserved pieces <unk>/<s>/</s> are CONTROL type: never segmentation candidates.
unk edge score = min(NORMAL piece scores) - 10.0  (kUnkPenalty).
This model has NO byte-fallback (no <0xNN> pieces), so unknown chars -> <unk>.
"""
from __future__ import annotations
import json
import unicodedata

SPACE = "\u2581"  # ▁ word-prefix symbol
RESERVED = {"<unk>", "<s>", "</s>"}
K_UNK_PENALTY = 10.0


class UnigramRef:
    def __init__(self, export_path: str):
        with open(export_path) as f:
            d = json.load(f)
        assert d.get("model") == "unigram", d.get("model")
        self.scores: dict[str, float] = {}
        for piece, score in d["pieces"]:
            if piece in RESERVED:
                continue
            self.scores[piece] = score
        self.min_score = min(self.scores.values())
        self.unk_score = self.min_score - K_UNK_PENALTY
        self.max_len = max(len(p) for p in self.scores)
        self._build_trie()

    def _build_trie(self) -> None:
        root: dict = {}
        for piece, score in self.scores.items():
            node = root
            for ch in piece:
                node = node.setdefault(ch, {})
            node["__score__"] = score
        self.trie = root

    # ---- normalization: NFKC + whitespace -> ▁ word prefixes ----
    def normalize(self, text: str) -> str:
        nfkc = unicodedata.normalize("NFKC", text)
        words = nfkc.split()  # splits on all Unicode whitespace, drops empties
        if not words:
            return ""
        return SPACE + SPACE.join(words)

    # ---- unigram Viterbi (optimized single-pass DP, mirrors EncodeOptimized) ----
    def encode_pieces(self, text: str) -> list[str]:
        norm = self.normalize(text)
        if not norm:
            return []
        n = len(norm)
        NEG = float("-inf")
        best = [NEG] * (n + 1)      # best score of a path covering [0, i)
        best[0] = 0.0
        back = [-1] * (n + 1)       # start position of best path ending at i
        back_id: list[str | None] = [None] * (n + 1)
        back_unk = [False] * (n + 1)  # True if back_id is an unk run piece
        unk = self.unk_score
        max_len = self.max_len
        for s in range(n):
            if best[s] == NEG:
                continue
            base = best[s]
            has_single = False
            node = self.trie
            upper = min(s + max_len, n)
            for e in range(s + 1, upper + 1):
                ch = norm[e - 1]
                if ch not in node:
                    break
                node = node[ch]
                sc = node.get("__score__")
                if sc is not None:
                    cand = base + sc
                    if back[e] == -1 or cand > best[e]:
                        best[e] = cand
                        back[e] = s
                        back_id[e] = norm[s:e]
                        back_unk[e] = False
                    if e - s == 1:
                        has_single = True
            if not has_single:
                # no single-codepoint piece here -> unk covers this char
                cand = base + unk
                if back[s + 1] == -1 or cand > best[s + 1]:
                    best[s + 1] = cand
                    back[s + 1] = s
                    back_id[s + 1] = norm[s:s + 1]
                    back_unk[s + 1] = True
        out: list[str] = []
        out_unk: list[bool] = []
        e = n
        while e > 0:
            out.append(back_id[e])  # type: ignore[arg-type]
            out_unk.append(back_unk[e])
            e = back[e]
        out.reverse()
        out_unk.reverse()
        # Merge adjacent unk tokens into a single raw-substring piece
        # (sentencepiece emits one unk per maximal OOV run, e.g. "😀😀" -> 1 unk).
        merged: list[str] = []
        prev_unk = False
        for piece, is_unk in zip(out, out_unk):
            if is_unk and prev_unk and merged:
                merged[-1] += piece
            else:
                merged.append(piece)
            prev_unk = is_unk
        return merged


def _validate() -> None:
    import os
    import sys
    here = os.path.dirname(os.path.abspath(__file__))
    repo_root = os.path.dirname(os.path.dirname(here))
    sys.path.insert(0, here)
    import sentencepiece as spm

    ref = UnigramRef(os.path.join(repo_root, "models", "spm-source-export.json"))
    sp = spm.SentencePieceProcessor()
    sp.Load(os.path.join(repo_root, "models", "opus-mt-en-el-source.spm"))

    corpus = [
        # travel / phrasebook English (the MT test phrases)
        "Hello", "Hello world", "Good morning", "How much is this?",
        "I would like a coffee", "Where is the toilet?", "Thank you very much",
        "Do you speak English?", "My name is Joe", "one two three",
        # punctuation / spacing edge cases
        "  leading and trailing  ", "double  space", "tabs\tand\nnewlines",
        "no-punctuation-hyphens", "dots.dots.dots", "quote\"and'apostrophe",
        "UPPER and lower and MiXeD", "a", "I", "OK?", "WAIT!!",
        # numbers / symbols
        "123", "3.14", "$5.99", "50%", "2026-12-22", "1/2",
        # NFKC-sensitive
        "\ufb01le", "\u2460", "cafe\u0301", "\u00bd", "\u00a0nbsp\u00a0",
        "\u201cquotes\u201d", "\u2026ellipsis",
        # Greek script (loan / mixed)
        "\u0391\u03b1\u03b2\u03b3", "\u0395\u03bb\u03bb\u03b7\u03bd\u03b9\u03ba\u03ac",
        "\u03ba\u03b1\u03bb\u03b7\u03bc\u03ad\u03c1\u03b1", "caf\u00e9",
        # non-BMP / emoji (codepoint handling)
        "\U0001F600 emoji", "hi \U0001F44B there", "\U0001F600\U0001F600",
        # longer natural sentences
        "The weather is nice today and I want to go to the park.",
        "Could you please tell me where the nearest train station is?",
        "I don't know if this is the right way to the museum.",
        "She said: \"where is the beach?\" and I answered \"two kilometers.\"",
        "", " ", "   ",
    ]

    norm_mismatch = 0
    piece_mismatch = 0
    total = 0
    for t in corpus:
        total += 1
        # normalize check
        ref_n = ref.normalize(t)
        sp_n = sp.Normalize(t)
        if ref_n != sp_n:
            norm_mismatch += 1
            print(f"[NORM] {t!r}\n  ref={ref_n!r}\n  spm={sp_n!r}")
            continue
        # piece check
        ref_p = ref.encode_pieces(t)
        sp_p = sp.encode(t, out_type=str)
        if ref_p != sp_p:
            piece_mismatch += 1
            print(f"[PIECE] {t!r}\n  ref={ref_p}\n  spm={sp_p}")
    print(f"\n== tokenizer validation: {total - norm_mismatch - piece_mismatch}/{total} exact, "
          f"{norm_mismatch} norm mismatches, {piece_mismatch} piece mismatches ==")


if __name__ == "__main__":
    _validate()