#!/usr/bin/env python3
"""
Generate lessons.json — the data-driven content for the Yiayia Says lesson
system (units -> lessons -> vocab + exercises).

The curriculum is a LINEAR, CEFR-aligned learning path for English speakers,
modelled on the ordering used by established Modern-Greek courses (Athena /
Integrated-Approach style syllabi, grecfacile's "what order to learn grammar",
Greek2Me's roadmap, Rizes Hub, and the CEFR A1->A2->B1 descriptors):

  Basic  (A1): alphabet -> first words -> numbers & politeness
               -> gender & articles -> είμαι/έχω -> present tense -> questions & negation
  Intermed(A2): adjectives & agreement -> plural & accusative -> around town
               -> food & shopping -> future with θα -> past (aorist)
  Advanced(B1): imperfect & aspect -> να + modals -> genitive & possession
               -> opinions & formal Greek

Every unit now teaches GRAMMARY explicitly via `grammar` cards (a rule explained
in plain English with worked Greek examples) interleaved with vocabulary and
drills — the previous version was phrase-only. Units are ordered by level (the
DB sorts by level then sortOrder), so the Lessons screen reads as one path.

Content mirrors data/AlphabetData.kt (24 letters) + data/PhrasebookData.kt
(phrasebook) for the basic level; the grammar units are authored here.
Exercises are generated programmatically with multiple-choice distractors.
Emitted exercise kinds are exactly those LessonPlayerScreen renders
(grammar, en_to_el, el_to_en, listening, speaking, letter_to_sound) —
`scramble` is deliberately NOT used (no UI). Re-run after editing:

    python3 ml/make_lesson_content.py

Output: app-src/app/src/main/res/raw/lessons.json (parsed by LessonSeeder).
"""
import json
import os
import random
import re

random.seed(42)  # reproducible distractor selection

# (upper, lower, name_en, name_gr, sound) — modern Greek values
LETTERS = [
    ("Α", "α", "Alpha", "Άλφα", 'a as in "father"'),
    ("Β", "β", "Beta", "Βήτα", 'v as in "very"'),
    ("Γ", "γ", "Gamma", "Γάμμα", 'g as in "go" (y before e/i)'),
    ("Δ", "δ", "Delta", "Δέλτα", 'th as in "this"'),
    ("Ε", "ε", "Epsilon", "Έψιλον", 'e as in "bet"'),
    ("Ζ", "ζ", "Zeta", "Ζήτα", 'z as in "zoo"'),
    ("Η", "η", "Eta", "Ήτα", 'ee as in "see"'),
    ("Θ", "θ", "Theta", "Θήτα", 'th as in "think"'),
    ("Ι", "ι", "Iota", "Ιώτα", 'ee as in "see"'),
    ("Κ", "κ", "Kappa", "Κάππα", 'k as in "skate"'),
    ("Λ", "λ", "Lambda", "Λάμβδα", 'l as in "love"'),
    ("Μ", "μ", "Mu", "Μυ", 'm as in "mama"'),
    ("Ν", "ν", "Nu", "Νι", 'n as in "no"'),
    ("Ξ", "ξ", "Xi", "Ξι", 'ks as in "boxes"'),
    ("Ο", "ο", "Omicron", "Όμικρον", 'o as in "go"'),
    ("Π", "π", "Pi", "Πι", 'p as in "spin"'),
    ("Ρ", "ρ", "Rho", "Ρω", "trilled r"),
    ("Σ", "σ", "Sigma", "Σίγμα", 's as in "see"'),
    ("Τ", "τ", "Tau", "Ταυ", 't as in "time"'),
    ("Υ", "υ", "Upsilon", "Ύψιλον", "ee (like French u)"),
    ("Φ", "φ", "Phi", "Φι", 'f as in "fish"'),
    ("Χ", "χ", "Chi", "Χι", 'ch as in "Bach"'),
    ("Ψ", "ψ", "Psi", "Ψι", 'ps as in "tips"'),
    ("Ω", "ω", "Omega", "Ωμέγα", 'o as in "go" (long)'),
]

# (category, english, greek, translit)
PHRASES = [
    ("Greetings", "Hello", "Γεια σου", "ya su"),
    ("Greetings", "Good morning", "Καλημέρα", "kaliméra"),
    ("Greetings", "Good evening", "Καλησπέρα", "kalispéra"),
    ("Greetings", "Good night", "Καληνύχτα", "calinícta"),
    ("Greetings", "Goodbye", "Αντίο", "antío"),
    ("Greetings", "See you later", "Στα λέμε", "sta léme"),
    ("Essentials", "Yes", "Ναι", "ne"),
    ("Essentials", "No", "Όχι", "óchi"),
    ("Essentials", "Please", "Παρακαλώ", "parakaló"),
    ("Essentials", "Thank you", "Ευχαριστώ", "efharistó"),
    ("Essentials", "You're welcome", "Παρακαλώ", "parakaló"),
    ("Essentials", "Excuse me", "Συγνώμη", "synómi"),
    ("Essentials", "Sorry", "Λυπάμαι", "lipáme"),
    ("Essentials", "I don't understand", "Δεν καταλαβαίνω", "den katalavéno"),
    ("Essentials", "Do you speak English?", "Μιλάτε Αγγλικά;", "miláte angliká;"),
    ("Eating & drinking", "I would like…", "Θα ήθελα…", "tha íthela…"),
    ("Eating & drinking", "The menu, please", "Το μενού, παρακαλώ", "to menú, parakaló"),
    ("Eating & drinking", "The bill, please", "Τον λογαριασμό, παρακαλώ", "ton logariasmó, parakaló"),
    ("Eating & drinking", "Water", "Νερό", "neró"),
    ("Eating & drinking", "Coffee", "Καφές", "kafés"),
    ("Eating & drinking", "Beer", "Μπύρα", "bíra"),
    ("Eating & drinking", "Wine", "Κρασί", "krasí"),
    ("Eating & drinking", "It was delicious", "Ήταν νόστιμο", "ítan nóstico"),
    ("Eating & drinking", "I'm vegetarian", "Είμαι χορτοφάγος", "Íme hortofágos"),
    ("Getting around", "Where is…?", "Πού είναι…;", "pu íne…;"),
    ("Getting around", "How much does it cost?", "Πόσο κοστίζει;", "póso kostízi;"),
    ("Getting around", "I want to go to…", "Θα ήθελα να πάω σε…", "tha íthela na páo se…"),
    ("Getting around", "The toilet", "Η τουαλέτα", "i tualéta"),
    ("Getting around", "My name is…", "Το όνομά μου είναι…", "to ónomá mou íne…"),
    ("Getting around", "I'm lost", "Είμαι χαμένος", "íme chamévos"),
    ("Help & health", "Help!", "Βοήθεια!", "vóithia!"),
    ("Help & health", "I need a doctor", "Χρειάζομαι γιατρό", "hreazóme giatró"),
    ("Help & health", "Call an ambulance", "Καλέστε ασθενοφόρο", "kaléste asthenóforo"),
    ("Help & health", "It hurts", "Πονάει", "ponáei"),
    ("Help & health", "I feel sick", "Αισθάνομαι άρρωστος", "aisthanome árrostos"),
]

