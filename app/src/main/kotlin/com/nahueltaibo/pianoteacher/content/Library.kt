package com.nahueltaibo.pianoteacher.content

import android.content.res.AssetManager
import com.nahueltaibo.pianoteacher.music.Hand
import com.nahueltaibo.pianoteacher.music.Note
import com.nahueltaibo.pianoteacher.music.Piece
import com.nahueltaibo.pianoteacher.music.TimeSig
import com.nahueltaibo.pianoteacher.music.pitch
import java.text.Normalizer
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/** Something that can be played and scored. */
sealed interface PieceRef {
    val key: String
    data class Drill(val lesson: Int, val index: Int) : PieceRef { override val key get() = "drill:$lesson:$index" }
    data class OfSong(val song: String, val version: String) : PieceRef { override val key get() = "song:$song:$version" }

    companion object {
        fun parse(key: String): PieceRef? {
            val p = key.split(":", limit = 3)
            return when (p.getOrNull(0)) {
                "drill" -> Drill(p[1].toInt(), p[2].toInt())
                "song" -> OfSong(p[1], p[2])
                else -> null
            }
        }
    }
}

data class Version(val name: String, val level: Int, val hands: Int, val opensAt: Int, val fits: Boolean)

class Song(val id: String, val title: String, val composer: String, val heardIn: List<String>, val subjects: List<String>, val versions: List<Version>, val own: Boolean = false) {
    val byline = composer + heardIn.firstOrNull()?.let { (if (composer.isEmpty()) "Heard in " else ", heard in ") + it.substringBefore(" (") }.orEmpty()
    internal val sorting = plain(title)
    internal val searchable = plain("$title $composer ${heardIn.joinToString(" ")}")
}

class Lesson(val number: Int, val title: String, val pieces: List<PieceRef>, val newSongs: List<String>)
class LessonUnit(val title: String, val lessons: List<Lesson>)

/** @param levels 0 for any, or 1 to 5 for levels 1-2 up to 9-10. @param hands 0 for any. */
data class SongFilter(val query: String = "", val subject: String? = null, val levels: Int = 0, val hands: Int = 0, val harder: Boolean = false) {
    val picky get() = levels > 0 || hands > 0
    fun fits(v: Version) = (levels == 0 || (v.level + 1) / 2 == levels) && (hands == 0 || v.hands == hands)
}

class SongRow(val song: Song, val versions: List<Version>) { val opensAt = versions.minOf { it.opensAt } }

fun interface ContentFiles {
    fun read(path: String): String?
}

class AssetFiles(private val assets: AssetManager) : ContentFiles {
    override fun read(path: String) = runCatching { assets.open(path).bufferedReader().use { it.readText() } }.getOrNull()
}

