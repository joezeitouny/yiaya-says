package com.joe.yiayiasays.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.joe.yiayiasays.data.PhrasebookData
import com.joe.yiayiasays.speech.SpeechRecorder
import com.joe.yiayiasays.speech.TtsHelper
import com.joe.yiayiasays.speech.TtsStatus
import com.joe.yiayiasays.speech.WhisperStt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Normalizer

/**
 * Repeat & Match — the voice-first pronunciation drill (Phase 2, DESIGN.md §7).
 *
 * Yiayia plays a phrase (TTS), the learner repeats it into the mic, whisper
 * transcribes it on-device, and a deliberately lenient scorer reacts. Grading is
 * accent/punctuation-insensitive and always shows the transcript, so a near-miss
 * feels encouraging rather than punitive.
 */
@Composable
fun RepeatScreen(
    whisper: WhisperStt,
    tts: TtsHelper,
    ttsStatus: TtsStatus,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val phrases = remember { PhrasebookData.phrases }
    var index by remember { mutableStateOf(0) }
    val phrase = phrases[index]
    var showTranslit by remember { mutableStateOf(true) }

    var recording by remember { mutableStateOf(false) }
    var transcribing by remember { mutableStateOf(false) }
    var transcript by remember { mutableStateOf<String?>(null) }
    var similarity by remember { mutableStateOf<Double?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(whisper.isReady) }
    var recordJob by remember { mutableStateOf<Job?>(null) }

    // Let the system back button return home instead of exiting the app.
    BackHandler { onBack() }

    LaunchedEffect(Unit) {
        while (!ready) {
            delay(250)
            ready = whisper.isReady
        }
    }

    // "Repeat after me": play the target phrase whenever it changes.
    LaunchedEffect(index) {
        delay(350)
        if (ttsStatus == TtsStatus.READY) tts.speak(phrase.greek)
    }

    fun startRecording() {
        if (recording || transcribing) return
        error = null
        transcript = null
        similarity = null
        recording = true
        recordJob = scope.launch {
            val pcm = try {
                SpeechRecorder.recordOnce()
            } catch (e: Exception) {
                null
            }
            recording = false
            recordJob = null
            if (pcm == null) {
                error = "Didn't catch that — tap the mic and repeat the phrase."
                return@launch
            }
            transcribing = true
            val text = withContext(Dispatchers.IO) {
                runCatching { whisper.transcribe(pcm) }.getOrNull().orEmpty()
            }
            transcribing = false
            transcript = text
            if (text.isBlank()) {
                error = "Couldn't make out any words. Try again."
            } else {
                similarity = PronunciationScorer.score(phrase.greek, text)
            }
        }
    }

    fun stopRecording() {
        recordJob?.cancel()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startRecording()
        else error = "Microphone permission is required to practise speaking."
    }

    fun onMicClick() {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        when {
            !granted -> permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            recording -> stopRecording()
            else -> startRecording()
        }
    }

    fun nextPhrase() {
        transcript = null
        similarity = null
        error = null
        index = (index + 1) % phrases.size
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
    ) {
        // Header: back + title + progress.
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                "Repeat & Match",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${index + 1}/${phrases.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))

        // Target phrase card.
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    phrase.english,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    phrase.greek,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                if (showTranslit) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        phrase.transliteration,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        // Listen + transliteration toggle.
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = { tts.speak(phrase.greek) },
                enabled = ttsStatus == TtsStatus.READY,
            ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Listen")
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = { showTranslit = !showTranslit }) {
                Text(if (showTranslit) "Hide spelling" else "Show spelling")
            }
        }
        if (ttsStatus != TtsStatus.READY) {
            Text(
                "Greek voice not available on this device — read the phrase above aloud instead.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(16.dp))

        // Mic button.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Button(
                onClick = { onMicClick() },
                enabled = ready && !transcribing,
                modifier = Modifier.size(112.dp),
                shape = CircleShape,
                colors = if (recording) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Icon(
                    imageVector = if (recording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = if (recording) "Stop" else "Repeat the phrase",
                    modifier = Modifier.size(52.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        // Status / feedback.
        when {
            !ready -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Loading the speech model…", style = MaterialTheme.typography.bodyMedium)
            }
            recording -> Text(
                "Listening… repeat the phrase (stops when you pause)",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
            transcribing -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Checking your pronunciation…", style = MaterialTheme.typography.bodyMedium)
            }
            similarity != null && transcript != null -> {
                val sim = similarity!!
                val (label, color) = when {
                    sim >= 0.85 -> "Great! 👏" to Color(0xFF2E7D32)
                    sim >= 0.60 -> "Close — nearly there! 🙌" to Color(0xFFF9A825)
                    else -> "Not quite — have another go 💪" to Color(0xFFEF6C00)
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "You said",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(transcript!!, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = color,
                        )
                        Text(
                            "${(sim * 100).toInt()}% match",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (ttsStatus == TtsStatus.READY && !transcript.isNullOrBlank()) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = { tts.speak(transcript!!) }) {
                                Text("Hear yours 🔊")
                            }
                        }
                    }
                }
            }
        }

        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        Spacer(Modifier.weight(1f))
        Button(onClick = { nextPhrase() }, modifier = Modifier.fillMaxWidth()) {
            Text("Next phrase →")
        }
    }
}

/**
 * Deliberately lenient, fully offline pronunciation grading (DESIGN.md §7).
 * Accent- and punctuation-insensitive character similarity with generous bands.
 */
private object PronunciationScorer {
    fun normalize(s: String): String {
        val nfd = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        val sb = StringBuilder(nfd.length)
        for (c in nfd) {
            // NFD splits accents into combining marks; keep letters/digits/spaces only.
            if (Character.isLetterOrDigit(c) || c == ' ') sb.append(c)
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev; prev = curr; curr = tmp
        }
        return prev[b.length]
    }

    /** Similarity in [0, 1]; 1.0 means the transcript matches the target exactly. */
    fun score(target: String, transcript: String): Double {
        val a = normalize(target)
        val b = normalize(transcript)
        if (a.isBlank() || b.isBlank()) return 0.0
        val dist = levenshtein(a, b)
        val maxLen = maxOf(a.length, b.length)
        return (1.0 - dist.toDouble() / maxLen).coerceIn(0.0, 1.0)
    }
}