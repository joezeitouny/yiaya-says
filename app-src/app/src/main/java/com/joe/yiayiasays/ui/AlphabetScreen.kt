package com.joe.yiayiasays.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joe.yiayiasays.data.AlphabetData
import com.joe.yiayiasays.data.GreekLetter
import com.joe.yiayiasays.data.ProgressStore
import com.joe.yiayiasays.speech.TtsHelper
import com.joe.yiayiasays.speech.TtsStatus

@Composable
fun AlphabetScreen(
    progressStore: ProgressStore,
    tts: TtsHelper,
    ttsStatus: TtsStatus,
) {
    val letters = AlphabetData.letters
    val pagerState = rememberPagerState(pageCount = { letters.size })

    // Reactive mirror of studied letters so toggles recompose immediately.
    var studiedSet by remember {
        mutableStateOf(letters.filter { progressStore.isLetterStudied(it.upper) }.map { it.upper }.toSet())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            "The Greek alphabet",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            "Swipe through the letters. Tap a speaker to hear it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))

        val page = pagerState.currentPage
        Text(
            "Letter ${page + 1} of ${letters.size}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinearProgressIndicator(
            progress = { (page + 1).toFloat() / letters.size },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        )

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
        ) { index ->
            val letter = letters[index]
            val studied = letter.upper in studiedSet
            LetterCard(
                letter = letter,
                studied = studied,
                ttsAvailable = ttsStatus == TtsStatus.READY,
                onSpeakLetter = { tts.speak(letter.speakText) },
                onSpeakExample = { letter.exampleGr?.let { tts.speak(it) } },
                onToggleStudied = {
                    studiedSet = if (studied) studiedSet - letter.upper else studiedSet + letter.upper
                    if (studied) progressStore.unmarkLetterStudied(letter.upper)
                    else progressStore.markLetterStudied(letter.upper)
                },
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun LetterCard(
    letter: GreekLetter,
    studied: Boolean,
    ttsAvailable: Boolean,
    onSpeakLetter: () -> Unit,
    onSpeakExample: () -> Unit,
    onToggleStudied: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Big letterforms
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    letter.upper.toString(),
                    fontSize = 84.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    letter.lower.toString(),
                    fontSize = 64.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Text(
                "${letter.nameEn}  ·  ${letter.nameGr}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Sounds like: ${letter.sound}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            // Listen to the letter name
            if (ttsAvailable) {
                FilledTonalButton(onClick = onSpeakLetter) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Hear the letter")
                }
            } else {
                Text(
                    "Greek voice not available on this device",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            // Example word
            if (letter.exampleGr != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                letter.exampleGr,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "${letter.exampleTranslit} — ${letter.exampleEn}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (ttsAvailable) {
                            OutlinedButton(onClick = onSpeakExample) {
                                Icon(Icons.Rounded.VolumeUp, contentDescription = "Speak example")
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onToggleStudied,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (studied) "✓ Learned — tap to undo" else "Mark as learned")
            }
        }
    }
}