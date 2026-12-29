package com.nahueltaibo.pianoteacher.content

import android.util.Xml
import com.nahueltaibo.pianoteacher.music.Hand
import com.nahueltaibo.pianoteacher.music.Note
import com.nahueltaibo.pianoteacher.music.Pitch
import com.nahueltaibo.pianoteacher.music.TimeSig
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlin.math.max
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

const val MAX_SCORE_BYTES = 20 shl 20
private const val MAX_BARS = 5000
private const val MAX_NOTES = 50_000
private const val MAX_BAR_BEATS = 256.0
private const val MAX_BEATS = 30_000.0
private const val MAX_BAR_LINES = 10_000.0
private val TAGS = listOf("subjects", "from", "level", "version")

/** Why a file can't be used, in words for the player. */
class BadScore(message: String) : Exception(message)

/** The notes of a score, ready to be played. */
class Music(val right: List<Note>, val left: List<Note>, val bpm: Double, val key: String, val sigs: List<TimeSig>, val pickup: Double)

/** @param tags the miscellaneous fields the app knows, with their names in lower case. */
class Score(val title: String, val composer: String, val tags: Map<String, String>, val music: Music)

/** @return null for an .xml file that holds something other than a score. */
fun readScore(name: String, input: InputStream): Score? {
    val bytes = input.readCapped()
    return try {
        ScoreReader().read(if (name.endsWith(".mxl", true)) unpack(bytes) else bytes)
    } catch (e: NotAScore) {
        if (name.endsWith(".xml", true)) null else throw BadScore("It isn’t a MusicXML score.")
    } catch (e: BadScore) {
        throw e
    } catch (e: Exception) {
        throw BadScore("The file is damaged.")
    }
}

private class NotAScore : Exception()

private fun InputStream.readCapped(limit: Int = MAX_SCORE_BYTES): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(1 shl 16)
    while (true) {
        val n = read(buffer)
        if (n < 0) return out.toByteArray()
        if (out.size() + n > limit) throw BadScore("It’s larger than 20 MB.")
        out.write(buffer, 0, n)
    }
}

/** Takes the score out of an .mxl file, which is a zip whose container.xml says where the score is. */
private fun unpack(zip: ByteArray): ByteArray {
    val files = HashMap<String, ByteArray>()
    var left = MAX_SCORE_BYTES
    ZipInputStream(ByteArrayInputStream(zip)).use { z ->
        // Everything counts towards the limit, because skipping a file unzips it too.
        while (true) { val e = z.nextEntry ?: break; files[e.name] = z.readCapped(left).also { left -= it.size } }
    }
    val x = parser(files["META-INF/container.xml"] ?: throw BadScore("The file is damaged."))
    while (x.next() != XmlPullParser.END_DOCUMENT) if (x.eventType == XmlPullParser.START_TAG && x.name == "rootfile")
        return files[x.getAttributeValue(null, "full-path")] ?: break
    throw BadScore("The file is damaged.")
}

private fun parser(bytes: ByteArray): XmlPullParser = Xml.newPullParser().apply {
    // Entities a file declares for itself stay unknown, so it can't make them grow.
    setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
    setInput(ByteArrayInputStream(bytes), null)
}

private class Struck(val at: Double, val length: Double, val pitch: Pitch, val staff: Int, val tied: Boolean)

/** One bar as written, with the notes of every part. */
private class Bar {
    val notes = mutableListOf<Struck>()
    var length = 0.0
    var skipped = 0.0 // where the last <forward> ends
    var sig: TimeSig? = null
    var opens = false
    var closes = 0 // how many times the repeat ending here is played
    var endings = emptySet<Int>()
    /** Jumps, by the names <sound> gives them: dacapo, dalsegno, segno, tocoda, coda and fine. */
    val signs = mutableSetOf<String>()
}

private class ScoreReader {
    private lateinit var x: XmlPullParser
    private var title = ""
    private var movement = ""
    private var composer = ""
    private val tags = HashMap<String, String>()
    private val bars = mutableListOf<Bar>()
    private val pitches = HashMap<Triple<Int, Int, Int>, Pitch>()
    private var staves = 0
    private var parts = 0
    private var notes = 0
    private var key: String? = null
    private var tempo: Double? = null
    private var tempoAt = Double.MAX_VALUE

