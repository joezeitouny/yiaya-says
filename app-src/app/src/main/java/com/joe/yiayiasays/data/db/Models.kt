package com.joe.yiayiasays.data.db

/**
 * Phase 1 lesson-system models.
 *
 * These are plain data classes persisted via raw SQLite (see [LessonDb]) — no
 * Room / annotation processing, because Room's kapt/KSP processors are not
 * compatible with this project's Kotlin 2.5.0 + AGP 9.5.3 toolchain. The shape
 * is identical to what a Room schema would have: a [StudyUnit] groups [Lesson]s; a
 * lesson owns [Exercise]s (the drill flow) and [VocabItem]s (words that also
 * feed spaced repetition via [VocabSrs] + [ReviewEvent]).
 */

/** Exercise kinds. Stored as [Exercise.kind] strings. */
object ExerciseKind {
    /** Show a Greek letter, choose its sound. */
    const val LETTER_TO_SOUND = "letter_to_sound"

    /** Show a sound / English name, choose the matching letter. */
    const val SOUND_TO_LETTER = "sound_to_letter"

    /** English word/phrase -> choose the Greek (multiple choice). */
    const val EN_TO_EL = "en_to_el"

    /** Greek word/phrase -> choose the English meaning (multiple choice). */
    const val EL_TO_EN = "el_to_en"

    /** TTS plays a Greek word -> choose what you heard (multiple choice). */
    const val LISTENING = "listening"

    /** Reassemble a scrambled Greek word/phrase. */
    const val SCRAMBLE = "scramble"

    /** Say the Greek aloud -> scored with on-device whisper STT. */
    const val SPEAKING = "speaking"

    /** Teaching card: a grammar rule explained with worked Greek examples. */
    const val GRAMMAR = "grammar"
}

/** Difficulty tiers. Units carry a [StudyUnit.level]; the UI groups them into learning paths. */
object LessonLevel {
    const val BASIC = "basic"
    const val INTERMEDIATE = "intermediate"
    const val ADVANCED = "advanced"

    /** Sort order for a level id (basic first). */
    fun order(level: String): Int = when (level) {
        BASIC -> 0
        INTERMEDIATE -> 1
        ADVANCED -> 2
        else -> 9
    }
}

/** A study unit (e.g. "The Greek alphabet", "First words"). Groups lessons. */
data class StudyUnit(
    val id: String,
    val title: String,
    val blurb: String,
    val sortOrder: Int,
    /** Difficulty tier ([LessonLevel]); drives learning-path grouping in the UI. */
    val level: String = LessonLevel.BASIC,
)

/** A single lesson within a unit — the playable chunk. */
data class Lesson(
    val id: Long = 0,
    val unitId: String,
    val title: String,
    val blurb: String,
    val sortOrder: Int,
    /** Rough expected duration, minutes. */
    val minutes: Int = 5,
    /** True for practice/review sessions that mix earlier material within the level. */
    val isPractice: Boolean = false,
)

/** A vocabulary item (word/phrase) belonging to a lesson; also the SRS unit. */
data class VocabItem(
    val id: Long = 0,
    val lessonId: Long,
    val greek: String,
    val translit: String,
    val english: String,
)

/** One exercise inside a lesson, played in [sortOrder]. */
data class Exercise(
    val id: Long = 0,
    val lessonId: Long,
    /** One of the [ExerciseKind] constants. */
    val kind: String,
    /** Primary prompt text (English word, letter, or Greek depending on kind). */
    val prompt: String,
    /** The correct answer (usually Greek). */
    val answer: String,
    /** JSON array of multiple-choice options; "[]" when not multiple choice. */
    val choices: String,
    /** Text for TTS to read aloud (e.g. a Greek letter name); "" -> read [prompt]. */
    val speak: String = "",
    val sortOrder: Int,
)

/** SM-2 spaced-repetition state for one vocab item. */
data class VocabSrs(
    val vocabItemId: Long,
    /** Ease factor (SM-2 "EF"), starts at 2.5. */
    val ease: Double = 2.5,
    /** Current interval in days. */
    val intervalDays: Int = 0,
    /** Successful repetitions in a row. */
    val reps: Int = 0,
    /** Number of times this item was forgotten. */
    val lapses: Int = 0,
    /** Day index (days since Unix epoch) on which this item becomes due. */
    val dueDay: Int = 0,
    /** Day index of the last review. */
    val lastDay: Int = 0,
)

/** Append-only history of individual reviews (for streaks / stats). */
data class ReviewEvent(
    val id: Long = 0,
    val vocabItemId: Long,
    /** Day index of the review. */
    val day: Int,
    /** SM-2 response quality, 0-5. */
    val quality: Int,
    /** Days since the previous review (for the SM-2 interval calc). */
    val elapsedDays: Int,
)

/** Projection of a due vocab item joined with its SM-2 state (review UI). */
data class VocabDue(
    val id: Long,
    val greek: String,
    val translit: String,
    val english: String,
    val ease: Double,
    val intervalDays: Int,
    val reps: Int,
    val lapses: Int,
    val dueDay: Int,
)