# Dedupe by Greek text (keep first) so multiple-choice exercises are never
# ambiguous — e.g. "Παρακαλώ" = Please / You're welcome; keep "Please".
_seen_greek = set()
_unique_phrases = []
for _p in PHRASES:
    if _p[2] not in _seen_greek:
        _seen_greek.add(_p[2])
        _unique_phrases.append(_p)
PHRASES = _unique_phrases

GROUPS = [LETTERS[0:6], LETTERS[6:12], LETTERS[12:18], LETTERS[18:24]]
GROUP_META = [
    ("Letters Α–Ζ", "alpha, beta, gamma, delta, epsilon, zeta"),
    ("Letters Η–Μ", "eta, theta, iota, kappa, lambda, mu"),
    ("Letters Ν–Ρ", "nu, xi, omicron, pi, rho, sigma"),
    ("Letters Σ–Ω", "tau, upsilon, phi, chi, psi, omega"),
]
CATEGORY_ORDER = ["Greetings", "Essentials", "Eating & drinking", "Getting around", "Help & health"]


def mc(correct, pool, n=3):
    """Shuffled choices: the correct answer + n distractors drawn from pool."""
    others = [x for x in pool if x != correct]
    random.shuffle(others)
    choices = others[:n] + [correct]
    random.shuffle(choices)
    return choices


def grammar_card(title, explanation, examples, speak=""):
    """A teaching card (kind=grammar): a rule + worked Greek examples.

    `examples` is a list of (greek, translit, english) triples, rendered as
    "greek · translit · english" lines. `prompt` carries "Title\\n\\nrule" so the
    UI can show the title bold and the rule as body text. `speak` is a short
    Greek phrase the Listen button reads aloud.
    """
    example_lines = [f"{gr}  ·  {tr}  ·  {en}" for (gr, tr, en) in examples]
    return {
        "kind": "grammar",
        "prompt": f"{title}\n\n{explanation}",
        "answer": "",
        "choices": example_lines,
        "speak": speak,
    }


def drills(items, pool_greek, pool_english, kinds=("en_to_el", "el_to_en", "speaking")):
    """Standard recognition + production drills over (english, greek, translit) items."""
    ex = []
    for (en, gr, _tr) in items:
        if "en_to_el" in kinds:
            ex.append({"kind": "en_to_el", "prompt": en, "answer": gr,
                       "choices": mc(gr, pool_greek), "speak": ""})
        if "el_to_en" in kinds:
            ex.append({"kind": "el_to_en", "prompt": gr, "answer": en,
                       "choices": mc(en, pool_english), "speak": gr})
        if "speaking" in kinds:
            ex.append({"kind": "speaking", "prompt": en, "answer": gr,
                       "choices": [], "speak": gr})
    return ex


def alphabet_unit():
    all_sounds = [l[4] for l in LETTERS]
    all_uppers = [l[0] for l in LETTERS]
    lessons = []
    for i, ((title, blurb), group) in enumerate(zip(GROUP_META, GROUPS)):
        vocab = [
            {"greek": f"{u} {lo}", "translit": ne, "english": snd}
            for (u, lo, ne, ng, snd) in group
        ]
        exercises = []
        for (u, lo, ne, ng, snd) in group:
            # See the letter -> choose its sound.
            exercises.append({
                "kind": "letter_to_sound", "prompt": u, "answer": snd,
                "choices": mc(snd, all_sounds), "speak": "",
            })
            # Hear the letter name -> choose the letter.
            exercises.append({
                "kind": "listening", "prompt": "Listen, then choose the letter",
                "answer": u, "choices": mc(u, all_uppers), "speak": ng,
            })
        lessons.append({
            "title": title, "blurb": blurb, "sortOrder": i, "minutes": 6,
            "vocab": vocab, "exercises": exercises,
        })
    return {
        "id": "alphabet", "title": "The Greek alphabet",
        "blurb": "Meet the 24 letters, from alpha to omega.",
        "sortOrder": 0, "level": "basic", "lessons": lessons,
    }


def first_words_unit():
    categories = []
    for cat in CATEGORY_ORDER:
        items = [(en, gr, tr) for (c, en, gr, tr) in PHRASES if c == cat]
        if items:
            categories.append((cat, items))
    pool_greek = [gr for _, items in categories for (_, gr, _) in items]
    # NOTE: items are (english, greek, translit) — bind position 0 for English.
    # (v0.9.0 bug: this used (_, en, _), which bound the GREEK element, so
    # el_to_en distractors were Greek phrases under an English answer.)
    pool_english = [en for _, items in categories for (en, _, _) in items]
    lessons = []
    for order, (cat_name, items) in enumerate(categories):
        vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in items]
        exercises = drills(items, pool_greek, pool_english)
        lessons.append({
            "title": cat_name, "blurb": f"{len(items)} phrases to say out loud",
            "sortOrder": order, "minutes": 8,
            "vocab": vocab, "exercises": exercises,
        })
    # Mixed review session over the whole unit.
    all_items = [(en, gr) for _, items in categories for (en, gr, _) in items]
    practice = []
    for (en, gr) in all_items:
        practice.append({"kind": "en_to_el", "prompt": en, "answer": gr,
                         "choices": mc(gr, pool_greek), "speak": ""})
        practice.append({"kind": "el_to_en", "prompt": gr, "answer": en,
                         "choices": mc(en, pool_english), "speak": gr})
        practice.append({"kind": "speaking", "prompt": en, "answer": gr,
                         "choices": [], "speak": gr})
    lessons.append({
        "title": "Practice: First words",
        "blurb": f"Mixed review of all {len(all_items)} phrases",
        "sortOrder": len(lessons), "minutes": 6, "practice": True,
        "vocab": [], "exercises": practice,
    })
    return {
        "id": "first_words", "title": "First words",
        "blurb": "Your first Greek words and phrases, ready to say out loud.",
        "sortOrder": 1, "level": "basic", "lessons": lessons,
    }


# ============================================================ A1 grammar units

NUMBERS_ITEMS = [
    ("Zero", "Μηδέν", "midén"),
    ("One", "Ένα", "éna"),
    ("Two", "Δύο", "dýo"),
    ("Three", "Τρία", "tría"),
    ("Four", "Τέσσερα", "téssera"),
    ("Five", "Πέντε", "pénde"),
    ("Six", "Έξι", "éksi"),
    ("Seven", "Επτά", "eptá"),
    ("Eight", "Οκτώ", "októ"),
    ("Nine", "Εννέα", "ennéa"),
    ("Ten", "Δέκα", "déka"),
    ("Eleven", "Έντεκα", "éndecca"),
    ("Twelve", "Δώδεκα", "dódhecca"),
    ("Twenty", "Είκοσι", "íkosi"),
    ("Thirty", "Τριάντα", "triánta"),
    ("Forty", "Σαράντα", "saránta"),
    ("Fifty", "Πενήντα", "penínda"),
    ("One hundred", "Εκατό", "ekató"),
]

POLITENESS_ITEMS = [
    ("Please", "Παρακαλώ", "parakaló"),
    ("Thank you very much", "Σας ευχαριστώ πολύ", "sas efharistó polí"),
    ("You're welcome", "Παρακαλώ πολύ", "parakaló polí"),
    ("Excuse me", "Συγγνώμη", "syngómi"),
    ("Sorry", "Λυπάμαι", "lipáme"),
    ("No problem", "Δεν πειράζει", "den pirázi"),
    ("Of course", "Φυσικά", "fisiká"),
    ("Maybe", "Μπορεί να είναι", "borí na íne"),
]


