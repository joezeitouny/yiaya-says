package com.joe.yiayiasays.speech

import java.text.Normalizer

/**
 * Deliberately lenient, fully offline pronunciation grading (DESIGN.md §7).
 *
 * Accent- and punctuation-insensitive character similarity with generous bands,
 * so a near-miss feels encouraging rather than punitive. Shared by the
 * Repeat & Match drill and the lesson player's speaking exercises.
 */
object PronunciationScorer {

    /** Lowercase, strip accents (NFD + drop combining marks), keep letters/digits/spaces. */
    fun normalize(s: String): String {
        val nfd = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        val sb = StringBuilder(nfd.length)
        for (c in nfd) {
            if (Character.isLetterOrDigit(c) || c == ' ') sb.append(c)
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev; prev = curr; curr = tmp
        }
        return prev[b.length]
    }

    /** Similarity in [0, 1]; 1.0 means the transcript matches the target exactly. */
    fun score(target: String, transcript: String): Double {
        val a = normalize(target)
        val b = normalize(transcript)
        if (a.isBlank() || b.isBlank()) return 0.0
        val dist = levenshtein(a, b)
        val maxLen = maxOf(a.length, b.length)
        return (1.0 - dist.toDouble() / maxLen).coerceIn(0.0, 1.0)
    }
}