    fun read(bytes: ByteArray): Score {
        x = parser(bytes)
        try { while (x.next() != XmlPullParser.START_TAG) if (x.eventType == XmlPullParser.END_DOCUMENT) throw NotAScore() } catch (e: XmlPullParserException) { throw NotAScore() }
        if (x.name != "score-partwise") throw NotAScore()
        children {
            when (it) {
                "work" -> children { if (it == "work-title") title = text(120) }
                "movement-title" -> movement = text(120)
                "identification" -> identification()
                "part" -> part()
            }
        }
        if (staves > 2) throw BadScore("It has $staves staves. Keep only the piano part.")
        val music = play()
        if (music.right.isEmpty() && music.left.isEmpty()) throw BadScore("It has no notes.")
        return Score(title.ifEmpty { movement }, composer, tags, music)
    }

    /** Hands each child element to [body], which may read as much of it as it likes. */
    private inline fun children(body: (String) -> Unit) {
        val depth = x.depth
        while (true) when (x.next()) {
            XmlPullParser.START_TAG -> {
                body(x.name)
                while (x.eventType != XmlPullParser.END_TAG || x.depth > depth + 1) if (x.next() == XmlPullParser.END_DOCUMENT) throw BadScore("The file is damaged.")
            }
            XmlPullParser.END_TAG -> return
            XmlPullParser.END_DOCUMENT -> throw BadScore("The file is damaged.")
        }
    }

    private fun text(longest: Int = 500) = x.nextText().trim().replace(Regex("\\s+"), " ").take(longest).trim()
    private fun number() = text().toDouble().also { require(it.isFinite()) }
    private fun attribute(name: String): String? = x.getAttributeValue(null, name)

    private fun identification() = children {
        when (it) {
            "creator" -> if (attribute("type").equals("composer", true) && composer.isEmpty()) composer = text(120)
            "miscellaneous" -> children {
                if (it == "miscellaneous-field") {
                    val name = attribute("name").orEmpty().trim().lowercase()
                    if (name in TAGS) tags[name] = text()
                }
            }
        }
    }

    private fun part() {
        val first = staves
        var mine = 1
        var divisions = 1.0
        var index = 0
        var endings = emptySet<Int>()
        parts++
        children { tag ->
            if (tag != "measure") return@children
            if (index == MAX_BARS) throw BadScore("It’s too long.")
            if (index == bars.size) bars += Bar()
            val bar = bars[index++]
            var pos = 0.0
            var last = 0.0
            var lastLength = 0.0
            var closing = false
            if (endings.isNotEmpty()) bar.endings = endings
            children { child ->
                when (child) {
                    "attributes" -> children {
                        when (it) {
                            "divisions" -> divisions = number().takeIf { it > 0 } ?: 1.0
                            "staves" -> mine = max(mine, text().toInt())
                            "key" -> readKey()
                            "time" -> readTime()?.let { if (parts == 1 && bar.sig == null) bar.sig = it }
                        }
                    }
                    "backup" -> pos = max(0.0, pos - duration() / divisions)
                    "forward" -> { pos += duration() / divisions; bar.skipped = max(bar.skipped, pos) }
                    "note" -> {
                        val n = readNote()
                        mine = max(mine, n.staff)
                        if (!n.grace) {
                            if (!n.chord) { last = pos; lastLength = n.duration / divisions; pos += lastLength }
                            // Some programs write a whole note's rest for an empty bar of any length.
                            if (!n.wholeBar) bar.length = max(bar.length, last + lastLength)
                            // Written this way round, it also refuses a length that isn't a number.
                            if (!n.wholeBar && !(last + lastLength <= MAX_BAR_BEATS)) throw BadScore("It has a bar that’s too long.")
                            if (n.pitch != null && lastLength > 0) {
                                if (++notes > MAX_NOTES) throw BadScore("It’s too long.")
                                bar.notes += Struck(last, lastLength, n.pitch, first + n.staff, n.tied)
                            }
                        }
                    }
                    "direction" -> readDirection(bar, index, pos)
                    "sound" -> offerTempo(readSound(bar), index, pos)
                    "barline" -> children {
                        when (it) {
                            "repeat" -> if (attribute("direction") == "forward") bar.opens = true else bar.closes = max(bar.closes, attribute("times")?.toIntOrNull()?.coerceIn(2, 16) ?: 2)
                            "ending" ->
                                if (attribute("type") == "start") {
                                    endings = Regex("\\d+").findAll(attribute("number").orEmpty()).mapNotNull { it.value.toIntOrNull() }.toSet().ifEmpty { setOf(1) }
                                    bar.endings = endings
                                } else closing = true
                        }
                    }
                }
            }
            if (closing) endings = emptySet()
        }
        staves += mine
    }

    private fun duration(): Double {
        var d = 0.0
        children { if (it == "duration") d = number() }
        return d.coerceAtLeast(0.0)
    }

