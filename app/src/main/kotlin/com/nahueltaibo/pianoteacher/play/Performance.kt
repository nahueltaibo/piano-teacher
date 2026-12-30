package com.nahueltaibo.pianoteacher.play

import com.nahueltaibo.pianoteacher.music.Piece
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Mode { LEARN, PERFORM }

/** GOOD: right first time. FIXED: right after a mistake. SKIPPED: past the ends of a 61-key piano. */
enum class Mark { AHEAD, GOOD, FIXED, MISSED, SKIPPED }

/** Moves a piece past the line and judges what is played. Learn mode waits for the right notes; Perform mode doesn't. */
class Performance(val piece: Piece, val mode: Mode, var speed: Int) {
    companion object {
        /** C2 to C7: the family's piano, and all the microphone can tell apart. */
        val KEYS = 36..96
        private const val EARLY = 0.2 // seconds before the line that still count as on time
        private const val WINDOW = 0.35 // seconds after the line that still count in Perform mode
        private const val DECIDING = 0.2 // a microphone needs this long to tell which note it heard
        private const val ON_TIME = 0.15
        private const val ECHO = 0.15
        private const val LATE_CREDIT = 0.6
        private const val GET_READY = 4.0 // beats before the next note when Perform mode starts or goes on
    }

    val marks = Array(piece.notes.size) { if (piece.notes[it].pitch.midi in KEYS) Mark.AHEAD else Mark.SKIPPED }
    /** Beats. Starts below zero so there's time to get ready. */
    var pos = if (mode == Mode.LEARN) -2.0 else -GET_READY
        private set
    var waiting = false
        private set
    /** The step at the line was played wrong and still has to be found. */
    var wrong = false
        private set

    private val slipped = BooleanArray(piece.steps.size)
    private val credit = DoubleArray(piece.notes.size)
    private var target = 0
    /** The line was moved, and playing hasn't gone on yet. */
    var moved = false
        private set
    private var clock = 0.0
    private var waitingSince = 0.0
    private var lastKeys = emptySet<Int>()
    private var lastAt = -10.0

    init { settle() }

    private val perSecond get() = piece.bpm / 60 * speed / 100
    private fun midi(note: Int) = piece.notes[note].pitch.midi
    private fun open(step: Int) = piece.steps[step].notes.filter { marks[it] == Mark.AHEAD }
    private fun settle() { while (target < piece.steps.size && open(target).isEmpty()) target++ }

    private val finish get() = piece.end + if (mode == Mode.LEARN) 0.0 else (WINDOW + DECIDING) * perSecond
    val done get() = pos >= finish

    /** Keys still to be played in the next step. */
    val wanted: Set<Int> get() = if (target < piece.steps.size) open(target).map(::midi).toSet() else emptySet()

    /** The beat of the next step to play, or null after the last one. */
    val next: Double? get() = piece.steps.getOrNull(target)?.beat

    /** Right notes, and notes judged so far. */
    val tally get() = marks.count { it == Mark.GOOD } to marks.count { it == Mark.GOOD || it == Mark.FIXED || it == Mark.MISSED }

    val percent: Int get() {
        val judged = marks.count { it != Mark.SKIPPED }
        return if (judged == 0) 0 else (100 * credit.sum() / judged).roundToInt()
    }

    /** The step closest to the line, where playing goes on after a [move]. */
    val nearest: Double get() = piece.steps.minByOrNull { abs(it.beat - pos) }?.beat ?: pos

    /** Moves the line, without judging or forgetting anything yet. Call [resume] before going on. @return how far it could go. */
    fun move(beats: Double): Double {
        val from = pos
        pos = (pos + beats).coerceIn(min(pos, 0.0), max(pos, piece.steps.lastOrNull()?.beat ?: 0.0))
        moved = true
        waiting = false
        return pos - from
    }

    /** Goes on after a pause. If the line was moved, what comes after it is played afresh, and only the new try counts. */
    fun resume() {
        if (moved) {
            pos = nearest
            target = piece.steps.indexOfFirst { it.beat >= pos }.coerceAtLeast(0)
            for (step in target until piece.steps.size) {
                slipped[step] = false
                for (note in piece.steps[step].notes) if (marks[note] != Mark.SKIPPED) { marks[note] = Mark.AHEAD; credit[note] = 0.0 }
            }
            lastKeys = emptySet()
            wrong = false
            moved = false
            settle()
        }
        // Learn mode waits at the note anyway.
        if (mode == Mode.PERFORM) next?.let { pos = min(pos, it - GET_READY) }
    }

    fun advance(seconds: Double) {
        clock += seconds
        var next = pos + seconds * perSecond
        val waited = waiting
        waiting = false
        if (mode == Mode.LEARN) {
            if (target < piece.steps.size && next >= piece.steps[target].beat) {
                next = piece.steps[target].beat
                waiting = true
                if (!waited) waitingSince = clock
            }
        } else {
            while (target < piece.steps.size && next > piece.steps[target].beat + (WINDOW + DECIDING) * perSecond) {
                open(target).forEach { marks[it] = Mark.MISSED }
                settle()
            }
        }
        pos = next.coerceAtMost(finish)
    }

    /**
     * @param ago seconds since the keys were struck.
     * @return the keys that were right, and played on time.
     */
    fun heard(keys: IntArray, ago: Double = 0.0): Set<Int> {
        val before = marks.copyOf()
        judge(keys, ago)
        return marks.indices.filter { marks[it] != before[it] }.map(::midi).toSet()
    }

    private fun judge(keys: IntArray, ago: Double) {
        if (keys.isEmpty() || done) return
        // One strike can be reported twice, or arrive again once the step it belongs to is finished.
        if (clock - lastAt < ECHO && keys.all { it in lastKeys }) return
        if (mode == Mode.LEARN) learn(keys, ago) else perform(keys, pos - ago * perSecond)
    }

    private fun learn(keys: IntArray, ago: Double) {
        if (target >= piece.steps.size) return
        // Once the piece waits, the line has stood still for a while already.
        val struck = pos - max(0.0, if (waiting) ago - (clock - waitingSince) else ago) * perSecond
        if (piece.steps[target].beat - struck > EARLY * perSecond + 1e-6) return
        val hit = open(target).filter { midi(it) in keys }
        if (hit.isEmpty()) {
            slipped[target] = true
            wrong = true
            return
        }
        wrong = false
        hit.forEach {
            marks[it] = if (slipped[target]) Mark.FIXED else Mark.GOOD
            credit[it] = if (slipped[target]) 0.0 else 1.0
        }
        if (open(target).isEmpty()) waiting = false
        remember(keys)
        settle()
    }

    private fun perform(keys: IntArray, at: Double) {
        val from = at - WINDOW * perSecond
        val to = at + EARLY * perSecond
        for (key in keys) {
            val step = (target until piece.steps.size).asSequence().takeWhile { piece.steps[it].beat <= to }
                .filter { s -> piece.steps[s].beat >= from && open(s).any { midi(it) == key } }
                .minByOrNull { abs(piece.steps[it].beat - at) } ?: continue
            val late = abs(piece.steps[step].beat - at) / perSecond
            open(step).filter { midi(it) == key }.forEach {
                marks[it] = Mark.GOOD
                credit[it] = if (late <= ON_TIME) 1.0 else LATE_CREDIT
            }
            remember(intArrayOf(key))
        }
        settle()
    }

    private fun remember(keys: IntArray) {
        lastKeys = if (clock - lastAt < ECHO) lastKeys + keys.toSet() else keys.toSet()
        lastAt = clock
    }
}
