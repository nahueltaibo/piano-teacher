package com.nahueltaibo.pianoteacher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nahueltaibo.pianoteacher.AppState
import com.nahueltaibo.pianoteacher.Screen
import com.nahueltaibo.pianoteacher.content.PieceRef
import com.nahueltaibo.pianoteacher.content.Song
import com.nahueltaibo.pianoteacher.content.SongFilter
import com.nahueltaibo.pianoteacher.content.SongRow
import com.nahueltaibo.pianoteacher.content.Version
import com.nahueltaibo.pianoteacher.content.plural
import com.nahueltaibo.pianoteacher.data.stars
import com.nahueltaibo.pianoteacher.listen.Piano
import com.nahueltaibo.pianoteacher.play.Mode
import kotlin.math.roundToInt

private val SUBJECTS = listOf("Disney", "Movies", "Classical", "Modern", "Jazz", "Kids", "Folk", "Holiday", "Hymns", "Opera", "Marches")
private val LEVELS = listOf("Any level", "1–2", "3–4", "5–6", "7–8", "9–10")

@Composable
fun SongsScreen(app: AppState, piano: Piano) = Column(Modifier.fillMaxSize()) {
    Header(app, piano)
    val filter = app.filter
    val reached = app.progress.lesson
    val visible = remember(filter.harder, reached) { app.library.visible(filter.harder, reached) }
    val rows = remember(filter, reached) { app.library.rows(filter, reached) }
    Row(Modifier.weight(1f).padding(start = pick(28, 24).dp, end = pick(28, 24).dp, top = pick(20, 12).dp), Arrangement.spacedBy(pick(24, 16).dp)) {
        Subjects(app, filter, reached, visible)
        Column(Modifier.weight(1f), Arrangement.spacedBy(pick(16, 10).dp)) {
            Filters(app, filter, reached, visible)
            val list = rememberLazyListState()
            LaunchedEffect(filter) { list.scrollToItem(0) }
            val keys = visible.maxOfOrNull { it.versions.size } ?: 1
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(rows, { it.song.id }) { SongLine(app, it, filter, reached, keys) }
                if (rows.isEmpty()) item { NoSongs(app, visible.isEmpty()) }
            }
        }
    }
}

@Composable
private fun NoSongs(app: AppState, early: Boolean) = Column(Modifier.padding(18.dp, 32.dp), Arrangement.spacedBy(14.dp)) {
    val first = remember { app.library.songs.minOf { s -> s.versions.minOf { it.opensAt } } }
    Txt(if (early) "Your first song opens in lesson $first." else "No songs match.", 17)
    Btn(if (early) "Show harder songs" else "Show all songs", height = 44, size = 15, pad = 20, fill = Green, color = White) {
        app.filter = SongFilter(harder = early || app.filter.harder)
    }
}

@Composable
private fun Subjects(app: AppState, filter: SongFilter, reached: Int, visible: List<SongRow>) =
    Column(Modifier.width(pick(208, 186).dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 12.dp), Arrangement.spacedBy(pick(4, 2).dp)) {
        Row(Modifier.fillMaxWidth().height(44.dp).background(White, RoundedCornerShape(8.dp)).padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Icon("M4 10.5a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0M15.5 15.5L21 21", 18.dp, Soft, stroke = 2.4f)
            BasicTextField(
                filter.query, { app.filter = filter.copy(query = it) }, Modifier.weight(1f).semantics { contentDescription = "Search songs" }, singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 15.sp, fontFamily = Lexend), cursorBrush = SolidColor(Green),
                decorationBox = { inner -> Box { if (filter.query.isEmpty()) Txt("Song or film", 15, color = Soft, lines = 1); inner() } },
            )
        }
        Row(
            Modifier.fillMaxWidth().press(RoundedCornerShape(8.dp), role = Role.Checkbox) { app.filter = SongFilter(harder = !filter.harder, query = filter.query) }
                .semantics { selected = filter.harder }.height(44.dp).padding(horizontal = pick(14, 10).dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) { Txt("Show harder songs", pick(15, 14), weight = 600, lines = 1); Check(filter.harder, 24.dp) }
        Spacer(Modifier.height(pick(4, 2).dp))
        val here = remember(visible) { visible.flatMap { it.song.subjects }.toSet() }
        val counts = remember(filter.copy(subject = null), reached) { app.library.rows(filter.copy(subject = null), reached) }
        for (s in listOf(null) + (SUBJECTS + (here - SUBJECTS.toSet()).sorted()).filter { it in here || it == filter.subject }) {
            val on = s == filter.subject
            Row(
                Modifier.fillMaxWidth().press(RoundedCornerShape(8.dp)) { app.filter = filter.copy(subject = s) }.semantics { selected = on }
                    .height(44.dp).background(if (on) Ink else Color.Transparent).padding(horizontal = 14.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically,
            ) {
                Txt(s ?: "All songs", pick(16, 15), weight = if (on) 600 else 500, color = if (on) White else Ink, lines = 1)
                Txt("${counts.count { s == null || s in it.song.subjects }}", 14, weight = 500, color = if (on) White else Ink)
            }
        }
        Box(Modifier.press(RoundedCornerShape(8.dp)) { app.open(Screen.Credits) }.height(44.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
            Txt("Credits", 14, color = Soft)
        }
    }

@Composable
private fun Filters(app: AppState, filter: SongFilter, reached: Int, visible: List<SongRow>) {
    val levels = remember(visible) { listOf(0) + (1..5).filter { l -> visible.any { r -> r.versions.any(SongFilter(levels = l)::fits) } } }
    val twoHands = remember(visible) { visible.any { r -> r.versions.any { it.hands == 2 } } }
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (levels.size > 2 || twoHands) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (l in levels) Choice(LEVELS[l], l == filter.levels, keyShape(8)) { app.filter = filter.copy(levels = l) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((h, name) in listOf(1 to "One hand", 2 to "Two hands")) Choice(name, h == filter.hands, RoundedCornerShape(8.dp)) { app.filter = filter.copy(hands = if (filter.hands == h) 0 else h) }
            }
        } else if (visible.isNotEmpty()) {
            val more = app.library.lesson(reached + 1)?.newSongs?.size ?: 0
            Txt(if (more > 0) "Lesson ${reached + 1} opens $more more ${plural(more, "song")}" else "Songs you can play now", pick(18, 16), weight = 600)
        }
    }
}

