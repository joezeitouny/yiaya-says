package com.joe.yiayiasays

import android.app.Application
import com.joe.yiayiasays.data.ProgressStore
import com.joe.yiayiasays.data.db.LessonDb
import com.joe.yiayiasays.dialogue.ConversationResponder
import com.joe.yiayiasays.dialogue.ScenarioResponder
import com.joe.yiayiasays.mt.MarianTranslator
import com.joe.yiayiasays.speech.WhisperStt

/**
 * Application container for the heavy, lazily-created singletons (translation +
 * speech engines, progress, lesson DB). Mirrors FoodTracker's app-scoped DI.
 */
class YiayiaSaysApp : Application() {

    val translator: MarianTranslator by lazy { MarianTranslator(this) }

    /** Greek STT (whisper-base Greek fine-tune): voice drills, EL→EN dictation. */
    val whisperStt: WhisperStt by lazy { WhisperStt.greek(this) }

    /** English STT (whisper-base.en) for the Translate screen mic in EN→EL mode.
     *  Lazy: the 82 MB model is only copied + loaded if English dictation is used. */
    val whisperSttEn: WhisperStt by lazy { WhisperStt.english(this) }

    val progressStore: ProgressStore by lazy { ProgressStore(this) }

    /** SQLite-backed lesson curriculum + SM-2 progress (Phase 1). */
    val lessonDb: LessonDb by lazy { LessonDb.get(this) }

    /** Curated scenario conversation partner ("Yiayia"); pluggable per DESIGN.md §4. */
    val scenarioResponder: ConversationResponder by lazy { ScenarioResponder(this) }
}