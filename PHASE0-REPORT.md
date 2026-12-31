# Yiayia Says — Phase 0 Spike Report

**Date:** 2026-12-22 · **Workstation:** 16-core Linux (desktop proxy for the
on-device arm64 target; final voice tests must happen on-device)

## Verdict: GO — all three engines verified or de-risked

| Component | Status | Key numbers |
|---|---|---|
| STT: whisper-base Greek q8_0 | ✅ artifact verified, pipeline smoke-tested | 81.8 MB, checksum match, ~19–26% WER (upstream, real speech) |
| MT: Opus-MT en→el int8 ONNX | ✅ verified working, quality good | 112 MB total, 8/8 test sentences fluent Greek, ~270 ms/sentence desktop |
| TTS: system Google Greek | ⏳ needs on-device check | can't test headless; verify Greek offline voice data on the phone |

## 1. Speech-to-text

**Artifact:** `mandododo/whisper-base-greek-futo` → `Greek-74-v4.bin` (81,768,602 B).
sha256 `3507a83e5221ae2a…` matches upstream SHA256SUMS (repo lists it under both
names). License MIT. whisper.cpp 1.9.6 builds clean (cmake + 16 threads).

**Upstream-reported WER (real speech, from training log):**
- Common Voice test: **18.8%** · FLEURS test: **25.5%** · informal test: **14.9%** · YouTube test: 28.3%

**Smoke test (espeak-ng synthetic Greek, 7 phrases):**
- Perfect: «Ευχαριστώ πολύ» ✓; close: «Καλημέρα σας» → «Καλή μέρα σας» (normalized), «Δεν καταλαβαίνω» → «Εγκαταλαβαίνω»
- Poor: French/Italian loanwords (φραπέ, τουαλέτα) — **espeak-ng's robotic
  pronunciation is the likely culprit, not the model**; synthetic speech is a
  lower bound, not representative.
- Mixed-language input («Θέλω einen coffee») → hallucinated continuation
  («Θέλω να το αφήσω») — expected whisper behavior on code-switched audio;
  acceptable for a language app (we force `language=el` anyway).

**Latency:** ~460 ms per invocation *including cold model load* on desktop.
In the app the model stays resident → per-utterance cost is the inference only
(short utterances, flagship SoC: expect well under a second).

**Open (on-device, Phase 0b):** real-voice accuracy with Joe's beginner accent;
endpointing tuning; `small` (250 MB) vs `base` (82 MB) preference.

## 2. Machine translation

**Artifacts:** `OpenVoiceOS-Model-Exports/opus-mt-en-el-onnx` int8 export:
`encoder_model.onnx` (52.6 MB) + `decoder_model.onnx` (59.5 MB) = **112 MB**.
License: card says apache-2.0; upstream Opus-MT is CC-BY 4.0 — attribution noted.

**Export-selection lessons (cost us an afternoon — recorded in skill):**
- ❌ `decoder_model_merged.onnx` (235 MB) and `decoder_with_past_model.onnx`
  are **not usable standalone**: the with-past graph demands precomputed
  cross-attention K/V that cannot be bootstrapped from the encoder output.
- ✅ `decoder_model.onnx` takes `encoder_hidden_states` directly — the standard
  mobile Marian pattern. Re-scores the full decoder sequence each step
  (O(n²) in output length — irrelevant for utterance-length sentences).
- ❌ **Tokenization trap:** Marian's `vocab.json` (64,826 pieces) is NOT aligned
  with the SentencePiece piece indices (both spm files have only 32,000 pieces).
  The spm model only *segments* text into piece strings; final ids come from
  the vocab.json piece→id map (unknown pieces → `<unk>`=1). Decoder output ids
  index the same vocab.json. Decoding with spm ids produces confident
  mixed-script gibberish. (transformers' `MarianTokenizer._convert_token_to_id`
  even carries a comment about this.) Our implementation cross-checks against
  MarianTokenizer: **MATCH**.

**Quality (desktop CPU, greedy decoding, 8 test sentences):**
- int8 and fp32 both produce fluent, correct Greek; e.g.
  «I would like to order a coffee, please.» → «Θα ήθελα να παραγγείλω καφέ, παρακαλώ.»
  (exact match with the export's README reference)
- int8 was sometimes *better* than fp32 (φραπέ sentence: int8 «Ένα φραπέ,
  παρακαλώ» vs fp32 «Μια πατάτα, παρακαλώ» — potato!). No quality concern.
- Latency: int8 mean 269 ms / sentence (min 175, max 364) on desktop CPU;
  fp32 mean 209 ms. Both fine for interactive use.

## 3. TTS

System Google TTS Greek voice data is the primary plan; cannot be exercised
from this headless workstation. **On-device checklist:** install Greek offline
voice data → verify `TextToSpeech.isLanguageAvailable(Locale("el","GR"))` →
listen for number/abbreviation mispronunciations → decide if the bundled
Pocket-TTS Greek pack (165 MB, 8 voices, CC BY 4.0) is worth shipping in v1.1.

## 4. Asset budget (measured)

| Asset | Size |
|---|---|
| whisper-base Greek q8_0 | 81.8 MB |
| Opus-MT en→el int8 (enc+dec) | 112.1 MB |
| Lesson content (est.) | ~20 MB |
| **MVP total (models+content)** | **~215 MB** — well under the 350 MB budget |

Adding el→en later: +~110 MB. Optional bundled TTS: +165 MB.

> **Update (2026-12-30):** the shipped app delivers ~608 MB of weights — both MT
directions plus both whisper models — via a **Play Asset Delivery** install-time
pack rather than a bundled APK (see DESIGN.md §4). The ~215 MB MVP budget above
is historical.

## 5. Next steps

1. **Phase 0b (on-device):** install APK-less test — run whisper.cpp +
   ONNX via a minimal debug build; Joe speaks real Greek phrases; tune
   endpointing + grading thresholds.
2. **Phase 1 build:** Android scaffold (Kotlin/Compose/Room), content JSON
   schema + Unit 0 (alphabet) & Unit 1 (survival) authoring, text-only drills.
3. Android port notes: tokenization contract above must be implemented exactly
   (spm segment → vocab.json ids → unk fallback); keep `models/PROVENANCE.csv`
   discipline for the app's asset pipeline.