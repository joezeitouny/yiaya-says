# Privacy Policy — Yiayia Says

**Effective date:** 2026-12-30
**Developer:** Joe Zeitouny
**App:** Yiayia Says (`com.joe.yiayiasays`)

> Host this page at a public URL and paste it into the Play Console "Privacy policy" field.
> Planned host: `https://joezeitouny.github.io/yiaya-says/` (GitHub Pages, repo
> `joezeitouny/yiaya-says`).

---

## Summary

Yiayia Says is a **100% offline** app. It does not collect, transmit, or share any personal
data. The app does not hold the internet permission — nothing you do in the app can leave
your device.

## Information we collect

**None.** There is no account, no analytics, no advertising, no crash reporting, and no
tracking of any kind. The app declares no INTERNET permission (it is removed at the manifest
level, not merely unused), so transmitting your data is technically impossible.

## On-device processing

- **Microphone (speech practice):** audio you record is transcribed locally by an on-device
  speech-recognition model (whisper.cpp) and is used only to power the exercise. It is not
  stored, not uploaded, and not shared.
- **Photos (translation):** images you pick are processed on-device by the OCR engine
  (Tesseract). Photos are selected through the Android system photo picker — the app never
  scans your gallery, and images are never uploaded.
- **Translation:** runs entirely on your device using neural models bundled with the app
  (Opus-MT). No text is sent anywhere.
- **Text-to-speech:** the app uses the text-to-speech engine already installed on your device
  (for example, the Greek voice you downloaded). The engine is a separate system component
  governed by its own provider's policy; the app itself records and sends nothing.
- **Progress and settings:** stored only in the app's private database on your device.
  Uninstalling the app deletes them permanently.

## Permissions

The app requests exactly one runtime permission:

- **Microphone** — required for speech-practice exercises; transcription happens on-device.

Photos are chosen via the system photo picker, which requires no permission. No camera,
storage, location, or network permissions are declared.

## Children

The app is not directed to children under 13, and it collects no data from anyone —
including children.

## Changes to this policy

If this policy ever changes, the updated version will be posted at this URL with a new
effective date. Because the app collects no data, any future change would be announced
through the Play Store listing as well.

## Contact

Joe Zeitouny — **joezeitouny@gmail.com**