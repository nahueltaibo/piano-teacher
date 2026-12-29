package com.nahueltaibo.pianoteacher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.nahueltaibo.pianoteacher.AppState
import com.nahueltaibo.pianoteacher.Screen
import com.nahueltaibo.pianoteacher.content.Lesson
import com.nahueltaibo.pianoteacher.content.plural
import com.nahueltaibo.pianoteacher.data.DAILY_MINUTES
import com.nahueltaibo.pianoteacher.listen.Piano

@Composable
fun LessonsScreen(app: AppState, piano: Piano) = Column(Modifier.fillMaxSize()) {
    Header(app, piano)
    val current = app.progress.lesson
    val lesson = app.library.lesson(current)
    Row(Modifier.fillMaxWidth().height(pick(112, 76).dp).padding(horizontal = pick(28, 24).dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(pick(6, 3).dp)) {
            Txt(lesson?.title ?: "Every lesson done", pick(36, 23), weight = 700, lines = 1)
            Txt(todayText(app.progress.minutes(app.today()), app.streak), pick(16, 14), color = Soft, lines = 1)
        }
        Btn(if (lesson == null) "Pick a song" else "Start lesson $current", height = pick(56, 48), size = pick(19, 16), pad = pick(28, 24), fill = Green, color = White) {
            if (lesson == null) app.tab(Screen.Songs) else app.startLesson(current)
        }
    }
    val units = app.library.units
    val home = units.indexOfFirst { u -> u.lessons.any { it.number == current } }.let { if (it < 0) units.lastIndex else it }
    var unit by remember(home) { mutableIntStateOf(home) }
    Path(app, unit, home, Modifier.weight(1f))
    Row(Modifier.fillMaxWidth().height(pick(104, 72).dp).background(Ink).padding(start = 3.dp, end = 3.dp, top = pick(6, 4).dp), Arrangement.spacedBy(3.dp)) {
        units.forEachIndexed { i, u ->
            val done = i < home || current > app.library.lessons.size
            Box(
                Modifier.weight(1f).height(if (i == unit) pick(92, 64).dp else pick(76, 54).dp).press(keyShape(9)) { unit = i }.semantics { selected = i == unit }
                    .background(if (done) Green else if (i == home) Yellow else Pale)
                    .padding(start = pick(9, 6).dp, end = pick(9, 6).dp, bottom = pick(10, 6).dp),
                contentAlignment = Alignment.BottomStart,
            ) { Txt(u.title, pick(15, 14), weight = 600, color = if (done) White else if (i == home) Ink else Soft, lineHeight = 1.2.em) }
        }
    }
}

internal fun todayText(played: Int, run: Int): String {
    val minutes = if (played < DAILY_MINUTES) "$played of $DAILY_MINUTES minutes played today" else "$played minutes played today"
    return if (run == 0) minutes else "$minutes, $run ${plural(run, "day")} in a row"
}

/** One unit's lessons along a winding road. The player's animal stands on the lesson they're on. */
@Composable
private fun Path(app: AppState, unit: Int, home: Int, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxWidth().clipToBounds()) {
    val lessons = app.library.units[unit].lessons
    val current = app.progress.lesson
    val gap = maxWidth.value / lessons.size
    val cy = maxHeight.value * pick(0.411f, 0.34f)
    val amp = pick(42f, 20f)
    val spots = lessons.indices.map { Offset(gap * (it + 0.5f), cy + if (it % 2 == 1) -amp else amp) }
    val road = buildList {
        if (unit > 0) add(Offset(-gap / 2, cy - amp))
        addAll(spots)
        if (unit < app.library.units.lastIndex) add(Offset(maxWidth.value + gap / 2, cy + if (lessons.size % 2 == 1) -amp else amp))
    }
    val reach = when {
        unit < home || current > app.library.lessons.size -> road.size
        unit > home -> 0
        else -> (if (unit > 0) 1 else 0) + current - lessons.first().number + 1
    }
    val width = pick(26, 16).dp
    Canvas(Modifier.fillMaxSize()) {
        val style = Stroke(width.toPx(), cap = StrokeCap.Round)
        drawPath(curve(road, density), Color(0xFFB4CDC1), style = style)
        if (reach > 1) drawPath(curve(road.take(reach), density), Green, style = style)
    }
    lessons.forEachIndexed { i, l -> Stop(app, l, current, spots[i]) }
}

private fun curve(points: List<Offset>, scale: Float) = Path().apply {
    if (points.isEmpty()) return@apply
    moveTo(points[0].x * scale, points[0].y * scale)
    points.zipWithNext { a, b ->
        val m = (a.x + b.x) / 2 * scale
        cubicTo(m, a.y * scale, m, b.y * scale, b.x * scale, b.y * scale)
    }
}

@Composable
private fun Stop(app: AppState, lesson: Lesson, current: Int, at: Offset) {
    val done = lesson.number < current
    val now = lesson.number == current
    val radius = if (now) pick(52, 34) else pick(42, 28)
    val width = pick(144, 128)
    val opens = if (done) "" else app.library.opensText(lesson.number, current)
    val stars = app.progress.lessonStars[lesson.number] ?: 0
    val says = "Lesson ${lesson.number}, ${lesson.title}" + (if (done) ", $stars of 3 stars" else if (now) ", up next" else ", not open yet") + (if (opens.isEmpty()) "" else ", $opens")
    val start = { app.startLesson(lesson.number) }
    val open = done || now
    Column(
        Modifier.offset((at.x - width / 2).dp, (at.y - radius).dp).width(width.dp)
            .then(if (open) Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = start) else Modifier)
            .clearAndSetSemantics { contentDescription = says; if (open) onClick { start(); true } },
        Arrangement.spacedBy(pick(9, 5).dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size((radius * 2).dp).background(if (done) Green else if (now) Yellow else Pale, CircleShape), contentAlignment = Alignment.Center) {
            if (now) Emoji(app.profile?.animal.orEmpty(), pick(66, 42)) else Txt("${lesson.number}", pick(28, 20), weight = 700, color = if (done) White else Soft)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(pick(5, 2).dp)) {
            Txt(lesson.title, pick(16, 14), weight = 600, color = if (open) Ink else Soft, align = TextAlign.Center, balanced = true)
            if (done) Stars(stars, 16.dp, Color(0xFFAFC6BB))
            if (opens.isNotEmpty()) Txt(opens, 14, color = Soft, lines = 1)
        }
    }
}
