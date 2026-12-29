package com.nahueltaibo.pianoteacher.music

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max

enum class Hand { RIGHT, LEFT }

/** @param step lines and spaces above middle C. @param alter semitones added by the written accidental. */
data class Pitch(val midi: Int, val step: Int, val alter: Int) {
    val letter get() = LETTERS[step.mod(7)] + when (alter) { 2 -> "♯♯"; 1 -> "♯"; -1 -> "♭"; -2 -> "♭♭"; else -> "" }
}

private val LETTERS = listOf("C", "D", "E", "F", "G", "A", "B")
private val SEMITONES = intArrayOf(0, 2, 4, 5, 7, 9, 11)

/** Reads names such as "F#4" and "Bbb3". */
fun pitch(name: String): Pitch {
    val letter = "CDEFGAB".indexOf(name[0])
    val alter = name.count { it == '#' } - name.drop(1).count { it == 'b' }
    val octave = name.trimStart { !it.isDigit() && it != '-' }.toInt()
    return Pitch(12 * (octave + 1) + SEMITONES[letter] + alter, 7 * (octave - 4) + letter, alter)
}

/** Names a key of the piano, for keys that aren't tied to a written note. */
fun keyName(midi: Int) = listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")[midi.mod(12)]
fun isBlack(midi: Int) = midi.mod(12) in setOf(1, 3, 6, 8, 10)

/** Times are in quarter-note beats. */
data class Note(val start: Double, val length: Double, val pitch: Pitch, val hand: Hand)
data class TimeSig(val beat: Double, val num: Int, val den: Int) { val bar get() = num * 4.0 / den }

/** Everything struck at the same moment. [notes] are positions in the piece's note list. */
class Step(val beat: Double, val notes: List<Int>)

class Piece(
    val title: String, notes: List<Note>, val bpm: Double, val key: String,
    val sigs: List<TimeSig>, val pickup: Double = 0.0,
) {
    val notes = notes.sortedWith(compareBy({ it.start }, { it.hand }, { it.pitch.midi }))
    val steps: List<Step>
    val end = this.notes.maxOfOrNull { it.start + it.length } ?: 0.0
    val hands = this.notes.map { it.hand }.toSet()

    init {
        val out = mutableListOf<Step>()
        var from = 0
        for (i in 1..this.notes.size) {
            if (i < this.notes.size && this.notes[i].start - this.notes[from].start < 0.001) continue
            if (from < this.notes.size) out += Step(this.notes[from].start, (from until i).toList())
            from = i
        }
        steps = out
    }

    fun sigAt(beat: Double) = sigs.lastOrNull { it.beat <= beat + 0.001 } ?: sigs.first()
}

/** Sharps (positive) or flats (negative) in a key signature. */
fun fifths(key: String): Int {
    val tonic = key.removeSuffix("m")
    val major = listOf(0, 2, 4, -1, 1, 3, 5)["CDEFGAB".indexOf(tonic[0])] + 7 * (tonic.count { it == '#' } - tonic.drop(1).count { it == 'b' })
    return if (key.endsWith("m")) major - 3 else major
}

/** How the key signature changes each of the seven letters, starting at C. */
fun keyAlters(key: String): IntArray {
    val n = fifths(key).coerceIn(-7, 7)
    val out = IntArray(7)
    if (n > 0) for (i in 0 until n) out[SHARPS[i]] = 1 else for (i in 0 until -n) out[SHARPS[6 - i]] = -1
    return out
}

/** Letters in the order sharps are written; flats go the other way. */
val SHARPS = intArrayOf(3, 0, 4, 1, 5, 2, 6)

/** The accidental to draw before each note, or null when the key or an earlier note in the bar already says it. */
fun accidentals(piece: Piece): List<Int?> {
    val key = keyAlters(piece.key)
    val bars = barLines(piece)
    val now = HashMap<Pair<Hand, Int>, Int>()
    var bar = 0
    return piece.notes.map { n ->
        while (bar < bars.size && n.start > bars[bar] - 0.001) { bar++; now.clear() }
        val at = n.hand to n.pitch.step
        val before = now[at] ?: key[n.pitch.step.mod(7)]
        now[at] = n.pitch.alter
        n.pitch.alter.takeIf { it != before }
    }
}

/** Beats where a bar line goes. The start of the piece has none. */
fun barLines(piece: Piece): List<Double> {
    val out = mutableListOf<Double>()
    var at = if (piece.pickup > 0) piece.pickup else 0.0
    if (at > 0) out += at
    while (true) {
        var next = at + piece.sigAt(at).bar
        piece.sigs.firstOrNull { it.beat > at + 0.001 && it.beat < next - 0.001 }?.let { next = it.beat }
        if (next > piece.end + 0.001) return out
        out += next
        at = next
    }
}

data class Shape(val hollow: Boolean, val stem: Boolean, val flags: Int, val dotted: Boolean)

private val SHAPES = buildList {
    add(4.0 to Shape(true, false, 0, false))
    add(6.0 to Shape(true, false, 0, true))
    add(2.0 to Shape(true, true, 0, false))
    add(3.0 to Shape(true, true, 0, true))
    var length = 1.0
    for (flags in 0..4) {
        add(length to Shape(false, true, flags, false))
        add(length * 1.5 to Shape(false, true, flags, true))
        length /= 2
    }
}

/** The closest written note to a length, since performances and triplets give lengths no single note has. */
fun shape(length: Double): Shape {
    if (length >= 7) return SHAPES[0].second
    // Triplets are written with the next longer plain note.
    for (plain in listOf(2.0, 1.0, 0.5, 0.25, 0.125)) if (abs(length - plain * 2 / 3) < 0.012 * plain) return SHAPES.first { it.first == plain }.second
    return SHAPES.minBy { abs(ln(max(length, 0.01) / it.first)) }.second
}

/** Pixels per beat: [base], or more when the piece is quick enough for notes to run into each other. */
fun spacing(piece: Piece, base: Float, gap: Float): Float {
    val gaps = piece.steps.zipWithNext { a, b -> b.beat - a.beat }.filter { it > 0.06 }.sorted()
    if (gaps.isEmpty()) return base
    return (gap / gaps[gaps.size / 10]).toFloat().coerceIn(base, base * 4)
}
