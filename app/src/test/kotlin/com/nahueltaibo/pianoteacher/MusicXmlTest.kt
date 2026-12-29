package com.nahueltaibo.pianoteacher

import com.nahueltaibo.pianoteacher.content.*
import com.nahueltaibo.pianoteacher.music.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

fun fixture(name: String) = File("src/test/resources/scores/$name").readBytes()

/** A one-staff score with a quarter note of each pitch, four to a bar. */
fun scoreXml(notes: String = "C4 D4 E4 F4", title: String = "", composer: String = "", tags: Map<String, String> = emptyMap()) = xml(
    "<work><work-title>$title</work-title></work><identification><creator type=\"composer\">$composer</creator><miscellaneous>" +
        tags.map { (k, v) -> "<miscellaneous-field name=\"$k\">$v</miscellaneous-field>" }.joinToString("") + "</miscellaneous></identification>",
    notes.split(" ").chunked(4).map { bar -> bar.joinToString("") { quarter(it) } },
)
fun quarter(name: String) = "<note><pitch><step>${name[0]}</step><octave>${name[1]}</octave></pitch><duration>1</duration></note>"
private fun xml(head: String, bars: List<String>) = "<score-partwise>$head<part id=\"P1\">" +
    bars.joinToString("") { "<measure>$it</measure>" } + "</part></score-partwise>"

