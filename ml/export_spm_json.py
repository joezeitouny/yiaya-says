#!/usr/bin/env python3
"""Export a SentencePiece unigram model to the JSON format consumed by the
app's pure-Kotlin UnigramTokenizer (mt/UnigramTokenizer.kt):

    {"model": "unigram", "normalizer": "nmt_nfkc",
     "pieces": [[piece, score], ...]}

Control tokens (<unk>, <s>, </s>) come first with score 0.0 (the Kotlin
tokenizer skips them); real pieces follow sorted by score descending, matching
the existing spm-source-export.json layout.

Usage: python3 ml/export_spm_json.py <source.spm> <out.json>
"""
import json
import sys
from pathlib import Path

import sentencepiece as spm

CONTROL = {"<unk>", "<s>", "</s>"}


def main(argv: list[str]) -> int:
    if len(argv) != 3:
        print(__doc__)
        return 2
    spm_path, out_path = Path(argv[1]), Path(argv[2])
    sp = spm.SentencePieceProcessor()
    sp.Load(str(spm_path))

    controls = []
    pieces = []
    for i in range(sp.GetPieceSize()):
        piece = sp.IdToPiece(i)
        if piece in CONTROL:
            controls.append([piece, 0.0])
        else:
            pieces.append([piece, float(sp.GetScore(i))])
    pieces.sort(key=lambda p: -p[1])

    out = {"model": "unigram", "normalizer": "nmt_nfkc",
           "pieces": controls + pieces}
    out_path.write_text(json.dumps(out, ensure_ascii=False))
    print(f"wrote {out_path}: {len(controls)} control + {len(pieces)} pieces "
          f"({out_path.stat().st_size:,} bytes)")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))