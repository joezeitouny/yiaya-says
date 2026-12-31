package com.joe.yiayiasays.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.joe.yiayiasays.data.db.Exercise
import com.joe.yiayiasays.data.db.ExerciseKind
import com.joe.yiayiasays.data.db.LessonDb
import com.joe.yiayiasays.speech.PronunciationScorer
import com.joe.yiayiasays.speech.SpeechRecorder
import com.joe.yiayiasays.speech.TtsHelper
import com.joe.yiayiasays.speech.TtsStatus
import com.joe.yiayiasays.speech.WhisperStt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Kinds whose correct answer is Greek text (safe + useful to read aloud). */
private val GreekAnswerKinds = setOf(
    ExerciseKind.EN_TO_EL, ExerciseKind.EL_TO_EN, ExerciseKind.LISTENING, ExerciseKind.SPEAKING,
)

/**
 * Lesson player — walks through a lesson's exercises in order (Phase 1).
 *
 * Voice-first: each exercise is read aloud by TTS as it appears. Multiple-choice
 * exercises are answered by tapping; `speaking` exercises are answered into the
 * mic and scored on-device with whisper (the same lenient scorer as Repeat & Match).
 * The player is pure practice — it does not write to the database; persistent
 * progress lives in the SM-2 review flow ([ReviewScreen]).
 */
