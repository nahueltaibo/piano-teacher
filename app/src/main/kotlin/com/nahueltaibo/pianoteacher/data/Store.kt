package com.nahueltaibo.pianoteacher.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.nahueltaibo.pianoteacher.content.PieceRef
import com.nahueltaibo.pianoteacher.play.Mode
import java.time.LocalDate

data class Profile(val id: Long, val name: String, val animal: String) {
    val label get() = name.trim().ifEmpty { "New player" }
}

data class Play(val piece: PieceRef, val mode: Mode, val percent: Int)

/** @param lesson the lesson being worked on, one past the last one passed. @param plays oldest first. */
data class Progress(
    val xp: Int = 0, val lesson: Int = 1, val lessonStars: Map<Int, Int> = emptyMap(),
    val seconds: Map<LocalDate, Int> = emptyMap(), val plays: List<Play> = emptyList(),
) {
    private val bests = plays.groupBy { it.piece }.mapValues { e -> e.value.maxOf { it.percent } }
    private val bestsIn = plays.groupBy { it.piece to it.mode }.mapValues { e -> e.value.maxOf { it.percent } }
    fun best(piece: PieceRef) = bests[piece]
    fun best(piece: PieceRef, mode: Mode) = bestsIn[piece to mode]
    fun minutes(day: LocalDate) = (seconds[day] ?: 0) / 60
    fun daysPlayed() = seconds.filterValues { it >= 60 }.keys
}

/** Keeps profiles and their progress on the device. */
class Store(context: Context) : SQLiteOpenHelper(context, "piano.db", null, 1) {
    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        val owner = "profile INTEGER NOT NULL REFERENCES profile(id) ON DELETE CASCADE"
        db.execSQL("CREATE TABLE profile(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, animal TEXT NOT NULL)")
        db.execSQL("CREATE TABLE play(id INTEGER PRIMARY KEY AUTOINCREMENT, $owner, piece TEXT NOT NULL, mode TEXT NOT NULL, percent INTEGER NOT NULL, xp INTEGER NOT NULL, at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX play_profile ON play(profile)")
        db.execSQL("CREATE TABLE lesson($owner, number INTEGER NOT NULL, stars INTEGER NOT NULL, xp INTEGER NOT NULL, PRIMARY KEY(profile, number))")
        db.execSQL("CREATE TABLE day($owner, day TEXT NOT NULL, seconds INTEGER NOT NULL, PRIMARY KEY(profile, day))")
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit

    /** Copies whole tables in, or nothing if any row fails. */
    fun fill(tables: Map<String, List<ContentValues>>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for ((table, rows) in tables) for (row in rows) db.insertOrThrow(table, null, row)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun profiles() = query("SELECT id, name, animal FROM profile ORDER BY id") { Profile(getLong(0), getString(1), getString(2)) }

    fun addProfile(name: String, animal: String) =
        writableDatabase.insertOrThrow("profile", null, ContentValues().apply { put("name", name); put("animal", animal) })

    fun updateProfile(id: Long, name: String, animal: String) {
        writableDatabase.update("profile", ContentValues().apply { put("name", name); put("animal", animal) }, "id=?", arrayOf("$id"))
    }

    fun deleteProfile(id: Long) { writableDatabase.delete("profile", "id=?", arrayOf("$id")) }

    fun savePlay(profile: Long, piece: PieceRef, mode: Mode, percent: Int, xp: Int) {
        writableDatabase.insertOrThrow("play", null, ContentValues().apply {
            put("profile", profile); put("piece", piece.key); put("mode", mode.name); put("percent", percent); put("xp", xp)
            put("at", System.currentTimeMillis())
        })
    }

    /** @return whether this is the first time the lesson is passed; only then does it earn [xp]. */
    fun passLesson(profile: Long, number: Int, stars: Int, xp: Int): Boolean {
        val db = writableDatabase
        val first = db.insertWithOnConflict("lesson", null, ContentValues().apply {
            put("profile", profile); put("number", number); put("stars", stars); put("xp", xp)
        }, SQLiteDatabase.CONFLICT_IGNORE) != -1L
        if (!first) db.execSQL("UPDATE lesson SET stars=MAX(stars, ?) WHERE profile=? AND number=?", arrayOf<Any>(stars, profile, number))
        return first
    }

    fun addSeconds(profile: Long, day: LocalDate, seconds: Int) {
        writableDatabase.execSQL("INSERT OR IGNORE INTO day VALUES(?, ?, 0)", arrayOf<Any>(profile, "$day"))
        writableDatabase.execSQL("UPDATE day SET seconds=seconds+? WHERE profile=? AND day=?", arrayOf<Any>(seconds, profile, "$day"))
    }

    fun progress(profile: Long): Progress {
        val stars = query("SELECT number, stars FROM lesson WHERE profile=$profile") { getInt(0) to getInt(1) }.toMap()
        return Progress(
            xp = query("SELECT (SELECT TOTAL(xp) FROM play WHERE profile=$profile) + (SELECT TOTAL(xp) FROM lesson WHERE profile=$profile)") { getInt(0) }.first(),
            lesson = (stars.keys.maxOrNull() ?: 0) + 1,
            lessonStars = stars,
            seconds = query("SELECT day, seconds FROM day WHERE profile=$profile") { LocalDate.parse(getString(0)) to getInt(1) }.toMap(),
            plays = query("SELECT piece, mode, percent FROM play WHERE profile=$profile ORDER BY id") {
                PieceRef.parse(getString(0))?.let { Play(it, Mode.valueOf(getString(1)), getInt(2)) }
            }.filterNotNull(),
        )
    }

    private fun <T> query(sql: String, row: Cursor.() -> T): List<T> =
        readableDatabase.rawQuery(sql, null).use { c -> buildList { while (c.moveToNext()) add(c.row()) } }
}
