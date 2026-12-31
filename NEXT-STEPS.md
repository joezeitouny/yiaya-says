# Yiayia Says — Next Steps

**Last updated:** 2026-12-30 · **Current build:** v0.16.1 — Play Store prep: assets + listing ready · Play Asset Delivery implemented + verified on emulator · GitHub repo + policy site live · **Owner:** Joe

A living checklist of what's done and what's next. Keep this current — commit it
whenever the plan or status changes.

---

## 🐙 GitHub repo + policy hosting (2026-12-30) — LIVE

- **Privacy policy is live** via GitHub Pages (served from `docs/` on `main`):
  **https://joezeitouny.github.io/yiaya-says/** — this is the URL for the Play
  Console. `play-store/privacy-policy.md` stays the markdown source; `docs/index.html`
  is the rendered page (regenerate it if the policy text changes).
- Model weights (~608 MB) are **not** in the repo (gitignored; delivered via Play
  Asset Delivery). A root `README.md` was added for the public repo.

---

## 🏪 Play Store prep (2026-12-30) — assets + listing ready
- `play-store/assets/`: store icon 512×512, feature graphic 1024×500 (no transparency), and 7 phone screenshots at 1080×1920 (dark mode) — home, lessons, drill, phrases, translate (live "Good morning" → "Καλημέρα." output), speak, settings/about.
- `play-store/listing.md`: title / short / full / promo copy (all within Play char limits), Play Console form answers (Education · data safety "no data collected" · IARC Everyone). Decisions since: support email `joezeitouny@gmail.com`; policy hosting via GitHub Pages — **LIVE** at `joezeitouny.github.io/yiaya-says/`; size strategy = Play Asset Delivery; account created (verification pending); target-audience call deferred to Console time (recommend 13+).
- `play-store/privacy-policy.md`: full draft — 100% offline, no data collected, RECORD_AUDIO is the only permission, photos via system picker; contact email set to `joezeitouny@gmail.com`.
- Note: screenshot 07 was captured at native 1080×2340 and cropped to 1080×1920 — the About card clips its tagline at 1920 px height.
- Size strategy: ✅ **decided + implemented + verified** — install-time Play Asset Delivery pack (`app-src/models/`, six weight files ~608 MB moved out of base assets, which drop to ~16 MB). Verified against the official docs: install-time packs need **no runtime library** and are served through the standard `AssetManager` → zero app-code changes, permission surface stays RECORD_AUDIO-only, app stays 100% offline. **Verified end-to-end on the emulator (2026-12-30):** bundletool splits install (base 29 MB + 48 MB arm64 native + 607 MB `models` pack); all six weights copied to the sandbox at exact sizes; live EN→EL translation ("Hello, how are you?" → "Γεια σας, πώς είστε;") and whisper STT load both work from the pack.
- ⚠️ **Device-test workflow change:** debug APKs no longer contain the model weights (they live in the asset pack) — do **not** sideload `app-debug.apk` for QA; the app would install but fail to translate. Use `tools/make_device_apks.sh` (builds the AAB → bundletool APK set → installs to the attached device — the same AAB-based path Play uses). The older `dist/*.apk` files (≤ v0.16.1) are still self-contained and sideloadable.

---

## ℹ️ v0.16.1 — About: developer credit (2026-12-30)

Added **"Developed by Joe Zeitouny"** to the About panel in Settings, right
under the version line (body-medium, medium weight — verified on the emulator,
renders cleanly in dark mode). Version bumped 0.16.0 → 0.16.1 / code 24.

---

## 🃏 v0.16.0 — Drill: level → topic → cards (2026-12-30)

The vocabulary drill was one shuffled deck of **all 225 cards**. Joe asked for
cards grouped by topic and proficiency level, with the selection flow *level
first, then topic, then cards*. Implemented exactly that:

- **Stage 1 — level picker:** 🌱 Basic (7 topics · 122 cards), 📚 Intermediate
  (6 · 70), 🚀 Advanced (4 · 33) — same level metadata (`levelMeta`) as the
  Lessons learning path, now shared (`private` → `internal`).
- **Stage 2 — topic picker:** one card per study unit of the chosen level
  (title, blurb, card count) + a 🎲 **Mixed practice** card that drills the
  whole level in one shuffled deck (the old "everything" behaviour, scoped).
- **Stage 3 — cards:** unchanged flashcard UX (TTS read-aloud, reveal,
  "I know it", progress, reshuffle) scoped to the chosen deck; new breadcrumb
  header (back arrow · topic title · "level · N cards") and a proper
  🎉 deck-complete summary (fixes the old repeatable "Finish" double-count).
- **Data layer:** three new `LessonDb` reads — `getVocabForUnit` (vocab ⋈
  lessons by unit), `getVocabForLevel` (⋈ units, for mixed decks),
  `getVocabCountsByUnit` (GROUP BY counts for the pickers). No schema change;
  topic = existing `StudyUnit`, level = existing unit `level` column.
- Version bumped 0.15.1 → **0.16.0** (code 23).
- Verified on emulator (headless `greektest`): full flow driven via
  uiautomator — level counts sum to 225 ✓, topic list + counts ✓, "First
  words" deck (34 cards) reveal/advance/known counter ✓, back → topics →
  levels ✓, mixed practice deck (122 cards) ✓, no crashes; vision QA on both
  new screens clean (progress bar fill re-checked at 1/34 ≈ 3% ✓).

---

## 🎨 v0.15.1 — Launcher icon redesign (2026-12-30)