@Composable
fun LessonPlayerScreen(
    lessonDb: LessonDb,
    lessonId: Long,
    whisper: WhisperStt,
    tts: TtsHelper,
    ttsStatus: TtsStatus,
    ttsEn: TtsHelper,
    ttsEnStatus: TtsStatus,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var lessonTitle by remember { mutableStateOf<String?>(null) }
    var exercises by remember { mutableStateOf<List<Exercise>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    var idx by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf<String?>(null) }
    var revealed by remember { mutableStateOf(false) }
    var correctCount by remember { mutableStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    // Speaking-exercise state (reset whenever the exercise changes).
    var recording by remember { mutableStateOf(false) }
    var transcribing by remember { mutableStateOf(false) }
    var transcript by remember { mutableStateOf<String?>(null) }
    var similarity by remember { mutableStateOf<Double?>(null) }
    var speakError by remember { mutableStateOf<String?>(null) }
    var recordJob by remember { mutableStateOf<Job?>(null) }
    var whisperReady by remember { mutableStateOf(whisper.isReady) }

    BackHandler { onBack() }

    // Load the lesson title + exercises off the main thread.
    LaunchedEffect(lessonId) {
        val title = withContext(Dispatchers.IO) { lessonDb.getLesson(lessonId)?.title }
        val ex = withContext(Dispatchers.IO) { lessonDb.getExercisesForLesson(lessonId) }
        lessonTitle = title
        exercises = ex
        loaded = true
    }

    // Whisper loads in the background; poll until it's ready to score speaking.
    LaunchedEffect(Unit) {
        while (!whisperReady) {
            delay(250)
            whisperReady = whisper.isReady
        }
    }

    val ex = exercises.getOrNull(idx)
    val choices = remember(ex) {
        if (ex == null) emptyList()
        else runCatching {
            Json.decodeFromString(ListSerializer(String.serializer()), ex.choices)
        }.getOrDefault(emptyList())
    }
    val isSpeaking = ex != null && choices.isEmpty()

    // Speak with the voice that matches the text's script (v0.9.0): English
    // prompts and answers used to be read by the Greek voice with a Greek
    // accent. Falls back to the other voice if the matching one isn't ready.
    fun speakInMatchingVoice(text: String) {
        if (text.isBlank()) return
        val greek = text.count { it.code in 0x0370..0x03FF }
        val latin = text.count { (it in 'a'..'z') || (it in 'A'..'Z') }
        val primary = if (latin > greek) ttsEn else tts
        val fallback = if (latin > greek) tts else ttsEn
        when {
            primary.status == TtsStatus.READY -> primary.speak(text)
            fallback.status == TtsStatus.READY -> fallback.speak(text)
        }
    }

    // Reset answer state + auto-read the prompt whenever the exercise changes.
    LaunchedEffect(idx, loaded) {
        selected = null
        revealed = false
        transcript = null
        similarity = null
        speakError = null
        val current = exercises.getOrNull(idx)
        // Grammar cards are read at the learner's own pace (the Listen button
        // plays the Greek example); don't auto-read the long explanation.
        if (loaded && current != null && !finished
            && current.kind != ExerciseKind.GRAMMAR
            && (ttsStatus == TtsStatus.READY || ttsEnStatus == TtsStatus.READY)
        ) {
            delay(350)
            speakInMatchingVoice(if (current.speak.isNotBlank()) current.speak else current.prompt)
        }
    }

    fun startRecording(target: String) {
        if (recording || transcribing) return
        speakError = null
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
                speakError = "Didn't catch that — tap the mic and try again."
                return@launch
            }
            transcribing = true
            val text = withContext(Dispatchers.IO) {
                runCatching { whisper.transcribe(pcm) }.getOrNull().orEmpty()
            }
            transcribing = false
            transcript = text
            if (text.isBlank()) {
                speakError = "Couldn't make out any words. Try again."
            } else {
                val sim = PronunciationScorer.score(target, text)
                similarity = sim
                if (sim >= 0.6) correctCount++
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted && ex != null) startRecording(ex.answer)
        else speakError = "Microphone permission is required to answer by voice."
    }

    fun onMicClick(target: String) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        when {
            !granted -> permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            recording -> recordJob?.cancel()
            else -> startRecording(target)
        }
    }

    fun selectChoice(choice: String) {
        if (revealed || ex == null) return
        selected = choice
        revealed = true
        // v0.13.2: multiple-choice answers are graded too — previously only the
        // voice path incremented correctCount, so lessons made entirely of
        // multiple-choice exercises always ended "0 out of N".
        if (choice == ex.answer) correctCount++
        if (choice == ex.answer && ex.kind in GreekAnswerKinds) {
            speakInMatchingVoice(ex.answer) // reinforce the answer aloud, in its own language
        }
    }

    fun goNext() {
        if (idx + 1 >= exercises.size) finished = true else idx++
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
    ) {
        // Header: back + lesson title + progress.
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                lessonTitle ?: "Lesson",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            if (loaded && !finished && exercises.isNotEmpty()) {
                Text(
                    "${idx + 1}/${exercises.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        when {
            !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            exercises.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "This lesson has no exercises yet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            finished -> FinishedView(
                correct = correctCount,
                // v0.13.2: grammar cards are teaching, not graded — exclude
                // them from the denominator so a perfect run can reach N/N.
                total = exercises.count { it.kind != ExerciseKind.GRAMMAR },
                onBack = onBack,
            )

            ex != null && ex.kind == ExerciseKind.GRAMMAR -> {
                // ---- Grammar teaching card: rule + worked examples ----
                val current = ex
                LinearProgressIndicator(
                    progress = { (idx + 1).toFloat() / exercises.size },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                val parts = current.prompt.split("\n\n", limit = 2)
                val title = parts[0]
                val rule = if (parts.size > 1) parts[1] else ""
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        if (rule.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                rule,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        if (choices.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                choices.forEach { example ->
                                    Text(
                                        example,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                        if (current.speak.isNotBlank()) {
                            Spacer(Modifier.height(16.dp))
                            OutlinedButton(
                                onClick = { speakInMatchingVoice(current.speak) },
                                enabled = ttsStatus == TtsStatus.READY || ttsEnStatus == TtsStatus.READY,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Hear an example")
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = { goNext() }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (idx + 1 >= exercises.size) "Finish" else "Next →")
                }
            }

            else -> {
                val current = ex!!
                LinearProgressIndicator(
                    progress = { (idx + 1).toFloat() / exercises.size },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))

                // ---- Prompt card ----
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(
                        Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        when (current.kind) {
                            ExerciseKind.LETTER_TO_SOUND -> Text(
                                current.prompt,
                                fontSize = 72.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            ExerciseKind.LISTENING -> Text(
                                "👂 " + current.prompt,
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            else -> Text(
                                current.prompt,
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                speakInMatchingVoice(
                                    if (current.speak.isNotBlank()) current.speak else current.prompt,
                                )
                            },
                            enabled = ttsStatus == TtsStatus.READY || ttsEnStatus == TtsStatus.READY,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Listen")
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))

                if (isSpeaking) {
                    // ---- Speaking exercise: mic + whisper scoring ----
                    Text(
                        "Say it out loud in Greek:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        current.answer,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Button(
                            onClick = { onMicClick(current.answer) },
                            enabled = whisperReady && !transcribing,
                            modifier = Modifier.size(104.dp),
                            shape = CircleShape,
                            colors = if (recording) {
                                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                        ) {
                            Icon(
                                imageVector = if (recording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (recording) "Stop" else "Speak",
                                modifier = Modifier.size(48.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    SpeakingFeedback(
                        whisperReady = whisperReady,
                        recording = recording,
                        transcribing = transcribing,
                        transcript = transcript,
                        similarity = similarity,
                        error = speakError,
                        tts = tts,
                        ttsStatus = ttsStatus,
                    )
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { goNext() }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (idx + 1 >= exercises.size) "Finish" else "Next →")
                    }
                } else {
                    // ---- Multiple-choice exercise ----
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        choices.forEach { choice ->
                            ChoiceButton(
                                text = choice,
                                state = when {
                                    !revealed -> ChoiceState.Idle
                                    choice == current.answer -> ChoiceState.Correct
                                    choice == selected -> ChoiceState.Wrong
                                    else -> ChoiceState.Dim
                                },
                                onClick = { selectChoice(choice) },
                            )
                        }
                    }
                    if (revealed) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            if (selected == current.answer) "Correct! 🎉" else "Not quite — the answer is highlighted.",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (selected == current.answer) Color(0xFF2E7D32) else Color(0xFFEF6C00),
                        )
                        Spacer(Modifier.weight(1f))
                        Button(onClick = { goNext() }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (idx + 1 >= exercises.size) "Finish" else "Next →")
                        }
                    }
                }
            }
        }
    }
}

private enum class ChoiceState { Idle, Correct, Wrong, Dim }

@Composable
private fun ChoiceButton(text: String, state: ChoiceState, onClick: () -> Unit) {
    val container = when (state) {
        ChoiceState.Idle -> MaterialTheme.colorScheme.surfaceVariant
        ChoiceState.Correct -> Color(0xFF2E7D32)
        ChoiceState.Wrong -> Color(0xFFC62828)
        ChoiceState.Dim -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    }
    val content = when (state) {
        ChoiceState.Correct, ChoiceState.Wrong -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    Button(
        onClick = onClick,
        enabled = state == ChoiceState.Idle,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            // M3 ignores containerColor/contentColor once the button is
            // disabled (it paints the washed-out disabled grays instead) —
            // pass them for the disabled state too, or the reveal highlight
            // (green correct / red wrong) never becomes visible.
            disabledContainerColor = container,
            disabledContentColor = content,
        ),
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(6.dp))
    }
}

@Composable
private fun SpeakingFeedback(
    whisperReady: Boolean,
    recording: Boolean,
    transcribing: Boolean,
    transcript: String?,
    similarity: Double?,
    error: String?,
    tts: TtsHelper,
    ttsStatus: TtsStatus,
) {
    when {
        !whisperReady -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            Text("Loading the speech model…", style = MaterialTheme.typography.bodyMedium)
        }
        recording -> Text(
            "Listening… say the phrase (stops when you pause)",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
        )
        transcribing -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            Text("Checking your pronunciation…", style = MaterialTheme.typography.bodyMedium)
        }
        similarity != null && transcript != null -> {
            val sim = similarity
            val (label, color) = when {
                sim >= 0.85 -> "Great! 👏" to Color(0xFF2E7D32)
                sim >= 0.60 -> "Close — nearly there! 🙌" to Color(0xFFF9A825)
                else -> "Not quite — have another go 💪" to Color(0xFFEF6C00)
            }
            Text(
                "You said: $transcript",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "$label  ${(sim * 100).toInt()}% match",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = color,
            )
            if (ttsStatus == TtsStatus.READY && !transcript.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { tts.speak(transcript) }) {
                    Text("Hear yours 🔊")
                }
            }
        }
    }
    error?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun FinishedView(correct: Int, total: Int, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🎓", fontSize = 64.sp)
        Spacer(Modifier.height(12.dp))
        Text(
            "Lesson complete!",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "You got $correct out of $total exercises right.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text("Back to lessons")
        }
    }
}