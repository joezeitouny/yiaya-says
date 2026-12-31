package com.joe.yiayiasays.data.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Offline lesson database — raw SQLite via [SQLiteOpenHelper].
 *
 * Deliberately NOT Room: Room's annotation processors (kapt/KSP) are incompatible
 * with this project's Kotlin 2.5.0 + AGP 9.5.3 toolchain (kapt's kotlin-metadata-jvm
 * caps at metadata 2.3.0; KSP ships no Kotlin-2.5 line; AGP's built-in Kotlin rejects
 * kapt). SQLite is a framework API, so it sidesteps all of that while giving the exact
 * same lesson system. Schema version 1; upgrades are destructive for now (pre-release —
 * the only user state is SRS progress).
 */
class LessonDb private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, NAME, null, VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE units (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                blurb TEXT NOT NULL,
                sortOrder INTEGER NOT NULL,
                level TEXT NOT NULL DEFAULT 'basic'
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE lessons (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                unitId TEXT NOT NULL,
                title TEXT NOT NULL,
                blurb TEXT NOT NULL,
                sortOrder INTEGER NOT NULL,
                minutes INTEGER NOT NULL DEFAULT 5,
                isPractice INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_lessons_unit ON lessons(unitId)")
        db.execSQL(
            """
            CREATE TABLE vocab (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                lessonId INTEGER NOT NULL,
                greek TEXT NOT NULL,
                translit TEXT NOT NULL,
                english TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_vocab_lesson ON vocab(lessonId)")
        db.execSQL(
            """
            CREATE TABLE exercises (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                lessonId INTEGER NOT NULL,
                kind TEXT NOT NULL,
                prompt TEXT NOT NULL,
                answer TEXT NOT NULL,
                choices TEXT NOT NULL DEFAULT '[]',
                speak TEXT NOT NULL DEFAULT '',
                sortOrder INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_exercises_lesson ON exercises(lessonId)")
        db.execSQL(
            """
            CREATE TABLE vocab_srs (
                vocabItemId INTEGER PRIMARY KEY,
                ease REAL NOT NULL DEFAULT 2.5,
                intervalDays INTEGER NOT NULL DEFAULT 0,
                reps INTEGER NOT NULL DEFAULT 0,
                lapses INTEGER NOT NULL DEFAULT 0,
                dueDay INTEGER NOT NULL DEFAULT 0,
                lastDay INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE review_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                vocabItemId INTEGER NOT NULL,
                day INTEGER NOT NULL,
                quality INTEGER NOT NULL,
                elapsedDays INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_review_day ON review_log(day)")
        // v0.9.0: tiny key/value store for the curriculum content version
        // (re-seed trigger when the bundled lessons.json is newer). Also
        // created lazily on existing installs that predate this table.
        db.execSQL("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Pre-release: destructive reset is acceptable (only user state is SRS progress).
        db.execSQL("DROP TABLE IF EXISTS review_log")
        db.execSQL("DROP TABLE IF EXISTS vocab_srs")
        db.execSQL("DROP TABLE IF EXISTS exercises")
        db.execSQL("DROP TABLE IF EXISTS vocab")
        db.execSQL("DROP TABLE IF EXISTS lessons")
        db.execSQL("DROP TABLE IF EXISTS units")
        onCreate(db)
    }

    // ---------- cursor helpers ----------

    private fun Cursor.str(col: String): String = getString(getColumnIndexOrThrow(col))
    private fun Cursor.intg(col: String): Int = getInt(getColumnIndexOrThrow(col))
    private fun Cursor.lng(col: String): Long = getLong(getColumnIndexOrThrow(col))
    private fun Cursor.dbl(col: String): Double = getDouble(getColumnIndexOrThrow(col))

    private fun lessonFrom(c: Cursor) = Lesson(
        id = c.lng("id"),
        unitId = c.str("unitId"),
        title = c.str("title"),
        blurb = c.str("blurb"),
        sortOrder = c.intg("sortOrder"),
        minutes = c.intg("minutes"),
        isPractice = c.intg("isPractice") != 0,
    )

    // ---------- reads ----------

    fun getUnits(): List<StudyUnit> {
        val out = ArrayList<StudyUnit>()
        readableDatabase.query("units", null, null, null, null, null, "sortOrder ASC").use { c ->
            while (c.moveToNext()) {
                out += StudyUnit(
                    id = c.str("id"),
                    title = c.str("title"),
                    blurb = c.str("blurb"),
                    sortOrder = c.intg("sortOrder"),
                    level = c.str("level"),
                )
            }
        }
        // Learning paths: order by level (basic first), then sortOrder within the level.
        return out.sortedWith(compareBy({ LessonLevel.order(it.level) }, { it.sortOrder }))
    }

    fun getAllLessons(): List<Lesson> {
        val out = ArrayList<Lesson>()
        readableDatabase.query("lessons", null, null, null, null, null, "unitId ASC, sortOrder ASC").use { c ->
            while (c.moveToNext()) out += lessonFrom(c)
        }
        return out
    }

    fun getLesson(id: Long): Lesson? =
        readableDatabase.query("lessons", null, "id = ?", arrayOf(id.toString()), null, null, null).use { c ->
            if (c.moveToFirst()) lessonFrom(c) else null
        }

    fun getLessonsForUnit(unitId: String): List<Lesson> {
        val out = ArrayList<Lesson>()
        readableDatabase.query("lessons", null, "unitId = ?", arrayOf(unitId), null, null, "sortOrder ASC").use { c ->
            while (c.moveToNext()) out += lessonFrom(c)
        }
        return out
    }

    fun getVocabForLesson(lessonId: Long): List<VocabItem> {
        val out = ArrayList<VocabItem>()
        readableDatabase.query("vocab", null, "lessonId = ?", arrayOf(lessonId.toString()), null, null, null).use { c ->
            while (c.moveToNext()) {
                out += VocabItem(
                    id = c.lng("id"),
                    lessonId = c.lng("lessonId"),
                    greek = c.str("greek"),
                    translit = c.str("translit"),
                    english = c.str("english"),
                )
            }
        }
        return out
    }

    /** Every vocab item in the curriculum, in seed order. */
    fun getAllVocab(): List<VocabItem> {
        val out = ArrayList<VocabItem>()
        readableDatabase.query("vocab", null, null, null, null, null, "id ASC").use { c ->
            while (c.moveToNext()) {
                out += VocabItem(
                    id = c.lng("id"),
                    lessonId = c.lng("lessonId"),
                    greek = c.str("greek"),
                    translit = c.str("translit"),
                    english = c.str("english"),
                )
            }
        }
        return out
    }

    /** Vocabulary for one topic (study unit), joined through its lessons. */
    fun getVocabForUnit(unitId: String): List<VocabItem> {
        val out = ArrayList<VocabItem>()
        val sql = """
            SELECT v.id AS id, v.lessonId AS lessonId, v.greek AS greek, v.translit AS translit, v.english AS english
            FROM vocab v INNER JOIN lessons l ON v.lessonId = l.id
            WHERE l.unitId = ?
            ORDER BY v.id ASC
        """.trimIndent()
        readableDatabase.rawQuery(sql, arrayOf(unitId)).use { c ->
            while (c.moveToNext()) {
                out += VocabItem(
                    id = c.lng("id"),
                    lessonId = c.lng("lessonId"),
                    greek = c.str("greek"),
                    translit = c.str("translit"),
                    english = c.str("english"),
                )
            }
        }
        return out
    }

    /** Vocabulary for every topic in one level — the drill's "mixed practice" deck. */
    fun getVocabForLevel(level: String): List<VocabItem> {
        val out = ArrayList<VocabItem>()
        val sql = """
            SELECT v.id AS id, v.lessonId AS lessonId, v.greek AS greek, v.translit AS translit, v.english AS english
            FROM vocab v
            INNER JOIN lessons l ON v.lessonId = l.id
            INNER JOIN units u ON l.unitId = u.id
            WHERE u.level = ?
            ORDER BY v.id ASC
        """.trimIndent()
        readableDatabase.rawQuery(sql, arrayOf(level)).use { c ->
            while (c.moveToNext()) {
                out += VocabItem(
                    id = c.lng("id"),
                    lessonId = c.lng("lessonId"),
                    greek = c.str("greek"),
                    translit = c.str("translit"),
                    english = c.str("english"),
                )
            }
        }
        return out
    }

    /** Vocab-card count per unit id — feeds the drill's topic picker. */
    fun getVocabCountsByUnit(): Map<String, Int> {
        val out = HashMap<String, Int>()
        readableDatabase.rawQuery(
            "SELECT l.unitId AS unitId, COUNT(v.id) AS n " +
                "FROM lessons l LEFT JOIN vocab v ON v.lessonId = l.id " +
                "GROUP BY l.unitId",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out[c.str("unitId")] = c.intg("n")
            }
        }
        return out
    }

    fun getExercisesForLesson(lessonId: Long): List<Exercise> {
        val out = ArrayList<Exercise>()
        readableDatabase.query("exercises", null, "lessonId = ?", arrayOf(lessonId.toString()), null, null, "sortOrder ASC").use { c ->
            while (c.moveToNext()) {
                out += Exercise(
                    id = c.lng("id"),
                    lessonId = c.lng("lessonId"),
                    kind = c.str("kind"),
                    prompt = c.str("prompt"),
                    answer = c.str("answer"),
                    choices = c.str("choices"),
                    speak = c.str("speak"),
                    sortOrder = c.intg("sortOrder"),
                )
            }
        }
        return out
    }

    fun getSrs(vocabItemId: Long): VocabSrs? =
        readableDatabase.query("vocab_srs", null, "vocabItemId = ?", arrayOf(vocabItemId.toString()), null, null, null).use { c ->
            if (c.moveToFirst()) {
                VocabSrs(
                    vocabItemId = c.lng("vocabItemId"),
                    ease = c.dbl("ease"),
                    intervalDays = c.intg("intervalDays"),
                    reps = c.intg("reps"),
                    lapses = c.intg("lapses"),
                    dueDay = c.intg("dueDay"),
                    lastDay = c.intg("lastDay"),
                )
            } else null
        }

    fun getDueVocab(day: Int): List<VocabDue> {
        val out = ArrayList<VocabDue>()
        val sql =
            """
            SELECT v.id AS id, v.greek AS greek, v.translit AS translit, v.english AS english,
                   s.ease AS ease, s.intervalDays AS intervalDays, s.reps AS reps,
                   s.lapses AS lapses, s.dueDay AS dueDay
            FROM vocab v INNER JOIN vocab_srs s ON v.id = s.vocabItemId
            WHERE s.dueDay <= ?
            ORDER BY s.dueDay ASC
            """.trimIndent()
        readableDatabase.rawQuery(sql, arrayOf(day.toString())).use { c ->
            while (c.moveToNext()) {
                out += VocabDue(
                    id = c.lng("id"),
                    greek = c.str("greek"),
                    translit = c.str("translit"),
                    english = c.str("english"),
                    ease = c.dbl("ease"),
                    intervalDays = c.intg("intervalDays"),
                    reps = c.intg("reps"),
                    lapses = c.intg("lapses"),
                    dueDay = c.intg("dueDay"),
                )
            }
        }
        return out
    }

    fun dueCount(day: Int): Int =
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM vocab_srs WHERE dueDay <= ?",
            arrayOf(day.toString()),
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    fun studiedDays(): List<Int> {
        val out = ArrayList<Int>()
        readableDatabase.rawQuery("SELECT DISTINCT day FROM review_log ORDER BY day ASC", null).use { c ->
            while (c.moveToNext()) out += c.getInt(0)
        }
        return out
    }

    /** True once content has been seeded (used to seed exactly once). */
    fun isSeeded(): Boolean =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM units", null).use { c ->
            c.moveToFirst() && c.getInt(0) > 0
        }

    // ---------- writes ----------

    fun insertUnit(unit: StudyUnit) {
        val cv = ContentValues().apply {
            put("id", unit.id)
            put("title", unit.title)
            put("blurb", unit.blurb)
            put("sortOrder", unit.sortOrder)
            put("level", unit.level)
        }
        writableDatabase.insertWithOnConflict("units", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun insertLesson(lesson: Lesson): Long {
        val cv = ContentValues().apply {
            put("unitId", lesson.unitId)
            put("title", lesson.title)
            put("blurb", lesson.blurb)
            put("sortOrder", lesson.sortOrder)
            put("minutes", lesson.minutes)
            put("isPractice", if (lesson.isPractice) 1 else 0)
        }
        return writableDatabase.insertOrThrow("lessons", null, cv)
    }

    fun insertVocab(item: VocabItem): Long {
        val cv = ContentValues().apply {
            put("lessonId", item.lessonId)
            put("greek", item.greek)
            put("translit", item.translit)
            put("english", item.english)
        }
        return writableDatabase.insertOrThrow("vocab", null, cv)
    }

    fun insertExercise(ex: Exercise) {
        val cv = ContentValues().apply {
            put("lessonId", ex.lessonId)
            put("kind", ex.kind)
            put("prompt", ex.prompt)
            put("answer", ex.answer)
            put("choices", ex.choices)
            put("speak", ex.speak)
            put("sortOrder", ex.sortOrder)
        }
        writableDatabase.insertOrThrow("exercises", null, cv)
    }

    // ---------- curriculum content version (v0.9.0 re-seed trigger) ----------

    /** Version of the curriculum content currently seeded (0 = never seeded). */
    fun contentVersion(): Int {
        val db = writableDatabase
        db.execSQL("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value INTEGER NOT NULL)")
        return db.rawQuery("SELECT value FROM meta WHERE key = 'curriculum_version'", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun setContentVersion(version: Int) {
        val db = writableDatabase
        db.execSQL("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value INTEGER NOT NULL)")
        val cv = ContentValues().apply {
            put("key", "curriculum_version")
            put("value", version)
        }
        db.insertWithOnConflict("meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /**
     * Delete all curriculum content AND learner progress so a newer bundled
     * lessons.json can be seeded cleanly: vocab ids change on re-seed, so old
     * SRS rows would orphan. Pre-release policy — content upgrades are
     * destructive (same as schema upgrades). Used by [LessonSeeder].
     */
    fun wipeContentForReseed() {
        val db = writableDatabase
        db.delete("review_log", null, null)
        db.delete("vocab_srs", null, null)
        db.delete("exercises", null, null)
        db.delete("vocab", null, null)
        db.delete("lessons", null, null)
        db.delete("units", null, null)
    }

    fun upsertSrs(srs: VocabSrs) {
        val cv = ContentValues().apply {
            put("vocabItemId", srs.vocabItemId)
            put("ease", srs.ease)
            put("intervalDays", srs.intervalDays)
            put("reps", srs.reps)
            put("lapses", srs.lapses)
            put("dueDay", srs.dueDay)
            put("lastDay", srs.lastDay)
        }
        writableDatabase.insertWithOnConflict("vocab_srs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun insertReview(event: ReviewEvent) {
        val cv = ContentValues().apply {
            put("vocabItemId", event.vocabItemId)
            put("day", event.day)
            put("quality", event.quality)
            put("elapsedDays", event.elapsedDays)
        }
        writableDatabase.insertOrThrow("review_log", null, cv)
    }

    /**
     * Wipe learner progress (SRS state + review log) but keep the seeded content,
     * re-dueing every vocab item for first review. Used by Settings -> Reset.
     */
    fun resetProgress() {
        val db = writableDatabase
        db.delete("vocab_srs", null, null)
        db.delete("review_log", null, null)
        val today = Srs.todayDayIndex()
        db.execSQL(
            "INSERT INTO vocab_srs (vocabItemId, ease, intervalDays, reps, lapses, dueDay, lastDay) " +
                "SELECT id, 2.5, 0, 0, 0, ?, 0 FROM vocab",
            arrayOf(today),
        )
    }

    /** Run [block] inside a single SQLite transaction (used for bulk seeding). */
    fun runInTransaction(block: () -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            block()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        private const val NAME = "yiayia_says.db"
        private const val VERSION = 3

        @Volatile
        private var instance: LessonDb? = null

        fun get(context: Context): LessonDb =
            instance ?: synchronized(this) {
                instance ?: LessonDb(context).also { instance = it }
            }
    }
}