package com.joe.yiayiasays.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.joe.yiayiasays.mt.MarianTranslator
import com.joe.yiayiasays.mt.MtDirection
import com.joe.yiayiasays.speech.SpeechRecorder
import com.joe.yiayiasays.speech.TtsHelper
import com.joe.yiayiasays.speech.TtsStatus
import com.joe.yiayiasays.speech.WhisperStt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val EN_SUGGESTIONS = listOf(
    "Hello, how are you?",
    "One coffee, please.",
    "Where is the toilet?",
    "How much does it cost?",
    "I would like some water.",
)

private val EL_SUGGESTIONS = listOf(
    "Γεια σου! Πώς είσαι;",
    "Ένας καφές, παρακαλώ.",
    "Πού είναι τουαλέτα;",
    "Πόσο κάνει;",
    "Θέλω νερό, παρακαλώ.",
)

/**
 * Bidirectional MT screen: English ⇄ Greek via the on-device Opus-MT models.
 * Paragraph-length input is supported (the translator chunks it sentence by
 * sentence), the photo button reads text from a gallery picture with on-device
 * Tesseract OCR (no ML Kit, no camera permission) and translates it IN THE
 * DIRECTION SELECTED ABOVE, rendering the translation in place on the picture
 * — and the mic button dictates the source text: speech is transcribed
 * on-device by the STT model matching the chosen direction (Greek fine-tune
 * for EL→EN, English base for EN→EL) and placed in the input field.
 */