def numbers_politeness_unit():
    pool_g = [gr for (_, gr, _) in NUMBERS_ITEMS + POLITENESS_ITEMS]
    pool_e = [en for (en, _, _) in NUMBERS_ITEMS + POLITENESS_ITEMS]
    num_vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in NUMBERS_ITEMS]
    pol_vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in POLITENESS_ITEMS]
    return {
        "id": "numbers_politeness", "title": "Numbers & politeness",
        "blurb": "Count, pay, and be polite — the backbone of everyday transactions.",
        "sortOrder": 2, "level": "basic",
        "lessons": [
            {
                "title": "Numbers 0–100", "blurb": "Count like a local",
                "sortOrder": 0, "minutes": 7,
                "vocab": num_vocab,
                "exercises": drills(NUMBERS_ITEMS, pool_g, pool_e),
            },
            {
                "title": "Being polite", "blurb": "Please, thanks, excuse me",
                "sortOrder": 1, "minutes": 6,
                "vocab": pol_vocab,
                "exercises": drills(POLITENESS_ITEMS, pool_g, pool_e),
            },
        ],
    }


def gender_articles_unit():
    cards = [
        grammar_card(
            "Noun gender",
            "Every Greek noun is masculine, feminine, or neuter. Gender is "
            "grammatical, not always about real life — you simply learn each "
            "noun's gender, and the article (the/a) tells you which one it is.",
            [
                ("ο άντρας", "o óndras", "the man (masculine)"),
                ("η γυναίκα", "i ginéka", "the woman (feminine)"),
                ("το παιδί", "to pedí", "the child (neuter)"),
            ],
            speak="ο άντρας, η γυναίκα, το παιδί",
        ),
        grammar_card(
            "Definite articles — «the»",
            "Put «the» before a noun, just like English — but it changes with "
            "gender and number. Singular: ο (m), η (f), το (n). Plural: οι "
            "(m and f), τα (n).",
            [
                ("ο καφές", "o kafés", "the coffee"),
                ("η πόρτα", "i pórta", "the door"),
                ("το βιβλίο", "to vivlío", "the book"),
                ("οι φίλοι", "i fíli", "the friends"),
                ("τα παιδιά", "ta pedá", "the children"),
            ],
            speak="ο καφές, η πόρτα, το βιβλίο",
        ),
        grammar_card(
            "Indefinite articles — «a / an»",
            "For «a» / «an»: ένας (m), μία or μια (f), ένα (n). You'll meet "
            "έναν later — that's the accusative (object) form of ένας.",
            [
                ("ένας φίλος", "énas fílos", "a friend"),
                ("μία γυναίκα", "mía ginéka", "a woman"),
                ("ένα παιδί", "éna pedí", "a child"),
            ],
            speak="ένας φίλος, μία γυναίκα, ένα παιδί",
        ),
    ]
    nouns = [
        ("The friend", "Ο φίλος", "O fílos"),
        ("The woman", "Η γυναίκα", "I ginéka"),
        ("The child", "Το παιδί", "To pedí"),
        ("The house", "Το σπίτι", "To spíti"),
        ("The coffee", "Ο καφές", "O kafés"),
        ("The water", "Το νερό", "To neró"),
        ("The door", "Η πόρτα", "I pórta"),
        ("The book", "Το βιβλίο", "To vivlío"),
        ("The day", "Η μέρα", "I méra"),
        ("The road", "Ο δρόμος", "O drómos"),
        ("The market", "Η αγορά", "I agorá"),
        ("The hotel", "Το ξενοδοχείο", "To ksenodochío"),
    ]
    pool_g = [gr for (_, gr, _) in nouns]
    pool_e = [en for (en, _, _) in nouns]
    vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in nouns]
    # Grammar cards first (teach), then recognition + production drills.
    exercises = cards + drills(nouns, pool_g, pool_e)
    return {
        "id": "gender_articles", "title": "Gender & articles",
        "blurb": "The foundation of Greek: who is ο, who is η, who is το.",
        "sortOrder": 3, "level": "basic",
        "lessons": [
            {
                "title": "ο · η · το", "blurb": "Gender and the three articles",
                "sortOrder": 0, "minutes": 9,
                "vocab": vocab, "exercises": exercises,
            },
        ],
    }


def to_be_to_have_unit():
    cards = [
        grammar_card(
            "«Είμαι» — to be",
            " είμαι is the most common verb: «to be». Learn it by heart — you "
            "use it constantly to say who and what you are.",
            [
                ("Είμαι", "Íme", "I am"),
                ("Είσαι", "Íse", "you are"),
                ("Είναι", "Íne", "he / she / it is"),
                ("Είμαστε", "Ímasté", "we are"),
                ("Είστε", "ÍSTé", "you (plural) are"),
                ("Είναι", "Íne", "they are"),
            ],
            speak="Είμαι, είσαι, είναι",
        ),
        grammar_card(
            "«Έχω» — to have",
            "έχω means «to have». Together with είμαι, these two verbs cover "
            "a huge amount of everyday speech.",
            [
                ("Έχω", "Écho", "I have"),
                ("Έχεις", "Éhis", "you have"),
                ("Έχει", "Éhi", "he / she / it has"),
                ("Έχουμε", "Éhumé", "we have"),
                ("Έχετε", "Éhéte", "you (plural) have"),
                ("Έχουν", "Éhun", "they have"),
            ],
            speak="Έχω, έχεις, έχει",
        ),
        grammar_card(
            "Introducing yourself",
            "Combine είμαι with a name, a country, or a feeling to introduce "
            "yourself. «Είμαι από…» = «I am from…».",
            [
                ("Είμαι ο Γιάννης", "Íme o Yánnis", "I am Gianni"),
                ("Είμαι από την Ελλάδα", "Íme apó tin Elláda", "I am from Greece"),
                ("Είμαι χαρούμενος", "Íme haroúmenos", "I am happy"),
            ],
            speak="Είμαι ο Γιάννης, είμαι από την Ελλάδα",
        ),
    ]
    intro = [
        ("I am", "Είμαι", "Íme"),
        ("You are", "Είσαι", "Íse"),
        ("I have", "Έχω", "Écho"),
        ("I am from Greece", "Είμαι από την Ελλάδα", "Íme apó tin Elláda"),
        ("I am happy", "Είμαι χαρούμενος", "Íme haroúmenos"),
        ("I have time", "Έχω χρόνο", "Écho hróno"),
        ("I have a question", "Έχω μια ερώτηση", "Écho mia erótitis"),
        ("He is", "Είναι", "Íne"),
    ]
    pool_g = [gr for (_, gr, _) in intro]
    pool_e = [en for (en, _, _) in intro]
    vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in intro]
    exercises = cards + drills(intro, pool_g, pool_e)
    return {
        "id": "to_be_to_have", "title": "«Είμαι» & «Έχω»",
        "blurb": "To be and to have — the two verbs you'll use every single day.",
        "sortOrder": 4, "level": "basic",
        "lessons": [
            {
                "title": "To be & to have", "blurb": " είμαι + έχω, fully conjugated",
                "sortOrder": 0, "minutes": 9,
                "vocab": vocab, "exercises": exercises,
            },
        ],
    }


