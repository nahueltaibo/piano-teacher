package com.nahueltaibo.pianoteacher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LongState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.nahueltaibo.pianoteacher.music.Chord
import com.nahueltaibo.pianoteacher.music.Engraving
import com.nahueltaibo.pianoteacher.music.Hand
import com.nahueltaibo.pianoteacher.music.Staff
import com.nahueltaibo.pianoteacher.music.Tile
import com.nahueltaibo.pianoteacher.music.fifths
import com.nahueltaibo.pianoteacher.music.spacing
import com.nahueltaibo.pianoteacher.play.Mark
import com.nahueltaibo.pianoteacher.play.Performance
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Sizes from the design's player screens, in dp. [space] is the gap between staff lines, [bottoms] where each bottom line is. */
class StaffSizes(val height: Int, val lane: Int, val space: Float, val bottoms: List<Float>, val line: Float, val halo: Float, val beat: Float, val panel: Float, val clefAt: Float, val timeAt: Float, val timeSize: Int, val letter: Int)

fun staffSizes(phone: Boolean, two: Boolean) = when {
    !phone && !two -> StaffSizes(368, 304, 22f, listOf(212f), 320f, 33f, 104f, 132f, 24f, 96f, 48, 26)
    !phone -> StaffSizes(368, 304, 12.5f, listOf(118f, 218f), 320f, 19f, 104f, 100f, 24f, 70f, 28, 19)
    !two -> StaffSizes(236, 188, 13f, listOf(140f), 285f, 19.5f, 88f, 84f, 16f, 58f, 29, 19)
    else -> StaffSizes(248, 196, 12f, listOf(72f, 166f), 285f, 18f, 88f, 84f, 16f, 58f, 26, 19)
}

private val Fixed = Color(0xFF8A5A00)
private val Missed = Color(0xFF667C74)

/** The staff that scrolls right to left, with the letter lane below it. Redraws whenever [frame] changes. */
@Composable
fun StaffView(e: Engraving, performance: Performance, frame: LongState, letters: Boolean, modifier: Modifier) {
    val sizes = staffSizes(LocalPhone.current, e.staves.size == 2)
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val painter = remember(e, sizes.height, sizes.space, density) { StaffPainter(e, sizes, measurer) }
    Canvas(modifier.clipToBounds()) {
        frame.longValue
        scale(density.density, Offset.Zero) { painter.draw(this, size.width / density.density, performance, letters, density.density) }
    }
}

/** Draws in dp: the canvas is already scaled. */
private class StaffPainter(private val e: Engraving, private val z: StaffSizes, private val measurer: TextMeasurer) {
    private val s = z.space
    private val ppb = spacing(e.piece, z.beat, s * 1.9f)
    private val texts = HashMap<Triple<String, Float, Boolean>, TextLayoutResult>()
    private val stem = max(2f, s * 0.13f)
    private val keySteps = fifths(e.piece.key).coerceIn(-7, 7)
    private val keyWidth = if (keySteps == 0) 0f else abs(keySteps) * s * 0.75f + s
    private val panel = z.panel + keyWidth
    private val laneHeight = (z.height - z.lane).toFloat()
    private val two = e.staves.size == 2

    /** Text is measured at 1 sp = 1 dp and drawn on the scaled canvas, so it's measured at the real density and shrunk back. */
    private fun text(t: String, size: Float, music: Boolean = false) = texts.getOrPut(Triple(t, size, music)) {
        measurer.measure(t, TextStyle(fontSize = size.sp, fontFamily = if (music) Music else Lexend, fontWeight = if (music) FontWeight.Normal else FontWeight.Bold), softWrap = false)
    }

    private fun DrawScope.write(t: String, size: Float, x: Float, y: Float, color: Color, px: Float, music: Boolean = false, centreX: Boolean = false) {
        val m = text(t, size, music)
        val w = m.size.width / px; val h = m.size.height / px
        translate(if (centreX) x - w / 2 else x, y - h / 2) { scale(1 / px, Offset.Zero) { drawText(m, color) } }
    }

    private fun y(staff: Staff, step: Int): Float {
        val i = e.staves.indexOf(staff)
        return z.bottoms[i] - (step - staff.bottom) * s / 2
    }

