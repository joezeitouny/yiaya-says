package com.joe.yiayiasays.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.sp
import com.joe.yiayiasays.data.db.LessonDb
import com.joe.yiayiasays.data.db.LessonLevel
import com.joe.yiayiasays.data.db.LessonSeeder
import com.joe.yiayiasays.data.db.StudyUnit
import com.joe.yiayiasays.data.db.VocabItem
import com.joe.yiayiasays.speech.TtsHelper
import com.joe.yiayiasays.speech.TtsStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Vocabulary flashcard drill, grouped by proficiency level and topic
 * (v0.16.0): pick a level (Basic / Intermediate / Advanced), then a topic
 * (study unit) — or "Mixed practice" for the whole level — and drill that
 * deck. Each card shows the Greek word; tap "Read aloud" to hear the TTS
 * voice before revealing the English. "I know it" moves on; a finished deck
 * shows a summary and can be re-shuffled with "Practice again".
 *
 * The old behaviour (one shuffled deck of ALL vocab) lives on as the
 * per-level "Mixed practice" option.
 */

/** Which step of the drill flow the screen is showing. */
private enum class DrillStage { LEVEL, TOPIC, CARDS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrillScreen(
    lessonDb: LessonDb,
    tts: TtsHelper,
    ttsStatus: TtsStatus,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ---- flow state ----------------------------------------------------
    var stage by remember { mutableStateOf(DrillStage.LEVEL) }
    var selectedLevel by remember { mutableStateOf<String?>(null) }
    var topicTitle by remember { mutableStateOf("") } // "Mixed practice" or unit title
    var deck by remember { mutableStateOf<List<VocabItem>?>(null) }
    var index by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var known by remember { mutableIntStateOf(0) }

    // ---- curriculum (loaded once): units + vocab count per unit --------
    var units by remember { mutableStateOf<List<StudyUnit>?>(null) }
    var counts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            LessonSeeder.ensureSeeded(context, lessonDb)
            lessonDb.getUnits() to lessonDb.getVocabCountsByUnit()
        }
        units = loaded.first
        counts = loaded.second
    }

    fun speakGreek(text: String) {
        // TtsHelper.speak is a no-op unless a Greek voice is READY.
        tts.speak(text)
    }

    /** Load the deck for the chosen level + topic and move to the card stage. */
    fun startDeck(level: String, unit: StudyUnit?) {
        selectedLevel = level
        topicTitle = unit?.title ?: "Mixed practice"
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val d = if (unit == null) lessonDb.getVocabForLevel(level)
                        else lessonDb.getVocabForUnit(unit.id)
                d.shuffled()
            }
            deck = loaded
            index = 0
            revealed = false
            known = 0
            stage = DrillStage.CARDS
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
    ) {
        Text(
            "Vocabulary drill",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(12.dp))

        val loadedUnits = units
        when {
            // ---- curriculum still loading ------------------------------
            loadedUnits == null -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            // ---- stage 1: pick a proficiency level ---------------------
            stage == DrillStage.LEVEL -> {
                Text(
                    "Choose your level",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(LessonLevel.BASIC, LessonLevel.INTERMEDIATE, LessonLevel.ADVANCED)
                        .forEach { level ->
                            val levelUnits = loadedUnits.filter { it.level == level }
                            if (levelUnits.isNotEmpty()) {
                                val (emoji, label, blurb) = levelMeta(level)
                                val cardCount = levelUnits.sumOf { counts[it.id] ?: 0 }
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedLevel = level
                                            stage = DrillStage.TOPIC
                                        },
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    ),
                                ) {
                                    Row(
                                        Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(emoji, fontSize = 28.sp)
                                        Spacer(Modifier.width(14.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                label,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                blurb,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                "${levelUnits.size} topics · $cardCount cards",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                                    }
                                }
                            }
                        }
                }
            }

            // ---- stage 2: pick a topic within the level ----------------
            stage == DrillStage.TOPIC -> {
                val level = selectedLevel ?: LessonLevel.BASIC
                val (emoji, label, _) = levelMeta(level)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { stage = DrillStage.LEVEL }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to levels",
                        )
                    }
                    Text(
                        "$emoji  $label",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Choose a topic",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val levelUnits = loadedUnits.filter { it.level == level }.sortedBy { it.sortOrder }
                    val levelTotal = levelUnits.sumOf { counts[it.id] ?: 0 }

                    // Mixed practice: the whole level in one shuffled deck.
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { startDeck(level, null) },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("🎲", fontSize = 28.sp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Mixed practice",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "All $levelTotal cards in $label",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                        }
                    }

                    levelUnits.forEach { unit ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { startDeck(level, unit) },
                        ) {
                            Row(
                                Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        unit.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (unit.blurb.isNotBlank()) {
                                        Text(
                                            unit.blurb,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        "${counts[unit.id] ?: 0} cards",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                            }
                        }
                    }
                }
            }

            // ---- stage 3: drill the chosen deck ------------------------
            else -> {
                val d = deck
                if (d == null || d.isEmpty()) {
                    Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "No cards in this deck yet.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (index >= d.size) {
                    // Deck complete: summary + reshuffle.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("🎉", fontSize = 48.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Deck complete!",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "You marked $known of ${d.size} cards as known.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = {
                            deck = d.shuffled()
                            index = 0
                            revealed = false
                            known = 0
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Practice again")
                    }
                } else {
                    val card = d[index]
                    val levelLabel = selectedLevel?.let { levelMeta(it).second } ?: ""

                    // Breadcrumb header: back to topics + which deck is playing.
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { stage = DrillStage.TOPIC }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to topics",
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                topicTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "$levelLabel · ${d.size} cards",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))

                    LinearProgressIndicator(
                        progress = { (index + 1).toFloat() / d.size },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${index + 1} / ${d.size}    ·    known: $known",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))

                    // The card.
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                card.greek,
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(8.dp))
                            if (revealed) {
                                Text(
                                    card.translit,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    card.english,
                                    style = MaterialTheme.typography.headlineSmall,
                                    textAlign = TextAlign.Center,
                                )
                            } else {
                                Text(
                                    "Tap “Read aloud”, then reveal",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))

                    if (!revealed) {
                        Button(
                            onClick = { speakGreek(card.greek) },
                            enabled = ttsStatus == TtsStatus.READY,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("🔊 Read aloud")
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { revealed = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Reveal answer")
                        }
                    } else {
                        Button(
                            onClick = {
                                known += 1
                                if (index < d.size - 1) {
                                    index += 1
                                    revealed = false
                                } else {
                                    index = d.size // -> deck-complete view
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (index < d.size - 1) "I know it ✓" else "Finish")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            // Re-shuffle the deck into a fresh pass.
                            deck = d.shuffled()
                            index = 0
                            revealed = false
                            known = 0
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Practice again")
                    }
                }
            }
        }
    }

    // Speak the Greek word as each card comes up.
    val loadedDeck = deck
    if (loadedDeck != null && loadedDeck.isNotEmpty() && stage == DrillStage.CARDS && index < loadedDeck.size) {
        LaunchedEffect(index) { speakGreek(loadedDeck[index].greek) }
    }
}