PRESENT_ROUTINE = [
    ("I speak Greek", "Μιλάω ελληνικά", "Miláo elliniká"),
    ("I work", "Δουλεύω", "Duliévo"),
    ("I live in Athens", "Ζώ στην Αθήνα", "Zó stin Athína"),
    ("I eat", "Τρώω", "Tróo"),
    ("I drink coffee", "Πίνω καφέ", "Píno kafé"),
    ("I read a book", "Διαβάζω ένα βιβλίο", "Diavázo éna vivlío"),
    ("I watch television", "Βλέπω τηλεόραση", "Vlépo tilórasi"),
    ("I listen to music", "Ακούω μουσική", "Akúo museikí"),
    ("I sleep early", "Κοιμάμαι νωρίς", "Kimáme norís"),
    ("I go to work", "Πάω στη δουλειά", "Páo stis duliá"),
]


def present_tense_unit():
    cards = [
        grammar_card(
            "The present tense — «-άω» verbs",
            "Most Greek verbs in the present end in -άω or -ώ. Take «μιλάω» "
            "(I speak): drop the -ω and add the endings -άω, -άς, -άει, -άμε, "
            "-άτε, -άνε. The stress stays on the same syllable.",
            [
                ("Μιλάω", "Miláo", "I speak"),
                ("Μιλάς", "Milás", "you speak"),
                ("Μιλάει", "Milái", "he / she speaks"),
                ("Μιλάμε", "Miláme", "we speak"),
            ],
            speak="Μιλάω, μιλάς, μιλάει",
        ),
        grammar_card(
            "The present tense — «-ώ» verbs",
            "Verbs whose stem ends in a consonant + ώ keep that ώ and add "
            "-ώ, -είς, -εί, -ούμε, -είτε, -ούνε — like «δουλεύω» (I work) "
            "and «μένω» (I live).",
            [
                ("Δουλεύω", "Duliévo", "I work"),
                ("Δουλεύεις", "Duliévis", "you work"),
                ("Μένω", "Méro", "I live"),
                ("Μένεις", "Ménis", "you live"),
            ],
            speak="Δουλεύω, μένω",
        ),
        grammar_card(
            "Talking about now",
            "Greek has no separate «am/is/are» progressive — the present tense "
            "covers both «I speak» and «I am speaking». Add time words like "
            "τώρα (now) or κάθε μέρα (every day).",
            [
                ("Τώρα μιλάω ελληνικά", "Tóra miláo elliniká", "Now I speak Greek"),
                ("Κάθε μέρα μαθαίνω", "Kápe méra mathéno", "Every day I learn"),
            ],
            speak="Τώρα μιλάω ελληνικά",
        ),
    ]
    pool_g = [gr for (_, gr, _) in PRESENT_ROUTINE]
    pool_e = [en for (en, _, _) in PRESENT_ROUTINE]
    vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in PRESENT_ROUTINE]
    exercises = cards + drills(PRESENT_ROUTINE, pool_g, pool_e)
    return {
        "id": "present_tense", "title": "Present tense",
        "blurb": "Regular -άω and -ώ verbs — talk about your daily life.",
        "sortOrder": 5, "level": "basic",
        "lessons": [
            {
                "title": "Regular present verbs", "blurb": "-άω and -ώ, day in the life",
                "sortOrder": 0, "minutes": 10,
                "vocab": vocab, "exercises": exercises,
            },
        ],
    }


def questions_negation_unit():
    cards = [
        grammar_card(
            "Negation with «δεν»",
            "To negate a verb, put «δεν» right before it. Nothing else changes "
            "— no verb form, no extra word. This is one of the easiest rules "
            "in Greek.",
            [
                ("Δεν μιλάω", "Den miláo", "I don't speak"),
                ("Δεν ξέρω", "Den séro", "I don't know"),
                ("Δεν θέλω", "Den thélo", "I don't want"),
                ("Δεν κατάλαβα", "Den katálava", "I didn't understand"),
            ],
            speak="Δεν μιλάω, δεν ξέρω",
        ),
        grammar_card(
            "Question words",
            "Question words sit at the front of the question. Greek intonation "
            "rises at the end — no auxiliary verb like «do» is needed.",
            [
                ("Πού;", "Pú;", "Where?"),
                ("Πότε;", "Póte;", "When?"),
                ("Ποιος;", "Pios;", "Who?"),
                ("Τι;", "Ti;", "What?"),
                ("Πώς;", "Pós;", "How?"),
                ("Πόσο;", "Póso;", "How much?"),
            ],
            speak="Πού; Πότε; Ποιος; Τι; Πώς; Πόσο;",
        ),
        grammar_card(
            "Asking and answering",
            "Turn a statement into a question just by intonation, or use a "
            "question word. Answer with ναι (yes) / όχι (no), or repeat the "
            "verb.",
            [
                ("Μιλάς ελληνικά;", "Milás elliniká;", "Do you speak Greek?"),
                ("Πού μένεις;", "Pú ménis;", "Where do you live?"),
                ("Τι θέλεις;", "Ti thélis;", "What do you want?"),
            ],
            speak="Μιλάς ελληνικά; Πού μένεις;",
        ),
    ]
    q_items = [
        ("Where do you live?", "Πού μένεις;", "Pú ménis;"),
        ("What do you want?", "Τι θέλεις;", "Ti thélis;"),
        ("Do you speak Greek?", "Μιλάς ελληνικά;", "Milás elliniká;"),
        ("I don't know", "Δεν ξέρω", "Den séro"),
        ("I don't want", "Δεν θέλω", "Den thélo"),
        ("When?", "Πότε;", "Póte;"),
        ("How much?", "Πόσο;", "Póso;"),
        ("I don't understand", "Δεν καταλαβαίνω", "Den katalavéno"),
    ]
    pool_g = [gr for (_, gr, _) in q_items]
    pool_e = [en for (en, _, _) in q_items]
    vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in q_items]
    exercises = cards + drills(q_items, pool_g, pool_e)
    return {
        "id": "questions_negation", "title": "Questions & negation",
        "blurb": "Say «not» with δεν, and ask the questions that keep a conversation alive.",
        "sortOrder": 6, "level": "basic",
        "lessons": [
            {
                "title": "δεν + question words", "blurb": "Negate and ask",
                "sortOrder": 0, "minutes": 9,
                "vocab": vocab, "exercises": exercises,
            },
        ],
    }


# ============================================================ A2 grammar units

ADJ_ITEMS = [
    ("The good coffee", "Ο καλός καφές", "O kalós kafés"),
    ("The cheap price", "Η φτηνή τιμή", "I ftiné timí"),
    ("The big house", "Το μεγάλο σπίτι", "To megálo spíti"),
    ("The new book", "Το καινούριο βιβλίο", "To kenúrio vivlío"),
    ("The delicious food", "Το νόστιμο φαγητό", "To nóstico fagitó"),
    ("The expensive hotel", "Το ακριβό ξενοδοχείο", "To akrivó ksenodochío"),
    ("The small market", "Η μικρή αγορά", "I mikrí agorá"),
    ("The beautiful day", "Η ωραία μέρα", "I oría méra"),
]