@Composable
fun TranslateScreen(
    translator: MarianTranslator,
    tts: TtsHelper,
    ttsStatus: TtsStatus,
    ttsEn: TtsHelper,
    ttsEnStatus: TtsStatus,
    whisper: WhisperStt,
    whisperEn: WhisperStt,
) {
    var directionName by rememberSaveable { mutableStateOf(MtDirection.EN_TO_EL.name) }
    val direction = MtDirection.entries.first { it.name == directionName }

    var ready by remember { mutableStateOf(translator.isReady(direction)) }
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf<String?>(null) }
    var translating by remember { mutableStateOf(false) }
    var showPhoto by remember { mutableStateOf(false) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var autoTranslate by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // ----- Voice input (mic) -----
    // Records through the existing VAD recorder (SpeechRecorder.recordOnce:
    // 16 kHz mono, auto-stops on trailing silence, 12 s cap), transcribes with
    // the STT instance matching the chosen direction, and drops the transcript
    // into the input field.
    var recording by remember { mutableStateOf(false) }
    var transcribing by remember { mutableStateOf(false) }
    var micError by remember { mutableStateOf<String?>(null) }
    var recordJob by remember { mutableStateOf<Job?>(null) }
    val context = LocalContext.current

    /** English mic needs the English model; Greek mic the Greek fine-tune. */
    fun sttForCurrentDirection(): WhisperStt =
        if (direction == MtDirection.EN_TO_EL) whisperEn else whisper

    fun startRecording() {
        if (translating || transcribing || recording) return
        micError = null
        // Capture the engine now: flipping direction mid-utterance must not
        // change the language the in-flight recording is transcribed with.
        val stt = sttForCurrentDirection()
        recording = true
        recordJob = scope.launch {
            var pcm: FloatArray? = null
            try {
                pcm = SpeechRecorder.recordOnce()
            } catch (e: CancellationException) {
                throw e // tap-to-stop: finally below resets the UI state
            } catch (e: Exception) {
                pcm = null
            } finally {
                recording = false
                recordJob = null
            }
            if (pcm == null) {
                micError = "Didn't catch that — tap the mic and speak a little closer."
                return@launch
            }
            transcribing = true
            // transcribe() lazily loads the model; the FIRST EN→EL dictation
            // also copies the 82 MB English model, so it takes longer.
            val text = withContext(Dispatchers.IO) {
                runCatching { stt.transcribe(pcm) }.getOrNull().orEmpty()
            }
            transcribing = false
            if (text.isBlank()) {
                micError = "Couldn't make out any words — try again."
                return@launch
            }
            input = text
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording()
        else micError = "Microphone permission is required for voice input."
    }

    // Gallery photo → on-device OCR → translation overlaid on the picture.
    // The system photo picker needs NO runtime permission (it grants URI
    // access out-of-process), so there's nothing to ask for here.
    val pickPhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            photoUri = uri
            showPhoto = true
        }
    }

    fun launchPhotoPick() {
        if (DebugOcrHook.enabled) {
            // Developer hook (see DebugOcrHook): open the overlay with the
            // bundled sample + canned OCR instead of the gallery picker —
            // Tesseract is arm64-only, and a test emulator may have no images.
            photoUri = Uri.parse("debug://sample")
            showPhoto = true
        } else {
            pickPhoto.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }

    fun onMicClick() {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        when {
            !granted -> permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            recording -> recordJob?.cancel() // tap again to stop early
            else -> startRecording()
        }
    }

    // Load the selected direction on a background thread. EN→EL is warmed up at
    // app start; EL→EN loads lazily (and only one model pair is resident at a
    // time, so switching directions can trigger a reload — the card below shows it).
    LaunchedEffect(direction) {
        ready = translator.isReady(direction)
        if (!ready) {
            withContext(Dispatchers.IO) { runCatching { translator.load(direction) } }
            while (!translator.isReady(direction)) delay(250)
        }
        ready = true
    }

    fun doTranslate() {
        if (input.isBlank() || translating) return
        scope.launch {
            translating = true
            output = null
            val text = input
            val dir = direction
            val result = withContext(Dispatchers.IO) {
                runCatching { translator.translateParagraph(text, dir) }.getOrNull()
            }
            output = result
            translating = false
        }
    }

    // Camera returned text: translate once the (possibly new) direction is ready.
    LaunchedEffect(autoTranslate, direction, ready) {
        if (autoTranslate && ready && input.isNotBlank()) {
            autoTranslate = false
            doTranslate()
        }
    }

    val suggestions = if (direction == MtDirection.EN_TO_EL) EN_SUGGESTIONS else EL_SUGGESTIONS
    val speakReady =
        if (direction == MtDirection.EL_TO_EN) ttsEnStatus == TtsStatus.READY
        else ttsStatus == TtsStatus.READY

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Text(
                "Translate",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                if (direction == MtDirection.EN_TO_EL)
                    "English → Greek, entirely on your device (Opus-MT, offline)."
                else
                    "Greek → English, entirely on your device (Opus-MT tc-big, offline).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))

            // ----- Direction toggle -----
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MtDirection.entries.forEach { dir ->
                    FilterChip(
                        selected = dir == direction,
                        onClick = {
                            if (dir != direction) {
                                directionName = dir.name
                                output = null
                            }
                        },
                        label = { Text(dir.label) },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            if (!ready) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Loading the ${direction.label} model…",
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            if (direction == MtDirection.EL_TO_EN)
                                "First use copies ~360MB of model data to internal storage."
                            else
                                "This happens once on first launch.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            } else {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            if (direction == MtDirection.EN_TO_EL) "Type, paste or speak English"
                            else "Type, paste or speak Greek",
                        )
                    },
                    placeholder = { Text("A whole paragraph works too…") },
                    minLines = 3,
                    maxLines = 8,
                )

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    suggestions.forEach { s ->
                        FilterChip(
                            selected = false,
                            onClick = { input = s },
                            label = { Text(s) },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { doTranslate() },
                        enabled = input.isNotBlank() && !translating && !recording && !transcribing,
                        modifier = Modifier.weight(1f),
                    ) {
                        // Deliberately short: "Translate to Greek" wrapped to
                        // two lines on phones (Joe, v0.13.0). The direction is
                        // already shown by the chips above and the output card.
                        Text(
                            if (translating) "Translating…" else "Translate",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = { launchPhotoPick() },
                        enabled = !translating && !recording && !transcribing,
                    ) {
                        Icon(
                            Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Photo")
                    }
                    OutlinedButton(
                        onClick = { onMicClick() },
                        enabled = !translating && !transcribing,
                        colors = if (recording) ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ) else ButtonDefaults.outlinedButtonColors(),
                    ) {
                        Icon(
                            if (recording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = if (recording) "Stop recording" else "Speak",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (recording) "Stop" else "Mic")
                    }
                }

                when {
                    micError != null -> {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            micError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    recording -> {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Listening… speak now (tap Stop when done).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    transcribing -> {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Transcribing…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                when {
                    translating -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            ),
                        ) {
                            Column(Modifier.padding(20.dp)) {
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                                Spacer(Modifier.height(8.dp))
                                Text("Translating…")
                            }
                        }
                    }

                    output != null -> {
                        val out = output.orEmpty()
                        if (out.isBlank()) {
                            Text(
                                "No translation produced — try shorter, simpler text.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            direction.targetLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Text(
                                            out,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                    if (speakReady) {
                                        OutlinedButton(onClick = {
                                            if (direction == MtDirection.EL_TO_EN) ttsEn.speak(out)
                                            else tts.speak(out)
                                        }) {
                                            Icon(Icons.Rounded.VolumeUp, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Speak")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "Tip: paragraphs translate sentence by sentence — menus and letters are " +
                    "welcome. Short, simple sentences translate best. Photo text is " +
                    "translated in the direction you select above, overlaid right on " +
                    "the picture in place of the original text.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Photo OCR overlay: translation rendered on top of the picked picture.
        val pickedUri = photoUri
        if (showPhoto && pickedUri != null) {
            PhotoTranslateScreen(
                imageUri = pickedUri,
                translator = translator,
                direction = direction,
                onPickAnother = { launchPhotoPick() },
                onUseText = { text, showingTranslation ->
                    input = text
                    // The input field must hold text in the direction's SOURCE
                    // language: handing back a translation flips the direction
                    // (no re-translation needed); handing back the recognized
                    // original keeps the direction and re-translates via
                    // autoTranslate.
                    directionName = if (showingTranslation) {
                        if (direction == MtDirection.EN_TO_EL) MtDirection.EL_TO_EN.name
                        else MtDirection.EN_TO_EL.name
                    } else {
                        direction.name
                    }
                    output = null
                    showPhoto = false
                    autoTranslate = !showingTranslation
                },
                onClose = { showPhoto = false },
            )
        }
    }
}