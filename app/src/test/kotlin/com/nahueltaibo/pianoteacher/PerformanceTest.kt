package com.nahueltaibo.pianoteacher

import com.nahueltaibo.pianoteacher.music.*
import com.nahueltaibo.pianoteacher.play.*
import com.nahueltaibo.pianoteacher.play.Mark.*
import org.junit.Assert.*
import org.junit.Test

class PerformanceTest {
    private fun Performance.run(seconds: Double) { repeat((seconds * 100).toInt()) { advance(0.01) } }
    private fun learn(names: String) = Performance(piece(line(names)), Mode.LEARN, 100)

    @Test fun `learn mode waits at the note`() {
        val p = learn("C4 D4")
        p.run(10.0)
        assertTrue(p.waiting); assertEquals(0.0, p.pos, 1e-9); assertEquals(setOf(60), p.wanted)
    }

    @Test fun `a right note moves on and counts`() {
        val p = learn("C4 D4"); p.run(3.0); p.heard(intArrayOf(60)); p.run(0.5)
        assertEquals(GOOD, p.marks[0]); assertEquals(0.5, p.pos, 0.02)
    }

    @Test fun `a wrong note turns red, waits, and costs the first try`() {
        val p = learn("C4 D4"); p.run(3.0); p.heard(intArrayOf(62)); p.run(1.0)
        assertTrue(p.wrong); assertEquals(0.0, p.pos, 1e-9)
        p.heard(intArrayOf(60))
        assertFalse(p.wrong); assertEquals(FIXED, p.marks[0])
        p.run(2.0); p.heard(intArrayOf(62)); p.run(3.0)
        assertTrue(p.done); assertEquals(50, p.percent)
    }

    @Test fun `it stops waiting as soon as the note is right`() {
        val p = learn("C4 D4"); p.run(3.0); p.heard(intArrayOf(60)); assertFalse(p.waiting)
    }

    @Test fun `chords can arrive one key at a time`() {
        val p = Performance(piece(notes(Hand.RIGHT, Triple(0.0, 1.0, "C4"), Triple(0.0, 1.0, "E4"))), Mode.LEARN, 100)
        p.run(3.0); p.heard(intArrayOf(64))
        assertTrue(p.waiting); assertEquals(setOf(60), p.wanted)
        p.heard(intArrayOf(60)); p.run(2.0)
        assertTrue(p.done); assertEquals(100, p.percent)
    }

    @Test fun `one key plays the same note written for both hands`() {
        val p = Performance(piece(line("C4") + line("C4", hand = Hand.LEFT)), Mode.LEARN, 100)
        p.run(3.0); p.heard(intArrayOf(60)); assertEquals(listOf(GOOD, GOOD), p.marks.toList())
    }

    @Test fun `the same strike heard twice is not a mistake`() {
        val p = learn("C4 D4"); p.run(3.0); p.heard(intArrayOf(60)); p.run(0.05); p.heard(intArrayOf(60)); p.run(2.0)
        assertFalse(p.wrong); p.heard(intArrayOf(62)); assertEquals(GOOD, p.marks[1])
    }

    @Test fun `playing long before the first note does nothing`() {
        val p = learn("C4 D4"); p.heard(intArrayOf(62)); p.heard(intArrayOf(60)); p.run(3.0)
        assertTrue(p.waiting); assertFalse(p.wrong)
    }

    @Test fun `a right key played ahead of time does not count in learn mode`() {
        for (early in listOf(0.9, 0.5, 0.3)) {
            val p = learn("C4 D4"); p.run(3.0); p.heard(intArrayOf(60)); p.run(1 - early)
            assertEquals(emptySet<Int>(), p.heard(intArrayOf(62)))
            assertEquals("$early early", AHEAD, p.marks[1])
            p.run(2.0); assertTrue(p.waiting); assertFalse(p.wrong)
            assertEquals(setOf(62), p.heard(intArrayOf(62))); assertEquals(GOOD, p.marks[1])
        }
    }

    @Test fun `a hair early is on time`() {
        val p = learn("C4 D4"); p.run(3.0); p.heard(intArrayOf(60)); p.run(0.85); p.heard(intArrayOf(62)); assertEquals(GOOD, p.marks[1])
    }

    @Test fun `on time is measured in seconds, however fast the piece goes`() {
        val p = Performance(piece(line("C4 D4")), Mode.LEARN, 40); p.run(6.0); p.heard(intArrayOf(60)); p.run(2.0)
        assertEquals("half a second early", emptySet<Int>(), p.heard(intArrayOf(62)))
    }

    @Test fun `learn mode goes by when the key was struck, not when it was recognised`() {
        fun struck(early: Double): Mark {
            val p = learn("C4 D4"); p.run(3.0); p.heard(intArrayOf(60)); p.run(1.0 - early + 0.3); p.heard(intArrayOf(62), 0.3); return p.marks[1]
        }
        assertEquals(AHEAD, struck(0.4)); assertEquals(GOOD, struck(0.1)); assertEquals(GOOD, struck(-1.0))
    }

    @Test fun `perform mode does not take a note ahead of time`() {
        fun play(early: Double) = Performance(piece(line("C4")), Mode.PERFORM, 100).run { run(4.0 - early); heard(intArrayOf(60)); marks[0] }
        assertEquals(AHEAD, play(0.3)); assertEquals(GOOD, play(0.1))
    }