def adjectives_unit():
    cards = [
        grammar_card(
            "Adjectives agree with nouns",
            "An adjective must match its noun in gender, number, and case. Most "
            "adjectives have three forms — -ος (m), -η (f), -ο (n) — like "
            "καλός / καλή / καλό (good).",
            [
                ("Καλός καφές", "Kalós kafés", "good coffee (m)"),
                ("Καλή μέρα", "Kalí méra", "good day (f)"),
                ("Καλό ταξίδι", "Kaló taxídi", "good journey (n)"),
            ],
            speak="Καλός, καλή, καλό",
        ),
        grammar_card(
            "Adjective position",
            "Adjectives usually go AFTER the noun in Greek — «ο καλός καφές» "
            "(the good coffee). The article + adjective + noun all agree.",
            [
                ("Ο καλός φίλος", "O kalós fílos", "the good friend"),
                ("Η ωραία πόλη", "I oría pólí", "the beautiful city"),
            ],
            speak="Ο καλός φίλος, η ωραία πόλη",
        ),
    ]
    pool_g = [gr for (_, gr, _) in ADJ_ITEMS]
    pool_e = [en for (en, _, _) in ADJ_ITEMS]
    vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in ADJ_ITEMS]
    exercises = cards + drills(ADJ_ITEMS, pool_g, pool_e)
    return {
        "id": "adjectives", "title": "Adjectives & agreement",
        "blurb": "Describe things — and make the adjective agree with the noun.",
        "sortOrder": 7, "level": "intermediate",
        "lessons": [
            {
                "title": "Agreement", "blurb": "-ος / -η / -ο adjectives",
                "sortOrder": 0, "minutes": 9,
                "vocab": vocab, "exercises": exercises,
            },
        ],
    }


PLURAL_ITEMS = [
    ("The friends", "Οι φίλοι", "I fíli"),
    ("The children", "Τα παιδιά", "Ta pedá"),
    ("The books", "Τα βιβλία", "Ta vivlía"),
    ("The houses", "Τα σπίτια", "Ta spítia"),
    ("The doors", "Οι πόρτες", "I pórtes"),
    ("The days", "Οι μέρες", "I méres"),
    ("The coffees", "Οι καφέδες", "I kafédes"),
    ("The waters", "Τα νερά", "Ta nerá"),
]

ACC_ITEMS = [
    ("I see the friend", "Βλέπω τον φίλο", "Vlépo ton fílo"),
    ("I want the coffee", "Θέλω τον καφέ", "Thélo ton kafé"),
    ("I read the book", "Διαβάζω το βιβλίο", "Diavázo to vivlío"),
    ("I call the woman", "Καλώ τη γυναίκα", "Kaló ti ginéka"),
    ("I eat the food", "Τρώω το φαγητό", "Tróo to fagitó"),
]


def plural_accusative_unit():
    cards = [
        grammar_card(
            "Plurals",
            "Nouns change in the plural, and so do the articles. Common "
            "patterns: -ος → -οι (m), -α/-η → -α/-ες (f), -ι/-ο/-μα → -ια/-ο/-ματα (n). "
            "Many are irregular — learn them as you meet them.",
            [
                ("Ο φίλος → Οι φίλοι", "O fílos → I fíli", "the friend → the friends"),
                ("Το παιδί → Τα παιδιά", "To pedí → Ta pedá", "the child → the children"),
                ("Η πόρτα → Οι πόρτες", "I pórta → I pórtés", "the door → the doors"),
            ],
            speak="Οι φίλοι, τα παιδιά, οι πόρτες",
        ),
        grammar_card(
            "The accusative — direct objects",
            "When a noun is the direct object of a verb, it takes the accusative. "
            "The article changes: τον (m), την/ην (f), το (n); plural τους (m), "
            "τις (f), τα (n). Most nouns just lose a final -ς in the m. singular.",
            [
                ("Βλέπω τον φίλο", "Vlépo ton fílo", "I see the friend"),
                ("Αγαπώ τη γυναίκα", "Agapó ti ginéka", "I love the woman"),
                ("Διαβάζω το βιβλίο", "Diavázo to vivlío", "I read the book"),
            ],
            speak="Βλέπω τον φίλο, αγαπώ τη γυναίκα",
        ),
    ]
    all_items = PLURAL_ITEMS + ACC_ITEMS
    pool_g = [gr for (_, gr, _) in all_items]
    pool_e = [en for (en, _, _) in all_items]
    vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in all_items]
    exercises = cards + drills(all_items, pool_g, pool_e)
    return {
        "id": "plural_accusative", "title": "Plural & accusative",
        "blurb": "Make plurals, and put things in the accusative (direct object).",
        "sortOrder": 8, "level": "intermediate",
        "lessons": [
            {
                "title": "Plurals & objects", "blurb": "-οι/-ες/-ια and τον/την/το",
                "sortOrder": 0, "minutes": 10,
                "vocab": vocab, "exercises": exercises,
            },
        ],
    }


# --------------------------------------------------- reused vocabulary units

AROUND_TOWN = [
    ("Places", [
        ("The square", "Η πλατεία", "I platía"),
        ("The street", "Ο δρόμος", "O drómos"),
        ("The station", "Ο σταθμός", "O stathmós"),
        ("The market", "Η αγορά", "I agorá"),
        ("The pharmacy", "Το φαρμακείο", "To farmakeío"),
        ("The restaurant", "Το εστιατόριο", "To estiatorío"),
        ("The museum", "Το μουσείο", "To mouseío"),
        ("The hotel", "Το ξενοδοχείο", "To ksenodochío"),
    ]),
    ("Directions", [
        ("How do I get to…?", "Πώς πάω σε…;", "Pós páo se…;"),
        ("Turn left", "Γυρίστε αριστερά", "Giríte aristerá"),
        ("Turn right", "Γυρίστε δεξιά", "Giríte dexioná"),
        ("Straight ahead", "Ευθεία μπροστά", "Efthiá brostá"),
        ("It's far", "Είναι μακριά", "Íne makriá"),
        ("It's close", "Είναι κοντά", "Íne kondá"),
        ("Where is the station?", "Πού είναι ο σταθμός;", "Pu íne o stathmós;"),
    ]),
    ("Transport", [
        ("The bus", "Το λεωφορείο", "To leoforío"),
        ("The metro", "Το μετρό", "To metró"),
        ("The taxi", "Το ταξί", "To taxisí"),
        ("The train", "Το τρένο", "To tréno"),
        ("One ticket", "Ένα εισιτήριο", "Éna isitírio"),
        ("I go by bus", "Πάω με λεωφορείο", "Páo me leoforío"),
    ]),
]


def around_town_unit():
    pool_g = [gr for _, items in AROUND_TOWN for (_, gr, _) in items]
    pool_e = [en for _, items in AROUND_TOWN for (en, _, _) in items]
    lessons = []
    for order, (cat, items) in enumerate(AROUND_TOWN):
        vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in items]
        lessons.append({
            "title": cat, "blurb": f"{len(items)} phrases",
            "sortOrder": order, "minutes": 8,
            "vocab": vocab, "exercises": drills(items, pool_g, pool_e),
        })
    return {
        "id": "around_town", "title": "Around town",
        "blurb": "Places, directions and transport — get anywhere in Greek.",
        "sortOrder": 9, "level": "intermediate", "lessons": lessons,
    }


