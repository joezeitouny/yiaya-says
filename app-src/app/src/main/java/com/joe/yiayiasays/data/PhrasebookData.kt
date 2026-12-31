package com.joe.yiayiasays.data

/**
 * A phrasebook entry: English meaning, Greek text, and a readable
 * transliteration. [category] groups phrases in the UI; [level] is the
 * difficulty tier (v0.14.0) — entries without an explicit level default to
 * beginner.
 */
data class Phrase(
    val category: String,
    val english: String,
    val greek: String,
    val transliteration: String,
    val level: String = PhrasebookData.LEVEL_BEGINNER,
)

object PhrasebookData {

    const val CAT_GREETINGS = "Greetings"
    const val CAT_ESSENTIALS = "Essentials"
    const val CAT_DINING = "Eating & drinking"
    const val CAT_TRAVEL = "Getting around"
    const val CAT_HELP = "Help & health"

    const val LEVEL_BEGINNER = "Beginner"
    const val LEVEL_INTERMEDIATE = "Intermediate"
    const val LEVEL_ADVANCED = "Advanced"

    val levels: List<String> =
        listOf(LEVEL_BEGINNER, LEVEL_INTERMEDIATE, LEVEL_ADVANCED)

    val phrases: List<Phrase> = listOf(
        // ----- Greetings -----
        Phrase(CAT_GREETINGS, "Hello", "Γεια σου", "ya su"),
        Phrase(CAT_GREETINGS, "Good morning", "Καλημέρα", "kaliméra"),
        Phrase(CAT_GREETINGS, "Good evening", "Καλησπέρα", "kalispéra"),
        Phrase(CAT_GREETINGS, "Good night", "Καληνύχτα", "calinícta"),
        Phrase(CAT_GREETINGS, "Goodbye", "Αντίο", "antío"),
        Phrase(CAT_GREETINGS, "See you later", "Στα λέμε", "sta léme"),

        // ----- Essentials -----
        Phrase(CAT_ESSENTIALS, "Yes", "Ναι", "ne"),
        Phrase(CAT_ESSENTIALS, "No", "Όχι", "óchi"),
        Phrase(CAT_ESSENTIALS, "Please", "Παρακαλώ", "parakaló"),
        Phrase(CAT_ESSENTIALS, "Thank you", "Ευχαριστώ", "efharistó"),
        Phrase(CAT_ESSENTIALS, "You're welcome", "Παρακαλώ", "parakaló"),
        Phrase(CAT_ESSENTIALS, "Excuse me", "Συγνώμη", "synómi"),
        Phrase(CAT_ESSENTIALS, "Sorry", "Λυπάμαι", "lipáme"),
        Phrase(CAT_ESSENTIALS, "I don't understand", "Δεν καταλαβαίνω", "den katalavéno"),
        Phrase(CAT_ESSENTIALS, "Do you speak English?", "Μιλάτε Αγγλικά;", "miláte angliká;"),

        // ----- Eating & drinking -----
        Phrase(CAT_DINING, "I would like…", "Θα ήθελα…", "tha íthela…"),
        Phrase(CAT_DINING, "The menu, please", "Το μενού, παρακαλώ", "to menú, parakaló"),
        Phrase(CAT_DINING, "The bill, please", "Τον λογαριασμό, παρακαλώ", "ton logariasmó, parakaló"),
        Phrase(CAT_DINING, "Water", "Νερό", "neró"),
        Phrase(CAT_DINING, "Coffee", "Καφές", "kafés"),
        Phrase(CAT_DINING, "Beer", "Μπύρα", "bíra"),
        Phrase(CAT_DINING, "Wine", "Κρασί", "krasí"),
        Phrase(CAT_DINING, "It was delicious", "Ήταν νόστιμο", "ítan nóstico"),
        Phrase(CAT_DINING, "I'm vegetarian", "Είμαι χορτοφάγος", "Íme hortofágos"),

        // ----- Getting around -----
        Phrase(CAT_TRAVEL, "Where is…?", "Πού είναι…;", "pu íne…;"),
        Phrase(CAT_TRAVEL, "How much does it cost?", "Πόσο κοστίζει;", "póso kostízi;"),
        Phrase(CAT_TRAVEL, "I want to go to…", "Θα ήθελα να πάω σε…", "tha íthela na páo se…"),
        Phrase(CAT_TRAVEL, "The toilet", "Η τουαλέτα", "i tualéta"),
        Phrase(CAT_TRAVEL, "My name is…", "Το όνομά μου είναι…", "to ónomá mou íne…"),
        Phrase(CAT_TRAVEL, "I'm lost", "Είμαι χαμένος", "íme chamévos"),

        // ----- Help & health -----
        Phrase(CAT_HELP, "Help!", "Βοήθεια!", "vóithia!"),
        Phrase(CAT_HELP, "I need a doctor", "Χρειάζομαι γιατρό", "hreazóme giatró"),
        Phrase(CAT_HELP, "Call an ambulance", "Καλέστε ασθενοφόρο", "kaléste asthenóforo"),
        Phrase(CAT_HELP, "It hurts", "Πονάει", "ponáei"),
        Phrase(CAT_HELP, "I feel sick", "Αισθάνομαι άρρωστος", "aisthanome árrostos"),

        // ----- Intermediate (v0.14.0) -----
        Phrase(CAT_GREETINGS, "How are you?", "Πώς είσαι;", "pós íse", LEVEL_INTERMEDIATE),
        Phrase(CAT_GREETINGS, "Nice to meet you.", "Χαιρόμαστε που σας γνωρίζω.", "herómuste pu sas gnorízo", LEVEL_INTERMEDIATE),
        Phrase(CAT_GREETINGS, "Where are you from?", "Από πού είσαι;", "apó pu íse", LEVEL_INTERMEDIATE),
        Phrase(CAT_ESSENTIALS, "Can you help me?", "Μπορείτε να με βοηθήσετε;", "boríte na me vohísete", LEVEL_INTERMEDIATE),
        Phrase(CAT_ESSENTIALS, "I don't know.", "Δεν ξέρω.", "den séro", LEVEL_INTERMEDIATE),
        Phrase(CAT_ESSENTIALS, "Can you repeat that, please?", "Μπορείτε να το επαναλάβετε, παρακαλώ;", "boríte na to epanalávete, parakaló", LEVEL_INTERMEDIATE),
        Phrase(CAT_ESSENTIALS, "How do you say … in Greek?", "Πώς λέγεται … στα ελληνικά;", "pós légete … sta elliniká", LEVEL_INTERMEDIATE),
        Phrase(CAT_DINING, "I'd like to book a table.", "Θα ήθελα να κλείσω ένα τραπέζι.", "tha íthela na klíso éna trapézi", LEVEL_INTERMEDIATE),
        Phrase(CAT_DINING, "Could I have …?", "Μπορούσα να έχω …;", "borúsa na ého …", LEVEL_INTERMEDIATE),
        Phrase(CAT_DINING, "The food was wonderful.", "Το φαγητό ήταν υπέροχο.", "to fagitó ítan ipéroho", LEVEL_INTERMEDIATE),
        Phrase(CAT_TRAVEL, "How do I get to …?", "Πώς πάω στο …;", "pós páo sto …", LEVEL_INTERMEDIATE),
        Phrase(CAT_TRAVEL, "Which bus goes to the centre?", "Ποιο λεωφορείο πάει στο κέντρο;", "pio leofório páei sto kéndro", LEVEL_INTERMEDIATE),
        Phrase(CAT_TRAVEL, "I'd like to exchange some money.", "Θα ήθελα να αλλάξω λεφτά.", "tha íthela na alláso leftá", LEVEL_INTERMEDIATE),
        Phrase(CAT_TRAVEL, "This is my first time in Greece.", "Είναι η πρώτη μου φορά στην Ελλάδα.", "íne i próti mou fotá stin Elláda", LEVEL_INTERMEDIATE),
        Phrase(CAT_HELP, "I'm allergic to …", "Έχω αλλεργία σε …", "ého alerjía se …", LEVEL_INTERMEDIATE),
        Phrase(CAT_HELP, "I took my medication.", "Πήρα το φάρμακό μου.", "íra to fármakó mou", LEVEL_INTERMEDIATE),

        // ----- Advanced (v0.14.0): idioms, discourse markers, formal register -----
        Phrase(CAT_ESSENTIALS, "It depends.", "Εξαρτάται.", "eksartáte", LEVEL_ADVANCED),
        Phrase(CAT_ESSENTIALS, "If I'm not mistaken, …", "Αν δεν κάνω λάθος, …", "an den káno láthos, …", LEVEL_ADVANCED),
        Phrase(CAT_ESSENTIALS, "Despite everything, …", "Παρ' όλ' αυτά, …", "par' ol' aftá, …", LEVEL_ADVANCED),
        Phrase(CAT_ESSENTIALS, "In short, …", "Εν ολίγοις, …", "en olígos, …", LEVEL_ADVANCED),
        Phrase(CAT_ESSENTIALS, "Forgive me for disturbing you.", "Συγχωρήστε με που ενοχλώ.", "sihchoríste me pu enohló", LEVEL_ADVANCED),
        Phrase(CAT_ESSENTIALS, "It's not what it's cracked up to be.", "Δεν είναι ό,τι λέγεται.", "den íne óti légete", LEVEL_ADVANCED),
        Phrase(CAT_ESSENTIALS, "If it were raining, we wouldn't go out.", "Αν έβρεχε, δεν θα βγαίναμε.", "an évrehe, den tha vgaíname", LEVEL_ADVANCED),
        Phrase(CAT_ESSENTIALS, "As you sow, so shall you reap.", "Όποιος σπείρει, και θερίζει.", "ópios spíri, ke théri zi", LEVEL_ADVANCED),
        Phrase(CAT_GREETINGS, "The weather is all over the place.", "Ο καιρός παίζει μπάλα.", "o kairós paízi bála", LEVEL_ADVANCED),
        Phrase(CAT_DINING, "I'd appreciate a discount.", "Θα εκτιμούσα μια έκπτωση.", "tha ektimúsa mia éktosi", LEVEL_ADVANCED),
        Phrase(CAT_DINING, "Is VAT included?", "Είναι συμπεριλημμένος ο ΦΠΑ;", "íne simperiliménos o FPA", LEVEL_ADVANCED),
        Phrase(CAT_TRAVEL, "Could you drop me at the airport?", "Μπορείτε να με αφήσετε στο αεροδρόμιο;", "boríte na me afísete sto aerodromío", LEVEL_ADVANCED),
        Phrase(CAT_HELP, "I urgently need help.", "Χρειάζομαι επειγόντως βοήθεια.", "hreazóme epiegnótos vóithia", LEVEL_ADVANCED),
        Phrase(CAT_HELP, "I feel dizzy and nauseous.", "Έχω ζαλάδα και ναυτία.", "ého zaláda ke navtía", LEVEL_ADVANCED),
    )

    val categories: List<String> =
        phrases.map { it.category }.distinct()

    fun byCategory(category: String): List<Phrase> =
        phrases.filter { it.category == category }

    fun byLevel(level: String): List<Phrase> =
        phrases.filter { it.level == level }

    fun countByLevel(level: String): Int =
        phrases.count { it.level == level }

    /** Categories that actually have phrases at [level] (null = every level). */
    fun categoriesForLevel(level: String?): List<String> =
        (level?.let { byLevel(it) } ?: phrases).map { it.category }.distinct()

    /** Combined level + category filter (null = no constraint). */
    fun filter(level: String?, category: String?): List<Phrase> =
        phrases.filter {
            (level == null || it.level == level) &&
                (category == null || it.category == category)
        }
}