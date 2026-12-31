package com.joe.yiayiasays.speech

/**
 * JNI bridge to the vendored whisper.cpp native library (libyiayia_says_speech.so),
 * built from app/src/main/cpp (CMake + NDK). See whisper_jni.cpp for the C++ side.
 *
 * The context pointer returned by [init] is opaque; pass it back to [transcribe]
 * and [release]. All three are blocking — call them off the main thread.
 */
internal object WhisperNative {
    init {
        System.loadLibrary("yiayia_says_speech")
    }

    /** Load the ggml model at [modelPath]; returns a native context pointer (0 on failure). */
    external fun init(modelPath: String): Long

    /**
     * Transcribe 16 kHz mono PCM samples in [-1, 1]; returns the transcript.
     * [language] selects the recognition language ("el" / "en") and must match
     * the loaded model (see WhisperStt.greek / WhisperStt.english).
     */
    external fun transcribe(ptr: Long, pcm: FloatArray, nThreads: Int, language: String): String

    /** Free the native context. Safe to call once. */
    external fun release(ptr: Long)
}