New launcher icon matching the **Yiayia Says** name: a flat-design yiayia face
(gray bun + side hair, round glasses, rosy cheeks, warm smile, crow's feet &
smile lines) on a **warm terracotta** background — replacing the old white Γ
monogram on Greek blue. Design iterated in SVG (v1→v7) with visual QA between
passes; a headscarf variant was tried and dropped (read as "babushka", less
yiayia). All art sits inside the 66dp adaptive-icon safe zone.

- `res/drawable/ic_launcher_foreground.xml` + `ic_launcher_background.xml` rewritten as VectorDrawables (circles → arc paths, strokes preserved); adaptive-icon mipmap XML unchanged.
- Version bumped 0.15.0 → **0.15.1** (code 22).
- Verified on emulator: app-info screen shows the new icon rendering correctly under the circular mask.

---

## 🗂️ v0.15.0 — Renamed to "Yiayia Says" (2026-12-30)

Joe picked the new name from a shortlist (Yiayia Says beat Kafeneio/Glyko/Rema/
Ellinika; Lalo & Glossa & Foni were already-taken names). Full package rename,
not just the label:

- **Package** `com.joe.yiayiasays` (namespace + applicationId; 45 files
  touched).
- **Classes**: `YiayiaSaysApp`, `YiayiaSaysRoot`, `YiayiaSaysTheme`; style
  `Theme.YiayiaSays`; `rootProject.name` = `yiayia-says`.
- **Native**: JNI symbols `Java_com_joe_yiayiasays_speech_*`; library
  `libyiayia_says_speech.so` (CMake target renamed too); log tag
  `YiayiaSaysWhisper`.
- **User-visible**: app label + intro title "Yiayia Says"; About section
  "About Yiayia Says"; prefs file `yiayia_says_progress`; DB `yiayia_says.db`
  (fresh-install artifacts — no migration, the old app's data stays behind
  under the old package).
- Verified on emulator-5554: badging `com.joe.yiayiasays` / label 'Yiayia
  Says' / v0.15.0; new .so loads under the new JNI symbols (whisper STT
  ready); intro + About screens show the new name; no crashes.

Note: the rename means a **fresh install** on Joe's phone — the previous
install and its progress stay on the device under the old package id; the new
app starts clean.

---

## 🗂️ v0.14.1 — Drop the Vulkan backend, APK size audit (2026-12-30)

Joe asked whether the distributable APK could be shrunk (report first), then
approved Tier 1 item 1 only.

**Size audit findings (v0.14.0 debug APK = 779 MB):**
- ~66% is model weights (MT ONNX int8 365 MB + Whisper q8 ×2 150 MB) — already
  compressed about as far as they go; the only sub-400 MB path is model changes.
- Native libs 185 MB stored *uncompressed*; x86_64 ABI = 94 MB (emulator-only);
  **libggml-vulkan.so = 89 MB across both ABIs** — dead weight (see below).
- DEX 66 MB stored *uncompressed*, unminified (debug).

**Done this release:**
- **Removed the ggml Vulkan backend** (`GGML_VULKAN OFF` in CMakeLists, plus the
  Vulkan SDK / SPIRV-Headers / shaders-gen host-toolchain machinery it needed).
  It was 100% dead weight: `whisper_jni.cpp` forces `use_gpu = false` because the
  Vulkan backend returned rc=0 but corrupted segment text on Adreno GPUs. Also
  dropped ~44.5 MB of dead `.so` per ABI. **APK: 779 MB → 691 MB (−88 MB).**
- Verified on emulator-5554: the native speech library loads ok, `whisper model
  loaded`, `whisper STT ready in 841ms`, no FATAL/dlopen errors, UI renders.

