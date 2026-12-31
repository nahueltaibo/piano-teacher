package com.nahueltaibo.pianoteacher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.nahueltaibo.pianoteacher.AppState
import com.nahueltaibo.pianoteacher.PASS_MARK
import com.nahueltaibo.pianoteacher.Screen
import com.nahueltaibo.pianoteacher.content.PieceRef
import com.nahueltaibo.pianoteacher.content.plural
import com.nahueltaibo.pianoteacher.data.DAILY_MINUTES
import com.nahueltaibo.pianoteacher.data.Play
import com.nahueltaibo.pianoteacher.data.stars
import com.nahueltaibo.pianoteacher.listen.Piano
import com.nahueltaibo.pianoteacher.play.Mode
import java.time.DayOfWeek
import java.time.format.TextStyle as DayStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Composable
fun ResultsScreen(app: AppState, r: Screen.Results) = Column(
    Modifier.fillMaxSize().padding(pick(36, 24).dp, pick(32, 12).dp), Arrangement.spacedBy(pick(36, 18).dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    Stars(stars(r.percent), pick(132, 84).dp, Color(0xFFAFC6BB), gap = pick(14, 10).dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(pick(10, 4).dp)) {
        Txt("${r.percent}% right", pick(60, 42), weight = 700)
        val name = r.title.trimEnd('.', '!', '?')
        val compared = when {
            r.before == null -> "$name."
            r.percent > r.before -> "$name. Your best yet, up from ${r.before}%."
            else -> "$name. Your best is ${r.before}%."
        }
        val goal = when {
            r.nowPerform -> " Now get $PASS_MARK% in Perform to go on."
            r.lesson == null || r.next != null || maxOf(r.percent, r.before ?: 0) >= PASS_MARK -> ""
            r.mode == Mode.LEARN -> " Get $PASS_MARK%, then play it in Perform."
            else -> " Get $PASS_MARK% in Perform to go on."
        }
        Txt(compared + goal, pick(20, 16), align = TextAlign.Center)
        Txt("+${r.xp} XP", pick(20, 16), weight = 600)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val height = pick(58, 48); val size = pick(20, 16)
        fun again(mode: Mode = r.mode) = app.replace(Screen.Player(r.piece, r.lesson, mode))
        val next = r.next
        if (next != null) {
            Btn("Next", height = height, size = size, fill = Green, color = White) { app.replace(Screen.Player(next, r.lesson)) }
            Btn("Play it again", height = height, size = size) { again() }
        } else if (r.nowPerform) {
            Btn("Play it in Perform", height = height, size = size, fill = Green, color = White) { again(Mode.PERFORM) }
            Btn("Play it again", height = height, size = size) { again() }
        } else if (app.has(r.piece)) Btn("Play it again", height = height, size = size, fill = Green, color = White) { again() }
        if (r.lesson != null) Btn("Back to lessons", height = height, size = size) { app.tab(Screen.Lessons) }
        else Btn("Back to songs", height = height, size = size) { app.tab(Screen.Songs) }
    }
}

@Composable
fun LessonDoneScreen(app: AppState, r: Screen.LessonDone) = Row(
    Modifier.fillMaxSize().padding(pick(56, 32).dp, pick(40, 16).dp), Arrangement.spacedBy(pick(56, 28).dp), Alignment.CenterVertically,
) {
    val opened = r.lesson + 1
    val songs = remember(app.library, r) { app.library.lesson(opened)?.newSongs.orEmpty().mapNotNull(app.library::song) }
    val versions = remember(app.library, r) { if (songs.isNotEmpty()) emptyList() else app.library.songs.flatMap { s -> s.versions.filter { it.opensAt == opened }.map { s to it } } }
    Column(Modifier.weight(1f), Arrangement.spacedBy(pick(26, 14).dp)) {
        Stars(r.stars, pick(64, 48).dp, Color(0xFFAFC6BB))
        Column(verticalArrangement = Arrangement.spacedBy(pick(10, 4).dp)) {
            Txt("Lesson ${r.lesson} done", pick(46, 32), weight = 700)
            Txt("+${r.xp} XP", pick(20, 16), weight = 600)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val height = pick(58, 48); val size = pick(19, 16); val pad = pick(29, 22)
            if (app.library.lesson(opened) != null) Btn("Go to lesson $opened", height = height, size = size, pad = pad, fill = Green, color = White) { app.tab(Screen.Lessons); app.startLesson(opened) }
            else Btn("Pick a song", height = height, size = size, pad = pad, fill = Green, color = White) { app.tab(Screen.Songs) }
            Btn("See the path", height = height, size = size, pad = pad) { app.tab(Screen.Lessons) }
        }
    }
    val total = songs.size + versions.size
    if (total > 0) Column(Modifier.width(pick(400, 340).dp), Arrangement.spacedBy(8.dp)) {
        Txt("$total new ${plural(total, if (songs.isNotEmpty()) "song" else "version")} to play", pick(24, 19), Modifier.padding(bottom = pick(8, 2).dp), weight = 600)
        val lines = songs.map { it to it.byline } + versions.map { (s, v) -> s to v.name }
        for ((song, below) in lines.take(3)) Row(
            Modifier.fillMaxWidth().press { app.tab(Screen.Songs); app.open(Screen.SongPage(song.id)) }.height(pick(72, 58).dp).background(White).padding(horizontal = pick(20, 16).dp),
            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Txt(song.title, pick(19, 16), weight = 600, lines = 1); Txt(below, pick(15, 14), color = Soft, lines = 1) }
            Icon("M4.4 19a4.6 3.5 -20 1 0 9.2 -3a4.6 3.5 -20 1 0 -9.2 3zM12.2 16.4V3.5h2v12.9z", 30.dp, Green)
        }
        if (total > 3) Btn("See them all", height = 44, size = 15, pad = 20, fill = Felt) { app.tab(Screen.Songs) }
    }
}

