#!/usr/bin/env python3
"""
Generate scenarios.json — the curated, branching Greek dialogues that power the
Speak-screen conversation with Yiayia (guided-with-branches design).

This is authored content, NOT generated Greek: every Yiayia line is hand-written
so it stays natural + correct (the reason we chose a scenario partner over an
on-device LLM). The app parses this with a keyword-branching engine:

    learner speaks -> whisper STT (Greek)  |  learner speaks English -> Opus-MT
    -> the text is matched against the current node's `corrections` then its
    `branches` (substring, accent-insensitive) -> Yiayia's next node is spoken
    (TTS) + shown, and so on.

Re-run after editing the content below:

    python3 ml/make_scenario_content.py

Output: app-src/app/src/main/res/raw/scenarios.json (parsed by the app).
Schema (mirrored by dialogue/ScenarioRepo.kt):
  node.el        Yiayia's Greek line (spoken + shown) — must be pure Greek
  node.en        English gloss (shown when translations are on)
  node.translit  romanisation (shown when transliteration is on)
  node.hint      optional English coaching cue for the learner
  node.branches  [{match:[keywords], go:nodeId}]  first match wins
  node.default   nodeId when nothing matches (usually a helpful re-prompt)
  node.corrections [{if:[keywords], el, en, retry:nodeId}] checked BEFORE branches
  node.end       true -> conversation complete (Yiayia wraps up)
"""
import json
import os
import re
import sys


def N(el, en, translit="", hint="", branches=None, default=None,
      corrections=None, end=False):
    """Build one scenario node."""
    return {
        "el": el,
        "en": en,
        "translit": translit,
        "hint": hint,
        "branches": branches or [],
        "default": default,
        "corrections": corrections or [],
        "end": end,
    }


def B(match, go):
    return {"match": list(match), "go": go}


def C(ifkw, el, en, retry, translit="", hint=""):
    return {"if": list(ifkw), "el": el, "en": en, "translit": translit,
            "hint": hint, "retry": retry}


