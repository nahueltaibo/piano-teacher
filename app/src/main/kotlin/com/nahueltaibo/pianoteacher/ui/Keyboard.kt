package com.nahueltaibo.pianoteacher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nahueltaibo.pianoteacher.music.Engraving
import com.nahueltaibo.pianoteacher.music.isBlack
import com.nahueltaibo.pianoteacher.music.keyName
import com.nahueltaibo.pianoteacher.play.Performance

/** The keys a piece needs, and enough around them to look like the design: 10 white keys for one hand, 18 for two. */
fun keyRange(e: Engraving): IntRange {
    val whites = Performance.KEYS.filterNot(::isBlack)
    val used = e.piece.notes.map { it.pitch.midi }.filter { it in Performance.KEYS }.ifEmpty { listOf(60) }
    val count = if (e.staves.size == 2) 18 else 10
    var first = whites.indexOfLast { it <= used.min() }
    var last = whites.indexOfFirst { it >= used.max() }
    if (count == 10) {
        // One hand starts at a C when everything still fits, so the keyboard is easy to place.
        val c = first - first % 7
        if (last < c + count) first = c
    }
    while (last - first + 1 < count) if (last < whites.lastIndex) last++ else first--
    return whites[first]..whites[last]
}

@Composable
fun Keyboard(range: IntRange, wanted: Set<Int>, right: Set<Int>, letters: Boolean, modifier: Modifier, onKey: ((Int) -> Unit)?) =
    BoxWithConstraints(modifier.background(Ink)) {
        val whites = range.filterNot(::isBlack)
        val gap = if (whites.size > 24) 2.dp else 3.dp
        val key = (maxWidth - gap * (whites.size + 1)) / whites.size
        val size = when { whites.size <= 10 -> pick(22, 18); key >= 34.dp -> 18; key >= 26.dp -> 14; else -> 12 }
        fun fill(m: Int, plain: androidx.compose.ui.graphics.Color) = if (m in right) Green else if (m in wanted) Yellow else plain
        fun Modifier.key(m: Int) = semantics { contentDescription = keyName(m) }.then(if (onKey == null) Modifier else Modifier.clickable { onKey(m) })
        Row(Modifier.fillMaxSize().padding(start = gap, end = gap, bottom = pick(8, 4).dp), Arrangement.spacedBy(gap)) {
            for (m in whites) Box(
                Modifier.weight(1f).fillMaxHeight().clip(keyShape(if (whites.size > 24) 5 else 8)).key(m).background(fill(m, White)).padding(bottom = pick(12, 6).dp),
                contentAlignment = Alignment.BottomCenter,
            ) { if (letters || m in wanted) Txt(keyName(m), if (m in wanted) maxOf(size, 18) else size, weight = 600, color = if (m in right) White else if (m in wanted) Ink else Soft, lines = 1) }
        }
        whites.dropLast(1).forEachIndexed { i, m ->
            if (isBlack(m + 1)) {
                val w = (key + gap) * 0.58f
                Box(
                    Modifier.offset(x = gap / 2 + (key + gap) * (i + 1) - w / 2).width(w).fillMaxHeight(0.58f).clip(keyShape(if (whites.size > 24) 4 else 6)).key(m + 1).background(fill(m + 1, Ebony)).padding(bottom = 6.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) { if (m + 1 in wanted && key >= 26.dp) Txt(keyName(m + 1), minOf(size, 18), weight = 600, lines = 1) }
            }
        }
    }