@Composable
private fun Choice(text: String, on: Boolean, shape: androidx.compose.ui.graphics.Shape, onClick: () -> Unit) = Box(
    Modifier.press(shape, onClick = onClick).semantics { selected = on }.widthIn(min = 44.dp).height(44.dp).background(if (on) Yellow else White).padding(horizontal = pick(14, 10).dp),
    contentAlignment = Alignment.Center,
) { Txt(text, 15, weight = 600, lines = 1) }

@Composable
private fun SongLine(app: AppState, row: SongRow, filter: SongFilter, reached: Int, keys: Int) = Row(
    Modifier.fillMaxWidth().press(RoundedCornerShape(8.dp)) { app.open(Screen.SongPage(row.song.id)) }.height(pick(68, 60).dp).background(White).padding(horizontal = pick(18, 14).dp),
    Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Txt(row.song.title, pick(18, 16), weight = 600, lines = 1)
        Txt(row.song.byline, 14, color = Soft, lines = 1)
    }
    if (row.opensAt > reached) Txt("Lesson ${row.opensAt}", 14, color = Soft, lines = 1)
    else Stars(row.song.versions.maxOf { stars(app.progress.best(PieceRef.OfSong(row.song.id, it.name)) ?: 0) }, 18.dp, Color(0xFFD3DFD9))
    Row(Modifier.width((keys * 32 - 3).dp).semantics(true) { contentDescription = "Versions at level " + row.versions.joinToString { "${it.level}" } }, Arrangement.spacedBy(3.dp)) {
        for (v in row.versions) {
            val on = filter.picky && filter.fits(v)
            val open = v.opensAt <= reached
            Box(Modifier.size(29.dp, 36.dp).background(if (on) Yellow else if (open) Ebony else Color(0xFFD5E2DB), keyShape(5)).padding(bottom = 6.dp), contentAlignment = Alignment.BottomCenter) {
                Txt("${v.level}", 15, weight = 600, color = if (on || !open) Ink else White, lines = 1)
            }
        }
    }
}

private fun Version.about(song: Song): String {
    val what = when (name) {
        "Melody" -> "One hand, the tune only"
        "Easy" -> "Two hands, left holds long notes"
        "Medium" -> "Two hands, chords in the left"
        "Full" -> "Two hands, moving left hand"
        "Original" -> if (song.folder == "songs") "Two hands, as ${song.composer.substringAfterLast(' ')} wrote it" else "Two hands, from your sheet music"
        else -> if (hands == 2) "Two hands" else "One hand"
    }
    return if (fits) what else "$what. Some notes are past a 61-key piano"
}