fun zip(vararg files: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
    ZipOutputStream(out).use { z -> for ((name, bytes) in files) { z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() } }
}.toByteArray()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MusicXmlTest {
    private fun read(xml: String, name: String = "a.musicxml") = readScore(name, xml.byteInputStream())!!
    private fun problem(bytes: ByteArray, name: String = "a.musicxml") = assertThrows(BadScore::class.java) { readScore(name, bytes.inputStream()) }.message
    /** Bars of one note each, so the order they're played in can be read from the notes. */
    private fun played(vararg bars: String) = read(xml("", bars.toList())).music.right.joinToString("") { "CDEFGAB"[it.pitch.step.mod(7)].toString() }
    private fun repeat(direction: String, more: String = "") = "<barline><repeat direction=\"$direction\" $more/></barline>"
    private fun ending(number: String, type: String, more: String = "") = "<barline><ending number=\"$number\" type=\"$type\"/>$more</barline>"
    private val back = "<repeat direction=\"backward\"/>"

    private fun assertNotes(expected: JSONArray, notes: List<Note>) {
        assertEquals(expected.length(), notes.size)
        notes.forEachIndexed { i, n ->
            val e = expected.getJSONArray(i)
            assertEquals(e.getDouble(0), n.start, 0.0); assertEquals(e.getDouble(1), n.length, 0.0); assertEquals(pitch(e.getString(2)), n.pitch)
        }
    }

    /** The expected values come from the music21 importer the content tools used. */
    private fun matches(name: String, score: Score) {
        val e = JSONObject(fixture("$name.json").decodeToString())
        val m = score.music
        assertNotes(e.getJSONArray("rh"), m.right); assertNotes(e.getJSONArray("lh"), m.left); assertNotes(e.getJSONArray("melody"), topLine(m.right))
        assertEquals(e.getDouble("bpm"), m.bpm, 0.0); assertEquals(e.getString("key"), m.key); assertEquals(e.getDouble("pickup"), m.pickup, 0.0)
        val sigs = e.optJSONArray("sigs") ?: JSONArray().put(JSONArray().put(0).put(e.getJSONArray("time")[0]).put(e.getJSONArray("time")[1]))
        assertEquals(List(sigs.length()) { i -> sigs.getJSONArray(i).let { TimeSig(it.getDouble(0), it.getInt(1), it.getInt(2)) } }, m.sigs)
        assertEquals(e.getInt("level"), levelOf(m.right, m.left, m.bpm)); assertEquals(e.getInt("melodyLevel"), levelOf(topLine(m.right), emptyList(), m.bpm))
    }

    @Test fun `reads a piano part with two staves`() {
        val s = readScore("a.musicxml", fixture("two-staves.musicxml").inputStream())!!
        matches("two-staves", s)
        assertEquals("The Test Bench Waltz", s.title); assertEquals("Ada Example", s.composer)
        assertEquals(mapOf("subjects" to "kids, FOLK, Plumbing", "from" to "The Made-Up Film (2001); Another One", "level" to "4", "version" to "full"), s.tags)
    }

    @Test fun `reads two parts as right and left hand`() {
        val s = readScore("a.xml", fixture("two-parts.musicxml").inputStream())!!
        matches("two-parts", s); assertEquals("Two Hands Apart", s.title); assertEquals("", s.composer)
    }

    @Test fun `follows the container of a zipped score`() {
        val container = "<container><rootfiles><rootfile full-path=\"in/score.xml\"/></rootfiles></container>".toByteArray()
        matches("two-staves", readScore("a.MXL", zip("other.xml" to "<x/>".toByteArray(), "META-INF/container.xml" to container, "in/score.xml" to fixture("two-staves.musicxml")).inputStream())!!)
        assertEquals("The file is damaged.", problem(zip("META-INF/container.xml" to container), "a.mxl"))
        assertEquals("The file is damaged.", problem(zip("in/score.xml" to fixture("two-staves.musicxml")), "a.mxl"))
        assertEquals("The file is damaged.", problem("not a zip".toByteArray(), "a.mxl"))
    }

    @Test fun `writes repeats out`() {
        val (c, d, e, f, g) = "C4 D4 E4 F4 G4".split(" ").map(::quarter)
        assertEquals("CDCDE", played(c, d + repeat("backward"), e))
        assertEquals("CDDDE", played(c, repeat("forward") + d + repeat("backward", "times=\"3\""), e))
        assertEquals("CDCEF", played(c, ending("1", "start") + d + ending("1", "stop", back), ending("2", "start") + e + ending("2", "stop"), f))
        assertEquals("CDCDCEF", played(c, ending("1, 2", "start") + d + ending("1, 2", "stop", back), ending("3", "start") + e + ending("3", "discontinue"), f))
        assertEquals("CDCEFGFG", played(c, ending("1", "start") + d + ending("1", "stop", back), ending("2", "start") + e + ending("2", "stop"), repeat("forward") + f, g + repeat("backward")))
        assertEquals("a first ending without a second", "CDCE", played(c, ending("1", "start") + d + ending("1", "stop", back), e))
    }

    @Test fun `goes back for da capo and dal segno`() {
        val (c, d, e, f, g) = "C4 D4 E4 F4 G4".split(" ").map(::quarter)
        assertEquals("CDDEFCDE", played(c, repeat("forward") + d + repeat("backward"), "$e<sound fine=\"yes\"/>", "$f<sound dacapo=\"yes\"/>"))
        assertEquals("CDEFDEG", played(c, "<sound segno=\"1\"/>$d", "$e<sound tocoda=\"1\"/>", "$f<sound dalsegno=\"1\"/>", "<sound coda=\"1\"/>$g"))
    }

    @Test fun `takes the tempo from a mark or a sound`() {
        fun bpm(direction: String) = read(xml("", listOf(direction + quarter("C4")))).music.bpm
        assertEquals(90.0, bpm(""), 0.0)
        assertEquals(76.0, bpm("<direction><sound tempo=\"76\"/></direction>"), 0.0)
        assertEquals(120.0, bpm("<direction><direction-type><metronome><beat-unit>half</beat-unit><per-minute>c. 60</per-minute></metronome></direction-type></direction>"), 0.0)
        assertEquals(90.0, bpm("<direction><sound tempo=\"0\"/></direction>"), 0.0)
    }

    @Test fun `says why a score can't be used`() {
        val part = "<part><measure>${quarter("C4")}</measure></part>"
        assertEquals("It has 3 staves. Keep only the piano part.", problem("<score-partwise>$part$part$part</score-partwise>".toByteArray()))
        assertEquals("It has no notes.", problem("<score-partwise><part><measure><note><rest/><duration>4</duration></note></measure></part></score-partwise>".toByteArray()))
        assertEquals("It isn’t a MusicXML score.", problem("<score-timewise/>".toByteArray()))
        assertEquals("It isn’t a MusicXML score.", problem(ByteArray(0)))
        assertEquals("The file is damaged.", problem(fixture("two-staves.musicxml").copyOf(3000)))
        assertEquals("The file is damaged.", problem(scoreXml().replace("<duration>1<", "<duration>NaN<").toByteArray()))
        assertEquals("It’s larger than 20 MB.", problem(ByteArray(MAX_SCORE_BYTES + 1)))
        assertEquals("It’s larger than 20 MB.", problem(zip("big" to ByteArray(MAX_SCORE_BYTES + 1)), "a.mxl"))
        assertNull("other .xml files are nobody's business", readScore("a.xml", "<recipe/>".byteInputStream()))
    }

    @Test fun `lengths no piece has are refused`() {
        fun note(duration: String, more: String = "") = "<note>$more<pitch><step>C</step><octave>4</octave></pitch><duration>$duration</duration></note>"
        val rest = "<rest measure=\"yes\"/>"
        assertEquals("It has no notes.", problem(xml("", listOf(note("1e300", rest))).toByteArray()))
        assertEquals(listOf(0.0), read(xml("", listOf(quarter("C4") + note("1e300", rest)))).music.right.map { it.start })
        val tooLong = "It has a bar that’s too long."
        assertEquals(tooLong, problem(xml("", listOf(note("1e300"))).toByteArray()))
        assertEquals("a chord on a long rest", tooLong, problem(xml("", listOf(note("1e300", rest) + note("1", "<chord/>"))).toByteArray()))
        assertEquals(tooLong, problem(xml("", listOf("<forward><duration>1e300</duration></forward>" + quarter("C4"))).toByteArray()))
        val nowhere = "<attributes><divisions>1e-300</divisions></attributes><forward><duration>1e300</duration></forward><backup><duration>1e300</duration></backup>"
        assertEquals(tooLong, problem(xml("", listOf(nowhere + quarter("C4"))).toByteArray()))
        val lost = "<attributes><divisions>1e-308</divisions></attributes><forward><duration>1e10</duration></forward><backup><duration>1e10</duration></backup><forward><duration>1</duration></forward>"
        assertEquals("It’s too long.", problem(xml("", listOf(quarter("C4") + lost, "<attributes><divisions>1</divisions></attributes>" + quarter("C4"))).toByteArray()))
    }

    @Test fun `a piece with too many bar lines is refused`() {
        val tiny = "<attributes><time><beats>1</beats><beat-type>32</beat-type></time></attributes>"
        val long = "<note><pitch><step>C</step><octave>4</octave></pitch><duration>250</duration></note>"
        assertEquals("It’s too long.", problem(xml("", listOf(tiny + long) + List(20) { long }).toByteArray()))
        assertEquals("It’s too long.", problem(xml("", List(200) { long }).toByteArray()))
        val music = read(xml("", List(1000) { "C4 D4 E4 F4".split(" ").joinToString("", transform = ::quarter) })).music
        assertEquals(1000, barLines(Piece("", music.right, music.bpm, music.key, music.sigs)).size)
    }

    @Test fun `a bar that ends in a skip keeps its length`() {
        fun starts(vararg bars: String) = read(xml("", bars.toList())).music.right.map { it.start }
        fun skip(n: Int) = "<forward><duration>$n</duration></forward>"
        assertEquals(listOf(0.0, 4.0, 5.0), starts(quarter("C4") + skip(3), quarter("D4") + skip(3).replace("3", "0"), quarter("E4")))
        assertEquals("never past the time signature", listOf(0.0, 4.0), starts(quarter("C4") + skip(9), quarter("D4")))
        assertEquals("notes may be", listOf(0.0, 5.0), starts(skip(0) + "C4 C4 C4 C4 C4".split(" ").joinToString("", transform = ::quarter), quarter("D4")).let { listOf(it.first(), it.last()) })
    }

    @Test fun `endless texts are cut`() {
        val s = read(scoreXml(title = "t".repeat(9999), composer = "c".repeat(9999), tags = mapOf("from" to "f".repeat(9999), "software" to "x")))
        assertEquals(listOf(120, 120, 500), listOf(s.title, s.composer, s.tags.getValue("from")).map { it.length }); assertEquals(setOf("from"), s.tags.keys)
    }

    @Test fun `entities and huge repeats don't blow up`() {
        val evil = "<!DOCTYPE score-partwise [<!ENTITY a \"aaaaaaaaaa\"><!ENTITY b \"&a;&a;&a;\"><!ENTITY f SYSTEM \"file:///etc/hosts\">]>"
        assertEquals("The file is damaged.", problem((evil + scoreXml(title = "&f;")).toByteArray()))
        assertEquals("The file is damaged.", problem((evil + scoreXml(title = "&b;")).toByteArray()))
        val long = List(600) { quarter("C4") } + (quarter("D4") + repeat("backward", "times=\"999\""))
        assertEquals("It’s too long.", problem(xml("", long).toByteArray()))
    }
}
