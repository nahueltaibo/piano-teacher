package com.nahueltaibo.pianoteacher.content

import java.security.MessageDigest

val SUBJECTS = listOf("Disney", "Movies", "Classical", "Modern", "Jazz", "Kids", "Folk", "Holiday", "Hymns", "Opera", "Marches")
private val VERSIONS = listOf("Melody", "Easy", "Medium", "Full", "Original")
private const val OWN = "own-"

class OwnVersion(val name: String, val level: Int, val music: Music) {
    val hands = if (music.right.isEmpty() || music.left.isEmpty()) 1 else 2
    val fits = (music.right + music.left).all { it.pitch.midi in 36..96 }
}

/** A song made from the family's own files. */
class OwnSong(val id: String, val title: String, val composer: String, val heardIn: List<String>, val subjects: List<String>, val versions: List<OwnVersion>)

data class Problem(val file: String, val reason: String)
class OwnSongs(val songs: List<OwnSong>, val problems: List<Problem>)

private class Entry(val file: String, val score: Score) {
    val title = score.title.ifEmpty { file.substringBeforeLast('.') }.take(120)
    val version = score.tags["version"].orEmpty().let { v -> VERSIONS.find { it.equals(v, true) } ?: v.takeIf { it.length in 1..20 } ?: "Original" }
    val level = score.tags["level"]?.toIntOrNull()?.takeIf { it in 1..10 } ?: score.music.run { levelOf(right, left, bpm) }
    val id = idOf(title, score.composer)
    fun list(tag: String, separator: Char) = score.tags[tag].orEmpty().split(separator).map { it.trim() }.filter { it.isNotEmpty() }
}

/** Makes files with the same title and composer into versions of one song. */
fun ownSongs(files: List<Pair<String, Score>>): OwnSongs {
    val problems = mutableListOf<Problem>()
    val songs = files.sortedWith(compareBy({ it.first.lowercase() }, { it.first })).map { (file, score) -> Entry(file, score) }.groupBy { it.id }.map { (id, group) ->
        val kept = mutableListOf<Entry>()
        for (e in group) {
            val same = kept.find { it.version.equals(e.version, true) }
            if (same == null) kept += e else problems += Problem(e.file, "It’s the same song and version (${e.version}) as ${same.file}.")
        }
        val versions = kept.map { OwnVersion(it.version, it.level, it.score.music) }.toMutableList()
        if (versions.none { it.name == "Melody" }) versions.filter { it.music.right.isNotEmpty() && it.music.left.isNotEmpty() }.minByOrNull { it.level }?.let { melody(it) }?.let { versions += it }
        OwnSong(id, kept[0].title, kept[0].score.composer, kept.flatMap { it.list("from", ';') }.distinct(),
            kept.flatMap { it.list("subjects", ',') }.mapNotNull { s -> SUBJECTS.find { it.equals(s, true) } }.distinct(),
            versions.sortedWith(compareBy({ it.level }, { v -> VERSIONS.indexOf(v.name).let { if (it < 0) 9 else it } })))
    }
    return OwnSongs(songs, problems)
}

private fun melody(full: OwnVersion): OwnVersion? {
    val m = full.music
    val tune = topLine(m.right).ifEmpty { return null }
    return OwnVersion("Melody", minOf(levelOf(tune, emptyList(), m.bpm), full.level), Music(tune, emptyList(), m.bpm, m.key, m.sigs, m.pickup))
}

/** Progress is stored under this, so it may only depend on the title and composer. The hash keeps names apart that read the same in a-z. */
private fun idOf(title: String, composer: String): String {
    val name = "$title\n$composer".lowercase()
    val hash = MessageDigest.getInstance("SHA-256").digest(name.toByteArray()).take(5).joinToString("") { "%02x".format(it) }
    return OWN + (plain(name).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.joinToString("-").take(60).trim('-') + "-" + hash).trim('-')
}
