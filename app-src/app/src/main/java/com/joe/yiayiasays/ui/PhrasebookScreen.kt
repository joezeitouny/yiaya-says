package com.joe.yiayiasays.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.joe.yiayiasays.data.Phrase
import com.joe.yiayiasays.data.PhrasebookData
import com.joe.yiayiasays.speech.TtsHelper
import com.joe.yiayiasays.speech.TtsStatus

@Composable
fun PhrasebookScreen(
    tts: TtsHelper,
    ttsStatus: TtsStatus,
) {
    var selectedLevel by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var showTranslit by remember { mutableStateOf(true) }

    // Categories that actually have phrases at the selected level.
    val categories = remember(selectedLevel) {
        PhrasebookData.categoriesForLevel(selectedLevel)
    }
    // Drop a category selection that the new level has no phrases for.
    LaunchedEffect(selectedLevel) {
        if (selectedCategory != null && selectedCategory !in categories) {
            selectedCategory = null
        }
    }

    val visiblePhrases = PhrasebookData.filter(selectedLevel, selectedCategory)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Phrasebook",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            TextButton(onClick = { showTranslit = !showTranslit }) {
                Text(if (showTranslit) "Hide hints" else "Show hints")
            }
        }
        Text(
            if (ttsStatus == TtsStatus.READY) "Tap a phrase to hear it." else "Greek voice unavailable — text only.",
            style = MaterialTheme.typography.bodySmall,
            color = if (ttsStatus == TtsStatus.READY) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        )

        Spacer(Modifier.height(8.dp))
        // Level filter chips (v0.14.0)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selectedLevel == null,
                onClick = { selectedLevel = null },
                label = { Text("All levels") },
            )
            PhrasebookData.levels.forEach { level ->
                FilterChip(
                    selected = selectedLevel == level,
                    onClick = { selectedLevel = level },
                    label = { Text("$level · ${PhrasebookData.countByLevel(level)}") },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        // Category filter chips — narrowed to the selected level
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { selectedCategory = null },
                label = { Text("All") },
            )
            categories.forEach { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { selectedCategory = category },
                    label = { Text(category) },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(visiblePhrases, key = { it.english + it.greek }) { phrase ->
                PhraseRow(
                    phrase = phrase,
                    showTranslit = showTranslit,
                    // Level badge is only meaningful when no level filter is active.
                    showLevel = selectedLevel == null,
                    ttsAvailable = ttsStatus == TtsStatus.READY,
                    onSpeak = { tts.speak(phrase.greek) },
                )
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun PhraseRow(
    phrase: Phrase,
    showTranslit: Boolean,
    showLevel: Boolean,
    ttsAvailable: Boolean,
    onSpeak: () -> Unit,
) {
    Card(
        onClick = if (ttsAvailable) onSpeak else ({}),
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (showLevel) {
                    Text(
                        phrase.level,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Text(
                    phrase.english,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    phrase.greek,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (showTranslit) {
                    Text(
                        phrase.transliteration,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (ttsAvailable) {
                IconButton(onClick = onSpeak) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Speak")
                }
            }
        }
    }
}