    fun draw(d: DrawScope, width: Float, p: Performance, letters: Boolean, px: Float) = with(d) {
        fun x(beat: Double) = z.line + ((beat - p.pos) * ppb).toFloat()
        val lane = z.lane.toFloat()
        drawRect(White, size = Size(width, z.height.toFloat()))
        drawRect(Green, size = Size(width * (p.pos / e.piece.end).toFloat().coerceIn(0f, 1f), 5f))
        drawRect(Pale, Offset(0f, lane), Size(width, laneHeight))
        drawPath(Path().apply { addRoundRect(RoundRect(Rect(z.line - z.halo, 5f, z.line + z.halo, z.height.toFloat()), bottomLeft = CornerRadius(8f), bottomRight = CornerRadius(8f))) },
            if (p.waiting && p.wrong) Color(0xFFF7D9D5) else Color(0xFFFBE3A9))
        staffLines(width)

        val from = p.pos - (z.line + 60) / ppb
        val to = p.pos + (width - z.line + 60) / ppb
        val top = z.bottoms.first() - 4 * s; val bottom = z.bottoms.last()
        for (b in visible(e.bars, from, to) { it }) {
            val at = x(b) - s * 1.5f - if (accidentalAt(b)) s * 0.75f else 0f
            drawRect(Ink, Offset(at, top), Size(1.5f, bottom - top))
        }
        val now = p.wanted
        val target = if (now.isEmpty()) -1.0 else e.piece.notes.indices.first { p.marks[it] == Mark.AHEAD }.let { e.piece.notes[it].start }
        for (c in visible(e.chords, from, to) { it.beat }) chord(c, x(c.beat), p, c.beat == target, px)
        for (t in visible(e.tiles, from - e.longest, to) { it.beat }) tile(t, x(t.beat), p, abs(t.beat - target) < 0.001, letters, px)

        // Notes disappear behind the clef.
        drawRect(White, Offset(0f, 5f), Size(panel, lane - 5f))
        drawRect(Pale, Offset(0f, lane), Size(panel, laneHeight))
        staffLines(panel)
        val sig = e.piece.sigAt(p.pos)
        e.staves.forEachIndexed { i, staff ->
            val middle = z.bottoms[i] - 2 * s
            clef(staff, z.bottoms[i], px)
            keySignature(staff, px)
            write("${sig.num}", z.timeSize.toFloat(), z.timeAt + keyWidth + z.timeSize * 0.3f, middle - s, Ink, px, centreX = true)
            write("${sig.den}", z.timeSize.toFloat(), z.timeAt + keyWidth + z.timeSize * 0.3f, middle + s, Ink, px, centreX = true)
        }
    }

    private fun accidentalAt(beat: Double) = visible(e.chords, beat - 0.001, beat + 0.001) { it.beat }.any { c -> c.notes.any { e.accidentals[it] != null } }

    private fun DrawScope.staffLines(width: Float) {
        for (b in z.bottoms) for (i in 0..4) drawRect(Ink, Offset(0f, b - i * s - 0.75f), Size(width, 1.5f))
    }

    /** Noto Music draws clefs for a staff four spaces high, with its bottom line on the baseline. */
    private fun DrawScope.clef(staff: Staff, bottom: Float, px: Float) {
        val m = text(if (staff == Staff.TREBLE) "\uD834\uDD1E" else "\uD834\uDD22", s * 4, music = true)
        translate(z.clefAt, bottom - m.firstBaseline / px) { scale(1 / px, Offset.Zero) { drawText(m, Ink) } }
    }

    private fun DrawScope.keySignature(staff: Staff, px: Float) {
        // Where each sharp or flat sits on the treble staff, in staff positions from middle C. The bass is two lower lines.
        val sharps = intArrayOf(10, 7, 11, 8, 5, 9, 6); val flats = intArrayOf(6, 9, 5, 8, 4, 7, 3)
        for (i in 0 until abs(keySteps)) {
            val step = (if (keySteps > 0) sharps[i] else flats[i]) - if (staff == Staff.BASS) 14 else 0
            accidental(if (keySteps > 0) 1 else -1, z.timeAt + s * 0.5f + i * s * 0.75f, y(staff, step), Ink, px)
        }
    }

    private fun DrawScope.accidental(alter: Int, x: Float, y: Float, color: Color, px: Float) {
        val glyph = when (alter) { 2 -> "♯♯"; 1 -> "♯"; -1 -> "♭"; -2 -> "♭♭"; else -> "♮" }
        val m = text(glyph, s * 3.4f, music = true)
        // The font centres its accidentals half a space above the baseline.
        translate(x - m.size.width / px / 2, y - m.firstBaseline / px + s * 3.4f / 8) { scale(1 / px, Offset.Zero) { drawText(m, color) } }
    }

    private fun color(note: Int, p: Performance, atLine: Boolean) = when (p.marks[note]) {
        Mark.AHEAD -> if (atLine && p.waiting && p.wrong) Red else Ink
        Mark.GOOD -> Green
        Mark.FIXED -> Fixed
        Mark.MISSED -> Missed
        Mark.SKIPPED -> Missed
    }