# ---------------------------------------------------------------------------
# 1. CAFÉ — order a drink, a little small talk, wrap up.  (basic)
# ---------------------------------------------------------------------------
def cafe():
    return {
        "id": "cafe",
        "title": "Στο καφέ",
        "titleEn": "At the café",
        "blurb": "Order a drink and make a little small talk",
        "level": "basic",
        "startNode": "greet",
        "nodes": {
            "greet": N(
                el="Καλημέρα σου! Καλώς όρισες. Τι θα ήθελες να πιεις;",
                en="Good morning! Welcome. What would you like to drink?",
                translit="Kaliméra sou! Kalós oríses. Ti tha ítheles na pies?",
                hint="Say what you'd like — e.g. «Έναν καφέ, παρακαλώ.»",
                branches=[
                    B(["καφέ", "kafé", "coffee"], "coffee"),
                    B(["τσάι", "tsai", "tea"], "tea"),
                    B(["νερό", "neró", "water"], "water"),
                ],
                default="help",
                corrections=[
                    C(["θέλω καφέ"],
                      "Στο καφέ λέμε: «Έναν καφέ, παρακαλώ.»",
                      "At the café we say: «Énan kafé, parakaló.»",
                      retry="greet"),
                ],
            ),
            "coffee": N(
                el="Έναν ελληνικό καφέ, τι ωραία! Να 'σαι καλά. Θέλεις και κάτι γλυκό μαζί;",
                en="A Greek coffee, how nice! Would you like something sweet with it?",
                translit="Énan ellinikó kafé, ti omórfa! Na 'sai kalá. Théles kai kati glykó mazí?",
                hint="Answer yes or no — «Ναι, ευχαριστώ.» or «Όχι, ευχαριστώ.»",
                branches=[
                    B(["γλυκό", "glykó", "ναι", "yes"], "sweet"),
                    B(["όχι", "ochi", "δεν", "den"], "day"),
                ],
                default="day",
            ),
            "tea": N(
                el="Ένα φρέσκο τσάι, τι ωραία! Να 'σαι καλά.",
                en="A fresh tea, how nice! Bless you.",
                translit="Éna frésko tsai, ti omórfa! Na 'sai kalá.",
                hint="Yiayia asks how your day is going next.",
                default="day",
            ),
            "water": N(
                el="Ένα νερό, με χαρά! Μένεις κοντά;",
                en="A water, with pleasure! Do you live nearby?",
                translit="Éna neró, me hará! Meneis kontá?",
                hint="Answer — «Ναι, μένω κοντά.» or «Όχι, είμαι τουρίστας.»",
                branches=[
                    B(["ναι", "yes", "μένω", "melo"], "near"),
                    B(["όχι", "ochi", "τουρίστα", "turista"], "tourist"),
                ],
                default="day",
            ),
            "sweet": N(
                el="Τι ωραίο! Είναι γλυκό μαζί με τον καφέ σου.",
                en="How lovely! A sweet with your coffee.",
                translit="Ti omórfo! Íne glykó mazí me ton kafé sou.",
                hint="Yiayia asks how your day is going next.",
                default="day",
            ),
            "day": N(
                el="Πώς περνάει η μέρα σου;",
                en="How is your day going?",
                translit="Pós pernáei i míra sou?",
                hint="Say how it is — «Καλή, ευχαριστώ.» or «Κούραση.»",
                branches=[
                    B(["καλή", "kali", "καλά", "kala"], "day_good"),
                    B(["κούραση", "kourasi", "κούρασ", "kouras"], "day_tired"),
                ],
                default="day_good",
            ),
            "day_good": N(
                el="Πολύ καλά! Χαιρόμαι που σε βλέπω.",
                en="Very good! I'm glad to see you.",
                translit="Poly kalá! Hairómai pou se vlépo.",
                hint="Wrap up politely — «Τα λέμε!»",
                default="bye",
            ),
            "day_tired": N(
                el="Κούραση; Κατάλαβα. Ένα ζεστό τσάι βοηθάει.",
                en="Tired? I understand. A hot tea helps.",
                translit="Koúrasi? Katalava. Éna zestó tsai vitháei.",
                hint="Yiayia wraps up next.",
                default="bye",
            ),
            "near": N(
                el="Τι ωραίο! Λοιπόν, γείτονας. Πόσο καιρό μένεις εδώ;",
                en="How nice! A neighbor then. How long have you lived here?",
                translit="Ti omórfo! Loipón yítonas. Póso keiró meneis edó;",
                hint="Answer — «Πολύ καιρό.» or «Λίγο καιρό.»",
                branches=[
                    B(["πολύ", "poly"], "bye"),
                    B(["λίγο", "ligo"], "bye"),
                ],
                default="bye",
            ),
            "tourist": N(
                el="Αχ, τουρίστα! Λοιπόν είναι εντάξει. Δες την αγορά δεξιά.",
                en="Ah, a tourist! Then it's fine. See the market to the right.",
                translit="A, turída! Loipón íne endáxi. Des ti agorá dexiá.",
                hint="Say thanks — «Ευχαριστώ πολύ!»",
                default="bye",
            ),
            "help": N(
                el="Μη βιάζεσαι. Πες μου μόνο: καφέ, τσάι, ή νερό;",
                en="No rush. Just tell me: coffee, tea, or water?",
                translit="Miaziázesai. Pes mou móno: kafé, tsai, i neró?",
                hint="Pick one: «καφέ», «τσάι», or «νερό».",
                branches=[
                    B(["καφέ", "kafé"], "coffee"),
                    B(["τσάι", "tsai"], "tea"),
                    B(["νερό", "neró"], "water"),
                ],
                default="bye",
            ),
            "bye": N(
                el="Σ'ευχαριστώ που ήρθες! Θέλεις τον λογαριασμό;",
                en="Thank you for coming! Would you like the bill?",
                translit="Se efharistó pou írthes! Théles ton logariasmó?",
                hint="Ask for the bill or say goodbye — «Τον λογαριασμό» / «Τα λέμε!»",
                branches=[
                    B(["λογαριασμ", "logariasm"], "bill"),
                    B(["τα λέμε", "sta léme", "αντίο", "antío"], "end"),
                ],
                default="end",
            ),
            "bill": N(
                el="Ορίστε, είσαι εδώ. Καλή σου μέρα!",
                en="Here you are. Have a good day!",
                translit="Oríte, íse edó. Kalí sou míra!",
                end=True,
            ),
            "end": N(
                el="Τα λέμε! Αν ήρθες ξανά, θα σε περιμένω. Αντίο!",
                en="See you! If you come again, I'll be waiting. Goodbye!",
                translit="Ta léme! An írthes kaná, tha se periméno. Antío!",
                end=True,
            ),
        },
    }


