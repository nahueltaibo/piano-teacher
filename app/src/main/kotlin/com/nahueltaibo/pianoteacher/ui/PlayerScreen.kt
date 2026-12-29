package com.nahueltaibo.pianoteacher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nahueltaibo.pianoteacher.AppState
import com.nahueltaibo.pianoteacher.Screen
import com.nahueltaibo.pianoteacher.content.PieceRef
import com.nahueltaibo.pianoteacher.listen.Piano
import com.nahueltaibo.pianoteacher.music.Engraving
import com.nahueltaibo.pianoteacher.music.Hand
import com.nahueltaibo.pianoteacher.play.Mode
import com.nahueltaibo.pianoteacher.play.Performance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Practice stops counting when nothing has been played for this long. */
private const val IDLE_SECONDS = 20.0
private const val SAVE_EVERY = 15.0

/** One go at a piece, and the time spent on it. */
class Session(val engraving: Engraving, mode: Mode, speed: Int) {
    var performance by mutableStateOf(Performance(engraving.piece, mode, speed))
    var running by mutableStateOf(true)
    var result by mutableStateOf<Screen?>(null)
    var tally by mutableStateOf(0 to 0)
    /** Keys on the screen's keyboard: the ones to find, and the ones just played right. */
    var wanted by mutableStateOf(emptySet<Int>())
    var right by mutableStateOf(emptySet<Int>())
    val frame = mutableLongStateOf(0L)

    private var rightUntil = 0.0
    private var clock = 0.0
    private var lastPlayed = 0.0
    private var unsaved = 0.0

    fun restart(mode: Mode, speed: Int) {
        performance = Performance(engraving.piece, mode, speed)
        result = null
        tally = 0 to 0
        running = true
    }

    fun heard(keys: IntArray, ago: Double) {
        lastPlayed = clock
        if (!running || performance.done) return
        val before = performance.wanted
        performance.heard(keys, ago)
        val hit = before intersect keys.toSet()
        if (hit.isNotEmpty()) { right = hit; rightUntil = clock + 0.35 }
        show()
    }

    fun tick(seconds: Double, save: (Int) -> Unit) {
        clock += seconds
        if (running && !performance.done) {
            performance.advance(seconds)
            if (clock - lastPlayed < IDLE_SECONDS) unsaved += seconds
            show()
        }
        if (clock > rightUntil && right.isNotEmpty()) right = emptySet()
        if (unsaved >= SAVE_EVERY) save(save)
        frame.longValue++
    }

    fun save(save: (Int) -> Unit) {
        val whole = unsaved.toInt()
        if (whole > 0) save(whole)
        unsaved -= whole
    }

    private fun show() {
        tally = performance.tally
        wanted = if (performance.waiting) performance.wanted else emptySet()
    }
}

@Composable
fun PlayerScreen(app: AppState, piano: Piano, at: Screen.Player, askForMic: () -> Unit) {
    val engraving by produceState<Engraving?>(null, at.piece) { value = withContext(Dispatchers.Default) { Engraving(app.library.piece(at.piece)) } }
    val ready = engraving
    if (ready == null) { Box(Modifier.fillMaxSize()); return }
    val session = remember(ready) { Session(ready, app.mode, app.speed) }
    LaunchedEffect(Unit) { askForMic() }
    LiveSession(app, piano, session)
    PlayerContent(app, at, session, canTap = !piano.hears)
}

