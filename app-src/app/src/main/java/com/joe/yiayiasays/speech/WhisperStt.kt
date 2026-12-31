package com.joe.yiayiasays.speech

import android.content.Context
import android.util.Log
import java.io.File

/**
 * On-device speech-to-text via the vendored whisper.cpp (native JNI).
 *
 * Two model variants share this class (see the [greek] / [english] factories):
 * the Greek fine-tune transcribes Greek audio, the English-only base transcribes
 * English audio — the language passed to the native layer must match the model.
 *
 * Mirrors [com.joe.yiayiasays.mt.MarianTranslator]'s lifecycle: copy the model out
 * of assets on first use, load it from disk, and expose blocking calls that the UI
 * runs off the main thread. whisper's context is NOT thread-safe, so load /
 * transcribe / release all synchronize on the same lock (the app only ever
 * transcribes one utterance at a time per instance).
 */
class WhisperStt(
    private val context: Context,
    private val modelAsset: String,
    private val modelSize: Long,
    private val language: String,
) {

    @Volatile private var loaded = false
    private val lock = Any()
    private var ptr = 0L

    /** Idempotent; copies the model asset + initializes the native context. Background thread. */
    fun load() {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val t0 = System.currentTimeMillis()
            val dir = File(context.filesDir, "whisper").apply { mkdirs() }
            val modelFile = copyAsset(modelAsset, File(dir, modelAsset))
            ptr = WhisperNative.init(modelFile.absolutePath)
            if (ptr == 0L) {
                Log.e(TAG, "native whisper init failed")
                return
            }
            loaded = true
            Log.i(TAG, "whisper STT ready in ${System.currentTimeMillis() - t0}ms (${defaultThreads} threads)")
        }
    }

    val isReady: Boolean get() = loaded

    /**
     * Transcribe 16 kHz mono PCM in [-1, 1]. Blocking; run off the main thread.
     * Returns the transcript ("" on failure or if nothing was heard).
     */
    fun transcribe(pcm: FloatArray, nThreads: Int = defaultThreads): String {
        load()
        if (!loaded) return ""
        synchronized(lock) {
            if (ptr == 0L) return ""
            val audioMs = pcm.size * 1000L / TARGET_RATE
            val t0 = System.currentTimeMillis()
            val result = WhisperNative.transcribe(ptr, pcm, nThreads, language)
            val elapsed = System.currentTimeMillis() - t0
            val preview = result.take(120).replace(Regex("\\s+"), " ")
            Log.i(TAG, "STT: ${audioMs}ms audio -> ${elapsed}ms on ${nThreads} threads | \"$preview\"")
            return result
        }
    }

    /** Convenience for testing: read a 16-bit PCM WAV from [path] and transcribe it. */
    fun transcribeWavFile(path: String): String {
        load()
        if (!loaded) return ""
        val bytes = File(path).readBytes()
        val (pcm, sampleRate) = decodeWav16(bytes)
        val resampled = if (sampleRate != TARGET_RATE) resampleLinear(pcm, sampleRate, TARGET_RATE) else pcm
        return transcribe(resampled)
    }

    /** Free the native model (e.g. on app trim / process teardown). */
    fun release() {
        synchronized(lock) {
            if (ptr != 0L) {
                WhisperNative.release(ptr)
                ptr = 0L
                loaded = false
            }
        }
    }

    /** Copy an asset to [target] unless already present at the right size; atomic via temp+rename. */
    private fun copyAsset(assetName: String, target: File): File {
        if (target.exists() && target.length() == modelSize) return target
        val tmp = File(target.parentFile, target.name + ".tmp")
        context.assets.open(assetName).use { input ->
            tmp.outputStream().use { output -> input.copyTo(output) }
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target
    }

    companion object {
        private const val TAG = "WhisperStt"

        // Greek fine-tune (mandododo/whisper-base-greek-futo, q8_0 ggml): transcribes
        // Greek audio only — used for every Greek-input surface (voice drills, EL→EN).
        private const val GREEK_MODEL_ASSET = "whisper-base-greek-q8.bin"
        private const val GREEK_MODEL_SIZE = 81_768_602L

        // English-only base (ggerganov/whisper.cpp ggml-base.en-q8_0): transcribes
        // English audio — the Translate screen mic uses it when the direction is
        // EN→EL (the Greek fine-tune above cannot transcribe English).
        private const val ENGLISH_MODEL_ASSET = "whisper-base-en-q8.bin"
        private const val ENGLISH_MODEL_SIZE = 81_781_811L

        /** Greek-input STT instance (language "el"). */
        fun greek(context: Context) = WhisperStt(context, GREEK_MODEL_ASSET, GREEK_MODEL_SIZE, "el")

        /** English-input STT instance (language "en"). */
        fun english(context: Context) = WhisperStt(context, ENGLISH_MODEL_ASSET, ENGLISH_MODEL_SIZE, "en")

        const val TARGET_RATE = 16000

        // Cap at 6 (not 4): flagship phones have 8 cores; whisper.cpp scales well with
        // more threads, leaving headroom for the UI/system threads.
        private val defaultThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)

        /** Minimal 16-bit PCM WAV decoder -> mono float samples in [-1, 1] + sample rate. */
        internal fun decodeWav16(bytes: ByteArray): Pair<FloatArray, Int> {
            fun tag(off: Int) = String(bytes, off, 4, Charsets.US_ASCII)
            require(bytes.size > 44 && tag(0) == "RIFF" && tag(8) == "WAVE") { "not a RIFF/WAVE file" }

            var pos = 12
            var sampleRate = TARGET_RATE
            var bits = 16
            var dataOffset = -1
            var dataLength = 0
            while (pos + 8 <= bytes.size) {
                val id = tag(pos)
                val size = (bytes[pos + 4].toInt() and 0xFF) or
                    ((bytes[pos + 5].toInt() and 0xFF) shl 8) or
                    ((bytes[pos + 6].toInt() and 0xFF) shl 16) or
                    ((bytes[pos + 7].toInt() and 0xFF) shl 24)
                val body = pos + 8
                when (id) {
                    "fmt " -> {
                        sampleRate = (bytes[body + 4].toInt() and 0xFF) or
                            ((bytes[body + 5].toInt() and 0xFF) shl 8) or
                            ((bytes[body + 6].toInt() and 0xFF) shl 16) or
                            ((bytes[body + 7].toInt() and 0xFF) shl 24)
                        bits = (bytes[body + 14].toInt() and 0xFF) or ((bytes[body + 15].toInt() and 0xFF) shl 8)
                    }
                    "data" -> {
                        dataOffset = body
                        dataLength = size
                    }
                }
                pos = body + size + (size and 1) // chunks are word-aligned
            }
            require(dataOffset >= 0) { "no data chunk" }
            require(bits == 16) { "only 16-bit PCM supported, got $bits-bit" }

            val sampleCount = dataLength / 2
            val out = FloatArray(sampleCount)
            for (i in 0 until sampleCount) {
                val lo = bytes[dataOffset + i * 2].toInt() and 0xFF
                val hi = bytes[dataOffset + i * 2 + 1].toInt() // signed
                out[i] = ((hi shl 8) or lo) / 32768f
            }
            return out to sampleRate
        }

        /** Linear-interpolation resample (good enough for speech; whisper is robust to it). */
        internal fun resampleLinear(input: FloatArray, fromRate: Int, toRate: Int): FloatArray {
            if (fromRate == toRate || input.isEmpty()) return input
            val ratio = fromRate.toDouble() / toRate
            val outLen = (input.size / ratio).toInt()
            val out = FloatArray(outLen)
            for (i in 0 until outLen) {
                val srcIdx = i * ratio
                val lo = srcIdx.toInt()
                val hi = minOf(lo + 1, input.size - 1)
                val frac = (srcIdx - lo).toFloat()
                out[i] = input[lo] * (1f - frac) + input[hi] * frac
            }
            return out
        }
    }
}