package com.joe.yiayiasays.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Availability of a Greek text-to-speech voice on this device. */
enum class TtsStatus { UNKNOWN, READY, NO_ENGINE, NO_GREEK }

/**
 * Thin wrapper around [TextToSpeech] for one locale (Greek by default; an
 * English instance speaks translated output). Initialisation is asynchronous;
 * [status] flips once the engine callback fires and [onStatusChange] lets the UI
 * react (e.g. hide/disable speak buttons and show a hint when the voice is absent).
 *
 * Degrades gracefully: if no engine or no voice for [locale] exists, [speak] is
 * a no-op rather than a crash — important on emulator images that ship no TTS data.
 */
class TtsHelper(
    private val context: Context,
    private val locale: Locale = Locale.forLanguageTag("el-GR"),
) {

    private var tts: TextToSpeech? = null
    private val utteranceId = "gg-${locale.language}"

    var status: TtsStatus = TtsStatus.UNKNOWN
        private set

    /** Invoked on the TTS callback thread once [status] is known. */
    var onStatusChange: (() -> Unit)? = null

    fun init() {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { result ->
            status = if (result == TextToSpeech.SUCCESS) {
                val lang = tts?.setLanguage(locale)
                val unsupported = lang == TextToSpeech.LANG_MISSING_DATA ||
                    lang == TextToSpeech.LANG_NOT_SUPPORTED
                if (unsupported) TtsStatus.NO_GREEK else TtsStatus.READY
            } else {
                TtsStatus.NO_ENGINE
            }
            if (status == TtsStatus.READY) {
                tts?.setSpeechRate(0.95f)
                tts?.setPitch(1.0f)
            }
            onStatusChange?.invoke()
        }
    }

    fun speak(text: String) {
        val t = tts ?: return
        if (status != TtsStatus.READY || text.isBlank()) return
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        status = TtsStatus.UNKNOWN
    }
}