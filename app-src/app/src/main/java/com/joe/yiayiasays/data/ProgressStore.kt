package com.joe.yiayiasays.data

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight persistence for learning progress, backed by SharedPreferences.
 * Tracks which alphabet letters have been marked studied and a simple daily
 * study streak. No network, no database — just key/value prefs.
 */
class ProgressStore(context: Context) {

    private val prefs =
        context.getSharedPreferences("yiayia_says_progress", Context.MODE_PRIVATE)

    private val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    // ----- alphabet progress -----

    fun studiedLetters(): Set<String> =
        prefs.getStringSet(KEY_STUDIED_LETTERS, emptySet()) ?: emptySet()

    fun isLetterStudied(upper: Char): Boolean =
        studiedLetters().contains(upper.toString())

    fun markLetterStudied(upper: Char) {
        val set = studiedLetters().toMutableSet()
        set += upper.toString()
        prefs.edit().putStringSet(KEY_STUDIED_LETTERS, set).apply()
        bumpStreak()
    }

    fun unmarkLetterStudied(upper: Char) {
        val set = studiedLetters().toMutableSet()
        set -= upper.toString()
        prefs.edit().putStringSet(KEY_STUDIED_LETTERS, set).apply()
    }

    fun studiedCount(): Int = studiedLetters().size

    // ----- streak -----

    val streak: Int get() = prefs.getInt(KEY_STREAK, 0)

    private fun bumpStreak() {
        val today = dayFormat.format(Date())
        val last = prefs.getString(KEY_LAST_DAY, null)
        if (last == today) return
        val newStreak = if (last == yesterday()) streak + 1 else 1
        prefs.edit()
            .putInt(KEY_STREAK, newStreak)
            .putString(KEY_LAST_DAY, today)
            .apply()
    }

    private fun yesterday(): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        return dayFormat.format(cal.time)
    }

    private companion object {
        const val KEY_STUDIED_LETTERS = "studied_letters"
        const val KEY_STREAK = "streak"
        const val KEY_LAST_DAY = "last_study_day"
    }
}