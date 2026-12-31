# Yiayia Says — Play Store Listing Package

Prepared 2026-12-30 for app v0.16.1 (`com.joe.yiayiasays`).
Everything here is ready to paste/upload into Play Console once the developer account exists.

---

## 1. Visual assets (`assets/`)

| File | Spec | Status |
|---|---|---|
| `assets/icon-512.png` | 512×512 PNG, ≤1024 KB (30 KB) | ✅ rendered from the shipped launcher vectors |
| `assets/feature-graphic-1024x500.png` | exactly 1024×500, PNG/JPEG, **no transparency** (53 KB, RGB) | ✅ yiayia face + "Yiayia Says" wordmark + tagline |
| `assets/screenshots/01-home.png` … `07-settings-about.png` | phone screenshots, 1080×1920 (9:16), dark mode, 149–188 KB each | ✅ 7 shots (Play requires ≥2) |

Screenshot set: home · lessons · drill (level picker) · phrases · translate (live
"Good morning" → "Καλημέρα." output) · speak · settings/about (shows
"Developed by Joe Zeitouny").

Notes:
- All shots are dark mode (matches Joe's device). Light-mode recaptures are a 5-minute job if preferred.
- `07-settings-about.png` was captured at native 1080×2340 and cropped to 1080×1920
  (the About card clips its tagline at 1920 px height; the 2340 capture shows it complete).
- Status bar / nav bar are visible on shots 01–06; shot 07 is content-only (cropped).

## 2. Store listing copy (Play Console → Store presence → Main store listing)

**App name** (≤30 chars):

```
Yiayia Says
```

**Short description** (≤80 chars — this one is 74):

```
Learn Greek 100% offline — lessons, drills, phrases, translation & speech.
```

**Full description** (≤4000 chars — this one is ~1,750):

```
Learn Greek with your own yiayia — no internet, ever.

Yiayia Says is a complete Greek course that lives entirely on your phone. Lessons, flashcards, phrases, translation and speech practice — all powered by on-device AI. No account, no ads, no tracking, no internet connection needed. Whether you're planning a trip, reconnecting with your roots, or just curious — Ya su! Let's learn.

📚 LESSONS THAT TAKE YOU FROM ZERO
Start with the 24-letter Greek alphabet, then progress through three levels — Basic, Intermediate and Advanced — covering greetings, food, travel, verbs, past and future tenses, and formal vs informal speech. Short lessons (≈6 minutes) fit into any day.

🔁 FLASHCARDS THAT STICK
225 vocabulary cards with spaced repetition (SM-2) — the algorithm behind the most proven language apps. Drill by level and topic, or take the 🎲 mixed-practice deck for a real workout.

🗣 SPEAK FROM DAY ONE
Have a conversation with Yiayia at the café, the market or the taverna. Your voice is transcribed on-device — nothing leaves your phone. "Repeat & Match" scores your pronunciation.

📖 PHRASEBOOK WITH PRONUNCIATION
51 essential phrases — from "Γεια σου" to ordering at the taverna — with romanized pronunciation and native Greek audio, filterable by level and category.

🔤 OFFLINE TRANSLATION + PHOTO OCR
English ⇄ Greek translation that runs entirely on your device. Point the photo button at a menu, sign or letter from your gallery — the text is recognized on-device and translated right on top of the picture, in whichever direction you choose.

🔒 PRIVATE BY DESIGN
The app has no internet permission at all. Your lessons, speech, photos and progress never leave your device. No account. No ads. No analytics. Works on airplane mode, in the mountains, anywhere.

100% free. No in-app purchases.
```

**Promotional text** (≤230 chars — optional, shown on the web listing, updatable without a release):

```
Yiayia Says teaches Greek the warm way — lessons, flashcards, phrases, translation and speech practice, all 100% on your device. No internet, no account, no ads. Ya su!
```

## 3. Play Console form answers

| Form | Answer |
|---|---|
| Category | **Education** |
| Contains ads | **No** |
| In-app purchases | **No** (free app) |
| Privacy policy | **Required** — `privacy-policy.md` → host at `https://joezeitouny.github.io/yiaya-says/` (repo `joezeitouny/yiaya-says`) and paste the URL |
| Data safety | **No data collected**, nothing shared. The app has no INTERNET permission (stripped at manifest level), so collection is structurally impossible. Mic/photo processing is on-device only; TTS uses the device's installed voice engine. |
| Content rating (IARC) | Expected **Everyone** — no violence, sex, profanity, UGC, gambling, drugs. Complete the questionnaire honestly (~2 min). |
| Target audience | **Joe's decision.** Declaring under-13 enrols the app in Designed for Families (extra privacy review + content restrictions). Recommended: declare **13+** unless the Families program is wanted. |
| App access | **None** — no login/account needed for reviewers |
| News / Health / Finance apps | No / No / No |
| Export classification | No encryption functionality (no network at all) → likely exempt; confirm in the questionnaire |
| Default language / store listing | English (United States); Greek (`el`) localization can be added later — all strings are already in code, only the listing needs translating |

## 4. Decisions & inputs (updated 2026-12-30)

1. **Google Play Developer account** — ✅ created; identity verification pending (Joe).
   ⚠️ Personal accounts created after 13 Nov 2023 must run a **closed test with ≥12 testers
   for 14 continuous days** before production access (organization accounts are exempt).
2. **Support email** — ✅ `joezeitouny@gmail.com` (wired into the privacy policy draft).
3. **Privacy policy hosting** — ✅ decided: GitHub Pages via repo
   [`joezeitouny/yiaya-says`](https://github.com/joezeitouny/yiaya-says) →
   `https://joezeitouny.github.io/yiaya-says/`. Static page staged; push pending `gh` login.
4. **Target-audience declaration** — still Joe's call at Console time; recommend **13+**
   (see table above). To be done together once Google's verification clears.
5. **Size strategy** — ✅ decided: **Play Asset Delivery, install-time packs**. The six
   large model weights (~608 MB) moved to an install-time asset pack (`app-src/models/`);
   the base APK drops to roughly 50 MB. Verified against the official docs: install-time
   packs need **no runtime library** and are read through the standard `AssetManager`, so
   there are zero app-code changes and the permission surface stays RECORD_AUDIO-only.

## 5. Remaining engineering steps before release

- [x] Verify the asset-pack bundle end-to-end — ✅ done 2026-12-30: bundletool splits installed on the emulator; live EN→EL translation ("Hello, how are you?" → "Γεια σας, πώς είστε;") and whisper STT load work from the pack; all six weights copied to the sandbox at exact sizes
- [ ] Keystore + release `signingConfigs` + **Play App Signing** (mandatory for new apps; AAB required)
- [ ] Finish `proguard-rules.pro` — done 2026-12-30 (Tesseract bridge + Whisper JNI keeps added); still needs a **release** bundletool regression on a real device since debug builds don't run R8
- [x] Real-device QA (arm64): real-mic whisper STT + real-photo OCR — ✅ passed (Joe, 2026-12-30)
- [x] Size strategy — ✅ Play Asset Delivery implemented + verified (install-time pack; see §4.5)
- [ ] 14-day closed test → production review

Note: since the asset-pack switch, plain debug APKs no longer contain the model
weights — phone QA installs go through `tools/make_device_apks.sh` (bundletool
+ adb), not by sideloading `app-debug.apk`.