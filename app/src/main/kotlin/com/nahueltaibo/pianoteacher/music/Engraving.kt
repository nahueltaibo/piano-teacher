package com.nahueltaibo.pianoteacher.music

enum class Staff(val bottom: Int) { TREBLE(2), BASS(-10) } // the note on the bottom line, counted from middle C

/** Notes that share a stem. [notes] go from low to high; [shifted] ones sit on the other side of the stem. */
class Chord(val beat: Double, val staff: Staff, val hand: Hand, val notes: List<Int>, val shifted: Set<Int>, val shape: Shape, val up: Boolean)

/** A block in the letter lane: what one hand strikes at one moment. */
class Tile(val beat: Double, val length: Double, val hand: Hand, val notes: List<Int>, val label: String)

/** A piece laid out for drawing, in beats and staff positions. */
class Engraving(val piece: Piece) {
    val staves: List<Staff> = if (piece.hands.size == 2) listOf(Staff.TREBLE, Staff.BASS) else if (Hand.LEFT in piece.hands) listOf(Staff.BASS) else listOf(Staff.TREBLE)
    val accidentals = accidentals(piece)
    val bars = barLines(piece)
    val chords: List<Chord>
    val tiles: List<Tile>
    /** The longest a tile lasts, so drawing knows how far back to look. */
    val longest: Double

    init {
        chords = piece.steps.flatMap { step ->
            step.notes.groupBy { Triple(piece.notes[it].hand, staffOf(piece.notes[it]), shape(piece.notes[it].length)) }.map { (k, notes) -> chord(step.beat, k.second, k.first, notes, k.third) }
        }
        val struck = piece.steps.flatMap { step -> step.notes.groupBy { piece.notes[it].hand }.map { (hand, notes) -> Triple(step.beat, hand, notes) } }
        val next = HashMap<Hand, Double>()
        tiles = struck.asReversed().map { (beat, hand, notes) ->
            val length = minOf(notes.maxOf { piece.notes[it].length }, next[hand]?.minus(beat) ?: Double.MAX_VALUE)
            next[hand] = beat
            Tile(beat, length, hand, notes, notes.map { piece.notes[it].pitch }.distinctBy { it.midi }.joinToString("") { it.letter })
        }.asReversed()
        longest = tiles.maxOfOrNull { it.length } ?: 0.0
    }

    /** Each hand has its staff, but notes that would run into the other one are written there. */
    private fun staffOf(n: Note): Staff = when {
        staves.size == 1 -> staves[0]
        n.hand == Hand.RIGHT -> if (n.pitch.step < -5) Staff.BASS else Staff.TREBLE
        else -> if (n.pitch.step > 5) Staff.TREBLE else Staff.BASS
    }

    private fun chord(beat: Double, staff: Staff, hand: Hand, notes: List<Int>, shape: Shape): Chord {
        val sorted = notes.sortedBy { piece.notes[it].pitch.step }
        fun place(i: Int) = piece.notes[i].pitch.step - staff.bottom - 4 // from the middle line
        val up = place(sorted.first()) + place(sorted.last()) < 0
        val shifted = mutableSetOf<Int>()
        // Neighbouring notes can't sit on top of each other, so every second one moves across the stem.
        val order = if (up) sorted else sorted.asReversed()
        order.zipWithNext { a, b -> if (kotlin.math.abs(place(a) - place(b)) <= 1 && a !in shifted) shifted += b }
        return Chord(beat, staff, hand, sorted, shifted, shape, up)
    }
}
