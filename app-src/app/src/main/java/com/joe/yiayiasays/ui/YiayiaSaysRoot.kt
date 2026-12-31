package com.joe.yiayiasays.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.OnApplyWindowInsetsListener
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.joe.yiayiasays.data.ProgressStore
import com.joe.yiayiasays.data.db.LessonDb
import com.joe.yiayiasays.dialogue.ConversationResponder
import com.joe.yiayiasays.mt.MarianTranslator
import com.joe.yiayiasays.speech.TtsHelper
import com.joe.yiayiasays.speech.TtsStatus
import com.joe.yiayiasays.speech.WhisperStt

/**
 * Top-level destinations, surfaced as a bottom navigation bar.
 *
 * v0.12.0 (make-interfaces-feel-better pass): each tab carries BOTH an
 * outlined and a filled silhouette — the bar shows the outlined icon while
 * unselected and the filled one when selected, so the active tab reads as
 * active by shape, not just colour (M3 navigation-bar convention; the repo's
 * icons rule: "outline = default state, fill = selected/active").
 */
enum class Screen(
    val label: String,
    val icon: ImageVector,
    val outlinedIcon: ImageVector,
    val showInNav: Boolean = true,
) {
    HOME("Learn", Icons.Rounded.Home, Icons.Outlined.Home),
    VOICE("Speak", Icons.Rounded.Mic, Icons.Outlined.Mic),
    // v0.11.0: the structured-lessons hub took the Alphabet tab's slot
    // (per Joe); the alphabet screen itself is still reachable from Home.
    LESSONS("Lessons", Icons.Rounded.Checklist, Icons.Outlined.Checklist),
    PHRASES("Phrases", Icons.AutoMirrored.Rounded.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    DRILL("Drill", Icons.Rounded.School, Icons.Outlined.School),
    TRANSLATE("Translate", Icons.Rounded.Translate, Icons.Outlined.Translate),
    // Reachable from Home cards / the lesson flow, not bottom-bar tabs.
    ALPHABET("Alphabet", Icons.Rounded.SortByAlpha, Icons.Outlined.SortByAlpha, showInNav = false),
    REPEAT("Repeat", Icons.Rounded.RecordVoiceOver, Icons.Outlined.RecordVoiceOver, showInNav = false),
    LESSON_PLAYER("Lesson", Icons.Rounded.School, Icons.Outlined.School, showInNav = false),
    REVIEW("Review", Icons.Rounded.Replay, Icons.Outlined.Replay, showInNav = false),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, showInNav = false),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun YiayiaSaysRoot(
    translator: MarianTranslator,
    progressStore: ProgressStore,
    whisper: WhisperStt,
    whisperEn: WhisperStt,
    lessonDb: LessonDb,
    scenarioResponder: ConversationResponder,
) {
    // v0.9.0: the intro screen shows at launch while both MT model pairs warm
    // up (MainActivity starts the loads on daemon threads); it gates on both
    // being ready and can be skipped — the loads keep running in the background.
    var showIntro by rememberSaveable { mutableStateOf(true) }

    // Remember the selected tab across configuration changes (String is saveable).
    var selectedName by rememberSaveable { mutableStateOf(Screen.HOME.name) }
    val selected = Screen.entries.first { it.name == selectedName }
    // Which lesson the player is showing (Phase 1); -1 = none yet.
    var currentLessonId by rememberSaveable { mutableStateOf(-1L) }

    // Shared Greek TTS, initialised once for the whole app session.
    val context = LocalContext.current
    val tts = remember { TtsHelper(context) }
    var ttsStatus by remember { mutableStateOf(TtsStatus.UNKNOWN) }
    // English TTS for translated output (Translate screen, Greek → English).
    val ttsEn = remember { TtsHelper(context, java.util.Locale.ENGLISH) }
    var ttsEnStatus by remember { mutableStateOf(TtsStatus.UNKNOWN) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        tts.onStatusChange = { ttsStatus = tts.status }
        tts.init()
        ttsEn.onStatusChange = { ttsEnStatus = ttsEn.status }
        ttsEn.init()
        onDispose {
            tts.onStatusChange = null
            tts.shutdown()
            ttsEn.onStatusChange = null
            ttsEn.shutdown()
        }
    }

    // v0.13.2: while the soft keyboard is up, the bottom nav bar is covered by
    // it anyway — but the Scaffold still reserved its height for the content,
    // so VoiceScreen's imePadding() (window-relative, and already including the
    // nav-bar area) over-lifted the input row by exactly the nav-bar height,
    // leaving a dead band between the input row and the keyboard. Hide the bar
    // while the IME is visible so the input row docks tight above the keyboard.
    // The listener sits on the decorView — ABOVE Compose's own listener in the
    // inset-dispatch chain — and passes insets through untouched.
    val decorView = LocalView.current.rootView
    var imeVisible by remember { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(decorView) {
        val listener = OnApplyWindowInsetsListener { _, insets ->
            imeVisible = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom > 0
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(decorView, listener)
        ViewCompat.requestApplyInsets(decorView) // pick up the current state immediately
        onDispose { ViewCompat.setOnApplyWindowInsetsListener(decorView, null) }
    }

    if (showIntro) {
        IntroScreen(translator = translator, onReady = { showIntro = false })
    }

    if (!showIntro) Scaffold(
        // Hide the nav bar while the keyboard is up (see imeVisible above).
        // An empty bottomBar measures 0dp tall, so the content reclaims the
        // space and VoiceScreen's imePadding() lifts the input row exactly
        // to the keyboard top.
        bottomBar = {
            if (!imeVisible) {
                NavigationBar {
                    Screen.entries.filter { it.showInNav }.forEach { screen ->
                        NavigationBarItem(
                            selected = screen == selected,
                            onClick = { selectedName = screen.name },
                            icon = {
                                Icon(
                                    // v0.12.0: filled silhouette when selected,
                                    // outlined otherwise (shape carries selection).
                                    if (screen == selected) screen.icon else screen.outlinedIcon,
                                    contentDescription = screen.label,
                                )
                            },
                            label = {
                                // v0.13.1: nav labels must never wrap — with six
                                // tabs, "Translate" broke mid-word ("Translat"/"e")
                                // on Joe's phone at his display font scale.
                                // Auto-size keeps the full label on one line:
                                // 12sp at normal scale, shrinking only when it
                                // must (floor 8sp), ellipsis as last resort.
                                Text(
                                    screen.label,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    autoSize = TextAutoSize.StepBased(
                                        minFontSize = 8.sp,
                                        maxFontSize = 12.sp,
                                        stepSize = 0.25.sp,
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (selected) {
                Screen.HOME -> HomeScreen(
                    progressStore = progressStore,
                    onNavigate = { selectedName = it.name },
                )
                Screen.VOICE -> VoiceScreen(whisper = whisper, tts = tts, ttsStatus = ttsStatus, translator = translator, responder = scenarioResponder)
                Screen.ALPHABET -> AlphabetScreen(progressStore = progressStore, tts = tts, ttsStatus = ttsStatus)
                Screen.PHRASES -> PhrasebookScreen(tts = tts, ttsStatus = ttsStatus)
                Screen.DRILL -> DrillScreen(lessonDb = lessonDb, tts = tts, ttsStatus = ttsStatus)
                Screen.TRANSLATE -> TranslateScreen(translator = translator, tts = tts, ttsStatus = ttsStatus, ttsEn = ttsEn, ttsEnStatus = ttsEnStatus, whisper = whisper, whisperEn = whisperEn)
                Screen.REPEAT -> RepeatScreen(
                    whisper = whisper,
                    tts = tts,
                    ttsStatus = ttsStatus,
                    onBack = { selectedName = Screen.HOME.name },
                )
                Screen.LESSONS -> LessonsScreen(
                    lessonDb = lessonDb,
                    onOpenLesson = { id ->
                        currentLessonId = id
                        selectedName = Screen.LESSON_PLAYER.name
                    },
                    onOpenReview = { selectedName = Screen.REVIEW.name },
                )
                Screen.LESSON_PLAYER -> LessonPlayerScreen(
                    lessonDb = lessonDb,
                    lessonId = currentLessonId,
                    whisper = whisper,
                    tts = tts,
                    ttsStatus = ttsStatus,
                    ttsEn = ttsEn,
                    ttsEnStatus = ttsEnStatus,
                    onBack = { selectedName = Screen.LESSONS.name },
                )
                Screen.REVIEW -> ReviewScreen(
                    lessonDb = lessonDb,
                    tts = tts,
                    ttsStatus = ttsStatus,
                    onBack = { selectedName = Screen.HOME.name },
                )
                Screen.SETTINGS -> SettingsScreen(
                    lessonDb = lessonDb,
                    ttsStatus = ttsStatus,
                    onBack = { selectedName = Screen.HOME.name },
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    progressStore: ProgressStore,
    onNavigate: (Screen) -> Unit,
) {
    val studied = progressStore.studiedCount()
    val total = com.joe.yiayiasays.data.AlphabetData.letters.size
    val streak = progressStore.streak

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            "Γεια σου! 👋",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            "Learn Greek from zero — offline, at your own pace.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("🔥", "$streak", if (streak == 1) "day streak" else "day streak", Modifier.weight(1f))
            StatCard("📖", "$studied/$total", "letters learned", Modifier.weight(1f))
        }

        Spacer(Modifier.height(4.dp))
        Text("Start here", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

        HomeCard(
            icon = Icons.Rounded.Mic,
            title = "Talk to Yiayia",
            subtitle = "Speak Greek — it's transcribed on-device. No lesson needed.",
            onClick = { onNavigate(Screen.VOICE) },
        )
        HomeCard(
            icon = Icons.Rounded.RecordVoiceOver,
            title = "Repeat & Match",
            subtitle = "Hear a phrase, repeat it, and get your pronunciation scored.",
            onClick = { onNavigate(Screen.REPEAT) },
        )
        HomeCard(
            icon = Icons.Rounded.Checklist,
            title = "Structured lessons",
            subtitle = "Work through guided lessons, from letters to first phrases.",
            onClick = { onNavigate(Screen.LESSONS) },
        )
        HomeCard(
            icon = Icons.Rounded.Replay,
            title = "Spaced review",
            subtitle = "Review vocabulary right before you forget it (SM-2).",
            onClick = { onNavigate(Screen.REVIEW) },
        )
        HomeCard(
            icon = Icons.Rounded.SortByAlpha,
            title = "The Greek alphabet",
            subtitle = "Meet all 24 letters, hear them, learn their sounds.",
            onClick = { onNavigate(Screen.ALPHABET) },
        )
        HomeCard(
            icon = Icons.AutoMirrored.Rounded.MenuBook,
            title = "Phrasebook",
            subtitle = "Beginner to advanced phrases with pronunciation, ready to speak.",
            onClick = { onNavigate(Screen.PHRASES) },
        )
        HomeCard(
            icon = Icons.Rounded.School,
            title = "Flashcard drill",
            subtitle = "Test yourself on the vocabulary from your lessons.",
            onClick = { onNavigate(Screen.DRILL) },
        )
        HomeCard(
            icon = Icons.Rounded.Translate,
            title = "Translate",
            subtitle = "English ⇄ Greek, or scan with the camera — fully on-device.",
            onClick = { onNavigate(Screen.TRANSLATE) },
        )
        HomeCard(
            icon = Icons.Rounded.Settings,
            title = "Settings",
            subtitle = "Study stats, voice status, and reset progress.",
            onClick = { onNavigate(Screen.SETTINGS) },
        )

        Spacer(Modifier.height(12.dp))
        Text(
            "Everything runs on your phone. No internet needed.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatCard(emoji: String, value: String, label: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
    )) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(emoji, fontSize = 22.sp)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HomeCard(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}