@Composable
fun SongScreen(app: AppState, song: Song) = Column(Modifier.fillMaxSize()) {
    val pad = pick(28, 24).dp
    val reached = app.progress.lesson
    Row(Modifier.padding(start = pad, top = pick(8, 2).dp)) { BackLink("Songs") { app.back() } }
    // Starts on the hardest version this player has reached but not mastered.
    var picked by remember(song.id) {
        val open = song.versions.filter { it.opensAt <= reached }
        mutableStateOf(open.firstOrNull { (app.progress.best(PieceRef.OfSong(song.id, it.name)) ?: 0) < 95 } ?: open.lastOrNull() ?: song.versions.first())
    }
    Row(Modifier.weight(1f).padding(start = pad, end = pad, top = pick(4, 0).dp, bottom = pick(28, 12).dp), Arrangement.spacedBy(pick(32, 20).dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(pick(18, 10).dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Txt(song.title, if (song.title.length > 32) pick(32, 22) else pick(44, 28), weight = 700)
                Txt(song.byline, pick(17, 14), color = Soft)
            }
            Column(verticalArrangement = Arrangement.spacedBy(pick(6, 4).dp)) {
                for (v in song.versions) VersionLine(app, song, v, v == picked, reached) { picked = v }
            }
        }
        Column(Modifier.width(pick(336, 320).dp).fillMaxHeight().background(White, RoundedCornerShape(14.dp)).padding(pick(22, 12).dp), Arrangement.spacedBy(pick(20, 4).dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(pick(6, 4).dp)) {
                for ((mode, about) in listOf(Mode.LEARN to "Waits for you until you play the right note.", Mode.PERFORM to "Keeps going. Scores your notes and timing.")) {
                    val on = app.mode == mode
                    val color = if (on) White else Ink
                    Column(
                        Modifier.fillMaxWidth().press { app.changeMode(mode) }.semantics { selected = on }.background(if (on) Ink else Pale).padding(pick(16, 14).dp, pick(14, 8).dp),
                        Arrangement.spacedBy(pick(4, 0).dp),
                    ) {
                        Txt(if (mode == Mode.LEARN) "Learn" else "Perform", pick(18, 16), weight = 600, color = color)
                        Txt(about, pick(15, 13), color = color, lineHeight = 1.35.em)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(pick(6, 0).dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Txt("Speed", pick(16, 15), weight = 600); Txt("${app.speed}%", pick(16, 15), weight = 600) }
                SpeedSlider(app.speed, app::changeSpeed)
            }
            Row(Modifier.fillMaxWidth().press(role = Role.Checkbox) { app.changeLetters(!app.letters) }.semantics { selected = app.letters }.height(44.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Txt("Show note letters", pick(16, 15), weight = 600); Check(app.letters, 26.dp)
            }
            Spacer(Modifier.weight(1f))
            Btn("Play", Modifier.fillMaxWidth(), height = pick(58, 48), size = pick(20, 18), fill = Green, color = White) { app.playSong(song.id, picked.name) }
        }
    }
}

@Composable
private fun VersionLine(app: AppState, song: Song, v: Version, on: Boolean, reached: Int, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().press(onClick = onClick).semantics { selected = on }.height(pick(112, 72).dp).background(if (on) Yellow else White).padding(start = pick(20, 14).dp, end = pick(18, 14).dp),
    Arrangement.spacedBy(pick(18, 14).dp),
) {
    Box(Modifier.size(pick(44, 36).dp, pick(84, 54).dp).background(Ebony, keyShape(8)).padding(bottom = pick(10, 6).dp), contentAlignment = Alignment.BottomCenter) {
        Txt("${v.level}", pick(22, 18), weight = 700, color = White)
    }
    val soft = if (on) Ink else Soft
    Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(pick(4, 2).dp, Alignment.CenterVertically)) {
        Txt(v.name, pick(18, 16), weight = 600)
        Txt(v.about(song), pick(15, 14), color = soft, lines = 2)
    }
    val best = app.progress.best(PieceRef.OfSong(song.id, v.name))
    Column(Modifier.fillMaxHeight(), Arrangement.spacedBy(pick(4, 2).dp, Alignment.CenterVertically), Alignment.End) {
        Stars(stars(best ?: 0), 18.dp, if (on) Color(0xFFD99A12) else Color(0xFFD3DFD9), on = if (on) Ink else Yellow)
        Txt(if (best != null) "Best $best%" else if (v.opensAt > reached) "From lesson ${v.opensAt}" else "Not played yet", 14, color = soft, lines = 1)
    }
}

@Composable
private fun SpeedSlider(speed: Int, onChange: (Int) -> Unit) {
    val change by rememberUpdatedState(onChange)
    Box(
        Modifier.fillMaxWidth().height(pick(44, 36).dp)
            .semantics {
                contentDescription = "Speed"
                progressBarRangeInfo = ProgressBarRangeInfo(speed.toFloat(), 40f..120f, 7)
                setProgress { change((it / 10).roundToInt() * 10); true }
            }
            .pointerInput(Unit) { detectTapGestures { change(speedAt(it.x, size.width, 9.dp.toPx())) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { p, _ -> p.consume(); change(speedAt(p.position.x, size.width, 9.dp.toPx())) } }
            .drawBehind {
                val r = 9.dp.toPx(); val h = 6.dp.toPx(); val y = size.height / 2
                val x = r + (size.width - 2 * r) * (speed - 40) / 80f
                drawRoundRect(Color(0xFFD3DFD9), Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h))
                drawRoundRect(Green, Offset(0f, y - h / 2), Size(x, h), CornerRadius(h))
                drawCircle(Green, r, Offset(x, y))
            },
    )
}

private fun speedAt(x: Float, width: Int, edge: Float) = 40 + ((x - edge) / (width - 2 * edge) * 8).roundToInt().coerceIn(0, 8) * 10