**Still on the table (not done — need Joe's go-ahead):**
- Tier 1: arm64-only dist APK (−94 MB, x86_64 is emulator-only); release build
  with R8 (−40–45 MB est., needs a signing key); optionally compress the .so in
  the zip (−55–120 MB, slower install).
- Tier 2 (model changes, quality tradeoffs): the el→en model is 286 MB because
  Helsinki-NLP's only official Greek→English Marian model is tc-big; a smaller
  el→en export or int4 could save ~150–200 MB. Whisper base→tiny would save
  ~80–110 MB but hurts Greek transcription accuracy.

---

## 🗂️ v0.14.0 — Phrasebook difficulty levels (2026-12-30)

Joe: the phrases on file were "mostly beginner" — add a beginner / intermediate /
advanced choice.

**Data** (`PhrasebookData.kt`): `Phrase` gains a `level` field defaulting to
`LEVEL_BEGINNER`, so all 35 original entries compile untouched. 16 Intermediate
phrases (polite requests, bookings, directions, allergies) and 14 Advanced ones
(idioms, discourse markers, conditional/habitual register, formal politeness)
added across the existing five categories — 65 total. Helpers: `byLevel`,
`countByLevel`, `categoriesForLevel`, `filter(level, category)`.

**UI** (`PhrasebookScreen.kt`): a level chip row ("All levels" + `Beginner · 35`,
`Intermediate · 16`, `Advanced · 14`) sits above the category chips; the category
chips narrow to those that actually have phrases at the selected level, and a
category selection the new level has nothing for auto-resets (`LaunchedEffect`).
Filters combine (level AND category). Each card carries a small level badge, shown
only when no level filter is active so it isn't redundant. Home-card subtitle now
reads "Beginner to advanced phrases…".

Verified on emulator at 0.14.0/19: both chip rows render, counts match the data,
Intermediate and Advanced filters show only their own phrases, and
Advanced + Essentials returns just the advanced essentials.

`Repeat & Match` still pulls `PhrasebookData.phrases` unfiltered, so the new
phrases join the review pool automatically — level filtering there is a possible
follow-up, not a regression.

---

## ⌨️🎓 v0.13.2 — Speak keyboard deadband + lesson score always 0 (2026-12-29)

Two bugs from Joe's screenshots, both reproduced on the emulator and fixed:

**1. Speak: dead band between the input row and the keyboard (~127dp).** The root
Scaffold reserves the nav-bar height as `innerPadding`, and `VoiceScreen` adds
`.imePadding()` on top — the IME inset is window-relative and *already includes the
nav-bar region*, so the input row was over-lifted by exactly the nav-bar height.
Fix (`YiayiaSaysRoot.kt`): while the IME is visible, the nav bar is covered by the
keyboard anyway — a decorView `OnApplyWindowInsetsListener` (pass-through, above
Compose's own listener in the dispatch chain) tracks `imeVisible`, and the bottomBar
renders nothing then (empty composable → Scaffold measures 0dp). The input row now
docks tight above the keyboard (remaining gap = the screen's own 20dp padding); the
nav bar returns when the keyboard closes. Verified on emulator: 350px gap → ~55px,
bubbles no longer clipped.

**2. Lessons: "You got 0 out of N" no matter the answers.** `correctCount` was only
incremented on the *voice* path — every multiple-choice exercise (the entire Letters
Α–Ζ lesson) could never score. Additionally, grammar cards (teaching, not graded)
counted toward the denominator. Fix (`LessonPlayerScreen.kt`): `selectChoice()`
increments on the correct choice, and `FinishedView` totals
`exercises.count { it.kind != ExerciseKind.GRAMMAR }`. Verified on emulator:
Letters Α–Ζ perfect run → "12 out of 12"; Possession (12 MC + 6 speaking + 2 grammar,
all correct/skipped) → "12 out of 18".

Note: `ViewCompat.doOnApplyWindowInsets` does **not** exist in core 1.20.0 (checked
with javap) — the decorView listener is the additive-safe pattern here.

---

## 🔤 v0.13.1 — Nav-bar "Translate" tab no longer wraps (2026-12-29)

Joe's follow-up screenshot showed the original complaint was really the **bottom navigation
bar**: the "Translate" tab label broke mid-word ("Translat" / "e") on his phone. (The v0.13.0
fix covered the Translate *screen's* action button — a different element.)

Root cause: material3 1.5.0's `NavigationBarItem` takes `label` as a composable slot and
applies **no typography or line constraints** — `YiayiaSaysRoot` passed a bare
`Text(screen.label)`. With six tabs (~65dp each), any display font scale above ~1.15× makes
"Translate" (the longest label) wrap. Reproduced on the emulator at `font_scale 1.3`:
Lessons/Phrases/Translate all rendered two lines (116px vs 58px label bounds); Learn/Speak/
Drill stayed one line — matching Joe's screenshot exactly.

Fix (`YiayiaSaysRoot.kt`): the nav label is now `maxLines = 1` + `softWrap = false` +
`TextOverflow.Ellipsis` **and** `TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize =
12.sp, stepSize = 0.25.sp)` — full size at normal scale (bounds byte-identical to before the
fix), auto-shrinking only when needed so the complete word stays visible at enlarged scales,
ellipsis only as a last resort. Verified on the emulator: all six labels render full and on
one line at font_scale 1.3 *and* 1.0.

Note for Joe: his phone's display font size is likely set to Large (~1.3×) — the app now copes
automatically, but Settings → Display → Font size is the knob if he prefers default sizing.

## 📸 v0.13.0 — In-place photo translation + Translate-button fix (2026-12-29)

Per Joe: *"1. The text of the translate button at the bottom of the screen doesn't fit all on
one line on my phone. … 2. Can you do the OCR translation in line on top of the photo supplied
instead of in a separate text file. Also can you take into consideration the state of which
translation mode is activated on that screen 'English to Greek' or 'Greek to English' and
translate that picture in the same direction"*

- **Translate button fixed**: the label *"Translate to Greek/English"* wrapped to two lines
  inside the `weight(1f)` button on Joe's phone (the v0.12.0 audit note below only checked
  that neighbours can't move — not that the label itself fits). The label is now simply
  **"Translate"** with `maxLines = 1` + ellipsis as a large-font-scale safety net; the active
  direction is already carried by the chips above and the output card title.
- **In-place photo translation** (`PhotoTranslateScreen`): the separate result text panel is
  gone. Recognized word clusters are translated **line by line** (Opus-MT on `Dispatchers.IO`,
  results streamed in as they finish) and each translation is drawn **on the picture, in place
  of the original text**: an opaque rounded panel covers the line's bounding box and the
  translation is word-wrapped to the box width with the font shrunk to fit (start ≈ 0.72× box
  height, ×0.85 steps, 10dp floor; a single over-long word may grow the panel slightly
  downward rather than clip). Drawing is native (`drawIntoCanvas` + `Paint.drawText` — note
  `nativeCanvas` is an *extension property* in Compose 1.13.1, needs
  `import androidx.compose.ui.graphics.nativeCanvas`). The **Original** chip still shows the
  highlight-box view; the target-language chip shows the overlay.
- **Direction comes from the screen**: the photo is translated in the direction selected on the
  Translate screen (passed in as `direction`) — no script detection. **"Use text"** flips the
  direction when handing back a translation (input then holds source-language text, no
  re-translation) and keeps the direction when handing back the recognized original
  (auto-retranslates). A gentle heads-up note appears when the photo's script disagrees with
  the selected direction (translation still runs in the selected direction).
- **"Pick another photo"** icon added to the top bar (was only reachable from the error card).
- **Debug hook for emulator verification** (`DebugOcrHook` + `assets/debug_ocr_sample.png`):
  launch with `--ez debug_photo_ocr true` to bypass the gallery picker and Tesseract
  (arm64-only natives) with a bundled sample + canned OCR lines — the real MT still translates
  the canned text, so the whole overlay pipeline runs on x86_64 emulators. No effect in normal
  use (flag only set from the launch intent).
- **Emulator-verified** (greektest, 1080×2400): panels fully occlude the Greek lines (the
  first pass at 95% alpha let the original ghost through → now fully opaque), translations fit
  and are readable, Original/target chip toggle works, "Use text" round-trips (input filled,
  direction flipped, no auto-translate). Real-photo OCR on a real arm64 device still pending Joe's
  test.
- Version 0.13.0 (code 16).

---

## 🎨 v0.12.0 — Dark-mode intro fix + feel-better UI pass (2026-12-29)

Per Joe: *"look at the skills described in this github repo
(jakubkrehel/make-interfaces-feel-better) and revisit this application UI to
align with the recommendations … also make the intro screen background match
with the rest of the app — on my phone the app is using a dark background
whereas the intro screen … is using a white background."*

**Root cause of the white intro:** the XML window theme was
`android:Theme.Material.Light.NoActionBar` (white `windowBackground`) while
Compose followed the system dark mode. Every screen inside a `Scaffold` paints
its own dark container, but the intro screen sits outside the Scaffold and
painted nothing — so the white window showed through on dark-mode phones.
- **Fix (window layer):** new `values-night/themes.xml` (dark Material parent)
  + explicit `windowBackground` colors in `values/` (`#FCFCFF`) and
  `values-night/` (`#1A1C1E`), mirroring the static fallbacks in `Theme.kt`.
  No more white flash at cold start or behind the system splash.
- **Fix (screen layer):** `IntroScreen` now paints
  `colorScheme.background` itself, so it can never inherit a mismatched window.

**Guideline alignment (repo: interactions/feedback/animations/surfaces/
typography/icons):**
- **Nav bar icons carry selection by shape**: outlined silhouette when
  unselected, filled when selected (M3 convention; repo icons rule "outline =
  default, fill = active"). Each `Screen` now has `icon` + `outlinedIcon`.
- **Intro entrance stagger**: emoji → title → subtitle → status → skip fade in
  with a 12dp rise, 100ms between groups, ~400ms ease-out (repo: "occasional
  introduction … try 100ms stagger"); fully skipped when the system's "Remove
  animations" accessibility setting is on (phone Compose has no reduced-motion
  local — `LocalReduceMotion` is Wear-only — so the setting is read directly).
- **Considered and deliberately skipped** (repo says don't add motion/Chrome
  where native behavior already covers it): press-scale on buttons (M3 state
  layers + ripple are the native press treatment), tabular-nums (no live
  counters — the only changing numbers are discrete session tallies), photo
  outline in the OCR viewer (it's an intentional full-black immersive surface),
  stacked save/processing labels (the Translate button is `weight(1f)`, so the
  label swap can't move its neighbours), screen-transition animations (repo:
  repeated navigation should be instant — NavHost already is).
- Version 0.12.0 (code 15).

---

## 🧭 v0.11.0 — Highlight fix, vocab drill, nav reshuffle (2026-12-29)

Per Joe's three requests: "When i am practicing the structured lessons and i
make a mistake i get the message 'not quite - the answer is highlighted'
however nothing is highlighed on the screen. … update the 'Drill' section to
include vocabulary terms instead of the alphabet. … replace the Alphabet bottom
tab button with a button that points to the structured lessons section."
- **Highlight bug fixed** (`LessonPlayerScreen`): the multiple-choice buttons
  become *disabled* once an answer is revealed, and Material3 ignores custom
  `containerColor`/`contentColor` on disabled buttons (it paints the washed-out
  disabled grays instead) — so the green-correct / red-wrong highlight was
  never actually visible. Fixed by passing the state colors as the disabled
  colors too.
- **Drill = vocabulary flashcards**: `DrillScreen` rewritten from alphabet
  letters to the lesson vocabulary (new `LessonDb.getAllVocab()`). Greek word
  on the front; tap reveals English + transliteration and reads the word aloud;
  "I know it" tallies a session score and advances, "Practice again" reshuffles.
  Free practice only — spaced repetition stays in the SM-2 Review flow, so the
  screen writes nothing. Home card subtitle updated to match.
- **Nav reshuffle**: the bottom bar's Alphabet tab is replaced by **Lessons**
  (the structured-lessons hub, taking Alphabet's old third slot). The alphabet
  screen itself is unchanged and still reachable from its Home card;
  `LessonsScreen`'s now-redundant back arrow was removed.
- Version 0.11.0 (code 14).

---

## 📷 v0.10.0 — Photo-translate overlay (2026-12-29)

Per Joe: "modify the camera feature so that it allows me to present it with a
picture from the gallery and it will overlay the translation on top of that
picture. i don't want you to use any of google ml kit, rather stick with the
tesseract module that you already hooked in the app."
- **New `PhotoTranslateScreen`**: pick a picture (system photo picker —
  `PickVisualMedia`, zero permissions, no camera needed) → Tesseract OCR
  (`ell+eng`, arm64) → the translation is rendered **over the picture itself**:
  recognized text lines are highlighted from Tesseract's per-word bounding
  boxes (grouped into lines, no ML Kit), with a Translation/Original toggle and
  "Use text" / "Pick another" actions. "Use text" hands the chosen text back to
  the Translate screen with the right direction pre-set.
- **Decode pipeline**: BitmapFactory with inSampleSize (longest side ≤ 2000 px)
  + EXIF-orientation rotation; `android.graphics.ImageDecoder` fallback for
  formats BitmapFactory can't sniff (HEIC & co). Boxes are computed in the
  decoded bitmap's coordinate space and mapped through the fit-center scale, so
  highlights stay aligned at any panel size.
- **Camera flow removed**: `CameraScreen.kt` deleted, CameraX dependencies
  dropped, CAMERA permission + camera `uses-feature` entries removed from the
  manifest (the app now requests only RECORD_AUDIO; the merged manifest still
  has no internet — verified with aapt2).
- Version 0.10.0 (code 13). The v0.7.0 "Camera OCR refinement (deferred)"
  backlog item is superseded — it applied to the live-camera flow, which no
  longer exists.
- **Verified on the greektest emulator** (x86_64, so Tesseract's arm64 natives
  can't load there): picker opens with no permission prompt, photo renders in
  the overlay screen, and the engine gate degrades gracefully with the
  arm64 notice. The overlay layout itself (fit-center scale/offset mapping,
  line highlights, Translation/Original toggle, "Use text" handoff with
  direction pre-set + auto-translate) was verified with a temporary stubbed
  OCR result — highlights landed exactly on the text lines and the real Marian
  EN→EL translation rendered; stub reverted afterwards. Real Tesseract OCR on
  a photo still needs a check on a real arm64 device.

---

## 🧹 v0.9.0 — UX polish batch (2026-12-29)

Per Joe's testing of v0.8.0 on his device ("i checked your version 0.8.0 and
it looks good. Few things i noticed"):
- **Speak screen keyboard fix**: the chat input row was covered by the keyboard;
  the root Column now applies `imePadding()` so the field stays visible while
  typing (manifest was already `adjustResize`).
- **Lesson TTS read English with a Greek accent**: the player only had the Greek
  TtsHelper. It now receives both voices and picks by script (Greek codepoints
  vs Latin letters) for auto-read, Listen buttons, and answer reinforcement.
- **Mixed-language quiz choices**: 116 `el_to_en` exercises had English answers
  with Greek distractors. Root cause: four `pool_english` comprehensions in
  `ml/make_lesson_content.py` unpacked `(en, gr, tr)` with `(_, en, _)`, binding
  the GREEK element. Fixed all four; regenerated `lessons.json` (version 3→4;
  all 545 MC exercises now single-language). `LessonSeeder` re-seeds on version
  bump (new `meta` table + `LessonDb.contentVersion/setContentVersion/
  wipeContentForReseed`) — re-seed resets SRS progress (pre-release policy).
- **Translate direction-switch stall**: `MarianTranslator` used to evict the
  other model pair on load. Both pairs may now stay resident; `MainActivity`
  warms EN→EL then EL→EN sequentially at startup, and a new **intro screen**
  gates launch on both being ready (skippable; 45s cap) so direction switching
  is instant.
- Bumped to **0.9.0 / versionCode 12**.

---

## 🎤 v0.8.0 — Translate mic dictation + honest version string (2026-12-28)

Per Joe's request ("add a microphone button on the translate screen so that i
talk to the app … in the chosen language and it will transcribe what i say and
place it inside the text field" + "the version number inside the about us
screen is still stuck at 0.3.0"):
- **Speak-to-translate mic** on the Translate screen: records through the
  existing VAD recorder (`SpeechRecorder.recordOnce`), transcribes on-device
  with the STT model matching the chosen direction — EL→EN uses the Greek
  fine-tune, EN→EL uses the **new** `whisper-base.en` q8_0 model (official
  `ggerganov/whisper.cpp` export of openai/whisper-base.en, 81.8 MB — the Greek
  fine-tune is Greek-only and the JNI language was hardcoded `"el"`) — and drops
  the transcript into the input field. Tap-to-stop cancels cleanly; no-speech /
  no-words degrade to friendly messages.
- **JNI**: `WhisperNative.transcribe` gained a `language` parameter (native
  rebuild, both ABIs); `WhisperStt` is parameterized (model asset/size/language)
  with `greek()` / `english()` factories; `YiayiaSaysApp` holds both instances
  (English is lazy — first EN→EL dictation copies + loads the 82 MB model).
- **About version fixed at the root**: `buildConfig = true` + the Settings
  screen renders `BuildConfig.VERSION_NAME` instead of a hardcoded string (stale
  at "0.3.0" since v0.4.0). Bumped to **0.8.0 / versionCode 11**.
- `fetch_models.py` + `setup_app_assets.sh` stage the English model (the Greek
  whisper bin was previously missing from the asset script — gap fixed too).
- Camera OCR refinement: **superseded** by v0.10.0 — the live-camera flow was
  replaced by gallery-photo OCR with an on-picture translation overlay.

---

## 🔁 v0.7.0 — bidirectional Translate + camera OCR (2026-12-28)

Per Joe's request ("translate from Greek to English **and** from English to Greek…
entire paragraphs… text that I am pointing to from my phone's camera"):
- **EN⇄EL direction toggle** on the Translate screen. EL→EN uses **Opus-MT tc-big**
  (`OpenVoiceOS-Model-Exports/opus-mt-tc-big-el-en-onnx` int8 ONNX — encoder 137 MB +
  decoder 223 MB; the only official Helsinki-NLP el→en Marian, plain `opus-mt-el-en`
  has no ONNX export). Only one model pair is resident at a time — loading a direction
  closes the other's sessions to bound memory.
- **Paragraph translation** — sentence-aware chunking (split on `.!?…;` + newlines;
  **one chunk per sentence** — the smaller en-el model translates the first sentence
  of a multi-sentence chunk and emits EOS, dropping the rest; oversized sentences are
  word-packed), paragraph structure preserved. Desktop spike: 44-token Greek paragraph
  → fluent English (2.1 s).
- **Camera OCR** — CameraX 1.7.0 capture + **Tesseract 5.5.0**
  (`dev.ffmpegkit-maintained:tesseract-android`, Apache-2.0; **arm64-v8a natives
  only**) with bundled `ell.traineddata` (tessdata_best) + the AAR's `eng` →
  `"ell+eng"`. Recognized text is direction-detected (Greek script → EL→EN, else
  EN→EL) and translated automatically. Fully offline; the only new permission is
  CAMERA (runtime, optional feature). Non-ARM64 devices get a graceful notice.
- **English TTS** — a second `TtsHelper` instance (en) speaks translated output.
- **EL→EN quality gate passed** (`ml/spike/test_translate_onnx_el_en.py`): 8/8 Greek
  sentences → fluent English, 159–336 ms/sentence on desktop CPU.
- Tooling: `ml/export_spm_json.py` (spm → Kotlin tokenizer JSON; validated by
  re-exporting the proven en-el spm — 0 mismatches / 32,000 pieces);
  `ml/fetch_models.py` extended (+7 el-en artifacts, + `ell.traineddata` URL artifact).

---

## 📚 v0.3.0 — structured lesson system (Phase 1 shipped, 2026-12-23)

Per Joe's "build the full lesson system now" call, Phase 1 is live and emulator-verified:
- **SQLite lesson DB** (`data/db/LessonDb.kt`, raw `SQLiteOpenHelper`). Room's kapt codegen
  is blocked by the Kotlin 2.5.0 toolchain (`kotlin-metadata-jvm` caps at 2.3.0), so we use
  raw SQLite. Schema: `units`, `lessons`, `exercises`, `vocab`, `vocab_srs`, `review_log`;
  idempotent JSON seeding runs at startup (`LessonSeeder`).
- **Lesson content** — `res/raw/lessons.json` (2 units / 9 lessons / 58 vocab / 150 exercises),
  generated by `ml/make_lesson_content.py` (seed 42, re-runnable). Unit 0 = alphabet,
  Unit 1 = first words.
- **SM-2 spaced repetition** (`data/db/Srs.kt`) — ease factor, 1→6→interval·ease scheduling,
  lapse handling. Home "Spaced review" shows the due count (58 cards due after seeding).
- **Lesson player** (`ui/LessonPlayerScreen.kt`) — voice-first exercise runner: letter→sound,
  listening, EN→EL, EL→EN (multiple choice) + speaking (whisper-graded). Progress bar,
  Listen (TTS), lenient scoring via the shared `speech/PronunciationScorer.kt`.
- **Lessons list / Review / Settings** screens (`ui/LessonsScreen.kt`, `ui/ReviewScreen.kt`,
  `ui/SettingsScreen.kt` — stats, about, reset progress).
- **Home reordered voice-first** + scrollable, with new cards for lessons / review / settings.
- **Emulator-verified:** seeding populates the DB, lessons render, and the player runs a full
  answer→feedback→next cycle (1/12 → 2/12) with no crashes.

**Notes:** the player is practice-only (SRS progress is recorded via the Review screen).
Speaking exercises need the mic (untested headless — the whisper STT engine itself is verified).

---

## 🎙️ v0.2.0 — voice-first (Phase 2 core shipped, 2026-12-23)

Per Joe's "voice-first" call, the whisper STT loop is now live and emulator-verified:
- **Native whisper.cpp engine** — our own `yiayia_says_speech` lib (CMake +
  `externalNativeBuild`, NDK r28.2), q8 whisper-base-greek model, **dual ABI
  (arm64-v8a + x86_64)** in one APK. No third-party AAR.
- **"Talk to Yiayia" (Speak tab)** — free-form: record → on-device transcribe → read back.
- **"Repeat & Match" drill (from Home)** — TTS plays a phrase → learner repeats →
  whisper transcribes → lenient accent-insensitive similarity score
  ("Great / Close / Not quite") + "Hear yours" playback. 35 phrasebook items.
- **On-device STT verified** on the x86_64 emulator: «Καλημέρα σας» transcribed
  perfectly through the native pipeline (`WhisperTest` debug hook), no crashes.
- Mic permission + graceful "no Greek TTS voice" degradation handled.

**Still ahead for full Phase 2:** intent parser, Translate voice commands, scenario
dialogues. **Phase 1 (structured lesson system)** is the next major effort.

---

## ✅ Where we are (MVP v0.1 — built, emulator-verified, committed)

Fully offline Kotlin/Compose app teaching Greek from zero. Verified on an
Android 36 emulator (headless, x86_64): all screens render, and the on-device
ONNX Runtime int8 Opus-MT translates correctly (e.g. "Hello, how are you?" →
"Γεια σας, πώς είστε;").

**Working now:**
- **Home hub** — streak + progress cards, feature shortcuts.
- **Alphabet** — 24 letters, swipeable cards, TTS, example words, "mark as learned."
- **Phrasebook** — ~30 phrases / 5 categories, transliteration toggle, TTS.
- **Flashcard drill** — flip / practice-again / I-know-it (simple re-queue, *not* SM-2 yet).
- **Translate** — English→Greek on-device (Opus-MT int8), suggestion chips, TTS.
- **Offline-first** — no `INTERNET` permission in the manifest.

**Artifacts:**
- APK: v0.1.0 debug-universal build (~250 MB, 4 ABIs, debug-signed).
- Project: `app-src/` (self-contained: vendored `android-sdk/` + `tools/java-25-openjdk`).
- Models: `models/` (fetched by `ml/fetch_models.py`); app assets via `ml/setup_app_assets.sh`.

---

## 🔜 Immediate

- [x] **Joe tested v0.1 on his device** → "I like it"; proceed to Phase 1+2.
- [ ] **Verify the arm64-v8a slice on real hardware** (emulator only exercised x86_64;
      the arm64 ORT + whisper libs are bundled but untested on a phone).
- [x] **APK packaging decided:** one dual-ABI APK (arm64-v8a + x86_64).
- [ ] **Polish:** fix the remaining `Icons.Rounded.VolumeUp` deprecation warnings →
      `Icons.AutoMirrored.Rounded.VolumeUp` (AlphabetScreen ×2, DrillScreen,
      PhrasebookScreen, TranslateScreen). *(RepeatScreen already uses AutoMirrored.)*
- [ ] **Optional:** signed **release** build (keystore + R8). Note `proguard-rules.pro`
      must keep the `WhisperNative` JNI methods; release build not yet tested.

---

## 🗣️ Next major effort — Speak-screen conversation (scenario-based Yiayia)

Joe chose a **scenario-based conversation partner** for the Speak screen (replacing the
one-shot record→transcribe flow). Yiayia guides curated, hand-written Greek dialogues —
café, market, meeting a friend, ordering food, family check-in, asking directions. Replies
are **natural, correct Greek (authored, not generated)** spoken via TTS; learner speech is
understood via whisper (EL) + Opus-MT (EN→EL); common mistakes get gentle curated
corrections. Content will be authored with a Python generator → JSON (same pattern as the
lessons), so the Greek is reliable and easy to expand.

**Why not an on-device LLM (investigated 2026-12-23):** tested Qwen2.5-1.5B + 3B Instruct
(GGUF Q4_K_M) via llama.cpp on desktop for Greek conversation + correction. Both produced
unnatural/incorrect Greek and failed grammar-correction probes (mis-corrected
"Εγώ πάει→πάω", invented words like "εκπαίδευσινό"). Phone-sized LLMs (≤3–4B) lack the
Greek capacity for reliable conversation; 7B+ is too slow/large for mobile. **Don't re-run
this test blindly** — small on-device LLMs are not viable for Greek conversation yet. (The
test models + the llama.cpp tree were deleted to reclaim ~3.5 GB.)

### 🔭 Future room — on-device LLM (Gemma 3 4B) for open-ended chat

Joe wants to keep exploring an **on-device LLM for a future version** (open-ended "free
chat" beyond scripted scenarios). Candidate: **Gemma 3 4B** (Google, ~140 languages,
~2.5 GB Q4). Before committing:
- [ ] Re-test Greek conversation + correction quality on desktop (same probe method as
      above) — Greek viability is the gate.
- [ ] If viable, integrate via a small JNI engine (re-vendor llama.cpp or a lighter
      runtime) as an **optional add-on** alongside the scenario partner.
- [ ] **Design the conversation response engine as pluggable now** (scenario responder
      today, LLM responder later) so the two coexist without rework.

---

## 🎙️ Next major phase — Phase 2: Voice partner "Yiayia" (whisper STT)

The headline feature: speak Greek to the app, get scored / answered. This is the
"hard part" and the biggest remaining build. Design reference: `DESIGN.md` §2.

**Model (already fetched + checksummed):**
- `models/whisper-base-greek-q8.bin` — 81,768,602 bytes, sha256 `3507a83e…`,
  MIT, from `mandododo/whisper-base-greek-futo` (file `Greek-74-v4.bin`).
- Desktop smoke test passed (~460 ms/short utterance). Upstream WER: 18.8%
  Common Voice, 14.9% informal speech.

**Build the native engine (do NOT use the ready-made AAR):**
- [x] Build **our own** whisper.cpp Android lib via the official
      `examples/whisper.android` sample (CMake + `externalNativeBuild`).
      NDK **r28.2.13676358** vendored at `android-sdk/ndk/`. **Dual ABI
      arm64-v8a + x86_64** — real arm64 phones + test emulator in one APK.
      Source pinned via `ml/setup_whisper_cpp.sh` (gitignored, fetched on demand).
- [x] ❌ Did *not* ship `dev.ffmpegkit-maintained:whisper-android` — its free tier
      excludes quantized models (ours is q8_0), VAD, and streaming.
- [x] Record via `AudioRecord` @ 16 kHz mono PCM; energy VAD endpointing +
      max-utterance timeout; transcribe with `language=el`, `task=transcribe`.

**Integrate:**
- [~] `VoiceEngine` interface (DESIGN.md §2) — used `WhisperStt` + `TtsHelper`
      directly instead of a formal interface; refactor later if STT/TTS get swapped.
- [x] **Repeat & Match** drill goes live: TTS plays Greek → user repeats → whisper
      transcript → lenient normalized character-similarity score ("Great / Close /
      Not quite") + "Hear yours" playback. (WER + slow-audio still TODO.)
- [ ] Rule-based **intent parser** (no LLM): "μετάφρασε … / translate … to greek",
      "ξαναπες αργοτερα / say that again", "πες μου … / how do you say …".
- [ ] Voice commands for the Translate screen ("translate *good morning* to Greek").
- [ ] Scenario dialogues v1 (café + taxi): scripted branching, answer by voice.

**Grading philosophy (from DESIGN.md §7):** grade leniently (WER threshold +
"close enough" band), always show the transcript so the learner sees what was
heard. Beginner accented speech is the hardest ML problem here — be forgiving.

---

## 📚 Phase 1 — structured lesson system ✅ (shipped in v0.3.0)

Done (details in the v0.3.0 section above):
- [x] **Lesson content pipeline:** `res/raw/lessons.json` via `ml/make_lesson_content.py`
      (Unit 0 = alphabet, Unit 1 = first words). *(Shipped as generated JSON in `res/raw`
      rather than `content/units/*.json` compiled at build time; the hardcoded
      Alphabet/Phrasebook data still backs those two screens.)*
- [x] **SQLite DB** for items / SRS state / progress (`LessonDb`, raw SQLite — Room is
      blocked by the Kotlin 2.5 toolchain). *FTS5 + migrating PhrasebookData into the DB
      are still TODO.*
- [x] **SM-2 spaced repetition** scheduler + Home "due count" (58 cards due after seeding).
- [x] **Lesson player** screen (exercise runner: progress bar, TTS, whisper speaking).
- [x] **More exercise generators:** letter→sound, listening, EN→EL, EL→EN, speaking (5 kinds).
- [x] **Settings screen:** stats, about, reset progress. *(TTS voice/speed + transliteration
      toggles + JSON progress export still TODO.)*
- [ ] **Greek TTS hygiene:** normalize numbers→words, expand abbrevs before synthesis.

---

## 💬 Phase 3 — Conversation & polish

- [x] **el→en MT direction:** shipped in v0.7.0 — tc-big int8 ONNX (+360 MB), own
      vocab/spm, direction toggle on the Translate screen (+ camera OCR + paragraphs).
- [ ] **Free-chat mode:** STT → keyword/dialogue fallback → MT → TTS ("Yiayia" chat).
- [ ] **Enhanced bundled TTS** option (sherpa-onnx + Pocket-TTS Greek, +165 MB) if
      the default Google Greek voice disappoints.
- [ ] **A2 content expansion** (past tense, cases in use, connected conversation).
- [ ] Streaks/stats deepening, progress export/import.

---

## 🧠 Carry-forward technical notes (don't re-derive these)

**MT tokenizer contract (the big trap):**
- Marian `vocab.json` (64,826 pieces) is **not** aligned with the SentencePiece
  indices (spm has 32,000). **spm only SEGMENTS; ids come from vocab.json.**
- Special ids: `<unk>`=1, `decoder_start`=`<pad>`=64825, `eos`=`</s>`=0.
  **EL→EN tc-big differs** (vocab 58,829): `<unk>`=30496, `<pad>`=decoder_start=58828,
  `eos`=`</s>`=25697. `MarianVocab` reads all specials from vocab.json itself
  (hardcoded fallbacks are the EN→EL values).
- Pure-Python reference tokenizer: `ml/spike/ref_tokenizer.py` — validated
  **48/48** vs sentencepiece (NFKC → whitespace-split → U+2581 join with leading ▁,
  Viterbi, `unk_score = min_score − 10`, adjacent OOV runs merge to ONE `<unk>`).
  This is the spec the Kotlin port (`app-src/.../mt/UnigramTokenizer.kt`) follows.

**ONNX Runtime (Android 1.32.0) decode loop:**
- `createTensor(env, buffer, shape)` — **shape args must be `Long`** (`1L`, `.toLong()`),
  not Int. (This bit us in the first build.)
- Encoder: `input_ids` (int64 `[1,N]`, append eos) + `attention_mask` →
  `last_hidden_state` `[1,N,512]`.
- Decoder: seed `input_ids=[[64825]]` + `encoder_hidden_states` +
  `encoder_attention_mask` → `logits` `[1,T,64826]`. Greedy: argmax `logits[0,-1,:]`,
  stop at eos=0 or `max_new=64`.
- Use `decoder_model.onnx` (takes `encoder_hidden_states` directly). The
  `decoder_model_merged` / `decoder_with_past` exports are NOT usable standalone.
- int8 ≈ fp32 quality; ~270 ms/sentence on desktop CPU.

**Toolchain (proven, all vendored in-project):**
- Gradle 9.9.4 · AGP 9.5.3 · Kotlin 2.5.0 · composeBom 2026.12.00 · ORT 1.32.0.
- compileSdk 37 (minor 1) · targetSdk 36 · minSdk 28 · JVM 17 target.
- JDK 25 at `tools/java-25-openjdk` (gates `gradle.properties` `org.gradle.java.home`).
- SDK at `android-sdk/` (~8 GB incl. emulator + system images + NDK r28.2 + cmake).
- Material icons 1.7.8 — verify icon names against the cached jar before use
  (`Icons.Rounded.Celebrate` does NOT exist; it broke a draft once).

**Known pitfalls:**
- Build-own whisper.cpp native lib for arm64 (free AAR excludes q8/VAD).
- sentencepiece Android build needs absl+protobuf → we use the Kotlin port instead.
- Emulator TTS has no Greek voice — verify graceful degradation, not actual speech.
- `ml/.venv217` (FoodTracker) Keras/Numpy save bug — irrelevant here, but note if
  reusing that venv.

---

## ✅ Resolved decisions (2026-12-23)

1. **Voice-first vs lessons-first:** → **voice-first** (Joe). Phase 2 whisper loop
   shipped first; the Phase 1 lesson system is next.
2. **APK packaging:** → **one dual-ABI APK (arm64-v8a + x86_64)** covering all
   arm64 Android phones and the x86_64 test emulator. (Model weights later moved
   to a Play Asset Delivery install-time pack — see 🏪 above.)
3. **Git identity:** → `Joe Zeitouny <joezeitouny@gmail.com>` (Joe's repo
   identity); MIT LICENSE added (2026-12-30).
4. **Speak-screen conversation:** → **scenario-based Yiayia** (Joe, 2026-12-23), after
   on-device LLMs (Qwen2.5 1.5B/3B) proved unfit for Greek conversation/correction. Room
   kept to explore **Gemma 3 4B** for open-ended chat in a future version (see 🔭 above).