    private fun readKey() {
        var fifths = 0
        var minor = false
        children { when (it) { "fifths" -> fifths = text().toInt().coerceIn(-7, 7); "mode" -> minor = text().equals("minor", true) } }
        if (key == null) key = if (minor) KEYS[fifths + 10] + "m" else KEYS[fifths + 7]
    }

    private fun readTime(): TimeSig? {
        val tops = mutableListOf<Int>()
        val bottoms = mutableListOf<Int>()
        children {
            when (it) {
                "beats" -> tops += text().split("+").sumOf { n -> n.trim().toIntOrNull() ?: 0 }
                "beat-type" -> bottoms += text().toIntOrNull() ?: 0
            }
        }
        if (tops.isEmpty() || tops.size != bottoms.size || tops.any { it !in 1..64 } || bottoms.any { it !in setOf(1, 2, 4, 8, 16, 32) }) return null
        val den = bottoms.max()
        return TimeSig(0.0, tops.zip(bottoms).sumOf { (n, d) -> n * den / d }, den)
    }

    private class Read(val chord: Boolean, val grace: Boolean, val wholeBar: Boolean, val tied: Boolean, val duration: Double, val staff: Int, val pitch: Pitch?)

    private fun readNote(): Read {
        var chord = false
        var grace = false
        var rest = false
        var wholeBar = false
        var tied = false
        var duration = 0.0
        var staff = 1
        var pitch: Pitch? = null
        children {
            when (it) {
                "chord" -> chord = true
                "grace" -> grace = true
                "rest" -> { rest = true; wholeBar = attribute("measure") == "yes" }
                "duration" -> duration = number().coerceAtLeast(0.0)
                "staff" -> staff = text().toInt().coerceAtLeast(1)
                "tie" -> if (attribute("type") == "stop") tied = true
                "pitch" -> pitch = readPitch()
            }
        }
        return Read(chord, grace, wholeBar, tied, duration, staff, pitch.takeIf { !rest })
    }

    private fun readPitch(): Pitch {
        var letter = 0
        var alter = 0
        var octave = 4
        children {
            when (it) {
                "step" -> letter = "CDEFGAB".indexOf(text().single()).also { i -> require(i >= 0) }
                "alter" -> alter = number().toInt().coerceIn(-2, 2)
                "octave" -> octave = text().toInt().coerceIn(0, 9)
            }
        }
        return pitches.getOrPut(Triple(letter, alter, octave)) { Pitch(12 * (octave + 1) + SEMITONES[letter] + alter, 7 * (octave - 4) + letter, alter) }
    }

    /** A metronome mark says more than the sound next to it, which may be how fast a performance was. */
    private fun readDirection(bar: Bar, index: Int, pos: Double) {
        var marked: Double? = null
        var sound: Double? = null
        children {
            when (it) {
                "direction-type" -> children { if (it == "metronome") marked = marked ?: metronome() }
                "sound" -> sound = readSound(bar)
            }
        }
        offerTempo(marked ?: sound, index, pos)
    }

    /** @return the tempo, if it sets one. */
    private fun readSound(bar: Bar): Double? {
        for (sign in SIGNS) if (attribute(sign) != null) bar.signs += sign
        return attribute("tempo")?.toDoubleOrNull()
    }

    private fun metronome(): Double? {
        var unit: Double? = null
        var dot = 0.0
        var units = 0
        var perMinute: Double? = null
        children {
            when (it) {
                "beat-unit" -> { unit = BEATS[text()]; dot = (unit ?: 0.0) / 2; units++ }
                "beat-unit-dot" -> { unit = unit?.plus(dot); dot /= 2 }
                "per-minute" -> perMinute = Regex("\\d+(\\.\\d+)?").find(text())?.value?.toDouble()
            }
        }
        val beats = unit ?: return null
        return if (units == 1) perMinute?.times(beats) else null
    }

    private fun offerTempo(bpm: Double?, bar: Int, pos: Double) {
        val at = bar * 1000 + pos
        if (bpm == null || bpm !in 10.0..500.0 || at >= tempoAt) return
        tempo = Math.rint(bpm)
        tempoAt = at
    }