/** Connects a session to the piano and the clock. */
@Composable
private fun LiveSession(app: AppState, piano: Piano, session: Session) {
    DisposableEffect(session) {
        piano.listener = { keys, at -> session.heard(keys, System.nanoTime() / 1e9 - at) }
        onDispose { piano.listener = null; piano.expect(emptySet()); session.save(app::played) }
    }
    LaunchedEffect(session) {
        var last = 0L
        var expected: Set<Int>? = null
        while (true) withFrameNanos { now ->
            session.tick(if (last == 0L) 0.0 else ((now - last) / 1e9).coerceAtMost(0.1), app::played)
            last = now
            val wanted = session.performance.wanted
            if (wanted != expected) { piano.expect(wanted); expected = wanted }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { session.running = false; session.save(app::played) }
    val view = LocalView.current
    DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
}

@Composable
fun PlayerContent(app: AppState, at: Screen.Player, session: Session, canTap: Boolean) = Column(Modifier.fillMaxSize()) {
    val e = session.engraving
    val p = session.performance
    val phone = LocalPhone.current
    val sizes = staffSizes(phone, e.staves.size == 2)
    val done = remember(p) { androidx.compose.runtime.derivedStateOf { session.frame.longValue; p.done } }.value
    LaunchedEffect(done) { if (done) { session.save(app::played); session.result = app.finish(at, p.mode, p.percent) } }

    fun change(mode: Mode) { if (mode != app.mode || session.result != null) { app.changeMode(mode); session.restart(mode, app.speed) } }
    fun speed(by: Int) { app.changeSpeed(app.speed + by); p.speed = app.speed }

    Row(Modifier.fillMaxWidth().height(pick(64, 48).dp).padding(horizontal = pick(28, 20).dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.offset(x = (-8).dp).press(label = "Back") { app.back() }.size(44.dp), contentAlignment = Alignment.CenterStart) { Icon(BACK, 20.dp, Ink, stroke = 2.4f) }
            Txt(app.title(at.piece), pick(20, 17), Modifier.offset(x = (-8).dp), weight = 600, lines = 1)
            Txt(about(app, at, e), 14, Modifier.weight(1f).padding(start = 6.dp), color = Soft, lines = 1)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(pick(20, 12).dp), verticalAlignment = Alignment.CenterVertically) {
            val (good, seen) = session.tally
            if (seen > 0) Txt("$good of $seen right", pick(16, 14), weight = 600, lines = 1)
            Row(Modifier.background(White, RoundedCornerShape(8.dp))) {
                for (m in Mode.entries) {
                    val on = p.mode == m
                    Box(
                        Modifier.press(RoundedCornerShape(8.dp)) { change(m) }.semantics { selected = on }.height(44.dp).background(if (on) Green else White).padding(horizontal = pick(16, 12).dp),
                        contentAlignment = Alignment.Center,
                    ) { Txt(if (m == Mode.LEARN) "Learn" else "Perform", pick(16, 14), weight = 600, color = if (on) White else Ink, lines = 1) }
                }
            }
            Row(Modifier.background(White, RoundedCornerShape(8.dp)), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.press(label = "Slower") { speed(-10) }.size(44.dp), contentAlignment = Alignment.Center) { Txt("−", 22) }
                Box(Modifier.widthIn(min = 44.dp), contentAlignment = Alignment.Center) { Txt("${app.speed}%", pick(16, 14), weight = 600, lines = 1) }
                Box(Modifier.press(label = "Faster") { speed(10) }.size(44.dp), contentAlignment = Alignment.Center) { Txt("+", 22) }
            }
            Box(Modifier.press(RoundedCornerShape(8.dp), if (session.running) "Pause" else "Play") { session.running = !session.running }.size(48.dp, 44.dp).background(Ink), contentAlignment = Alignment.Center) {
                Icon(if (session.running) "M7 5h4v14H7zM13 5h4v14h-4z" else "M8 5l11 7-11 7z", 22.dp, White)
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(sizes.height.dp)) {
        StaffView(e, p, session.frame, app.letters, Modifier.fillMaxSize().semantics { contentDescription = "Notes to play" })
        val result = session.result
        if (result != null) Row(Modifier.fillMaxSize().background(White), Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            Txt(if (at.piece is PieceRef.Drill) "Drill finished" else "Song finished", 26, weight = 700)
            Btn("See your score", height = 52, size = 18, pad = 26, fill = Green, color = White) { app.replace(result) }
        }
    }
    val range = remember(e) { keyRange(e) }
    Keyboard(range, session.wanted, session.right, app.letters, Modifier.weight(1f).fillMaxWidth(), if (canTap) { key -> session.heard(intArrayOf(key), 0.0) } else null)
}

private fun about(app: AppState, at: Screen.Player, e: Engraving): String {
    val hands = if (e.staves.size == 2) "both hands" else if (Hand.LEFT in e.piece.hands) "left hand" else "right hand"
    return (at.lesson?.let { "Lesson $it" } ?: "Level ${app.library.version(at.piece)?.level}") + ", $hands"
}
