package com.joe.yiayiasays.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joe.yiayiasays.data.db.LessonDb
import com.joe.yiayiasays.data.db.ReviewEvent
import com.joe.yiayiasays.data.db.Srs
import com.joe.yiayiasays.data.db.VocabDue
import com.joe.yiayiasays.data.db.VocabSrs
import com.joe.yiayiasays.speech.TtsHelper
import com.joe.yiayiasays.speech.TtsStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Spaced-repetition review — the persistent half of the lesson system (Phase 1).
 *
 * Shows every vocab card due today (SM-2 via [Srs]); the learner reveals the
 * meaning and self-grades. Each grade reschedules the card and is logged, which
 * is what drives the streak / stats.
 */
@Composable
fun ReviewScreen(
    lessonDb: LessonDb,
    tts: TtsHelper,
    ttsStatus: TtsStatus,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var queue by remember { mutableStateOf<List<VocabDue>>(emptyList()) }
    var idx by remember { mutableStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var reviewedCount by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        val due = withContext(Dispatchers.IO) { lessonDb.getDueVocab(Srs.todayDayIndex()) }
        queue = due
        loaded = true
        if (due.isEmpty()) done = true
    }

    // Read the Greek aloud when a card first appears.
    LaunchedEffect(idx, loaded) {
        val greek = queue.getOrNull(idx)?.greek
        if (loaded && greek != null && !revealed && ttsStatus == TtsStatus.READY) {
            delay(300)
            tts.speak(greek)
        }
    }

    fun grade(quality: Int) {
        val vd = queue.getOrNull(idx) ?: return
        val today = Srs.todayDayIndex()
        scope.launch {
            withContext(Dispatchers.IO) {
                val srs = lessonDb.getSrs(vd.id) ?: VocabSrs(vocabItemId = vd.id, dueDay = today)
                val elapsed = if (srs.lastDay == 0) 0 else (today - srs.lastDay).coerceAtLeast(0)
                lessonDb.upsertSrs(Srs.review(srs, quality, today))
                lessonDb.insertReview(
                    ReviewEvent(
                        vocabItemId = vd.id,
                        day = today,
                        quality = quality,
                        elapsedDays = elapsed,
                    ),
                )
            }
        }
        reviewedCount++
        revealed = false
        if (idx + 1 >= queue.size) done = true else idx++
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                "Spaced review",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (loaded && !done && queue.isNotEmpty()) {
                Text(
                    "${idx + 1}/${queue.size}",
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

            done || queue.isEmpty() -> AllCaughtUp(reviewedCount, onBack)

            else -> {
                val vd = queue[idx]
                LinearProgressIndicator(
                    progress = { (idx + 1).toFloat() / queue.size },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))

                // Front of the card: the Greek (read aloud automatically).
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(
                        Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            vd.greek,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        if (vd.translit.isNotBlank()) {
                            Text(
                                vd.translit,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { if (ttsStatus == TtsStatus.READY) tts.speak(vd.greek) },
                            enabled = ttsStatus == TtsStatus.READY,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Hear it")
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))

                if (revealed) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    ) {
                        Column(Modifier.padding(20.dp)) {
                            Text(
                                "Meaning",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                vd.english,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "How well did you know it?",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { grade(2) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFC62828),
                                contentColor = Color.White,
                            ),
                        ) { Text("Again") }
                        Button(
                            onClick = { grade(4) },
                            modifier = Modifier.weight(1f),
                        ) { Text("Good") }
                        Button(
                            onClick = { grade(5) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2E7D32),
                                contentColor = Color.White,
                            ),
                        ) { Text("Easy") }
                    }
                } else {
                    Button(
                        onClick = { revealed = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Show answer") }
                }
            }
        }
    }
}

@Composable
private fun AllCaughtUp(reviewed: Int, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🎉", fontSize = 64.sp)
        Spacer(Modifier.height(12.dp))
        Text(
            "All caught up!",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (reviewed > 0) "Nice work — you reviewed $reviewed card${if (reviewed == 1) "" else "s"} today. Come back tomorrow for more!"
            else "No cards are due right now. Do a lesson or come back tomorrow!",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text("Back")
        }
    }
}