    private fun DrawScope.chord(c: Chord, x: Float, p: Performance, atLine: Boolean, px: Float) {
        val side = if (c.up) 1 else -1
        val stemX = x + s * 0.56f * side
        val main = color(c.notes.firstOrNull { p.marks[it] == Mark.AHEAD } ?: c.notes.last(), p, atLine)
        val ys = c.notes.map { y(c.staff, e.piece.notes[it].pitch.step) }
        if (c.shape.stem) {
            val end = if (c.up) ys.min() - s * 3.2f else ys.max() + s * 3.2f
            drawLine(main, Offset(stemX, if (c.up) ys.max() else ys.min()), Offset(stemX, end), stem)
            for (f in 0 until c.shape.flags) flag(stemX, end + f * s * 0.75f * side, c.up, main)
        }
        c.notes.forEachIndexed { i, n ->
            val color = color(n, p, atLine)
            val at = if (n in c.shifted) x + s * 1.2f * side else x
            ledgers(c.staff, e.piece.notes[n].pitch.step, at)
            rotate(-20f, Offset(at, ys[i])) {
                val rx = s * 0.62f; val ry = s * 0.45f
                drawOval(if (c.shape.hollow) White else color, Offset(at - rx, ys[i] - ry), Size(rx * 2, ry * 2))
                drawOval(color, Offset(at - rx, ys[i] - ry), Size(rx * 2, ry * 2), style = Stroke(s * 0.17f))
            }
            if (c.shape.dotted) drawCircle(color, s * 0.17f, Offset(x + s * 1.1f, ys[i] - s * 0.25f))
            e.accidentals[n]?.let { accidental(it, x - s * 1.25f, ys[i], color, px) }
        }
        if (!two || c.staff == Staff.TREBLE && c.hand == Hand.RIGHT) mark(c, x, ys.min(), p, atLine)
    }

    private fun DrawScope.flag(x: Float, y: Float, up: Boolean, color: Color) {
        val k = if (up) 1f else -1f
        drawPath(Path().apply {
            moveTo(x, y)
            relativeQuadraticTo(s * .1f, s * .7f * k, s * .7f, s * 1.1f * k)
            relativeQuadraticTo(s * .4f, s * .5f * k, s * .1f, s * 1.2f * k)
        }, color, style = Stroke(stem))
    }

    private fun DrawScope.ledgers(staff: Staff, step: Int, x: Float) {
        val place = step - staff.bottom
        val lines = if (place <= -2) (place..-2) else if (place >= 10) (10..place) else return
        for (l in lines) if (l % 2 == 0) drawLine(Ink, Offset(x - s, y(staff, staff.bottom + l)), Offset(x + s, y(staff, staff.bottom + l)), 1.8f)
    }

    /** A tick, a cross or a dash above the note, so the colours aren't the only sign. */
    private fun DrawScope.mark(c: Chord, x: Float, top: Float, p: Performance, atLine: Boolean) {
        val states = c.notes.map { p.marks[it] }
        val y = max(top - s * 4.1f, 18f)
        val style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path()
        val color: Color
        if (atLine && p.waiting && p.wrong && Mark.AHEAD in states) {
            color = Red
            path.apply { moveTo(x - 5, y - 5); relativeLineTo(10f, 10f); relativeMoveTo(0f, -10f); relativeLineTo(-10f, 10f) }
        } else if (Mark.MISSED in states) {
            color = Missed
            path.apply { moveTo(x - 6, y); relativeLineTo(12f, 0f) }
        } else if (states.any { it == Mark.GOOD || it == Mark.FIXED } && Mark.AHEAD !in states) {
            color = if (Mark.FIXED in states) Fixed else Green
            path.apply { moveTo(x - 6, y); relativeLineTo(4f, 5f); relativeLineTo(8f, -10f) }
        } else return
        drawPath(path, color, style = style)
    }

    private fun DrawScope.tile(t: Tile, x: Float, p: Performance, atLine: Boolean, letters: Boolean, px: Float) {
        val row = if (two) laneHeight / 2 else laneHeight
        val inset = if (two) 2f else 5f
        val top = z.lane + inset + if (two && t.hand == Hand.LEFT) row else 0f
        val height = row - inset * 2
        val width = max((t.length * ppb).toFloat() * 0.6f, 6f)
        val states = t.notes.map { p.marks[it] }
        val waiting = atLine && p.waiting && Mark.AHEAD in states
        val fill = when {
            waiting && p.wrong -> Red
            waiting -> Ink
            Mark.AHEAD in states -> White
            Mark.MISSED in states -> Color(0xFFC9D6D0)
            Mark.FIXED in states -> Yellow
            Mark.GOOD in states -> Green
            else -> Color(0xFFC9D6D0)
        }
        val left = x - s * 0.75f
        drawRoundRect(fill, Offset(left, top), Size(width, height), CornerRadius(min(6f, width / 3)))
        if (!letters) return
        val pad = max(8f, s * 0.75f - 8)
        val full = text(t.label, z.letter.toFloat())
        val need = full.size.width / px
        val fits = pad + need <= width
        // Short notes get smaller letters, down to a size that can still be read.
        val size = if (fits) z.letter.toFloat() else (z.letter * (width - 4) / need).coerceIn(9f, z.letter.toFloat()).toInt().toFloat()
        val ink = if (fill == Red || fill == Green || fill == Ink) White else Ink
        if (fits) write(t.label, size, left + pad, top + height / 2, ink, px)
        else if (text(t.label, size).size.width / px <= width + 4) write(t.label, size, left + width / 2, top + height / 2, ink, px, centreX = true)
    }
}

/** The part of a sorted list between two beats. */
private fun <T> visible(list: List<T>, from: Double, to: Double, beat: (T) -> Double): List<T> {
    fun first(limit: Double): Int { val i = list.binarySearch { if (beat(it) < limit) -1 else 1 }; return -i - 1 }
    return list.subList(first(from), first(to))
}