# ---------------------------------------------------------------------------
# 2. MARKET — buy produce, ask the price.  (basic)
# ---------------------------------------------------------------------------
def market():
    return {
        "id": "market",
        "title": "Στην αγορά",
        "titleEn": "At the market",
        "blurb": "Buy some produce and ask the price",
        "level": "basic",
        "startNode": "greet",
        "nodes": {
            "greet": N(
                el="Καλημέρα! Τι θέλεις σήμερα;",
                en="Good morning! What would you like today?",
                translit="Kaliméra! Ti théles símera?",
                hint="Ask for something — «Ντομάτες, παρακαλώ.»",
                branches=[
                    B(["ντομάτε", "ntomate", "tomate"], "tomatoes"),
                    B(["πατάτε", "patate", "potate"], "potatoes"),
                    B(["τυρί", "tyri", "tyrí"], "cheese"),
                ],
                default="help",
            ),
            "tomatoes": N(
                el="Ντομάτες, τι ωραία! Έχουμε φρέσκες σήμερα. Πόσα κιλά;",
                en="Tomatoes, how nice! We have fresh ones today. How many kilos?",
                translit="Ntomátes, ti omórfa! Éhoume frékes símera. Póra kilá?",
                hint="Say a number — «Ένα κιλό» or «Δύο κιλά.»",
                branches=[
                    B(["ένα", "ena"], "one"),
                    B(["δύο", "dio"], "two"),
                ],
                default="one",
            ),
            "potatoes": N(
                el="Πατάτες, κλασικό! Έχουμε και γλυκές πατάτες. Θέλεις;",
                en="Potatoes, a classic! We have sweet ones too. Would you like some?",
                translit="Patátes, klasikó! Éhoume kai glykes patátes. Théles?",
                hint="Answer — «Ναι, δώσε μου ένα κιλό.» or «Όχι, ευχαριστώ.»",
                branches=[
                    B(["ναι", "yes"], "one"),
                    B(["όχι", "ochi"], "price"),
                ],
                default="price",
            ),
            "cheese": N(
                el="Τυρί, εντάξει! Έχουμε φέτα σήμερα. Θέλεις να δοκιμάσεις;",
                en="Cheese, alright! We have feta today. Would you like to try some?",
                translit="Tirí, endáxi! Éhoume féta símera. Théles na dokimáseis?",
                hint="Answer — «Ναι, παρακαλώ.» or «Όχι, ευχαριστώ.»",
                branches=[
                    B(["ναι", "yes"], "one"),
                    B(["όχι", "ochi"], "price"),
                ],
                default="price",
            ),
            "one": N(
                el="Ένα κιλό, ορίστε. Άλλο κάτι;",
                en="One kilo, here you are. Anything else?",
                translit="Éna kiló, oríte. Alo kati?",
                hint="Say yes or no — «Ναι, τυρί.» or «Όχι, ευχαριστώ.»",
                branches=[
                    B(["τυρί", "tyri"], "cheese"),
                    B(["όχι", "ochi", "δεν", "den"], "price"),
                ],
                default="price",
            ),
            "two": N(
                el="Δύο κιλά, υπέροχα! Ορίστε. Θέλεις και κάτι άλλο;",
                en="Two kilos, wonderful! Here you are. Would you like anything else?",
                translit="Dío kilá, ipéroha! Oríte. Théles kai kati alo?",
                hint="Say yes or no — «Ναι» or «Όχι, ευχαριστώ.»",
                branches=[
                    B(["ναι", "yes"], "one"),
                    B(["όχι", "ochi", "δεν", "den"], "price"),
                ],
                default="price",
            ),
            "price": N(
                el="Σύνολο: δώδεκα ευρώ. Θέλεις απόδειξη;",
                en="Total: twelve euros. Would you like a receipt?",
                translit="Sýnolo: dódheka evró. Théles apódexi?",
                hint="Ask or refuse — «Ναι, παρακαλώ.» or «Όχι, ευχαριστώ.»",
                branches=[
                    B(["ναι", "yes"], "thanks"),
                    B(["όχι", "ochi"], "thanks"),
                ],
                default="thanks",
            ),
            "thanks": N(
                el="Ορίστε. Σ'ευχαριστώ! Την επόμενη φορά.",
                en="Here you are. Thank you! Until next time.",
                translit="Oríte. Se efharistó! Ti epómeni forá.",
                hint="Say goodbye — «Αντίο!» or «Τα λέμε!»",
                branches=[
                    B(["αντίο", "antío", "τα λέμε", "sta léme"], "end"),
                ],
                default="end",
            ),
            "help": N(
                el="Πες μου μόνο τι θέλεις: ντομάτες, πατάτες, ή τυρί;",
                en="Just tell me what you want: tomatoes, potatoes, or cheese?",
                translit="Pes mou móno ti théles: ntomátes, patátes, i tirí?",
                hint="Pick one: «ντομάτες», «πατάτες», or «τυρί».",
                branches=[
                    B(["ντομάτε", "ntomate"], "tomatoes"),
                    B(["πατάτε", "patate"], "potatoes"),
                    B(["τυρί", "tyri"], "cheese"),
                ],
                default="thanks",
            ),
            "end": N(
                el="Τα λέμε! Καλή σου μέρα!",
                en="See you! Have a good day!",
                translit="Ta léme! Kalí sou míra!",
                end=True,
            ),
        },
    }