    @Test fun `perform mode never waits and misses what is not played`() {
        val p = Performance(piece(line("C4 D4")), Mode.PERFORM, 100); p.run(7.0)
        assertTrue(p.done); assertEquals(listOf(MISSED, MISSED), p.marks.toList()); assertEquals(0, p.percent)
    }

    @Test fun `perform mode scores notes and timing`() {
        fun play(late: Double): Int {
            val p = Performance(piece(line("C4 D4")), Mode.PERFORM, 100)
            p.run(4.0 + late); p.heard(intArrayOf(60)); p.run(1.0); p.heard(intArrayOf(62)); p.run(3.0)
            return p.percent
        }
        assertEquals(100, play(0.05))
        assertTrue(play(0.28) in 50..80)
    }

    @Test fun `the time a sound took to be recognised is taken off`() {
        val p = Performance(piece(line("C4")), Mode.PERFORM, 100); p.run(4.45); p.heard(intArrayOf(60), 0.4)
        assertEquals(GOOD, p.marks[0]); assertEquals(100, p.percent)
    }

    @Test fun `half speed takes twice as long`() {
        val p = Performance(piece(line("C4 D4")), Mode.PERFORM, 50); p.run(8.0); assertEquals(0.0, p.pos, 0.02)
    }

    @Test fun `keys the piano does not have are skipped and not scored`() {
        val p = learn("C8 C4"); p.run(3.0)
        assertEquals(SKIPPED, p.marks[0]); assertEquals(setOf(60), p.wanted)
        p.heard(intArrayOf(60)); p.run(2.0); assertEquals(100, p.percent)
    }

    @Test fun `going back plays the notes again, and the new try counts`() {
        val p = learn("C4 D4 E4"); p.run(3.0)
        p.heard(intArrayOf(60)); p.run(2.0); p.heard(intArrayOf(65)); p.heard(intArrayOf(62)); p.run(2.0)
        assertEquals(listOf(GOOD, FIXED, AHEAD), p.marks.toList())
        p.move(-0.9)
        assertEquals("nothing is lost while looking", listOf(GOOD, FIXED, AHEAD), p.marks.toList())
        p.resume()
        assertEquals(listOf(GOOD, AHEAD, AHEAD), p.marks.toList()); assertEquals(1.0, p.pos, 1e-9)
        p.run(0.5); assertTrue(p.waiting); assertEquals(setOf(62), p.wanted)
        p.heard(intArrayOf(62)); p.run(2.0); p.heard(intArrayOf(64)); p.run(2.0)
        assertTrue(p.done); assertEquals(100, p.percent)
    }

    @Test fun `looking back and returning keeps what was played`() {
        val p = learn("C4 D4 E4"); p.run(3.0); p.heard(intArrayOf(60)); p.run(2.0); p.heard(intArrayOf(62)); p.run(2.0)
        p.move(-2.0); p.move(2.0); p.resume()
        assertEquals(listOf(GOOD, GOOD, AHEAD), p.marks.toList())
    }

    @Test fun `it cannot be moved past the first or the last note`() {
        val p = learn("C4 D4 E4"); p.run(3.0)
        assertEquals(2.0, p.move(50.0), 1e-9); assertEquals(-2.0, p.move(-50.0), 1e-9); assertEquals(0.0, p.pos, 1e-9)
        assertFalse(p.done)
    }

    @Test fun `notes jumped over are not waited for and score nothing`() {
        val p = learn("C4 D4 E4 F4"); p.run(3.0); p.move(2.0); p.resume(); p.run(0.1)
        assertEquals(setOf(64), p.wanted); assertEquals(2.0, p.next!!, 1e-9)
        p.heard(intArrayOf(64)); p.run(2.0); p.heard(intArrayOf(65)); p.run(2.0)
        assertTrue(p.done); assertEquals(50, p.percent)
    }

    @Test fun `perform mode gives four beats to get ready, and does not judge the notes that go by`() {
        val p = Performance(piece(line("C4 D4 E4 F4 G4 A4")), Mode.PERFORM, 100); p.run(9.5)
        p.move(5.0 - p.pos); p.resume()
        assertEquals(1.0, p.pos, 1e-9)
        val before = p.marks.take(5)
        p.run(4.0); assertEquals(before, p.marks.take(5)); assertEquals(AHEAD, p.marks[5])
        p.heard(intArrayOf(69)); assertEquals(GOOD, p.marks[5])
    }

    @Test fun `pausing perform mode twice does not go back twice`() {
        val p = Performance(piece(line("C4 D4")), Mode.PERFORM, 100); p.run(4.0); p.heard(intArrayOf(60)); p.run(0.5)
        p.resume(); assertEquals(-3.0, p.pos, 1e-9); p.run(1.0); p.resume(); assertEquals(-3.0, p.pos, 1e-9)
        assertEquals(listOf(GOOD, AHEAD), p.marks.toList())
    }

    @Test fun `counts right notes so far`() {
        val p = learn("C4 D4 E4"); assertEquals(0 to 0, p.tally)
        p.run(3.0); p.heard(intArrayOf(60)); p.run(1.0); p.heard(intArrayOf(60)); p.heard(intArrayOf(62))
        assertEquals(1 to 2, p.tally)
    }
}
