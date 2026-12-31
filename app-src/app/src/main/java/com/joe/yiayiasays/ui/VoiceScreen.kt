package com.joe.yiayiasays.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.joe.yiayiasays.dialogue.ConversationResponder
import com.joe.yiayiasays.dialogue.ConversationTurn
import com.joe.yiayiasays.dialogue.Scenario
import com.joe.yiayiasays.mt.MarianTranslator
import com.joe.yiayiasays.speech.SpeechRecorder
import com.joe.yiayiasays.speech.TtsHelper
import com.joe.yiayiasays.speech.TtsStatus
import com.joe.yiayiasays.speech.WhisperStt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One chat bubble in the Yiayia conversation. */
private data class ChatMsg(
    val fromYiayia: Boolean,
    val text: String,
    val english: String = "",
    val hint: String = "",
    val isCorrection: Boolean = false,
)

/**
 * Speak screen v0.4.0 — a back-and-forth conversation with Yiayia across curated
 * branching scenarios (the "guided-with-branches" design).
 *
 * Pipeline per learner turn: whisper STT (Greek) -> if the text is mostly Latin,
 * Marian EN->EL so Yiayia "gets" English -> the [ConversationResponder] picks the
 * next node (corrections before branches) -> Yiayia's hand-written Greek line is
 * shown and spoken via TTS. The responder is pluggable (DESIGN.md §4): a future
 * on-device LLM can replace [com.joe.yiayiasays.dialogue.ScenarioResponder] later.
 *
 * Note: conversation state is held in `remember`, so it resets when leaving the
 * Speak tab (matches the app's existing per-screen state behaviour).
 */