FOOD_SHOPPING = [
    ("At the taverna", [
        ("I'm hungry", "Πεινάω", "Pináo"),
        ("I'm thirsty", "Διψάω", "Dipsáo"),
        ("What do you recommend?", "Τι προτείνετε;", "Ti protínete;"),
        ("I would like a coffee", "Θα ήθελα έναν καφέ", "Tha íthela énan kafé"),
        ("A table for two", "Ένα τραπέζι για δύο", "Éna trapézi gia dúo"),
        ("It's very delicious", "Είναι πολύ νόστιμο", "Íne polí nóstico"),
    ]),
    ("Shopping", [
        ("The price", "Η τιμή", "I timí"),
        ("Cheap", "Φτηνό", "Ftinó"),
        ("Expensive", "Ακριβό", "Akrivó"),
        ("I'm just looking", "Απλώς ψάχνω", "Aplós psáchno"),
        ("A kilo of apples", "Ένα κιλό μήλα", "Éna kiló míla"),
        ("I would like half", "Θα ήθελα μισό", "Tha íthela misó"),
    ]),
]


def food_shopping_unit():
    pool_g = [gr for _, items in FOOD_SHOPPING for (_, gr, _) in items]
    pool_e = [en for _, items in FOOD_SHOPPING for (en, _, _) in items]
    lessons = []
    for order, (cat, items) in enumerate(FOOD_SHOPPING):
        vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in items]
        lessons.append({
            "title": cat, "blurb": f"{len(items)} phrases",
            "sortOrder": order, "minutes": 8,
            "vocab": vocab, "exercises": drills(items, pool_g, pool_e),
        })
    return {
        "id": "food_shopping", "title": "Food & shopping",
        "blurb": "Order, shop, and haggle — plus «θα ήθελα» to be polite.",
        "sortOrder": 10, "level": "intermediate", "lessons": lessons,
    }


FUTURE_ITEMS = [
    ("I will go tomorrow", "Θα πάω αύριο", "Tha páo avrio"),
    ("I will call you", "Θα σε πάρω τηλέφωνο", "Tha se páro tiréfono"),
    ("It will rain", "Θα βρέξει", "Tha vréksi"),
    ("I will be there", "Θα είμαι εκεί", "Tha íme ekeí"),
    ("We will eat", "Θα φάμε", "Tha fáme"),
    ("I will study", "Θα σπουδάσω", "Tha spudáso"),
    ("She will come", "Θα έρθει", "Tha érthi"),
    ("They will work", "Θα δουλέψουν", "Tha duliépsun"),
]


def future_tha_unit():
    cards = [
        grammar_card(
            "The future with «θα»",
            "The future is easy: «θα» + the verb. It never changes for person — "
            "θα works for I, you, he, we, they. «Θα πάω» = I will go.",
            [
                ("Θα πάω", "Tha páo", "I will go"),
                ("Θα φας", "Tha fas", "you will eat"),
                ("Θα δούμε", "Tha doúme", "we will see"),
            ],
            speak="Θα πάω, θα φας, θα δούμε",
        ),
        grammar_card(
            "Talking about plans",
            "Use «θα» for intentions and predictions. Add time markers like "
            "αύριο (tomorrow), αύριο το πρωί (tomorrow morning), σύντομα (soon).",
            [
                ("Αύριο θα εργαστώ", "Avrio tha ergasló", "Tomorrow I will work"),
                ("Σύντομα θα έρθω", "Sýntoma tha érthu", "Soon I will come"),
            ],
            speak="Αύριο θα εργαστώ",
        ),
    ]
    pool_g = [gr for (_, gr, _) in FUTURE_ITEMS]
    pool_e = [en for (en, _, _) in FUTURE_ITEMS]
    vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in FUTURE_ITEMS]
    exercises = cards + drills(FUTURE_ITEMS, pool_g, pool_e)
    return {
        "id": "future_tha", "title": "The future «θα»",
        "blurb": "Talk about tomorrow — «θα» + verb, one word for every person.",
        "sortOrder": 11, "level": "intermediate",
        "lessons": [
            {
                "title": "Future plans", "blurb": "θα + verb",
                "sortOrder": 0, "minutes": 9,
                "vocab": vocab, "exercises": exercises,
            },
        ],
    }


PAST_ITEMS = [
    ("Yesterday I went", "Χθες πήγα", "Htes piga"),
    ("I saw a friend", "Είδα έναν φίλο", "Ída énan fílo"),
    ("We ate out", "Φάγαμε έξω", "Fágame éxo"),
    ("I bought a gift", "Αγόρασα ένα δώρο", "Agórsa éna doro"),
    ("It was beautiful", "Ήταν όμορφο", "Ítan ómorfo"),
    ("I spoke", "Μίλησα", "Mílisa"),
    ("I worked", "Δούλεψα", "Dúlepsa"),
    ("I came", "Ήρθα", "Irtha"),
]


def past_aorist_unit():
    cards = [
        grammar_card(
            "The simple past (aorist)",
            "The aorist is the tense you actually use to talk about the past — "
            "a completed action. For regular -άω/-ώ verbs it's built on the "
            "aorist stem: μίλησα (I spoke), δούλεψα (I worked).",
            [
                ("Μίλησα", "Mílisa", "I spoke"),
                ("Δούλεψα", "Dúlepsa", "I worked"),
                ("Είδα", "Ída", "I saw"),
            ],
            speak="Μίλησα, δούλεψα, είδα",
        ),
        grammar_card(
            "Common irregular aorists",
            "Some very common verbs have irregular aorists — learn these few "
            "by heart, because you'll use them every day.",
            [
                ("Πήγα", "Piga", "I went (πάω)"),
                ("Ήρθα", "Irtha", "I came (έρχομαι)"),
                ("Είδα", "Ida", "I saw (βλέπω)"),
                ("Είπα", "Eipa", "I said (λέω)"),
                ("Ήμουν", "Imun", "I was (είμαι)"),
            ],
            speak="Πήγα, ήρθα, είδα, είπα",
        ),
        grammar_card(
            "Time markers for the past",
            "Anchor your past tense with time words: χθες (yesterday), "
            "προχθές (the day before), περασμένη βδομάδα (last week), "
            "πέρσι (last year).",
            [
                ("Χθες πήγα στη θάλασσα", "Htes piga stin thálassa", "Yesterday I went to the sea"),
                ("Πέρσι ταξίδεψα", "Pérsi taxidépsa", "Last year I traveled"),
            ],
            speak="Χθες πήγα στη θάλασσα",
        ),
    ]
    pool_g = [gr for (_, gr, _) in PAST_ITEMS]
    pool_e = [en for (en, _, _) in PAST_ITEMS]
    vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in PAST_ITEMS]
    exercises = cards + drills(PAST_ITEMS, pool_g, pool_e)
    return {
        "id": "past_aorist", "title": "The past (aorist)",
        "blurb": "Talk about what you did — the simple past you'll use daily.",
        "sortOrder": 12, "level": "intermediate",
        "lessons": [
            {
                "title": "Simple past", "blurb": "Aorist + irregulars + time words",
                "sortOrder": 0, "minutes": 10,
                "vocab": vocab, "exercises": exercises,
            },
        ],
    }