class Library(
    val songs: List<Song>, val units: List<LessonUnit>, private val drills: Map<PieceRef.Drill, JSONObject>, private val files: ContentFiles,
    private val own: Map<PieceRef.OfSong, Music> = emptyMap(),
) {
    val lessons = units.flatMap { it.lessons }
    private val byId = songs.associateBy { it.id }
    private val opened = songs.flatMap { it.versions }.groupingBy { it.opensAt }.eachCount()

    fun song(id: String) = byId[id]
    fun lesson(number: Int) = lessons.getOrNull(number - 1)
    fun version(ref: PieceRef) = (ref as? PieceRef.OfSong)?.let { r -> song(r.song)?.versions?.find { it.name == r.version } }
    fun credits() = files.read("CREDITS.md").orEmpty()

    /** This library with [added] as the family's own songs, in place of any it had. */
    fun with(added: List<OwnSong>): Library {
        val ours = songs.filter { !it.own }
        // Their versions open when others of that level do.
        val usual = ours.flatMap { it.versions }.groupBy { it.level }.mapValues { e -> e.value.map { it.opensAt }.sorted().let { it[it.size / 2] } }
        fun opensAt(level: Int) = usual.minByOrNull { abs(it.key - level) }?.value ?: 1
        val theirs = added.map { s ->
            Song(s.id, s.title, s.composer, s.heardIn, s.subjects, s.versions.map { Version(it.name, it.level, it.hands, opensAt(it.level), it.fits) }, own = true)
        }
        val music = added.flatMap { s -> s.versions.map { PieceRef.OfSong(s.id, it.name) to it.music } }.toMap()
        return Library((ours + theirs).sortedBy { it.sorting }, units, drills, files, music)
    }

    /** Reads the notes. Slow for long songs, so keep it off the main thread. */
    fun piece(ref: PieceRef): Piece = when (ref) {
        is PieceRef.Drill -> piece(drills.getValue(ref).getString("title"), drills.getValue(ref))
        is PieceRef.OfSong -> {
            val song = byId.getValue(ref.song)
            own[ref]?.let { Piece(song.title, it.right + it.left, it.bpm, it.key, it.sigs, it.pickup) } ?: run {
                val json = JSONObject(checkNotNull(files.read("songs/${song.id}.json")))
                piece(song.title, json.getJSONArray("versions").objects().first { it.getString("name") == ref.version })
            }
        }
    }

    /** Songs a player can see, playable ones first, then by the lesson that opens them. */
    fun visible(harder: Boolean, reached: Int) = songs.mapNotNull { s ->
        s.versions.filter { harder || it.opensAt <= reached }.takeIf { it.isNotEmpty() }?.let { SongRow(s, it) }
    }

    fun rows(filter: SongFilter, reached: Int): List<SongRow> {
        val words = plain(filter.query).split(" ").filter { it.isNotEmpty() }
        return visible(filter.harder, reached)
            .filter { r -> (filter.subject == null || filter.subject in r.song.subjects) && r.versions.any(filter::fits) && words.all { it in r.song.searchable } }
            .sortedBy { if (it.opensAt <= reached) 0 else it.opensAt }
    }

    /** What the path says under a lesson that isn't done yet. */
    fun opensText(lesson: Int, current: Int): String {
        val songs = lesson(lesson)?.newSongs?.size ?: 0
        val versions = opened[lesson] ?: 0
        return when {
            songs > 0 -> if (lesson == current) "$songs new ${plural(songs, "song")}" else "Opens $songs ${plural(songs, "song")}"
            versions > 0 -> "$versions new ${plural(versions, "version")}"
            else -> ""
        }
    }

    companion object {
        fun load(files: ContentFiles): Library {
            val songs = JSONObject(checkNotNull(files.read("catalog.json"))).getJSONArray("songs").objects().map(::song)
            val drills = HashMap<PieceRef.Drill, JSONObject>()
            val units = JSONObject(checkNotNull(files.read("lessons.json"))).getJSONArray("units").objects().map { u ->
                LessonUnit(u.getString("title"), u.getJSONArray("lessons").objects().map { l ->
                    val number = l.getInt("number")
                    val own = l.getJSONArray("drills").objects().mapIndexed { i, d -> PieceRef.Drill(number, i).also { drills[it] = d } }
                    val played = l.getJSONArray("songs").objects().map { PieceRef.OfSong(it.getString("song"), it.getString("version")) }
                    Lesson(number, l.getString("title"), own + played, l.getJSONArray("newSongs").strings())
                })
            }
            return Library(songs.sortedBy { it.sorting }, units, drills, files)
        }

        private fun song(j: JSONObject) = Song(
            j.getString("id"), j.getString("title"), j.optString("composer"),
            j.optJSONArray("heardIn")?.strings().orEmpty(), j.optJSONArray("subjects")?.strings().orEmpty(),
            j.getJSONArray("versions").objects().map { v ->
                Version(v.getString("name"), v.getInt("level"), v.getInt("hands"), v.getInt("opensAtLesson"), v.getBoolean("fits61Keys"))
            }.sortedBy { it.level })

        private fun piece(title: String, j: JSONObject): Piece {
            fun hand(name: String, hand: Hand) = j.getJSONArray(name).let { a ->
                List(a.length()) { i -> a.getJSONArray(i).let { Note(it.getDouble(0), it.getDouble(1), pitch(it.getString(2)), hand) } }
            }
            val time = j.getJSONArray("time")
            val changes = j.optJSONArray("sigs")?.let { a -> List(a.length()) { i -> a.getJSONArray(i).let { TimeSig(it.getDouble(0), it.getInt(1), it.getInt(2)) } } }.orEmpty()
            val first = TimeSig(0.0, time.getInt(0), time.getInt(1))
            return Piece(title, hand("rh", Hand.RIGHT) + hand("lh", Hand.LEFT), j.getDouble("bpm"), j.optString("key", "C"),
                if (changes.any { it.beat <= 0.0 }) changes else listOf(first) + changes, j.optDouble("pickup", 0.0))
        }
    }
}

fun plural(n: Int, word: String) = if (n == 1) word else word + "s"

internal fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
private fun JSONArray.strings() = List(length()) { getString(it) }