@Composable
fun ProgressScreen(app: AppState, piano: Piano) = Column(Modifier.fillMaxSize()) {
    Header(app, piano)
    val today = app.today()
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val week = (0L..6L).map { monday.plusDays(it) }
    val minutes = week.map { app.progress.minutes(it) }
    Row(Modifier.weight(1f).padding(pick(28, 24).dp, pick(24, 12).dp), Arrangement.spacedBy(pick(32, 24).dp)) {
        Column(Modifier.width(pick(340, 290).dp).fillMaxHeight(), Arrangement.spacedBy(pick(16, 8).dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(pick(6, 2).dp)) {
                val run = app.streak
                Txt(if (run == 0) "Play today" else "$run ${plural(run, "day")} in a row", pick(36, 24), weight = 700)
                Txt("${minutes.sum()} ${plural(minutes.sum(), "minute")} this week. You can miss one day a week and keep your run.", pick(16, 14), color = Soft, lineHeight = 1.45.em)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.BottomStart) { Days(minutes, week.indexOf(today), Modifier.heightIn(max = 274.dp).fillMaxHeight()) }
            Txt("Minutes played each day", pick(15, 14), color = Soft)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(pick(12, 8).dp)) {
            Txt("Beat your best", pick(22, 18), Modifier.padding(top = pick(6, 0).dp), weight = 600)
            // The songs played most recently, with what's left to master first.
            val recent = remember(app.library, app.progress) {
                app.progress.plays.asReversed().filter { it.piece is PieceRef.OfSong && app.library.version(it.piece) != null }.map { it.piece }.distinct().take(12)
                    .sortedBy { stars(app.progress.best(it) ?: 0) == 3 }
            }
            if (recent.isEmpty()) Txt("The songs you play show up here.", pick(16, 14), color = Soft)
            for (piece in recent) BestLine(app, piece as PieceRef.OfSong)
        }
    }
}

/** A week of minutes as piano keys that fill up. */
@Composable
private fun Days(minutes: List<Int>, today: Int, modifier: Modifier) = Column(modifier.semantics { contentDescription = "Minutes played each day: " + minutes.take(today + 1).joinToString() }) {
    Box(Modifier.fillMaxWidth().height(pick(8, 5).dp).background(Ink))
    val full = maxOf(minutes.max(), DAILY_MINUTES) * 1.15f
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        minutes.forEachIndexed { i, m ->
            Column(Modifier.weight(1f), Arrangement.spacedBy(pick(8, 4).dp), Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).fillMaxWidth().clip(keyShape(9)).background(if (i > today) Pale else White), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(m / full).background(if (i == today) Yellow else Green))
                    if (m > 0) Txt("$m", 15, Modifier.padding(bottom = pick(8, 3).dp), weight = 600, color = if (i == today || m / full < 0.12f) Ink else White)
                }
                Txt(DayOfWeek.of(i + 1).getDisplayName(DayStyle.SHORT, Locale.ENGLISH), 14, weight = if (i == today) 600 else 400)
            }
        }
    }
}

@Composable
private fun BestLine(app: AppState, piece: PieceRef.OfSong) {
    val plays = app.progress.plays.filter { it.piece == piece }
    val best = plays.maxOf(Play::percent)
    Row(
        Modifier.fillMaxWidth().height(pick(86, 68).dp).background(White, RoundedCornerShape(10.dp)).padding(start = pick(18, 14).dp, end = 12.dp),
        Arrangement.spacedBy(pick(16, 12).dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Txt(app.title(piece), pick(17, 15), weight = 600, lines = 2)
            Txt("Level ${app.library.version(piece)?.level}, ${plays.size} ${if (plays.size == 1) "try" else "tries"}", 14, color = Soft, lines = 1)
        }
        Tries(plays.takeLast(4).map(Play::percent), Modifier.size(pick(112, 88).dp, 48.dp))
        Column(Modifier.width(62.dp), Arrangement.spacedBy(3.dp)) { Txt("$best%", 18, weight = 600); Stars(stars(best), 16.dp, Color(0xFFC3D3CB)) }
        Btn("Replay", height = 44, size = 15, pad = pick(22, 16), fill = Pale) { app.playSong(piece.song, piece.version) }
    }
}

@Composable
private fun Tries(percents: List<Int>, modifier: Modifier) = Canvas(modifier.semantics { contentDescription = "Last scores: " + percents.joinToString { "$it%" } }) {
    val edge = 12.dp.toPx()
    val points = percents.mapIndexed { i, p ->
        val x = if (percents.size == 1) size.width - edge else edge + (size.width - 2 * edge) * i / (percents.size - 1)
        Offset(x, (8.dp.toPx() + (size.height - 14.dp.toPx()) * (100 - p) / 45f).coerceAtMost(size.height - 6.dp.toPx()))
    }
    points.zipWithNext { a, b -> drawLine(Green, a, b, 2.5.dp.toPx()) }
    points.dropLast(1).forEach { drawCircle(Green, 4.dp.toPx(), it) }
    drawCircle(Yellow, 5.dp.toPx(), points.last())
    drawCircle(Ink, 5.dp.toPx(), points.last(), style = Stroke(1.5.dp.toPx()))
}
