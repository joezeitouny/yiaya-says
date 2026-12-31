package com.joe.yiayiasays.speech

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/**
 * Captures a single utterance from the mic at 16 kHz mono (whisper's input rate)
 * with simple energy-based voice-activity detection:
 *  - keeps a short pre-roll so the start of the first syllable isn't clipped,
 *  - adapts a noise floor while silent,
 *  - stops after [TRAILING_SILENCE_MS] of silence following speech, or at
 *    [MAX_UTTERANCE_MS], whichever comes first.
 *
 * Returns PCM samples normalized to [-1, 1], or null if no speech was detected.
 * The caller must hold RECORD_AUDIO permission (the UI requests it first).
 */
object SpeechRecorder {
    private const val TAG = "SpeechRecorder"
    const val SAMPLE_RATE = 16000

    private const val MAX_UTTERANCE_MS = 12_000 // hard cap per utterance
    private const val MAX_LISTEN_MS = 15_000 // give up if no speech starts in this window
    private const val MIN_UTTERANCE_MS = 350 // minimum speech before auto-stop is allowed
    private const val TRAILING_SILENCE_MS = 750 // stop after this much trailing silence
    private const val CHUNK_MS = 30 // analysis chunk size
    private const val PREROLL_CHUNKS = 6 // ~180 ms of audio kept before speech onset

    @SuppressLint("MissingPermission") // caller guarantees RECORD_AUDIO is granted
    suspend fun recordOnce(): FloatArray? = withContext(Dispatchers.IO) {
        val chunkSamples = SAMPLE_RATE * CHUNK_MS / 1000 // 480 samples per 30 ms
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf == AudioRecord.ERROR_BAD_VALUE || minBuf == AudioRecord.ERROR) {
            Log.e(TAG, "audio config not supported on this device")
            return@withContext null
        }

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, chunkSamples * 8),
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "RECORD_AUDIO permission missing", e)
            return@withContext null
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord failed to initialize")
            record.release()
            return@withContext null
        }

        val buffer = ShortArray(chunkSamples)
        val collected = ArrayList<Float>(SAMPLE_RATE * MAX_UTTERANCE_MS / 1000)
        val preroll = ArrayDeque<FloatArray>()
        var noiseFloor = 0.02f
        var speechStarted = false
        var speechMs = 0
        var silenceMs = 0
        val maxSamples = SAMPLE_RATE * MAX_UTTERANCE_MS / 1000
        val trailingChunks = TRAILING_SILENCE_MS / CHUNK_MS

        record.startRecording()
        // Wall-clock guard: `collected` only grows once speech is detected, so a
        // silent mic would otherwise keep the loop (and the mic indicator) alive
        // forever. Once speech HAS started, the sample-count cap above bounds it.
        val listenDeadlineMs = System.currentTimeMillis() + MAX_LISTEN_MS
        try {
            while (collected.size < maxSamples) {
                currentCoroutineContext().ensureActive() // allow manual stop via cancellation
                if (!speechStarted && System.currentTimeMillis() > listenDeadlineMs) {
                    Log.i(TAG, "no speech within ${MAX_LISTEN_MS}ms — stopping")
                    break
                }
                val read = record.read(buffer, 0, chunkSamples)
                if (read <= 0) break

                var sum = 0.0
                for (i in 0 until read) {
                    val v = buffer[i] / 32768f
                    sum += v.toDouble() * v
                }
                val rms = sqrt((sum / read).toFloat())
                val threshold = maxOf(noiseFloor * 3f, 0.025f)
                val chunk = FloatArray(read) { buffer[it] / 32768f }

                if (rms > threshold) {
                    if (!speechStarted) {
                        // Speech onset: flush the pre-roll so whisper hears the word start.
                        speechStarted = true
                        for (p in preroll) collected.addAll(p.asList())
                        preroll.clear()
                    }
                    speechMs += CHUNK_MS
                    silenceMs = 0
                    collected.addAll(chunk.asList())
                } else {
                    if (!speechStarted) {
                        // Track the noise floor slowly while waiting for speech.
                        noiseFloor = 0.92f * noiseFloor + 0.08f * rms
                        preroll.addLast(chunk)
                        if (preroll.size > PREROLL_CHUNKS) preroll.removeFirst()
                    } else {
                        silenceMs += CHUNK_MS
                        collected.addAll(chunk.asList())
                        if (silenceMs >= TRAILING_SILENCE_MS && speechMs >= MIN_UTTERANCE_MS) break
                    }
                }
            }
        } finally {
            try {
                record.stop()
            } catch (_: IllegalStateException) {
            }
            record.release()
        }

        if (!speechStarted || collected.size < SAMPLE_RATE * MIN_UTTERANCE_MS / 1000) {
            Log.i(TAG, "no speech detected")
            return@withContext null
        }
        Log.i(TAG, "captured ${collected.size} samples (${collected.size * 1000L / SAMPLE_RATE} ms)")
        collected.toFloatArray()
    }
}