package com.joe.yiayiasays.ui

/**
 * Developer validation hook for the photo-translation overlay (v0.13.0).
 *
 * The Tesseract AAR bundles arm64-only natives, so the OCR pipeline can't run
 * on x86_64 emulators. Launching the app with
 *
 *   adb shell am start -n com.joe.yiayiasays/.MainActivity --ez debug_photo_ocr true
 *
 * makes TranslateScreen open the photo overlay directly (gallery picker
 * bypassed) and PhotoTranslateScreen use a bundled sample photo with canned
 * OCR lines instead of Tesseract — the real on-device MT still translates the
 * canned text, so the whole overlay pipeline is exercised. No effect in normal
 * use (the flag is only ever set from the launch intent).
 */
object DebugOcrHook {
    @Volatile
    var enabled: Boolean = false
}