# ---------------------------------------------------------------------------
# 3. MEETING A FRIEND — greet, ask how they are, catch up.  (basic)
# ---------------------------------------------------------------------------
def friend():
    return {
        "id": "friend",
        "title": "Με ένα φίλο",
        "titleEn": "Meeting a friend",
        "blurb": "Greet a friend and catch up",
        "level": "basic",
        "startNode": "greet",
        "nodes": {
            "greet": N(
                el="Γεια σου! Πόσο καιρό! Πώς είσαι;",
                en="Hey! It's been ages! How are you?",
                translit="Ya su! Póso keró! Pós íse?",
                hint="Say how you are — «Είμαι καλά, εσύ;»",
                branches=[
                    B(["καλά", "kala", "καλή", "kali"], "good"),
                    B(["κούραση", "kourasi", "κούρασ", "kouras"], "tired"),
                ],
                default="good",
                corrections=[
                    C(["είμαι καλός"],
                      "Λένε «Είμαι καλά» — όχι «είμαι καλός» εδώ!",
                      "We say «Eímai kalá» — not «eímai kalós» here!",
                      retry="greet"),
                ],
            ),
            "good": N(
                el="Τι ωραίο που είσαι καλά! Τι καινούργιο;",
                en="So glad you're well! What's new?",
                translit="Ti omórfo pou íse kalá! Ti kenúrgio?",
                hint="Tell me something — «Δουλεύω» or «Σπούδάζω.»",
                branches=[
                    B(["δουλεύω", "dulevo", "δουλειά", "duleiá"], "work"),
                    B(["σπούδάζω", "spudazo", "σχολείο", "scholio"], "study"),
                ],
                default="news",
            ),
            "tired": N(
                el="Κούραση; Κατάλαβα. Θέλεις καφέ;",
                en="Tired? I understand. Would you like a coffee?",
                translit="Koúrasi? Katalava. Théles kafé?",
                hint="Accept or decline — «Ναι, παρακαλώ.» or «Όχι, ευχαριστώ.»",
                branches=[
                    B(["ναι", "yes"], "coffee"),
                    B(["όχι", "ochi"], "news"),
                ],
                default="news",
            ),
            "work": N(
                el="Δουλειά! Καλή τύχη! Πώς πάει;",
                en="Work! Good luck! How's it going?",
                translit="Duleiá! Kalí tíhi! Pós páei?",
                hint="Answer — «Καλά πάει.» or «Δεν είναι εύκολο.»",
                branches=[
                    B(["καλά", "kala"], "news"),
                    B(["δεν", "den"], "news"),
                ],
                default="news",
            ),
            "study": N(
                el="Σπουδές! Ωραία. Τι μελετάς;",
                en="Studies! Nice. What are you studying?",
                translit="Spoudés! Omórfa. Ti meletás?",
                hint="Say what — «Μηχανική» or «Ιατρική.»",
                branches=[
                    B(["μηχανικ", "ihanik"], "news"),
                    B(["ιατρικ", "iatrik"], "news"),
                ],
                default="news",
            ),
            "coffee": N(
                el="Ορίστε, καφές! Πες μου, τι καινούργιο;",
                en="Here, coffee! Tell me, what's new?",
                translit="Oríte, kafés! Pes mou, ti kenúrgio?",
                hint="Tell me anything — «Δουλεύω» or «Σπούδάζω.»",
                branches=[
                    B(["δουλεύω", "dulevo", "δουλειά", "duleiá"], "work"),
                    B(["σπούδάζω", "spudazo", "σχολείο", "scholio"], "study"),
                ],
                default="news",
            ),
            "news": N(
                el="Ωραία! Χαιρόμαι που σε βλέπω. Ας βγούμε κάποτε!",
                en="Nice! I'm glad to see you. Let's go out sometime!",
                translit="Omórfa! Hairómai pou se vlépo. As vgoume káporta!",
                hint="Agree — «Ναι, οπωσδήποτε!»",
                branches=[
                    B(["ναι", "yes", "οπωσδήποτε", "oposdípote"], "bye"),
                ],
                default="bye",
            ),
            "bye": N(
                el="Τα λέμε σύντομα! Φιλήστε!",
                en="See you soon! Kisses!",
                translit="Ta léme sínontoma! Filíste!",
                end=True,
            ),
        },
    }


