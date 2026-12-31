package com.joe.yiayiasays.data.db

import kotlin.math.roundToInt
import java.util.concurrent.TimeUnit

/**
 * SM-2 spaced-repetition scheduler (SuperMemo 2 algorithm).
 *
 * Each [VocabSrs] row carries the item's ease factor, current interval, and the
 * day it becomes due. On every review the caller passes a self-grade [quality]
 * (0-5; 0-2 = forgot, 3-5 = recalled) and [review] returns the updated state,
 * which the caller persists with `LessonDb.upsertSrs` + logs a [ReviewEvent].
 *
 * Day indices are whole days since the Unix epoch (UTC) — coarse but enough for
 * day-granular scheduling, and stable across app restarts / time zones.
 */
object Srs {

    /** Today as a whole-day index since the Unix epoch. */
    fun todayDayIndex(): Int = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis()).toInt()

    /**
     * Apply one SM-2 review and return the updated state.
     *
     * SM-2 recap:
     *  - quality < 3  -> "forgot": reset reps, show again in 1 day, count a lapse.
     *  - quality >= 3 -> recalled: reps++, interval grows 1 -> 6 -> interval*ease,
     *    and the ease factor is nudged by the SM-2 formula (floored at 1.3).
     */
    fun review(srs: VocabSrs, quality: Int, today: Int = todayDayIndex()): VocabSrs {
        val q = quality.coerceIn(0, 5)
        return if (q < 3) {
            srs.copy(
                reps = 0,
                intervalDays = 1,
                dueDay = today + 1,
                lapses = srs.lapses + 1,
                lastDay = today,
            )
        } else {
            val newReps = srs.reps + 1
            val newInterval = when {
                newReps == 1 -> 1
                newReps == 2 -> 6
                else -> (srs.intervalDays * srs.ease).roundToInt().coerceAtLeast(1)
            }
            // SM-2 ease adjustment; EF never drops below 1.3.
            val delta = 0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)
            val newEase = (srs.ease + delta).coerceAtLeast(1.3)
            srs.copy(
                ease = newEase,
                intervalDays = newInterval,
                reps = newReps,
                dueDay = today + newInterval,
                lastDay = today,
            )
        }
    }
}