@Composable
fun VoiceScreen(
    whisper: WhisperStt,
    tts: TtsHelper,
    ttsStatus: TtsStatus,
    translator: MarianTranslator,
    responder: ConversationResponder,
) {
    val context = LocalContext.current

    // Wait for the (heavy) whisper model to load before enabling the mic.
    var ready by remember { mutableStateOf(whisper.isReady) }
    LaunchedEffect(Unit) {
        while (!ready) {
            delay(250)
            ready = whisper.isReady
        }
    }

    // Conversation state.
    var scenarioId by remember { mutableStateOf<String?>(null) }
    var currentNodeId by remember { mutableStateOf<String?>(null) }
    var messages by remember { mutableStateOf(listOf<ChatMsg>()) }
    var ended by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var transcribing by remember { mutableStateOf(false) }
    var responding by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var recordJob by remember { mutableStateOf<Job?>(null) }
    val scrollState = rememberScrollState()

    val busy = recording || transcribing || responding
    val scenario = scenarioId?.let { id -> responder.scenarios.firstOrNull { it.id == id } }

    // Auto-scroll to the newest message.
    LaunchedEffect(messages.size) { scrollState.scrollTo(Int.MAX_VALUE) }

    // --- conversation logic (local helpers) ---

    fun yiayiaMsg(turn: ConversationTurn) = ChatMsg(
        fromYiayia = true,
        text = turn.yiayia,
        english = turn.yiayiaEn,
        hint = turn.hint,
        isCorrection = turn.isCorrection,
    )

    fun maybeTranslate(text: String): String {
        // Mostly-Latin text is treated as English and run through EN->EL MT;
        // Greek (or mixed) passes through untouched.
        val greek = text.count { it.code in 0x0370..0x03FF }
        val latin = text.count { (it in 'a'..'z') || (it in 'A'..'Z') }
        return if (latin > greek) {
            runCatching { translator.translate(text) }.getOrDefault(text)
        } else {
            text
        }
    }

    fun startScenario(id: String) {
        val turn = responder.start(id)
        scenarioId = id
        currentNodeId = turn.nodeId
        messages = listOf(yiayiaMsg(turn))
        ended = turn.isEnd
        error = null
        inputText = ""
        if (ttsStatus == TtsStatus.READY) tts.speak(turn.yiayia)
    }

    fun handleLearnerUtterance(text: String) {
        val sid = scenarioId ?: return
        val nodeId = currentNodeId ?: return
        if (text.isBlank() || busy) return
        error = null
        messages = messages + ChatMsg(fromYiayia = false, text = text)
        scope.launch {
            responding = true
            val greekText = withContext(Dispatchers.IO) { maybeTranslate(text) }
            val turn = runCatching { responder.respond(sid, nodeId, greekText) }.getOrNull()
            responding = false
            if (turn == null) {
                error = "Yiayia lost the thread — let's try that again."
                return@launch
            }
            currentNodeId = turn.nodeId
            messages = messages + yiayiaMsg(turn)
            ended = turn.isEnd
            if (ttsStatus == TtsStatus.READY) tts.speak(turn.yiayia)
        }
    }

    fun startRecording() {
        if (busy) return
        error = null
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
                error = "Didn't catch that — tap the mic and speak a little closer."
                return@launch
            }
            transcribing = true
            val text = withContext(Dispatchers.IO) {
                runCatching { whisper.transcribe(pcm) }.getOrNull().orEmpty()
            }
            transcribing = false
            if (text.isBlank()) {
                error = "Couldn't make out any words. Try again."
                return@launch
            }
            handleLearnerUtterance(text)
        }
    }

    fun stopRecording() {
        recordJob?.cancel()
    }

    fun changeScenario() {
        scenarioId = null
        currentNodeId = null
        messages = emptyList()
        ended = false
        error = null
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startRecording() else error = "Microphone permission is required to talk to Yiayia."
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding() // lift the input row above the keyboard (v0.9.0 fix)
            .padding(20.dp),
    ) {
        Text("Speak", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            if (scenario == null) {
                "Pick a scenario and have a real conversation with Yiayia. Your voice is transcribed on-device with whisper — nothing leaves your phone."
            } else {
                "Talk to Yiayia. Speak Greek (or type English) — she replies in Greek and gently corrects you."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        if (scenario == null) {
            ScenarioPicker(
                scenarios = responder.scenarios,
                ready = ready,
                onPick = { id -> startScenario(id) },
            )
        } else {
            // Chat header.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        scenario.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        scenario.titleEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = { changeScenario() }) { Text("Change") }
            }
            Spacer(Modifier.height(12.dp))

            // Chat transcript.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                messages.forEach { msg ->
                    if (msg.fromYiayia) YiayiaBubble(msg) else LearnerBubble(msg)
                }
                if (ended) {
                    Text(
                        "Conversation complete! 🎉 Yiayia is proud of you.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }

            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(Modifier.height(12.dp))

            if (!ready) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Loading the speech model…", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (ended) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { startScenario(scenario.id) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Start over")
                    }
                    OutlinedButton(
                        onClick = { changeScenario() },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Change scenario")
                    }
                }
            } else {
                // Status line.
                when {
                    recording -> Text(
                        "Listening… speak now (tap the mic to stop)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    transcribing -> Text(
                        "Transcribing…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    responding -> Text(
                        "Yiayia is thinking…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                // Input row: type English/Greek + mic.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Type in English or Greek…") },
                        enabled = !busy,
                        maxLines = 3,
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                val t = inputText
                                inputText = ""
                                handleLearnerUtterance(t)
                            }
                        },
                        enabled = !busy && inputText.isNotBlank(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onMicClick() },
                        enabled = !busy,
                        shape = CircleShape,
                        colors = if (recording) {
                            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                    ) {
                        Icon(
                            imageVector = if (recording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = if (recording) "Stop" else "Start recording",
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScenarioPicker(
    scenarios: List<Scenario>,
    ready: Boolean,
    onPick: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!ready) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Loading the speech model…", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(4.dp))
        }
        scenarios.forEach { s ->
            ScenarioCard(s, onClick = { onPick(s.id) })
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Yiayia's replies are hand-written Greek — natural, correct, and fully offline.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
        )
    }
}

@Composable
private fun ScenarioCard(s: Scenario, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    s.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    s.level.replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                s.titleEn,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(s.blurb, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun YiayiaBubble(msg: ChatMsg) {
    val container = if (msg.isCorrection) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val onContainer = if (msg.isCorrection) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    Card(
        modifier = Modifier.fillMaxWidth(0.92f),
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                if (msg.isCorrection) "Yiayia 👵 gently corrects:" else "Yiayia 👵",
                style = MaterialTheme.typography.labelSmall,
                color = onContainer,
            )
            Spacer(Modifier.height(4.dp))
            Text(msg.text, style = MaterialTheme.typography.bodyLarge, color = onContainer)
            if (msg.english.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    msg.english,
                    style = MaterialTheme.typography.bodySmall,
                    color = onContainer.copy(alpha = 0.8f),
                )
            }
            if (msg.hint.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "💡 " + msg.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = onContainer.copy(alpha = 0.9f),
                )
            }
        }
    }
}

@Composable
private fun LearnerBubble(msg: ChatMsg) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Card(
            modifier = Modifier.fillMaxWidth(0.92f),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "You",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(msg.text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}