package com.joe.yiayiasays

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.joe.yiayiasays.data.db.LessonSeeder
import com.joe.yiayiasays.mt.MtDirection
import com.joe.yiayiasays.ui.DebugOcrHook
import com.joe.yiayiasays.ui.YiayiaSaysRoot
import com.joe.yiayiasays.ui.theme.YiayiaSaysTheme
import java.io.File

class MainActivity : ComponentActivity() {

    private val app: YiayiaSaysApp get() = application as YiayiaSaysApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Warm BOTH MT model pairs sequentially (ORT session creation is
        // CPU-heavy, so don't race them): EN→EL first so the Translate default
        // is ready soonest, then EL→EN so switching direction never waits on a
        // load (the v0.9.0 intro screen gates on both). load() is idempotent
        // and guarded, so config-change recreations are safe.
        Thread({
            app.translator.load(MtDirection.EN_TO_EL)
            app.translator.load(MtDirection.EL_TO_EN)
        }, "mt-load").apply {
            isDaemon = true
            start()
        }
        // Same for the whisper speech-to-text model (Phase 2).
        Thread({ app.whisperStt.load() }, "whisper-load").apply {
            isDaemon = true
            start()
        }
        // Seed the bundled lesson curriculum into SQLite (idempotent, Phase 1).
        // Runs on a daemon thread so startup isn't blocked; ensureSeeded is a
        // no-op once the curriculum is present, so repeat launches are cheap.
        Thread({ LessonSeeder.ensureSeeded(this@MainActivity, app.lessonDb) }, "lesson-seed").apply {
            isDaemon = true
            start()
        }

        // Developer validation hook for the photo-translate overlay (no gallery
        // image / arm64 OCR needed): launch with
        //   adb shell am start -n com.joe.yiayiasays/.MainActivity --ez debug_photo_ocr true
        // to exercise the overlay with a bundled sample + canned OCR lines.
        DebugOcrHook.enabled = intent?.getBooleanExtra("debug_photo_ocr", false) == true

        // Developer validation hook (no mic needed): after copying a 16 kHz WAV
        // into the app's files dir, launch with
        //   adb shell am start -n com.joe.yiayiasays/.MainActivity --es debug_wav test.wav
        // to transcribe it and log the Greek transcript under the WhisperTest tag.
        val debugWav = intent?.getStringExtra("debug_wav")
        if (!debugWav.isNullOrBlank()) {
            Thread({
                app.whisperStt.load()
                val wav = File(filesDir, debugWav)
                val text = if (wav.exists()) {
                    app.whisperStt.transcribeWavFile(wav.absolutePath)
                } else {
                    "<wav not found: ${wav.absolutePath}>"
                }
                android.util.Log.i("WhisperTest", "DEBUG transcript: [$text]")
            }, "whisper-debug").apply {
                isDaemon = true
                start()
            }
        }

        setContent {
            YiayiaSaysTheme {
                YiayiaSaysRoot(
                    translator = app.translator,
                    progressStore = app.progressStore,
                    whisper = app.whisperStt,
                    whisperEn = app.whisperSttEn,
                    lessonDb = app.lessonDb,
                    scenarioResponder = app.scenarioResponder,
                )
            }
        }
    }
}