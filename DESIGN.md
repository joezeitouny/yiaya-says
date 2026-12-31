# Yiayia Says — Design Document

**Owner:** Joe · **Drafted:** 2026-12-22 (design v0.1) · **Updated:** 2026-12-30 to reflect the shipped architecture (v0.16.1)

An **fully offline** Android app that teaches Greek from zero: structured lessons,
exercises, a phrasebook, and a voice-AI you can speak Greek to — practice, get
scored, and ask for translations verbally.

**Target device:** arm64 Android phones (Play Store release; x86_64 debug slice for emulators) — no constraints
from low-end hardware, but the design keeps the app lean anyway.

**Hard constraints**
1. 100% offline at runtime. No network permission in the manifest.
2. Greek-first: UI in English (learner is an English speaker), all target-language
   content in Greek with transliteration support.
3. Same stack family as FoodTracker (Kotlin + Jetpack Compose + on-device models)
   so lessons learned there transfer.

---

## 1. Product shape

### 1.1 Core loops

| Loop | What the learner does | Tech behind it |
|---|---|---|
| **Learn** | Bite-sized lessons: alphabet → phrases → grammar, each with audio | Bundled content DB + TTS |
| **Practice** | Repeat-after-me, translation drills, listening quizzes, flashcards | ASR scoring, SM-2 spaced repetition |
| **Speak** | Free-form voice conversation with "Yiayia" (the app's persona): scripted scenarios or open chat | ASR → intent/dialogue engine → MT → TTS |
| **Look up** | Phrasebook & dictionary, searchable, with audio | SQLite FTS5 |

### 1.2 Screen map (MVP)

```
Home (streak, daily lesson, review-due count)
 ├─ Lessons        → Lesson list → Lesson player (text/audio/example, "I'm ready" → practice)
 ├─ Practice       → Drill hub → {Repeat & Match, Translate, Listen & Choose, Flashcards}
 ├─ Speak          → Scenario picker → dialogue runner  |  Free chat mode
 ├─ Phrasebook     → categories → phrase list → phrase detail (speak button, examples)
 └─ Translate      → text EN⇄EL (paragraphs) + gallery-photo OCR with translation overlaid on the picture, plus "speak it" voice mode
Settings           → voice engine, TTS voice/speed, transliteration on/off, data reset
```

---

## 2. Offline voice pipeline (the hard part)

Three capabilities, three engines, one thin Kotlin abstraction layer
(`VoiceEngine` interface) so engines are swappable and testable:

```
            ┌──────────── mic ─────────────┐
            ▼                              │
   [STT] whisper.cpp (Greek fine-tune)    │
            │ transcript                   │
            ▼                              │
   [Intent layer]  rule-based parser      │
   "translate X to greek" / practice      │
   repeat / chat / help                   │
            │                              │
            ▼                              ▼
   [Dialogue engine]   scripted scenarios + free-chat fallback
            │ Greek reply text
            ▼
   [MT] Opus-MT en→el / el→en (ONNX int8)   (only for free-chat & translate)
            │
            ▼
   [TTS] system Google TTS (Greek, offline voice data)
         fallback: bundled sherpa-onnx Pocket-TTS Greek (int8, 8 voices)
```

### 2.1 Speech-to-text (STT) — recommended: whisper.cpp with a Greek fine-tune

Options evaluated:

| Option | Size | Pros | Cons |
|---|---|---|---|
| **A. whisper.cpp + mandododo Greek fine-tunes** (tiny 39M / base 74M / small 244M params, q8_0 ggml, MIT) | ~40 / ~75 / ~250 MB | Best accuracy for Greek; fine-tuned on Common Voice + YouTube + audiobooks incl. informal speech; ACFT-tuned for short clips (exactly our "say one sentence" use case); ready-made prebuilt AAR on Maven Central | Non-streaming (record → endpoint → transcribe), ~0.5–2 s latency on short utterances on flagship SoC |
| B. Vosk small Greek (~40–50 MB) | small | Streaming, low latency, tiny | Noticeably worse Greek accuracy; limited vocabulary |
| C. Android `SpeechRecognizer` w/ offline Greek pack | 0 | Zero integration | Greek offline pack availability/reliability not guaranteed; no control over quality |

**Decision: A**, with model size as a user-selectable download-free preset
(bundled `base` q8_0 ≈ 75 MB by default; `small` offered as an in-app asset
option for accuracy seekers — modern arm64 phones run both comfortably).
B/C not needed given flagship hardware; the `VoiceEngine` interface keeps the
door open.

**Integration decision (Phase 0): build our own whisper.cpp native lib for
Android** via the official `examples/whisper.android` sample (CMake +
`externalNativeBuild`), NDK r28.2, **dual ABI (arm64-v8a + x86_64)**. We do NOT
use the ready-made `dev.ffmpegkit-maintained:whisper-android` AAR for shipping:
its free tier excludes quantized models (our Greek model is q8_0), VAD, and
streaming — all of which we need. Building whisper.cpp ourselves keeps q8_0,
the ACFT windowing, and VAD under our control with no third-party paywall.
Record with `AudioRecord` @16 kHz mono PCM, VAD endpointing (energy +
max-utterance timeout), then transcribe with `language=el`, `task=transcribe`.
Model shipped as an adb-pushed asset during the spike; in the shipped app the weights are delivered at install time via a **Play Asset Delivery** pack (see §4).

### 2.2 Text-to-speech (TTS) — system engine first, bundled engine as fallback

| Option | Size | Pros | Cons |
|---|---|---|---|
| **A. System TTS (Google "Speech Recognition & Synthesis") with Greek voice data downloaded** | 0 in-app | Greek officially supported; offline once voice data installed; zero integration risk | Quality/voice variety is Google-default; user must have downloaded Greek offline voices (one-time — a Settings step on most phones) |
| B. Bundled sherpa-onnx + Pocket-TTS Greek (int8, 8 voices incl. Athina/Eleni/Kostas, CC BY 4.0) | ~165 MB + runtime | Guaranteed offline, better/natural voices, rate control, no dependency on system engine | Extra native lib + asset weight; ~0.4 GB RAM while loaded |

**Decision: A as primary** (app checks `TextToSpeech.isLanguageAvailable(ell)`
and prompts the user to install Greek voice data on first run), **B as an
optional "Enhanced Greek voice" in-app download-free bundle** in v1.1 if
default Google Greek voice quality disappoints in practice.

TTS hygiene for Greek (known weak spots): normalize numbers to words, expand
abbreviations, strip diacritic-ambiguous tokens before synthesis; allow
slower speech rate for beginners.

### 2.3 Machine translation — Opus-MT en→el + el→en (ONNX int8)

- Helsinki-NLP `opus-mt-en-el` and `opus-mt-el-en` (Marian, CC-BY 4.0). In the
  shipped app **both direction pairs stay resident** (loaded at startup), and the
  el→en pair uses the larger `tc-big` export.
- Pre-made ONNX exports exist on Hugging Face (`OpenVoiceOS-Model-Exports/opus-mt-en-el-onnx`).
  **Measured (Phase 0):** int8 = encoder 52.6 MB + decoder 59.5 MB = **112 MB**
  per direction. Use `decoder_model.onnx` (takes `encoder_hidden_states`
  directly) — the `decoder_model_merged` and `decoder_with_past` exports are
  NOT usable standalone (see PHASE0-REPORT.md §2). **Tokenization trap:**
  Marian's vocab.json (64,826 pieces) is not aligned with the SentencePiece
  indices (spm files have 32,000 pieces) — spm only segments; ids come from
  vocab.json. Verified working: 8/8 test sentences fluent Greek, ~270 ms/sentence.
- Runtime: ONNX Runtime Mobile (already in our toolchain comfort zone from
  FoodTracker's TFLite work); SentencePiece tokenizer from the model repo.
- Latency: single-sentence Marian on a flagship CPU is well under a second.
- Scope guard: this is for the Translate screen and free-chat replies. The
  *lessons* never depend on MT — lesson content is hand-curated (see §3).

### 2.4 Voice intent parsing (no LLM needed)

Rule-based keyword/regex intents over the STT transcript, bilingual:
`μετάφρασε … / translate … to greek`, `ξαναπες αργοτερα / say that again`,
`πες μου … / how do you say …`, plus a Greek-words-only mode for free chat.
An LLM (even a 0.5B on-device) is explicitly **out of MVP scope** — the
dialogue engine + MT covers the promised behaviors deterministically and
offline. Revisit in v2 if conversation quality demands it.

---

## 3. Lesson content

### 3.1 Curriculum path (CEFR-aligned, authored in-repo as JSON)

- **Unit 0 — The Greek alphabet**: 24+ letters, sounds, transliteration,
  letter-tracing-free recognition drills (Greek is the only script gate —
  get through it fast with audio+image cards).
- **Unit 1 — Survival A1**: greetings, pleasantries, numbers, days, coffee
  culture, "I don't understand", politeness.
- **Unit 2–4 — A1 core**: present tense of eimi/péno-type verbs, articles,
  gender/case intro via chunks (not tables), food & ordering, directions,
  family, time.
- **Unit 5+ — A2**: past tense, more cases in use, connected conversation.

Content is authored as generated JSON (`res/raw/lessons.json`, produced by `ml/make_lesson_content.py`) and seeded into the app's SQLite at runtime (same pattern as FoodTracker's curated metadata —
curation is a first-class deliverable, with a provenance column per phrase
where a source matters).

### 3.2 Item schema (example)

```json
{
  "id": "u1.phrase.012",
  "type": "phrase",
  "el": "Καλημέρα σας!",
  "translit": "Kaliméra sas!",
  "en": "Good morning (formal)!",
  "audio": "tts:el",
  "tags": ["greeting", "formal"],
  "grammar_note": null,
  "srs": {"ease": 2.5, "interval": 0, "due": null}
}
```

Types: `phrase`, `word`, `dialogue`, `grammar_note`, `culture_note`.

### 3.3 Exercise generators (derived from content, not hand-authored)

1. **Repeat & Match** — TTS plays Greek (or user taps 🔊), user repeats;
   whisper transcript compared via normalized word-error-rate; score ≥
   threshold → "clear", else show what it heard + slow-audio button.
2. **Translate EN→EL / EL→EN** — typed or spoken answer; checked against a
   canonical answer + MT output as *reference* (with fuzzy match, since MT
   phrasing varies — grade on meaning-keywords + similarity).
3. **Listen & Choose** — 4-option multiple choice from the unit's phrase pool.
4. **Flashcards** — SM-2 spaced repetition over all item types; Home shows
   due-count.
5. **Scenario dialogue runner** — scripted branching conversations (café,
   taxi, shop) where the user answers by voice; branches on transcript
   keywords; wrong/missed answers get gentle repair prompts, not hard fails.

---

## 4. App architecture

```
yiayia-says/
├── app/                          # Android app (Kotlin, Compose, minSdk 28, target 36)
│   ├── ui/                       # Compose screens + ViewModels (home, lessons, translate, …)
│   ├── speech/                   # WhisperStt, TtsHelper, SpeechRecorder, PronunciationScorer
│   ├── mt/                       # MarianTranslator (Opus-MT EN⇄EL) + unigram tokenizer
│   ├── data/                     # raw SQLite (LessonDb: units/lessons/exercises/vocab/SRS)
│   └── src/main/cpp/             # whisper.cpp JNI → libyiayia_says_speech.so (CMake/NDK)
├── models/                       # :models asset-pack module — ~608 MB weights (PAD install-time pack)
├── ml/                           # python tooling: fetch_models.py, setup_app_assets.sh, content generators
├── tools/                        # make_device_apks.sh (bundletool device QA)
└── play-store/                   # listing, privacy policy, store assets
```

- **Storage:** raw SQLite (`SQLiteOpenHelper`) for items, SRS state and progress —
  Room's kapt codegen is blocked by the Kotlin 2.5 toolchain, so the app uses raw
  SQLite (FTS5 search still a future item). No cloud sync; JSON progress
  export/import is a future item.
- **Build:** Gradle KTS. Models are *downloaded by a script* (`ml/fetch_models.py`)
  with sha256 checksums — never committed — then laid out by `ml/setup_app_assets.sh`.
- **Distribution & size:** model weights (~608 MB) ship via a **Play Asset
  Delivery** install-time pack (the `:models` module), delivered with the app at
  install and read through the standard `AssetManager` — zero app-code changes, no
  extra permissions, app stays 100% offline. The base APK stays small (~16 MB of
  assets + native libs); both the Play base cap and the 1.5 GB asset-pack cap have
  headroom. (The earlier budget — bundled ≤350 MB / ~215 MB MVP — is superseded by PAD.)
- **Conversation response engine (pluggable):** the Speak-screen dialogue is built around a
  swappable responder interface — a **scenario-based responder** (curated, hand-written
  Greek; ships now) and, later, an **on-device LLM responder** (open-ended chat; candidate
  **Gemma 3 4B**, gated on Greek-quality testing). This keeps room to add an LLM in a future
  version without rework. See NEXT-STEPS.md → 🔭 Future room.

---

## 5. Assets, licenses

| Asset | Source | License | Size (approx) |
|---|---|---|---|
| Whisper Greek fine-tune (base/small q8_0) | mandododo/whisper-{base,small}-greek-futo (HF) | MIT | 75 / 250 MB |
| Opus-MT en→el, el→en int8 ONNX | Helsinki-NLP via HF ONNX exports (re-quantize if needed) | CC-BY 4.0 | ~80–120 MB/dir |
| Pocket-TTS Greek int8 (optional v1.1) | sherpa-onnx-compatible Greek pack (HF) | CC BY 4.0 | 165 MB |
| SentencePiece vocabs | ship with MT models | CC-BY 4.0 | <1 MB |
| Lesson content | authored in-repo, sources logged | ours | ~20 MB |
| System Greek TTS | Google (user-installed voice data) | Google TOS | 0 in-app |

Every model fetch records provenance (URL, revision, sha256) in
`models/PROVENANCE.csv` — same rule as FoodTracker thumbnails. The shipped asset
pack also includes the English whisper-base.en q8_0 model (EN→EL dictation, MIT)
and Tesseract OCR `ell.traineddata` (tessdata_best; the Tesseract Android AAR is
Apache-2.0, arm64-v8a natives only).

---

## 6. Roadmap

**Phase 0 — Spike (1–2 sessions):** verify on real hardware:
whisper base q8 Greek latency/accuracy on short utterances; ONNX opus-mt int8
size + speed; system TTS Greek offline voice data behavior. *Decides the
final STT/TTS presets before we commit app code.*

**Phase 1 — MVP (the walk-through core):**
alphabet unit + 2 survival units of content; Lesson player; Repeat & Match,
Translate, Listen & Choose, Flashcards (SM-2); Phrasebook; Translate screen
(text only); system TTS everywhere. No whisper yet — MVP ships with
text-based drills first so the learning loop works day one.

**Phase 2 — Voice:** whisper STT integration; Repeat & Match scoring goes
live; voice commands for Translate ("translate *good morning* to Greek");
scenario dialogues v1 (café + taxi).

**Phase 3 — Conversation & polish:** free-chat mode (STT → keyword/dialogue
fallback → MT → TTS); enhanced bundled TTS option; A2 content expansion;
streaks/stats; progress export.

**Phase 4 (optional, v2):** on-device tiny LLM for open-ended chat — candidate **Gemma 3 4B**
(~140 languages; re-test Greek conversation/correction quality first — Qwen2.5 1.5B/3B failed
Greek in the 2026-12-23 investigation, see NEXT-STEPS.md), speech-rate adaptive grading, more
scenarios.

---

## 7. Risks & mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Greek ASR accuracy on a *beginner's* accented speech is the hardest ML problem here | Practice scoring feels broken | Grade leniently (WER threshold + "close enough" band); show the transcript so the learner sees what was heard; slow-audio model; Phase 0 spike measures this before we build on it |
| MT output quality on colloquial input | Chat replies stilted | Lessons are curated, not MT'd; MT only for lookup/free-chat; fuzzy grading on meaning keywords |
| TTS mispronouncing raw text (numbers, abbrevs) | Bad pronunciation modeling | Text normalizer before TTS (numbers→words); test Greek normalization rules in Phase 0 |
| Content authoring is the real long pole | App feels empty | Schema + generators make exercises free once phrases exist; I can draft units for Joe to review |
| Model artifact drift (stale HF exports) | Broken builds | Checksummed fetch script + CI content/model validation |

---

## 8. Decisions (resolved 2026-12-22, Joe approved recommendations)

1. **Alphabet-first: YES.** Unit 0 teaches the Greek script from scratch
   (~10 lessons); transliteration toggle stays available as a setting.
2. **Voice partner persona: "Yiayia"** (grandma) — friendly Greek
   conversation partner.
3. **Daily goal: 10 minutes/day** for the daily-lesson target.