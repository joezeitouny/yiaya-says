package com.joe.yiayiasays.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joe.yiayiasays.data.db.Lesson
import com.joe.yiayiasays.data.db.LessonDb
import com.joe.yiayiasays.data.db.LessonLevel
import com.joe.yiayiasays.data.db.LessonSeeder
import com.joe.yiayiasays.data.db.StudyUnit
import com.joe.yiayiasays.data.db.Srs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lessons hub — lists every unit and its lessons (seeded from the bundled
 * curriculum JSON), grouped into the Basic → Intermediate → Advanced learning
 * path, plus an entry point into the SM-2 spaced-review flow.
 */
@Composable
fun LessonsScreen(
    lessonDb: LessonDb,
    onOpenLesson: (Long) -> Unit,
    onOpenReview: () -> Unit,
) {
    val context = LocalContext.current
    var units by remember { mutableStateOf<List<StudyUnit>>(emptyList()) }
    var lessonsByUnit by remember { mutableStateOf<Map<String, List<Lesson>>>(emptyMap()) }
    var dueCount by remember { mutableStateOf(0) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val (u, m, d) = withContext(Dispatchers.IO) {
            // Idempotent: seeds the bundled curriculum on first launch, no-op after.
            LessonSeeder.ensureSeeded(context, lessonDb)
            val units = lessonDb.getUnits()
            val map = units.associate { unit -> unit.id to lessonDb.getLessonsForUnit(unit.id) }
            val due = lessonDb.dueCount(Srs.todayDayIndex())
            Triple(units, map, due)
        }
        units = u
        lessonsByUnit = m
        dueCount = d
        loaded = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Lessons",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))

        // Spaced-review entry point.
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenReview() },
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ),
        ) {
            Row(
                Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("🔁", fontSize = 28.sp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Spaced review", fontWeight = FontWeight.Bold)
                    Text(
                        if (dueCount > 0) "$dueCount card${if (dueCount == 1) "" else "s"} due today"
                        else "All caught up — nothing due 🎉",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null)
            }
        }
        Spacer(Modifier.height(18.dp))

        if (!loaded) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Learning path: units grouped into Basic → Intermediate → Advanced.
                listOf(LessonLevel.BASIC, LessonLevel.INTERMEDIATE, LessonLevel.ADVANCED)
                    .forEach { level ->
                        val levelUnits = units.filter { it.level == level }.sortedBy { it.sortOrder }
                        if (levelUnits.isNotEmpty()) {
                            val (emoji, label, blurb) = levelMeta(level)
                            Column(Modifier.padding(top = 10.dp)) {
                                Text(
                                    "$emoji  $label",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (blurb.isNotBlank()) {
                                    Text(
                                        blurb,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            levelUnits.forEach { unit ->
                                Column(Modifier.padding(top = 4.dp)) {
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
                                }
                                lessonsByUnit[unit.id]?.forEach { lesson ->
                                    LessonCard(lesson = lesson, onClick = { onOpenLesson(lesson.id) })
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun LessonCard(lesson: Lesson, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(lesson.title, fontWeight = FontWeight.SemiBold)
                    if (lesson.isPractice) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Practice",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.tertiaryContainer,
                                    RoundedCornerShape(6.dp),
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                if (lesson.blurb.isNotBlank()) {
                    Text(
                        lesson.blurb,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "≈ ${lesson.minutes} min",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
        }
    }
}

/** Display metadata for a learning-path level: emoji, label, subtitle.
 *  internal (not private) so the drill's level picker can reuse it (v0.16.0). */
internal fun levelMeta(level: String): Triple<String, String, String> = when (level) {
    LessonLevel.BASIC -> Triple("🌱", "Basic", "Start here — the alphabet and your first words")
    LessonLevel.INTERMEDIATE -> Triple("📚", "Intermediate", "Everyday Greek — verbs, around town, food & numbers")
    LessonLevel.ADVANCED -> Triple("🚀", "Advanced", "The past, the future, opinions and formal Greek")
    else -> Triple("📘", level, "")
}