    /** The bars in the order they're played, with repeats written out. */
    private fun order(): List<Int> {
        val out = mutableListOf<Int>()
        // Endings next to each other belong to the same repeat until one starts from 1 again.
        val group = IntArray(bars.size) { -1 }
        for (i in bars.indices) if (bars[i].endings.isNotEmpty()) {
            val before = if (i > 0) bars[i - 1].endings else emptySet()
            group[i] = if (before.isEmpty() || before != bars[i].endings && bars[i].endings.min() <= before.min()) i else group[i - 1]
        }
        val last = bars.indices.filter { group[it] >= 0 }.groupBy { group[it] }.mapValues { (_, g) ->
            g.maxOf { bars[it].endings.max() }.let { if (g.map { i -> bars[i].endings }.distinct().size == 1) it + 1 else it }
        }
        var start = 0
        var pass = 1
        var i = 0
        var back = false // after D.C. or D.S. each repeat is played once, with its last ending
        while (i < bars.size) {
            val bar = bars[i]
            if (i > 0 && group[i - 1] >= 0 && group[i] != group[i - 1] || bar.opens && i != start) { if (i != start) pass = 1; start = i }
            if (group[i] >= 0 && (if (back) last.getValue(group[i]) else pass) !in bar.endings) { i++; continue }
            out += i
            if (out.size > MAX_BARS) throw BadScore("It’s too long.")
            if (bar.closes > 0 && !back) {
                if (pass < (last[group[i]] ?: bar.closes)) { pass++; i = start; continue }
                if (group[i] < 0) { start = i + 1; pass = 1 }
            }
            if (back && "fine" in bar.signs) break
            if (back && "tocoda" in bar.signs) bars.indices.find { it > i && "coda" in bars[it].signs }?.let { i = it - 1 }
            if (!back && ("dacapo" in bar.signs || "dalsegno" in bar.signs)) {
                back = true
                i = if ("dacapo" in bar.signs) 0 else bars.indexOfFirst { "segno" in it.signs }.coerceAtLeast(0)
                continue
            }
            i++
        }
        return out
    }

    private fun play(): Music {
        val written = arrayOfNulls<TimeSig>(bars.size)
        var now = TimeSig(0.0, 4, 4)
        for ((i, b) in bars.withIndex()) { b.sig?.let { now = it }; written[i] = now }
        val hands = List(2) { mutableListOf<Struck>() }
        val sigs = mutableListOf<TimeSig>()
        var at = 0.0
        var pickup = 0.0
        var lines = 0.0
        for ((n, i) in order().withIndex()) {
            val bar = bars[i]
            val sig = checkNotNull(written[i])
            if (sigs.lastOrNull()?.let { it.num == sig.num && it.den == sig.den } != true) sigs += sig.copy(beat = thousandths(at))
            // More staves than two are refused before this.
            for (s in bar.notes) hands[s.staff - 1] += Struck(at + s.at, s.length, s.pitch, s.staff, s.tied)
            if (hands[0].size + hands[1].size > MAX_NOTES) throw BadScore("It’s too long.")
            val length = if (bar.length > 0) max(bar.length, minOf(bar.skipped, sig.bar)) else sig.bar
            if (n == 0 && length < sig.bar - 0.001) pickup = length
            at += length
            lines += length / sig.bar
            if (!(at <= MAX_BEATS && lines <= MAX_BAR_LINES)) throw BadScore("It’s too long.")
        }
        return Music(join(hands[0], Hand.RIGHT), join(hands[1], Hand.LEFT), tempo ?: 90.0, key ?: "C", sigs.ifEmpty { listOf(now) }, thousandths(pickup))
    }

    /** Turns tied notes into one long note, and notes two voices share into one. */
    private fun join(struck: List<Struck>, hand: Hand): List<Note> {
        val lengths = LinkedHashMap<Pair<Double, Pitch>, Double>()
        val ending = HashMap<Pair<Pitch, Long>, Pair<Double, Pitch>>()
        fun moment(t: Double) = Math.rint(t * 100).toLong()
        for (s in struck.sortedBy { it.at }) {
            val at = thousandths(s.at)
            val length = thousandths(s.length)
            var note = if (s.tied) ending[s.pitch to moment(at)] else null
            if (note != null) lengths[note] = thousandths(lengths.getValue(note) + length)
            else { note = at to s.pitch; lengths[note] = max(lengths[note] ?: 0.0, length) }
            ending[s.pitch to moment(note.first + lengths.getValue(note))] = note
        }
        return lengths.map { (k, length) -> Note(k.first, length, k.second, hand) }.sortedWith(compareBy({ it.start }, { it.pitch.midi }))
    }

    private fun thousandths(t: Double) = Math.rint(t * 1000) / 1000

    private companion object {
        val SEMITONES = intArrayOf(0, 2, 4, 5, 7, 9, 11)
        val KEYS = "Cb Gb Db Ab Eb Bb F C G D A E B F# C# G# D# A#".split(" ")
        val SIGNS = listOf("dacapo", "dalsegno", "segno", "tocoda", "coda", "fine")
        val BEATS = mapOf("breve" to 8.0, "whole" to 4.0, "half" to 2.0, "quarter" to 1.0, "eighth" to 0.5, "16th" to 0.25, "32nd" to 0.125)
    }
}
