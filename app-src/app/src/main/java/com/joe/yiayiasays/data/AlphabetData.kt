package com.joe.yiayiasays.data

/**
 * The Greek alphabet — Unit 0 content.
 *
 * Letter names and sounds follow Modern Greek pronunciation (the erasmatic
 * / modern values), cross-checked against the Wikipedia "Greek alphabet"
 * letter table. Example words are common, beginner-friendly Greek words that
 * start with the letter; a few letters (Ρ, Χ, Ψ) intentionally ship without an
 * example word rather than risk an inaccurate one — the card then just shows
 * the letter, name and sound, and TTS speaks the letter name.
 *
 * `speakText` is what the TTS voice reads for the card (the Greek letter name).
 */
data class GreekLetter(
    val upper: Char,
    val lower: Char,
    val nameEn: String,
    val nameGr: String,
    val sound: String,
    val exampleGr: String?,
    val exampleTranslit: String?,
    val exampleEn: String?,
) {
    /** Text handed to the TTS engine for this card. */
    val speakText: String get() = nameGr
}

object AlphabetData {

    val letters: List<GreekLetter> = listOf(
        GreekLetter('Α', 'α', "Alpha", "Άλφα", "a as in \u201cfather\u201d",
            "αγάπη", "agápi", "love"),
        GreekLetter('Β', 'β', "Beta", "Βήτα", "v as in \u201cvery\u201d",
            "βιβλίο", "vivlío", "book"),
        GreekLetter('Γ', 'γ', "Gamma", "Γάμμα", "g as in \u201cgo\u201d (y before e/i)",
            "γάτα", "gáta", "cat"),
        GreekLetter('Δ', 'δ', "Delta", "Δέλτα", "th as in \u201cthis\u201d",
            "δέντρο", "déndro", "tree"),
        GreekLetter('Ε', 'ε', "Epsilon", "Έψιλον", "e as in \u201cbet\u201d",
            "ελάφι", "eláfi", "deer"),
        GreekLetter('Ζ', 'ζ', "Zeta", "Ζήτα", "z as in \u201czoo\u201d",
            "ζέβρα", "zébra", "zebra"),
        GreekLetter('Η', 'η', "Eta", "Ήτα", "ee as in \u201csee\u201d",
            "ήλιος", "ílios", "sun"),
        GreekLetter('Θ', 'θ', "Theta", "Θήτα", "th as in \u201cthink\u201d",
            "θάλασσα", "thálassa", "sea"),
        GreekLetter('Ι', 'ι', "Iota", "Ιώτα", "ee as in \u201csee\u201d",
            "ιστορία", "istoría", "story"),
        GreekLetter('Κ', 'κ', "Kappa", "Κάππα", "k as in \u201cskate\u201d",
            "καφέ", "kafé", "coffee"),
        GreekLetter('Λ', 'λ', "Lambda", "Λάμβδα", "l as in \u201clove\u201d",
            "λουλούδι", "louloudi", "flower"),
        GreekLetter('Μ', 'μ', "Mu", "Μυ", "m as in \u201cmama\u201d",
            "μαμά", "mam á", "mom"),
        GreekLetter('Ν', 'ν', "Nu", "Νι", "n as in \u201cno\u201d",
            "νερό", "neró", "water"),
        GreekLetter('Ξ', 'ξ', "Xi", "Ξι", "ks as in \u201cboxes\u201d",
            "ξένος", "xenos", "guest"),
        GreekLetter('Ο', 'ο', "Omicron", "Όμικρον", "o as in \u201cgo\u201d",
            "όνομα", "ónoma", "name"),
        GreekLetter('Π', 'π', "Pi", "Πι", "p as in \u201cspin\u201d",
            "πόρτα", "pórta", "door"),
        GreekLetter('Ρ', 'ρ', "Rho", "Ρω", "trilled r",
            null, null, null),
        GreekLetter('Σ', 'σ', "Sigma", "Σίγμα", "s as in \u201csee\u201d",
            "σήμα", "síma", "sign"),
        GreekLetter('Τ', 'τ', "Tau", "Ταυ", "t as in \u201ctime\u201d",
            "τσάι", "tsái", "tea"),
        GreekLetter('Υ', 'υ', "Upsilon", "Ύψιλον", "ee (like French u)",
            "ύπνος", "ípnos", "sleep"),
        GreekLetter('Φ', 'φ', "Phi", "Φι", "f as in \u201cfish\u201d",
            "φεγγάρι", "fengári", "moon"),
        GreekLetter('Χ', 'χ', "Chi", "Χι", "ch as in \u201cBach\u201d",
            null, null, null),
        GreekLetter('Ψ', 'ψ', "Psi", "Ψι", "ps as in \u201ctips\u201d",
            null, null, null),
        GreekLetter('Ω', 'ω', "Omega", "Ωμέγα", "o as in \u201cgo\u201d (long)",
            "ώρα", "óra", "time"),
    )

    /** Letters grouped into small study chunks for the lesson flow. */
    val groups: List<List<GreekLetter>> = listOf(
        letters.subList(0, 6),
        letters.subList(6, 12),
        letters.subList(12, 18),
        letters.subList(18, 24),
    )
}