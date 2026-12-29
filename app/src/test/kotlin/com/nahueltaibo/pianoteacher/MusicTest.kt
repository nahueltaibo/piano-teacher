package com.nahueltaibo.pianoteacher

import com.nahueltaibo.pianoteacher.music.*
import org.junit.Assert.*
import org.junit.Test

fun notes(hand: Hand, vararg n: Triple<Double, Double, String>) = n.map { Note(it.first, it.second, pitch(it.third), hand) }
fun line(names: String, length: Double = 1.0, hand: Hand = Hand.RIGHT) =
    names.split(" ").mapIndexed { i, n -> Note(i * length, length, pitch(n), hand) }
fun piece(notes: List<Note>, key: String = "C", num: Int = 4, den: Int = 4, pickup: Double = 0.0, sigs: List<TimeSig> = emptyList()) =
    Piece("Test", notes, 60.0, key, sigs.ifEmpty { listOf(TimeSig(0.0, num, den)) }, pickup)

class MusicTest {
    @Test fun `reads note names`() {
        assertEquals(listOf(60, 0, 0), pitch("C4").run { listOf(midi, step, alter) })
        assertEquals(listOf(66, 3, 1), pitch("F#4").run { listOf(midi, step, alter) })
        assertEquals(listOf(58, -1, -1), pitch("Bb3").run { listOf(midi, step, alter) })
        assertEquals(listOf(60, -1, 1), pitch("B#3").run { listOf(midi, step, alter) })
        assertEquals(listOf(69, 6, -2), pitch("Bbb4").run { listOf(midi, step, alter) })
        assertEquals("F♯", pitch("F#4").letter)
        assertEquals("B♭", pitch("Bb4").letter)
    }

    @Test fun `notes struck together are one step`() {
        val p = piece(line("C4 D4") + notes(Hand.LEFT, Triple(0.0, 2.0, "C3")))
        assertEquals(2, p.steps.size)
        assertEquals(setOf(60, 48), p.steps[0].notes.map { p.notes[it].pitch.midi }.toSet())
        assertEquals(2.0, p.end, 0.0)
        assertEquals(setOf(Hand.RIGHT, Hand.LEFT), p.hands)
    }

    @Test fun `key signatures`() {
        assertEquals(0, fifths("C")); assertEquals(1, fifths("G")); assertEquals(-1, fifths("F"))
        assertEquals(0, fifths("Am")); assertEquals(4, fifths("C#m")); assertEquals(-6, fifths("Ebm")); assertEquals(6, fifths("F#"))
        assertEquals(6, fifths("D#m")); assertEquals(-5, fifths("Bbm"))
    }

    @Test fun `accidentals follow the key and last until the bar ends`() {
        val g = piece(line("F#4 F4 F4 F#4 F#4 F4"), key = "G")
        assertEquals(listOf(null, 0, null, 1, null, 0), accidentals(g))
        val c = piece(line("F#4 F#5 F#4 E4 F#4"))
        assertEquals("each octave is marked, and again in the next bar", listOf(1, 1, null, null, 1), accidentals(c))
    }

    @Test fun `bar lines respect the pickup and time signature changes`() {
        assertEquals(listOf(4.0, 8.0), barLines(piece(line("C4 C4 C4 C4 C4 C4 C4 C4"))))
        assertEquals(listOf(1.0, 4.0), barLines(piece(line("C4 C4 C4 C4"), num = 3, pickup = 1.0)))
        assertEquals(listOf(3.0, 6.0), barLines(piece(line("C4 C4 C4 C4 C4 C4"), num = 6, den = 8)))
        assertEquals(listOf(4.0, 7.0), barLines(piece(line("C4 C4 C4 C4 C4 C4 C4"), sigs = listOf(TimeSig(0.0, 4, 4), TimeSig(4.0, 3, 4)))))
    }

    @Test fun `note shapes`() {
        assertEquals(Shape(hollow = true, stem = false, flags = 0, dotted = false), shape(4.0))
        assertEquals(Shape(true, true, 0, true), shape(3.0))
        assertEquals(Shape(true, true, 0, false), shape(2.0))
        assertEquals(Shape(false, true, 0, true), shape(1.5))
        assertEquals(Shape(false, true, 0, false), shape(1.0))
        assertEquals(Shape(false, true, 1, false), shape(0.5))
        assertEquals(Shape(false, true, 2, false), shape(0.25))
        assertEquals("a triplet eighth is drawn as an eighth", Shape(false, true, 1, false), shape(0.333))
        assertEquals("a long drone is still a whole note", Shape(true, false, 0, false), shape(16.0))
    }

    @Test fun `quick pieces are spread out so notes do not touch`() {
        assertEquals(104f, spacing(piece(line("C4 D4 E4 F4")), 104f, 40f), 0f)
        assertEquals(160f, spacing(piece(line("C4 D4 E4 F4", 0.25)), 104f, 40f), 0.1f)
    }
}

class EngravingTest {
    @Test fun `each hand gets a staff only when it plays`() {
        assertEquals(listOf(Staff.TREBLE), Engraving(piece(line("C4"))).staves)
        assertEquals(listOf(Staff.BASS), Engraving(piece(line("C3", hand = Hand.LEFT))).staves)
        assertEquals(listOf(Staff.TREBLE, Staff.BASS), Engraving(piece(line("C4") + line("C3", hand = Hand.LEFT))).staves)
    }

    @Test fun `stems go up below the middle line and down from it`() {
        assertEquals(listOf(true, true, false, false), Engraving(piece(line("C4 A4 B4 C5"))).chords.map { it.up })
    }

    @Test fun `notes next to each other in a chord do not overlap`() {
        val c = Engraving(piece(notes(Hand.RIGHT, Triple(0.0, 1.0, "C4"), Triple(0.0, 1.0, "D4"), Triple(0.0, 1.0, "G4")))).chords.single()
        assertEquals(1, c.shifted.size)
    }

    @Test fun `letter blocks last as long as the note but stop at the next one`() {
        val e = Engraving(piece(notes(Hand.RIGHT, Triple(0.0, 4.0, "C4"), Triple(1.0, 1.0, "E4"), Triple(1.0, 1.0, "F#4"), Triple(4.0, 2.0, "G4"))))
        assertEquals(listOf(1.0, 1.0, 2.0), e.tiles.map { it.length }); assertEquals(listOf("C", "EF♯", "G"), e.tiles.map { it.label })
    }
}