# ============================================================ B1 grammar units

IMPERFECT_ITEMS = [
    ("I was speaking", "Μίλαγα", "Milaga"),
    ("I was working", "Δούλευα", "Duleva"),
    ("I was living", "Έμενα", "Émena"),
    ("I was eating", "Έτρωγα", "Etroga"),
    ("While I was reading", "Ενώ διάβαζα", "Enó diavaza"),
    ("I used to go", "Πήγαινα", "Pigena"),
]


def imperfect_aspect_unit():
    cards = [
        grammar_card(
            "The imperfect — «was -ing»",
            "The imperfect describes ongoing or repeated past actions — «I was "
            "speaking», «I used to go». Built on the aorist stem minus the "
            "past ending, plus -αγα/-ηγα: μίλαγα, έμενα, έτρωγα.",
            [
                ("Μίλαγα", "Milaga", "I was speaking"),
                ("Έμενα", "Émena", "I was living / used to live"),
                ("Έτρωγα", "Etroga", "I was eating"),
            ],
            speak="Μίλαγα, έμενα, έτρωγα",
        ),
        grammar_card(
            "Aspect: aorist vs imperfect",
            "Greek cares about ASPECT, not just time. The aorist sees an "
            "action as a complete event (έφαγα = I ate); the imperfect sees "
            "it as ongoing or habitual (έτρωγα = I was eating). Pick the "
            "aspect that matches your story.",
            [
                ("Χθες έφαγα γρήγορα", "Htes éfaga grígora", "Yesterday I ate quickly (one event)"),
                ("Χθες έτρωγα όταν ήρθε", "Htes etroga ótan írthe", "Yesterday I was eating when he came"),
            ],
            speak="Έφαγα, έτρωγα",
        ),
    ]
    pool_g = [gr for (_, gr, _) in IMPERFECT_ITEMS]
    pool_e = [en for (en, _, _) in IMPERFECT_ITEMS]
    vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in IMPERFECT_ITEMS]
    exercises = cards + drills(IMPERFECT_ITEMS, pool_g, pool_e)
    return {
        "id": "imperfect_aspect", "title": "Imperfect & aspect",
        "blurb": "«Was -ing» and the aorist-vs-imperfect distinction that makes Greek flow.",
        "sortOrder": 13, "level": "advanced",
        "lessons": [
            {
                "title": "Ongoing past", "blurb": "Imperfect + aspect",
                "sortOrder": 0, "minutes": 10,
                "vocab": vocab, "exercises": exercises,
            },
        ],
    }


MODAL_ITEMS = [
    ("I want to go", "Θέλω να πάω", "Thélo na páo"),
    ("I must study", "Πρέπει να σπουδάσω", "Prépi na spudáso"),
    ("I can help", "Μπορώ να βοηθήσω", "Boró na voithíso"),
    ("I would like to speak", "Θα ήθελα να μιλήσω", "Tha íthela na milíso"),
    ("Do you want to come?", "Θέλεις να έρθεις;", "Thélis na érthis;"),
    ("I can't", "Δεν μπορώ", "Den boró"),
]


def subjunctive_modals_unit():
    cards = [
        grammar_card(
            "«Να» + subjunctive",
            "After θέλω, πρέπει, μπορώ, and similar verbs, the second verb "
            "goes into the subjunctive introduced by «να». It uses the aorist "
            "stem: θέλω να πάω (I want to go), πρέπει να δω (I must see).",
            [
                ("Θέλω να πάω", "Thélo na páo", "I want to go"),
                ("Πρέπει να φύγω", "Prépi na fýgo", "I must leave"),
                ("Μπορώ να έρθω", "Boró na érthu", "I can come"),
            ],
            speak="Θέλω να πάω, πρέπει να φύγω",
        ),
        grammar_card(
            "Modals of ability & necessity",
            "Three modals cover most needs: θέλω (to want), πρέπει (must), "
            "μπορώ (can / be able). Each is followed by να + verb.",
            [
                ("Θέλω να μάθω", "Thélo na máthu", "I want to learn"),
                ("Πρέπει να δουλεύω", "Prépi na duliévo", "I must work"),
                ("Δεν μπορώ να έρθω", "Den boró na érthu", "I can't come"),
            ],
            speak="Θέλω να μάθω, πρέπει να φύγω",
        ),
    ]
    pool_g = [gr for (_, gr, _) in MODAL_ITEMS]
    pool_e = [en for (en, _, _) in MODAL_ITEMS]
    vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in MODAL_ITEMS]
    exercises = cards + drills(MODAL_ITEMS, pool_g, pool_e)
    return {
        "id": "subjunctive_modals", "title": "«Να» & modals",
        "blurb": "Want, must, can — the subjunctive «να» that unlocks real speech.",
        "sortOrder": 14, "level": "advanced",
        "lessons": [
            {
                "title": "Subjunctive", "blurb": "να + modals",
                "sortOrder": 0, "minutes": 10,
                "vocab": vocab, "exercises": exercises,
            },
        ],
    }


GENITIVE_ITEMS = [
    ("The friend's book", "Το βιβλίο του φίλου", "To vivlío tu fílu"),
    ("The city's market", "Η αγορά της πόλης", "I agorá tis pólis"),
    ("The house of my friend", "Το σπίτι του φίλου μου", "To spíti tu fílu mu"),
    ("The price of the coffee", "Η τιμή του καφέ", "I timí tu kafé"),
    ("The name of the hotel", "Το όνομα του ξενοδοχείου", "To ónoma tu ksenodochío"),
    ("A cup of coffee", "Ένας καφές", "Énas kafés"),
]


def genitive_possession_unit():
    cards = [
        grammar_card(
            "The genitive — possession",
            "The genitive shows possession or «of». For nouns: του (m), της "
            "(f), του (n) before the possessed thing, and the possessor takes "
            "the genitive: ο φίλος → του φίλου (of the friend).",
            [
                ("Το βιβλίο του φίλου", "To vivlío tu fílu", "the friend's book"),
                ("Η πόρτα του σπιτιού", "I pórta tu spitiú", "the door of the house"),
            ],
            speak="Το βιβλίο του φίλου",
        ),
        grammar_card(
            "Possessive pronouns",
            "«My / your / his…» attach to the possessed noun: ο φίλος μου (my "
            "friend), η δουλειά σου (your work), το σπίτι του (his house). "
            "Note the possessive comes AFTER the noun.",
            [
                ("Ο φίλος μου", "O fílos mu", "my friend"),
                ("Η δουλειά σου", "I duliá su", "your work"),
                ("Το σπίτι του", "To spíti tu", "his / her house"),
                ("Τα παιδιά μας", "Ta pedá mas", "our children"),
            ],
            speak="Ο φίλος μου, η δουλειά σου, το σπίτι του",
        ),
    ]
    pool_g = [gr for (_, gr, _) in GENITIVE_ITEMS]
    pool_e = [en for (en, _, _) in GENITIVE_ITEMS]
    vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in GENITIVE_ITEMS]
    exercises = cards + drills(GENITIVE_ITEMS, pool_g, pool_e)
    return {
        "id": "genitive_possession", "title": "Genitive & possession",
        "blurb": "Say «of» and «my / your / his» — the genitive case.",
        "sortOrder": 15, "level": "advanced",
        "lessons": [
            {
                "title": "Possession", "blurb": "Genitive + possessives",
                "sortOrder": 0, "minutes": 10,
                "vocab": vocab, "exercises": exercises,
            },
        ],
    }