# ---------------------------------------------------------------------------
# 4. ORDERING FOOD — at a taverna, order + ask a recommendation.  (intermediate)
# ---------------------------------------------------------------------------
def food():
    return {
        "id": "food",
        "title": "Στο ταβερνάκι",
        "titleEn": "At the taverna",
        "blurb": "Order food and ask what Yiayia recommends",
        "level": "intermediate",
        "startNode": "greet",
        "nodes": {
            "greet": N(
                el="Καλησπέρα σας! Καλώς ήρθατε. Έχετε κρατήσει;",
                en="Good evening! Welcome. Do you have a reservation?",
                translit="Kalispéra sas! Kalós írthate. Échete krátishei?",
                hint="Answer — «Όχι, τραπέζι για δύο.»",
                branches=[
                    B(["δύο", "dio"], "table"),
                    B(["όχι", "ochi"], "table"),
                ],
                default="table",
            ),
            "table": N(
                el="Ορίστε, τραπέζι για δύο. Ορίστε το μενού. Τι επιθυμείτε;",
                en="Here, a table for two. Here's the menu. What would you like?",
                translit="Oríte, trapézi ya dío. Oríte to menu. Ti epithimíte?",
                hint="Ask for a recommendation or order — «Τι συστήνετε;»",
                branches=[
                    B(["συστήνετε", "sistíne", "προτείν", "propin"], "recommend"),
                    B(["σουβλάκι", "souvlaki"], "souvlaki"),
                    B(["σαλάτα", "salata", "saláta"], "salad"),
                ],
                default="recommend",
            ),
            "recommend": N(
                el="Σας προτείνω μουσακά — είναι πολύ νόστιμο.",
                en="I recommend the moussaka — it's very tasty.",
                translit="Sas propino mousaká — íne poly nóstico.",
                hint="Order it or ask another — «Ναι, μουσακά.» or «Άλλο;»",
                branches=[
                    B(["μουσακά", "mousaká"], "order"),
                    B(["άλλο", "alo"], "order"),
                ],
                default="order",
            ),
            "souvlaki": N(
                el="Σουβλάκι, εξαιρετική επιλογή! Με πατάτες;",
                en="Souvlaki, an excellent choice! With fries?",
                translit="Souvlaki, exairetikí epilogí! Me patátes?",
                hint="Answer — «Ναι, με πατάτες.» or «Όχι, ευχαριστώ.»",
                branches=[
                    B(["ναι", "yes"], "order"),
                    B(["όχι", "ochi"], "order"),
                ],
                default="order",
            ),
            "salad": N(
                el="Σαλάτα, ελαφρύ! Τι σάλτσα θέλεις;",
                en="Salad, light! What dressing would you like?",
                translit="Saláta, elafrí! Ti sáltsa théles?",
                hint="Say — «Βασικό, ευχαριστώ.»",
                branches=[
                    B(["βασικό", "vasiko"], "order"),
                ],
                default="order",
            ),
            "order": N(
                el="Ορίστε, τα παραγγείλατε. Θέλεις κάτι να πιεις;",
                en="Alright, you've ordered. Would you like something to drink?",
                translit="Oríte, ta parangílate. Théles kati na pies?",
                hint="Order a drink — «Ένα νερό», «Ένα κρασί», or «μία μπύρα.»",
                branches=[
                    B(["νερό", "neró", "water"], "drink"),
                    B(["κρασί", "krasi", "wine"], "drink"),
                    B(["μπίρα", "bira", "μπί", "bi"], "drink"),
                ],
                default="drink",
            ),
            "drink": N(
                el="Ορίστε, τα ποτά! Θέλεις επιδόρπιο;",
                en="Here are your drinks! Would you like dessert?",
                translit="Oríte, ta potá! Théles epidórpio?",
                hint="Answer — «Ναι, γλυκό.» or «Όχι, τον λογαριασμό.»",
                branches=[
                    B(["γλυκό", "glyko", "ναι", "yes"], "dessert"),
                    B(["λογαριασμ", "logariasm", "όχι", "ochi"], "bill"),
                ],
                default="bill",
            ),
            "dessert": N(
                el="Ένα γλυκό, τι ωραίο! Σας φέρνω ρυζόγαλο;",
                en="A dessert, how nice! Shall I bring rice pudding?",
                translit="Éna glykó, ti omórfo! Sas fernó rizógalo?",
                hint="Accept or go to the bill — «Ναι» or «Όχι, τον λογαριασμό.»",
                branches=[
                    B(["ναι", "yes"], "bill"),
                    B(["όχι", "ochi", "λογαριασμ"], "bill"),
                ],
                default="bill",
            ),
            "bill": N(
                el="Ορίστε τον λογαριασμό. Ήταν νόστιμο;",
                en="Here's the bill. Was it delicious?",
                translit="Oríte ton logariasmó. Ítan nóstico?",
                hint="Answer — «Ναι, πολύ νόστιμο.»",
                branches=[
                    B(["νόστιμο", "nostimo", "ναι", "yes"], "thanks"),
                ],
                default="thanks",
            ),
            "thanks": N(
                el="Σ'ευχαριστώ! Καλή σας βραδιά!",
                en="Thank you! Have a good evening!",
                translit="Se efharistó! Kalí sas vradiá!",
                end=True,
            ),
        },
    }


