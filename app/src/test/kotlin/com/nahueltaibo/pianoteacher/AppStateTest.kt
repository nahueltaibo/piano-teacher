package com.nahueltaibo.pianoteacher

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.nahueltaibo.pianoteacher.content.PieceRef
import com.nahueltaibo.pianoteacher.content.ownSongs
import com.nahueltaibo.pianoteacher.content.readScore
import com.nahueltaibo.pianoteacher.data.Store
import com.nahueltaibo.pianoteacher.play.Mode
import com.nahueltaibo.pianoteacher.ui.todayText
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppStateTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val app = AppState(LibraryTest.library, Store(context), context.getSharedPreferences("t", 0))

    private fun player(name: String) { app.addProfile(); app.edit(app.profiles.last().copy(name = name)); app.choose(app.profiles.last()) }
    private fun play(percent: Int, mode: Mode = Mode.PERFORM): Screen {
        val at = app.screen as Screen.Player
        return app.finish(at, mode, percent).also(app::replace)
    }

    @Test fun `a lesson goes through its pieces and opens the next one`() {
        player("Ana"); app.startLesson(1)
        assertEquals(PieceRef.Drill(1, 1), (play(90) as Screen.Results).next)
        app.replace(Screen.Player(PieceRef.Drill(1, 1), 1))
        assertEquals(1, app.progress.lesson)
        assertTrue(play(100) is Screen.LessonDone)
        assertEquals(2, app.progress.lesson); assertEquals(mapOf(1 to 3), app.progress.lessonStars)
    }

    @Test fun `passing in learn asks for perform and does not move on`() {
        player("Ana"); app.startLesson(1)
        val r = play(100, Mode.LEARN) as Screen.Results
        assertNull(r.next); assertTrue(r.nowPerform)
        app.tab(Screen.Lessons); app.startLesson(1)
        assertEquals(PieceRef.Drill(1, 0), (app.screen as Screen.Player).piece)
    }

    @Test fun `the last piece passed in learn does not finish the lesson`() {
        player("Ana"); app.startLesson(1); play(90); app.replace(Screen.Player(PieceRef.Drill(1, 1), 1))
        assertTrue((play(100, Mode.LEARN) as Screen.Results).nowPerform); assertEquals(1, app.progress.lesson)
        app.replace(Screen.Player(PieceRef.Drill(1, 1), 1)); assertTrue(play(80) is Screen.LessonDone); assertEquals(2, app.progress.lesson)
    }

    @Test fun `perform is not asked for before learn is passed, after a perform try, or outside a lesson`() {
        player("Ana"); app.startLesson(1)
        assertFalse((play(79, Mode.LEARN) as Screen.Results).nowPerform)
        app.replace(Screen.Player(PieceRef.Drill(1, 0), 1)); assertFalse((play(79) as Screen.Results).nowPerform)
        app.tab(Screen.Songs); app.playSong("ode-to-joy", "Melody"); assertFalse((play(90, Mode.LEARN) as Screen.Results).nowPerform)
    }

    @Test fun `a piece in a lesson starts in learn, and in perform once learn is passed`() {
        player("Ana"); app.changeMode(Mode.PERFORM); app.startLesson(1)
        assertEquals(Mode.LEARN, app.modeFor(app.screen as Screen.Player))
        play(90, Mode.LEARN); app.tab(Screen.Lessons); app.startLesson(1)
        assertEquals(Mode.PERFORM, app.modeFor(app.screen as Screen.Player))
        assertEquals(Mode.LEARN, app.modeFor(Screen.Player(PieceRef.Drill(1, 0), 1, Mode.LEARN)))
        app.playSong("ode-to-joy", "Melody"); assertEquals(Mode.PERFORM, app.modeFor(app.screen as Screen.Player))
    }

    @Test fun `in a lesson a perform score is compared with perform scores`() {
        player("Ana"); app.startLesson(1); play(100, Mode.LEARN)
        app.replace(Screen.Player(PieceRef.Drill(1, 0), 1)); assertNull((play(60) as Screen.Results).before)
        app.replace(Screen.Player(PieceRef.Drill(1, 0), 1)); assertEquals(60, (play(70) as Screen.Results).before)
    }

    @Test fun `stars of a lesson come from perform`() {
        player("Ana"); app.startLesson(1); play(100, Mode.LEARN); app.replace(Screen.Player(PieceRef.Drill(1, 0), 1)); play(82)
        for (mode in listOf(Mode.LEARN, Mode.PERFORM)) { app.replace(Screen.Player(PieceRef.Drill(1, 1), 1)); play(if (mode == Mode.LEARN) 100 else 84, mode) }
        assertEquals(2, (app.screen as Screen.LessonDone).stars)
    }

    @Test fun `a score below the pass mark does not move on`() {
        player("Ana"); app.startLesson(1)
        assertNull((play(79) as Screen.Results).next); assertEquals(1, app.progress.lesson)
    }

    @Test fun `a piece passed before still leads on after a worse try`() {
        player("Ana"); app.startLesson(1); play(90)
        app.replace(Screen.Player(PieceRef.Drill(1, 0), 1)); assertEquals(PieceRef.Drill(1, 1), (play(40) as Screen.Results).next)
    }

    @Test fun `a poor try at the end of a passed lesson shows the score`() {
        player("Ana"); app.startLesson(1); play(90); app.replace(Screen.Player(PieceRef.Drill(1, 1), 1)); play(90)
        app.replace(Screen.Player(PieceRef.Drill(1, 1), 1)); val r = play(40) as Screen.Results
        assertNull(r.next); assertEquals(90, r.before)
    }

    @Test fun `the goal is only counted until it is reached`() {
        assertEquals("6 of 10 minutes played today, 5 days in a row", todayText(6, 5))
        assertEquals("12 minutes played today, 1 day in a row", todayText(12, 1))
        assertEquals("0 of 10 minutes played today", todayText(0, 0))
    }

    @Test fun `a lesson left halfway starts where it was left`() {
        player("Ana"); app.startLesson(1); play(90); app.tab(Screen.Lessons); app.startLesson(1)
        assertEquals(PieceRef.Drill(1, 1), (app.screen as Screen.Player).piece)
    }

    @Test fun `repeating a passed lesson earns its bonus once`() {
        player("Ana"); app.startLesson(1); play(90); app.replace(Screen.Player(PieceRef.Drill(1, 1), 1)); play(90)
        app.tab(Screen.Lessons); app.startLesson(1)
        assertEquals(PieceRef.Drill(1, 0), (app.screen as Screen.Player).piece)
        assertEquals(PieceRef.Drill(1, 1), (play(90) as Screen.Results).next)
        app.replace(Screen.Player(PieceRef.Drill(1, 1), 1)); assertEquals(37, (play(90) as Screen.LessonDone).xp)
    }

    @Test fun `results compare with the best before`() {
        player("Ana"); app.playSong("ode-to-joy", "Melody")
        assertNull((play(87) as Screen.Results).before)
        app.replace(Screen.Player(PieceRef.OfSong("ode-to-joy", "Melody"), null)); assertEquals(87, (play(93) as Screen.Results).before)
    }

    @Test fun `players do not share progress or settings`() {
        player("Ana"); app.changeSpeed(60); app.playSong("ode-to-joy", "Melody"); play(90)
        player("Leo"); assertEquals(0, app.progress.xp); assertEquals(80, app.speed)
        app.choose(app.profiles.first()); assertEquals(60, app.speed); assertTrue(app.progress.xp > 0)
    }

    @Test fun `own songs can change while one is played`() {
        fun tune(level: Int) = ownSongs(listOf("a.xml" to readScore("a.xml", scoreXml(title = "Test Tune", tags = mapOf("level" to "$level")).byteInputStream())!!)).songs
        player("Ana"); app.useSongs(tune(9))
        val song = app.library.songs.single { it.own }
        val piece = PieceRef.OfSong(song.id, "Original")
        app.open(Screen.SongPage(song.id)); app.playSong(song.id, "Original")
        app.useSongs(emptyList())
        assertEquals("Test Tune", app.title(piece)); assertEquals(9, app.library.version(piece)?.level)
        val r = play(100) as Screen.Results
        assertEquals("Test Tune", r.title); assertEquals(72, r.xp)
        assertFalse(app.has(piece)); assertTrue(app.back()); assertEquals(Screen.SongPage(song.id), app.screen)
        app.choose(app.profiles.last()); assertEquals(100, app.progress.best(piece))
        app.useSongs(tune(3)); assertTrue(app.has(piece)); assertEquals(100, app.progress.best(piece))
    }

    @Test fun `new players get an animal nobody uses`() {
        repeat(3) { app.addProfile() }
        assertEquals(listOf("🦊", "🐼", "🦁"), app.profiles.map { it.animal })
    }
}