OPINIONS_FORMAL = [
    ("Opinions", [
        ("I think that…", "Νομίζω ότι…", "Nomízo óti…"),
        ("In my opinion", "Στην γνώμη μου", "Stin gnómi mu"),
        ("I agree with you", "Συμφωνώ μαζί σου", "Simfónó mázi su"),
        ("I don't agree", "Δεν συμφωνώ", "Den simfónó"),
        ("It depends", "Εξαρτάται", "Exartáte"),
        ("That's true", "Είναι αλήθεια", "Íne alíthia"),
    ]),
    ("Formal register", [
        ("Good day", "Καλή σας μέρα", "Kalí sas méra"),
        ("How may I help you?", "Πώς μπορώ να βοηθήσω;", "Pós boró na voithíso;"),
        ("I would like to speak with…", "Θα ήθελα να μιλήσω με…", "Tha íthela na milíso me…"),
        ("Thank you very much", "Σας ευχαριστώ πολύ", "Sas efharistó polí"),
        ("Please, sir or madam", "Παρακαλώ, κύριε ή κυρία", "Parakaló, kírie í kiría"),
    ]),
    ("Useful connectors", [
        ("Because", "Επειδή", "Epidí"),
        ("However", "Όμως", "Ómós"),
        ("For example", "Για παράδειγμα", "Ya parádeigma"),
        ("In conclusion", "Συμπερασματικά", "Simperasmatiká"),
    ]),
]


def opinions_formal_unit():
    pool_g = [gr for _, items in OPINIONS_FORMAL for (_, gr, _) in items]
    pool_e = [en for _, items in OPINIONS_FORMAL for (en, _, _) in items]
    lessons = []
    for order, (cat, items) in enumerate(OPINIONS_FORMAL):
        vocab = [{"greek": gr, "translit": tr, "english": en} for (en, gr, tr) in items]
        lessons.append({
            "title": cat, "blurb": f"{len(items)} phrases",
            "sortOrder": order, "minutes": 7,
            "vocab": vocab, "exercises": drills(items, pool_g, pool_e),
        })
    return {
        "id": "opinions_formal", "title": "Opinions & formal Greek",
        "blurb": "Express views, agree, disagree, and switch to formal register.",
        "sortOrder": 16, "level": "advanced", "lessons": lessons,
    }


# --------------------------------------------------------------- validation

_GREEK_RE = re.compile(r"[\u0370-\u03FF\u1F00-\u1FFF]")
_ASCII_LETTER_RE = re.compile(r"[A-Za-z]")
# Stray scripts that must never appear (Cyrillic, CJK, kana) — safety net for typos.
_STRAY_RE = re.compile(r"[\u0400-\u04FF\u4E00-\u9FFF\u3040-\u30FF\u0530-\u05FF]")
_ALLOWED_KINDS = {"letter_to_sound", "sound_to_letter", "en_to_el",
                  "el_to_en", "listening", "speaking", "grammar"}
_ALLOWED_LEVELS = {"basic", "intermediate", "advanced"}
# Kinds where `choices` are answer options (so `answer` must be among them).
_MC_KINDS = {"letter_to_sound", "sound_to_letter", "en_to_el", "el_to_en", "listening"}


def validate(content):
    """Fail loudly on cross-contaminated Greek/translit text or bad exercises."""
    errors = []
    # Global stray-script scan: nothing outside Greek/Latin should slip in.
    blob = json.dumps(content, ensure_ascii=False)
    stray = sorted(set(_STRAY_RE.findall(blob)))
    if stray:
        errors.append(f"stray non-Greek/Latin scripts in content: {stray!r}")
    for u in content["units"]:
        if u.get("level") not in _ALLOWED_LEVELS:
            errors.append(f"unit {u['id']!r}: bad level {u.get('level')!r}")
        for l in u["lessons"]:
            where = f"{u['id']}/{l['title']}"
            for v in l["vocab"]:
                if _ASCII_LETTER_RE.search(v["greek"]):
                    errors.append(f"{where}: latin letters in greek {v['greek']!r}")
                if _GREEK_RE.search(v["translit"]):
                    errors.append(f"{where}: greek in translit {v['translit']!r}")
                if _GREEK_RE.search(v["english"]):
                    errors.append(f"{where}: greek in english {v['english']!r}")
            for ex in l["exercises"]:
                if ex["kind"] not in _ALLOWED_KINDS:
                    errors.append(f"{where}: disallowed exercise kind {ex['kind']!r}")
                # Grammar cards carry examples in `choices` with answer="", and
                # speaking cards carry the target in `answer` with no choices —
                # only true multiple-choice kinds must have answer among choices.
                if ex["kind"] in _MC_KINDS and ex["choices"] and ex["answer"] not in ex["choices"]:
                    errors.append(f"{where}: answer not among choices {ex['answer']!r}")
    return errors


def main():
    content = {
        "version": 4,
        "units": [
            # ---- Basic (A1): foundations ----
            alphabet_unit(),
            first_words_unit(),
            numbers_politeness_unit(),
            gender_articles_unit(),
            to_be_to_have_unit(),
            present_tense_unit(),
            questions_negation_unit(),
            # ---- Intermediate (A2): building sentences ----
            adjectives_unit(),
            plural_accusative_unit(),
            around_town_unit(),
            food_shopping_unit(),
            future_tha_unit(),
            past_aorist_unit(),
            # ---- Advanced (B1): speaking fluently ----
            imperfect_aspect_unit(),
            subjunctive_modals_unit(),
            genitive_possession_unit(),
            opinions_formal_unit(),
        ],
    }
    errors = validate(content)
    if errors:
        for e in errors:
            print("VALIDATION ERROR:", e)
        raise SystemExit(1)

    out = os.path.normpath(os.path.join(
        os.path.dirname(__file__), "..",
        "app-src", "app", "src", "main", "res", "raw", "lessons.json",
    ))
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8") as f:
        json.dump(content, f, ensure_ascii=False, indent=2)
        f.write("\n")

    n_units = len(content["units"])
    n_lessons = sum(len(u["lessons"]) for u in content["units"])
    n_vocab = sum(len(l["vocab"]) for u in content["units"] for l in u["lessons"])
    n_ex = sum(len(l["exercises"]) for u in content["units"] for l in u["lessons"])
    n_grammar = sum(1 for u in content["units"] for l in u["lessons"]
                    for ex in l["exercises"] if ex["kind"] == "grammar")
    n_practice = sum(1 for u in content["units"] for l in u["lessons"] if l.get("practice"))
    print(f"wrote {out}")
    print(f"  units={n_units} lessons={n_lessons} vocab={n_vocab} "
          f"exercises={n_ex} grammar_cards={n_grammar} practice_lessons={n_practice}")
    for lvl in ("basic", "intermediate", "advanced"):
        us = [u["id"] for u in content["units"] if u["level"] == lvl]
        print(f"  {lvl}: {', '.join(us)}")


if __name__ == "__main__":
    main()