# ---------------------------------------------------------------------------
# 5. FAMILY CHECK-IN — call/check in with family.  (basic)
# ---------------------------------------------------------------------------
def family():
    return {
        "id": "family",
        "title": "Με την οικογένεια",
        "titleEn": "Family check-in",
        "blurb": "Check in with family, ask how they are",
        "level": "basic",
        "startNode": "greet",
        "nodes": {
            "greet": N(
                el="Γεια σου, αγάπη μου! Πώς είσαι; Τι κάνεις;",
                en="Hey, my love! How are you? What are you doing?",
                translit="Ya su, agápi mou! Pós íse? Ti káneis?",
                hint="Say how you are — «Είμαι καλά, μάμα.»",
                branches=[
                    B(["καλά", "kala", "καλή", "kali"], "good"),
                    B(["κούραση", "kourasi", "κούρασ", "kouras"], "tired"),
                ],
                default="good",
            ),
            "good": N(
                el="Τι ωραίο που είσαι καλά, αγάπη μου!",
                en="How nice that you're well, my love!",
                translit="Ti omórfo pou íse kalá, agápi mou!",
                hint="Yiayia asks if you miss each other next.",
                default="miss",
            ),
            "tired": N(
                el="Κούραση, αγάπη μου; Θέλεις να ξαπλώσεις;",
                en="Tired, my love? Would you like to rest?",
                translit="Koúrasi, agápi mou; Théles na xaplóseis?",
                hint="Answer — «Ναι, θα ξαπλώσω.» or «Λίγο, ευχαριστώ.»",
                branches=[
                    B(["ναι", "yes"], "miss"),
                    B(["λίγο", "ligo"], "miss"),
                ],
                default="miss",
            ),
            "miss": N(
                el="Με λείπεις; Και εσύ με λείπεις;",
                en="Do you miss me? Do you miss me too?",
                translit="Me lípis? Ke esí me lípis;",
                hint="Say yes — «Πολύ!» or «Ναι!»",
                branches=[
                    B(["πολύ", "poly", "ναι", "yes"], "food"),
                    B(["λίγο", "ligo"], "food"),
                ],
                default="food",
            ),
            "food": N(
                el="Τι ωραίο! Θέλεις να φας κάτι; Έφτιασα φαγητό.",
                en="How nice! Would you like to eat something? I made food.",
                translit="Ti omórfo! Théles na fas kati? Éftiasa fayitó.",
                hint="Accept — «Ναι, τι έφτιαξες;» or decline — «Όχι, ευχαριστώ.»",
                branches=[
                    B(["ναι", "yes"], "whatfood"),
                    B(["όχι", "ochi"], "visit"),
                ],
                default="visit",
            ),
            "whatfood": N(
                el="Έφτιασα κοκκινιστό μοσχαρίσιο με πατάτες. Ταιριάζει;",
                en="I made braised beef with potatoes. Does it sound good?",
                translit="Éftiasa kokkinistó mosharísio me patátes. Teriázei?",
                hint="Say it sounds good — «Ακούγεται υπέροχο!»",
                branches=[
                    B(["ακούγεται", "akougete", "ναι", "yes"], "visit"),
                ],
                default="visit",
            ),
            "visit": N(
                el="Λοιπόν, πότε έρχεσαι; Σ'περιμένω.",
                en="So when are you coming? I'll be waiting.",
                translit="Loipón, pôte érchese; Sepriméno.",
                hint="Say when — «Σάββατο» or «Στο τέλος της βδομάδας.»",
                branches=[
                    B(["σάββα", "savva", "Σάββα"], "bye"),
                    B(["βδομά", "vdoma"], "bye"),
                ],
                default="bye",
            ),
            "bye": N(
                el="Τα λέμε σύντομα! Φιλήστε από μέρους μου!",
                en="See you soon! Say hi from me!",
                translit="Ta léme sínontoma! Filíste apó mérus mu!",
                end=True,
            ),
        },
    }


