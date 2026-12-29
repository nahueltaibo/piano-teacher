package com.nahueltaibo.pianoteacher.listen

import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

/** The proof of concept's checks for the code that hears the piano. */
class ListenTest {
    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    @Test fun `reads key presses from a MIDI stream cut anywhere`() {
        val keys = mutableListOf<Int>(); val p = MidiParser { keys += it }
        val b = bytes(0xFE, 0x90, 60, 64, 64, 0xF8, 80, 60, 0, 0xC0, 5, 0x80, 64, 0, 0xF0, 1, 2, 3, 0xF7, 0x91, 67, 1)
        p.feed(b, 0, 5); p.feed(b, 5, b.size - 5)
        assertEquals(listOf(60, 64, 67), keys)
    }

    @Test fun `reads USB packets and ignores padding`() {
        val seen = mutableListOf<String>()
        val p = UsbMidiParser(object : UsbMidiParser.Listener {
            override fun onKey(midi: Int, velocity: Int) { seen += "+$midi" }
            override fun onRelease(midi: Int) { seen += "-$midi" }
        })
        val b = bytes(9, 0x90, 60, 64, 15, 0xF8, 0, 0, 9, 0x90, 60, 0, 8, 0x80, 64, 10, 0, 0, 0, 0, 0x19, 0x91, 67, 1, 9, 0x90, 72)
        p.feed(b, b.size)
        assertEquals(listOf("+60", "-60", "-64", "+67"), seen)
    }

    @Test fun `a replugged piano is not opened before the old connection is closed`() {
        val s = PlugState()
        assertTrue(s.delay(0.0) < 0); s.attached(10.0); assertEquals(PlugState.SETTLE, s.delay(10.0), 0.0); assertEquals(0.0, s.delay(12.0), 0.0)
        s.opened(); assertTrue(s.delay(20.0) < 0); s.closing(); s.detached(); assertTrue(s.delay(30.0) < 0)
        s.attached(31.0); assertEquals(PlugState.CLOSING_CHECK, s.delay(40.0), 0.0); s.closed(); assertEquals(0.0, s.delay(40.0), 0.0)
    }

    @Test fun `hears single notes and a chord`() {
        assertEquals(listOf(60), hear(60)); assertEquals(listOf(48), hear(48)); assertEquals(listOf(79), hear(79))
        assertEquals(listOf(60, 64, 67), hear(60, 64, 67))
    }

    @Test fun `a voice sliding past the right note is not a key`() {
        // Speech never holds a pitch: this one rises or falls three semitones in half a second, through middle C.
        for (glide in listOf(-6.0, 6.0)) assertEquals(emptyList<Int>(), listen(60) { t -> voice(60 - glide * 0.1 + glide * t.coerceAtMost(0.5), t) })
    }

    @Test fun `a voice between two keys is not a key`() = assertEquals(emptyList<Int>(), listen(60) { t -> voice(60.35, t) })

    private var phase = 0.0
    private fun voice(pitch: Double, t: Double): Double {
        phase += 2 * PI * 440 * 2.0.pow((pitch - 69) / 12) / NoteDetector.RATE
        return (1..12).sumOf { h -> 0.05 / h * sin(phase * h) } * min(1.0, t / 0.01) * ((0.6 - t) / 0.1).coerceIn(0.0, 1.0)
    }

    private fun listen(expected: Int, sound: (Double) -> Double): List<Int> {
        val out = sortedSetOf<Int>(); phase = 0.0
        val d = NoteDetector { m, _, _, _ -> out += m.toList() }
        d.setExpected(expected)
        val rate = NoteDetector.RATE; val noise = java.util.Random(1)
        val x = FloatArray(rate * 2) { i -> val t = i / rate.toDouble() - 0.5; (noise.nextGaussian() * 0.0003 + if (t > 0) sound(t) else 0.0).toFloat() }
        d.feed(x, x.size)
        return out.toList()
    }

    private fun hear(vararg midi: Int): List<Int> {
        val out = sortedSetOf<Int>()
        val d = NoteDetector { m, _, _, _ -> out += m.toList() }
        d.setExpected(*midi)
        val rate = NoteDetector.RATE; val x = FloatArray(rate * 2); val noise = java.util.Random(1)
        for (i in x.indices) {
            x[i] = (noise.nextGaussian() * 0.0003).toFloat()
            val t = (i - rate / 2) / rate.toDouble()
            if (t > 0) for (m in midi) { val f = 440 * 2.0.pow((m - 69) / 12.0)
                for (h in 1..8) if (f * h < 9000) x[i] += (0.1 / midi.size * h.toDouble().pow(-1.2) * exp(-t * (1.5 + h * 0.4)) * min(1.0, t / 0.003) * sin(2 * PI * f * h * t)).toFloat() }
        }
        d.feed(x, x.size)
        return out.toList()
    }
}