# ---------------------------------------------------------------------------
# 6. ASKING DIRECTIONS — ask how to get somewhere.  (intermediate)
# ---------------------------------------------------------------------------
def directions():
    return {
        "id": "directions",
        "title": "Ρωτάω κατεύθυνση",
        "titleEn": "Asking directions",
        "blurb": "Ask how to get to a place and follow the directions",
        "level": "intermediate",
        "startNode": "greet",
        "nodes": {
            "greet": N(
                el="Ναι; Τι θέλεις;",
                en="Yes? What do you want?",
                translit="Ne? Ti théles?",
                hint="Ask the way — «Συγνώμη, πώς πάω στη πλατεία;»",
                branches=[
                    B(["πλατεία", "plateia"], "to_square"),
                    B(["σταθμό", "stathmo", "στάση", "stasi"], "to_stop"),
                    B(["μουσείο", "mouseio"], "to_museum"),
                ],
                default="help",
                corrections=[
                    C(["πού είμαι"],
                      "Για κατεύθυνση λέμε «Πώς πάω σε…»; — όχι «πού είμαι»!",
                      "For directions we say «Pós páo se…?» — not «poú íme» (that's 'where am I').",
                      retry="greet"),
                ],
            ),
            "to_square": N(
                el="Στην πλατεία; Πάμε ευθεία, μετά δεξιά. Είναι πέντε λεπτά.",
                en="To the square? Go straight, then right. It's five minutes.",
                translit="Ti plateía; Páme efthiá, meta dexiá. Íne pénte leptá.",
                hint="Confirm — «Ευχαριστώ πολύ!»",
                branches=[
                    B(["ευχαριστώ", "efharistó"], "confirm"),
                ],
                default="confirm",
            ),
            "to_stop": N(
                el="Στη στάση; Περπάτα ευθεία ώς το φως, μετά αριστερά.",
                en="To the stop? Walk straight to the light, then left.",
                translit="Ti stási; Perpáta efthiá vos to fos, meta aristerá.",
                hint="Confirm — «Ευχαριστώ!»",
                branches=[
                    B(["ευχαριστώ", "efharistó"], "confirm"),
                ],
                default="confirm",
            ),
            "to_museum": N(
                el="Στο μουσείο; Πάμε δεξιά, μετά αριστερά. Δεν είναι μακριά.",
                en="To the museum? Go right, then left. It's not far.",
                translit="To mouseío; Páme dexiá, meta aristerá. Den íne makriá.",
                hint="Confirm — «Ευχαριστώ πολύ!»",
                branches=[
                    B(["ευχαριστώ", "efharistó"], "confirm"),
                ],
                default="confirm",
            ),
            "confirm": N(
                el="Κάτι άλλο;",
                en="Anything else?",
                translit="Kati alo?",
                hint="Say no thanks — «Όχι, ευχαριστώ.» or ask more.",
                branches=[
                    B(["όχι", "ochi", "δεν", "den"], "bye"),
                    B(["ναι", "yes"], "help"),
                ],
                default="bye",
            ),
            "help": N(
                el="Πες μου πώς το βρήκες. Είμαι εδώ να βοηθήσω.",
                en="Tell me how you found it. I'm here to help.",
                translit="Pes mou pos to vríkes. Íme edó na vithíso.",
                hint="Ask again — «Πώς πάω στη πλατεία;»",
                branches=[
                    B(["πλατεία", "plateia"], "to_square"),
                    B(["σταθμό", "stathmo"], "to_stop"),
                    B(["μουσείο", "mouseio"], "to_museum"),
                ],
                default="bye",
            ),
            "bye": N(
                el="Καλή σου μέρα! Προσοχή στο δρόμο!",
                en="Have a good day! Be careful on the road!",
                translit="Kalí sou míra! Prosohé sto drómo!",
                end=True,
            ),
        },
    }


SCENARIOS = [cafe(), market(), friend(), food(), family(), directions()]


# Characters that must NOT appear in a Greek `el` line (stray Latin/CJK/Cyrillic).
_BAD_IN_EL = re.compile(r"[A-Za-z\u0400-\u04FF\u3040-\u30FF\u4E00-\u9FFF]")
# `translit` is romanisation: Latin is fine, but Cyrillic/CJK is a bug.
_BAD_IN_TRANSLIT = re.compile(r"[\u0400-\u04FF\u3040-\u30FF\u4E00-\u9FFF]")


def _validate(content):
    """Collect ALL structural + language problems; print and exit nonzero if any."""
    problems = []
    for s in content["scenarios"]:
        sid = s["id"]
        nodes = s["nodes"]
        if s["startNode"] not in nodes:
            problems.append(f"{sid}: startNode '{s['startNode']}' missing")
        # every node's references resolve
        for nid, n in nodes.items():
            if _BAD_IN_EL.search(n["el"]):
                bad = sorted(set(_BAD_IN_EL.findall(n["el"])))
                problems.append(f"{sid}.{nid}: stray chars {bad} in el: {n['el']!r}")
            if _BAD_IN_TRANSLIT.search(n.get("translit", "")):
                problems.append(f"{sid}.{nid}: stray chars in translit: {n['translit']!r}")
            if not n["en"]:
                problems.append(f"{sid}.{nid}: missing en")
            for b in n["branches"]:
                if b["go"] not in nodes:
                    problems.append(f"{sid}.{nid}: branch -> '{b['go']}' missing")
            if n["default"] and n["default"] not in nodes:
                problems.append(f"{sid}.{nid}: default -> '{n['default']}' missing")
            for c in n["corrections"]:
                if c["retry"] not in nodes:
                    problems.append(f"{sid}.{nid}: correction retry -> '{c['retry']}' missing")
                if _BAD_IN_EL.search(c["el"]):
                    problems.append(f"{sid}.{nid}: stray chars in correction el: {c['el']!r}")
        # reachability: every node reachable from start (ignoring end-ness)
        seen = set()
        stack = [s["startNode"]]
        while stack:
            cur = stack.pop()
            if cur in seen or cur not in nodes:
                continue
            seen.add(cur)
            n = nodes[cur]
            for b in n["branches"]:
                stack.append(b["go"])
            if n["default"]:
                stack.append(n["default"])
            for c in n["corrections"]:
                stack.append(c["retry"])
        unreachable = set(nodes) - seen
        if unreachable:
            problems.append(f"{sid}: unreachable nodes {sorted(unreachable)}")
    return problems


def main():
    content = {"version": 1, "scenarios": SCENARIOS}
    problems = _validate(content)
    if problems:
        print("VALIDATION FAILED:", file=sys.stderr)
        for p in problems:
            print("  - " + p, file=sys.stderr)
        sys.exit(1)

    out = os.path.normpath(os.path.join(
        os.path.dirname(__file__), "..",
        "app-src", "app", "src", "main", "res", "raw", "scenarios.json",
    ))
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8") as f:
        json.dump(content, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print(f"wrote {out}")
    total_nodes = 0
    for s in SCENARIOS:
        nodes = s["nodes"]
        total_nodes += len(nodes)
        n_end = sum(1 for n in nodes.values() if n["end"])
        print(f"  {s['id']:>10}: {len(nodes)} nodes, {n_end} terminal")
    print(f"  total: {total_nodes} nodes across {len(SCENARIOS)} scenarios")
    print("  validation: OK (refs resolve, all nodes reachable, el fields pure Greek)")


if __name__ == "__main__":
    main()