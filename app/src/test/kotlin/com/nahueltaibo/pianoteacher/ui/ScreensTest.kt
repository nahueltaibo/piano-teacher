package com.nahueltaibo.pianoteacher.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.nahueltaibo.pianoteacher.AppState
import com.nahueltaibo.pianoteacher.FakeFolders
import com.nahueltaibo.pianoteacher.LibraryTest
import com.nahueltaibo.pianoteacher.Screen
import com.nahueltaibo.pianoteacher.fixture
import com.nahueltaibo.pianoteacher.scoreXml
import com.nahueltaibo.pianoteacher.content.PieceRef
import com.nahueltaibo.pianoteacher.content.SongFolder
import com.nahueltaibo.pianoteacher.data.Store
import com.nahueltaibo.pianoteacher.listen.MicState
import com.nahueltaibo.pianoteacher.listen.Piano
import com.nahueltaibo.pianoteacher.music.Engraving
import com.nahueltaibo.pianoteacher.play.Mark
import com.nahueltaibo.pianoteacher.play.Mode
import com.nahueltaibo.pianoteacher.update.ReleaseHttp
import com.nahueltaibo.pianoteacher.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** Draws every screen with real content. Run with -Pshots=<folder> to save the pictures. */
abstract class ScreensTest(private val phone: Boolean, private val size: String = if (phone) "Phone" else "") {
    @get:Rule val rule = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.of(2026, 12, 31)
    private val store = Store(context)
    private val app = AppState(LibraryTest.library, store, context.getSharedPreferences("t", 0)) { today }
    private val piano = Piano(context)

    /** A family of three, with Ana reaching [lesson]. */
    private fun family(lesson: Int = 10) {
        val ana = store.addProfile("Ana", "🦊"); store.addProfile("Leo", "🐼"); store.addProfile("Mia", "🦁")
        for (n in 1 until lesson) store.passLesson(ana, n, if (n % 3 == 0) 2 else 3, 40)
        listOf(12, 9, 15, 0, 8, 11).forEachIndexed { i, m -> store.addSeconds(ana, today.minusDays(i.toLong()), m * 60) }
        val open = app.library.rows(com.nahueltaibo.pianoteacher.content.SongFilter(), lesson).filter { it.opensAt <= lesson }
        for ((i, row) in open.take(6).withIndex()) for (p in listOf(62, 71, 78, 87).take(1 + i % 4)) store.savePlay(ana, PieceRef.OfSong(row.song.id, row.versions[0].name), Mode.LEARN, p + i, 30)
        app.select(ana); app.choose(app.profiles.first())
    }

    private lateinit var view: View
    private fun shoot(name: String, content: @Composable () -> Unit) {
        rule.setContent { view = LocalView.current; FitScreen(1f) { Box(Modifier.fillMaxSize().background(Felt)) { content() } } }
        save(name)
    }

    private fun save(name: String) {
        val folder = System.getProperty("shots").orEmpty().ifEmpty { return }
        File(folder).mkdirs()
        File(folder, name + size + ".png").outputStream().use { out ->
            val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            rule.runOnIdle { view.draw(Canvas(picture)) }
            picture.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    @Test fun `each screen size gets the layout it fits`() = shoot("Fit") { assertEquals(phone, LocalPhone.current) }

    @Test fun who() { family(); app.who(); shoot("Main") { WhoScreen(app) }; rule.onNodeWithText("Leo").performClick(); assertEquals("Leo", app.profile?.name) }
    @Test fun nobodyYet() { shoot("MainEmpty") { WhoScreen(app) } }
    /** An updater that found a newer version. */
    private fun updater(problem: String? = null) = Updater(1, "1.0.1", "", object : ReleaseHttp {
        override suspend fun text(url: String) = """{"tag_name":"v1.1.7","assets":[{"name":"a.apk","browser_download_url":"https://example.com/a.apk"}]}"""
        override suspend fun download(url: String, file: File, progress: (Float) -> Unit) {}
    }, { problem }, File(""), CoroutineScope(Dispatchers.Unconfined))

    @Test fun updateOffer() {
        family(); app.who()
        val updates = updater("Allow Piano teacher to install apps, then try again.").apply { check() }
        shoot("Update") { Box { WhoScreen(app); UpdateOffer(updates, Modifier.align(Alignment.BottomCenter)) } }
        rule.onNodeWithText("Update").performClick()
        rule.onNodeWithText("Try again").assertIsDisplayed()
        save("UpdateProblem")
        rule.onNodeWithContentDescription("Not now").performClick()
        rule.onNodeWithText("Try again").assertDoesNotExist()
    }
    @Test fun profilesWithVersion() {
        family()
        shoot("ProfilesVersion") { CompositionLocalProvider(LocalUpdater provides updater()) { ProfilesScreen(app, app.profiles[0].id) } }
        rule.onNodeWithText("Version 1.0.1").assertIsDisplayed()
        rule.onNodeWithText("Check for updates").performClick()
        rule.onNodeWithText("Version 1.1.7 is ready to install.").assertIsDisplayed()
    }
    @Test fun profiles() { family(); shoot("Profiles") { ProfilesScreen(app, app.profiles[0].id) } }
    private val folders = FakeFolders()
    private fun folder() = SongFolder(folders, context.getSharedPreferences("f", 0), CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined) { app.useSongs(it) }
    private val scores = android.net.Uri.parse("content://files/tree/Scores")

    @Test fun songFolderRow() {
        family(); app.select(app.profiles[0].id); shoot("ProfilesFolder") { ProfilesScreen(app, app.profiles[0].id) }
        rule.onNodeWithText("Song folder").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(Screen.Folder, app.screen); app.back(); assertTrue(app.screen is Screen.Profiles)
    }
    @Test fun songFolderNone() {
        family(); val folder = folder(); var asked = 0
        shoot("FolderNone") { SongFolderContent(folder, emptyList(), {}) { asked++; folder.cannotChoose() } }
        rule.onNodeWithText("Read again").assertDoesNotExist()
        rule.onNodeWithText("Choose folder").assertIsDisplayed().performClick()
        assertEquals(1, asked); rule.onNodeWithText("This device has no app for choosing folders.").assertIsDisplayed()
    }
    @Test fun songFolder() {
        family()
        for (i in 1..12) folders.put("broken $i.musicxml", "<score-partwise>")
        folders.put("tune.musicxml", scoreXml(title = "Test Tune"))
        val folder = folder().apply { choose(scores) }
        shoot("Folder") { SongFolderScreen(app, folder) }
        for (text in listOf("Scores", "1 song read", "12 files left out", "Songs above a player’s lesson appear with “Show harder songs”.", "Change folder")) rule.onNodeWithText(text).assertIsDisplayed()
        folders.files.clear(); rule.onNodeWithText("Read again").assertIsDisplayed().performClick()
        rule.onNodeWithText("There are no MusicXML files in this folder.").assertIsDisplayed()
        folders.error = SecurityException(); rule.onNodeWithText("Read again").performClick()
        rule.onNodeWithText("The app isn’t allowed to read this folder any more. Choose it again.").assertIsDisplayed()
        rule.onNodeWithText("Stop using this folder").assertIsDisplayed().performClick()
        rule.onNodeWithText("No folder chosen").assertIsDisplayed()
    }
    @Test fun songFolderList() {
        family()
        for (i in 1..60) folders.put("tune $i.musicxml", scoreXml(title = "Test Tune $i with quite a long name to fit", tags = mapOf("level" to "${1 + i % 10}")))
        folders.put("waltz.musicxml", fixture("two-staves.musicxml").decodeToString()); folders.put("zz.musicxml", "")
        val folder = folder().apply { choose(scores) }
        shoot("FolderSongs") { SongFolderScreen(app, folder) }
        rule.onNodeWithText("61 songs read").assertIsDisplayed(); rule.onNodeWithText("1 file left out").assertIsDisplayed()
        val waltz = app.library.songs.single { it.title == "The Test Bench Waltz" }
        rule.onNodeWithTag("files").performScrollToNode(hasText(waltz.title))
        save("FolderSongsEnd")
        for (v in waltz.versions) rule.onNodeWithText("${v.name}, level ${v.level}, from lesson ${v.opensAt}").assertIsDisplayed()
    }
    @Test fun ownSongOnItsScreens() {
        family(); folders.put("tune.musicxml", scoreXml(title = "Test Tune", tags = mapOf("level" to "1")))
        val folder = folder().apply { choose(scores) }
        val piece = PieceRef.OfSong(app.library.songs.single { it.own }.id, "Original")
        store.savePlay(app.profile!!.id, piece, Mode.LEARN, 70, 30); app.choose(app.profile!!)
        app.tab(Screen.Progress)
        shoot("OwnSong") {
            when (val s = app.screen) {
                Screen.Progress -> ProgressScreen(app, piano)
                Screen.Songs -> SongsScreen(app, piano)
                is Screen.SongPage -> app.library.song(s.song)?.let { SongScreen(app, it) } ?: SongGone(app)
                is Screen.Results -> ResultsScreen(app, s)
                else -> {}
            }
        }
        rule.onNodeWithText("Test Tune").performScrollTo().assertIsDisplayed()
        folder.stop(); rule.onNodeWithText("Test Tune").assertDoesNotExist()
        app.open(Screen.Results(piece, "Test Tune", null, 70, 60, 20, null, Mode.LEARN)); rule.onNodeWithText("Play it again").assertDoesNotExist()
        app.open(Screen.SongPage(piece.song)); rule.onNodeWithText("This song isn’t in your folder any more.").assertIsDisplayed()
        folder.choose(scores); rule.onNodeWithText("Test Tune").assertIsDisplayed()
        app.tab(Screen.Songs); app.filter = app.filter.copy(query = "test tune", harder = true); rule.onNodeWithText("Test Tune").assertIsDisplayed()
        folder.stop(); rule.onNodeWithText("No songs match.").assertIsDisplayed()
    }
    @Test fun lessons() { family(); shoot("Home") { LessonsScreen(app, piano) } }
    @Test fun lessonsAtTheStart() { family(1); shoot("HomeStart") { LessonsScreen(app, piano) } }
    @Test fun lessonsAtTheEnd() { family(39); shoot("HomeEnd") { LessonsScreen(app, piano) } }
    @Test fun songs() { family(); app.tab(Screen.Songs); shoot("Songs") { SongsScreen(app, piano) } }
    @Test fun songsHarder() { family(); app.filter = app.filter.copy(harder = true); app.tab(Screen.Songs); shoot("SongsHarder") { SongsScreen(app, piano) } }
    @Test fun noSongsYet() { family(1); app.tab(Screen.Songs); shoot("SongsNone") { SongsScreen(app, piano) } }
    @Test fun song() { family(); shoot("Song") { SongScreen(app, app.library.song("ode-to-joy")!!) } }
    @Test fun progress() { family(); app.tab(Screen.Progress); shoot("Progress") { ProgressScreen(app, piano) } }
    @Test fun progressAtTheStart() { store.addProfile("Ana", "🦊"); app.select(1); app.choose(app.profiles[0]); app.tab(Screen.Progress); shoot("ProgressStart") { ProgressScreen(app, piano) } }
    @Test fun credits() { family(); shoot("Credits") { CreditsScreen(app) } }
    @Test fun connectCable() = shoot("Connect") { ConnectContent(true, "", MicState.BROKEN, setOf(64), {}, {}, {}) }
    @Test fun connectNothing() = shoot("ConnectNothing") { ConnectContent(false, "", MicState.NOT_ALLOWED, emptySet(), {}, {}, {}) }

    private val ode = PieceRef.OfSong("ode-to-joy", "Melody")
    @Test fun results() { family(); shoot("Results") { ResultsScreen(app, Screen.Results(ode, "Ode to Joy", null, 93, 87, 38, null, Mode.PERFORM)) } }
    @Test fun resultsBelowTheMark() { family(); shoot("ResultsLow") { ResultsScreen(app, Screen.Results(ode, "Ode to Joy", 8, 63, 71, 29, null, Mode.PERFORM)) } }
    @Test fun resultsWithMoreToCome() { family(); shoot("ResultsNext") { ResultsScreen(app, Screen.Results(ode, "Ode to Joy", 8, 83, null, 29, PieceRef.Drill(8, 1), Mode.PERFORM)) } }
    @Test fun resultsAskForPerform() {
        family()
        shoot("ResultsPerform") { ResultsScreen(app, Screen.Results(ode, "Ode to Joy", 8, 92, null, 29, null, Mode.LEARN, nowPerform = true)) }
        rule.onNodeWithText("Ode to Joy. Now get 80% in Perform to go on.").assertIsDisplayed()
        rule.onNodeWithText("Next").assertDoesNotExist(); rule.onNodeWithText("Play it again").assertIsDisplayed(); rule.onNodeWithText("Back to lessons").assertIsDisplayed()
        rule.onNodeWithText("Play it in Perform").assertIsDisplayed().performClick()
        assertEquals(Screen.Player(ode, 8, Mode.PERFORM), app.screen)
    }
    @Test fun switchingModeInALessonKeepsTheSetting() {
        val s = player("PlayerSwitch", PieceRef.Drill(1, 0), 0, lesson = 1)
        rule.onNodeWithText("Perform").performClick()
        assertEquals(Mode.PERFORM, s.performance.mode); assertEquals(Mode.LEARN, app.mode)
    }
    @Test fun lessonDone() { family(); shoot("LessonDone") { LessonDoneScreen(app, Screen.LessonDone(9, 3, 70)) } }
    @Test fun lessonDoneWithVersions() { family(); shoot("LessonDoneVersions") { LessonDoneScreen(app, Screen.LessonDone(app.library.lessons.first { l -> app.library.lesson(l.number + 1)?.newSongs?.isEmpty() == true && app.library.songs.any { s -> s.versions.any { it.opensAt == l.number + 1 } } }.number, 2, 70)) } }

    /** Plays the first [notes] steps right and stops at the next one. */
    private fun player(name: String, piece: PieceRef, notes: Int, wrong: Boolean = false, mode: Mode = Mode.LEARN, lesson: Int? = null): Session {
        if (app.profile == null) family()
        app.changeMode(mode)
        val s = Session(Engraving(app.library.piece(piece)), mode, 80)
        var played = 0
        repeat(60 * 120) {
            if (played == notes && (mode == Mode.PERFORM || s.performance.waiting)) return@repeat
            s.tick(1 / 60.0) {}
            if (played < notes && (if (mode == Mode.LEARN) s.performance.waiting else s.performance.pos >= s.engraving.piece.steps[played].beat && s.performance.wanted.isNotEmpty())) { s.heard(s.performance.wanted.toIntArray(), 0.0); played++ }
        }
        if (wrong) s.heard(intArrayOf(s.performance.wanted.first() + 1), 0.0)
        shoot(name) { PlayerContent(app, Screen.Player(piece, lesson), s, true) }
        return s
    }

    @Test fun playerLearn() { player("Player", ode, 5) }
    @Test fun playerWrong() { val s = player("PlayerWrong", ode, 5, wrong = true); assertTrue(s.performance.wrong) }
    @Test fun playerTwoHands() { player("PlayerPerform", twoHands(1..5), 14, mode = Mode.PERFORM) }
    @Test fun playerHardest() { player("PlayerHard", twoHands(10..10), 12, mode = Mode.PERFORM) }
    @Test fun playerDrill() { player("PlayerDrill", PieceRef.Drill(12, 0), 3, lesson = 12) }
    @Test fun playerDraggedBack() {
        val s = player("PlayerRunning", ode, 5)
        val at = s.performance.pos
        rule.onNodeWithContentDescription("Pause").assertIsDisplayed()
        rule.onNodeWithContentDescription("Notes to play").performTouchInput { swipe(center, center + Offset(width / 4f, 0f), 600) }
        rule.waitForIdle()
        save("PlayerPaused")
        val back = s.performance.pos
        assertFalse(s.running); assertTrue("$back is before $at", back < at)
        assertTrue("rests on a note", s.engraving.piece.steps.any { kotlin.math.abs(it.beat - back) < 1e-4 })
        assertEquals(5 to 5, s.tally)
        rule.onNodeWithContentDescription("Play").performClick()
        assertTrue(s.running); assertTrue(s.tally.second < 5)
        s.tick(0.1) {}; assertTrue(s.performance.waiting); assertEquals(back, s.performance.pos, 1e-3)
        rule.onNodeWithContentDescription("Start again").performClick()
        assertTrue(s.running); assertEquals(0 to 0, s.tally); assertEquals(-2.0, s.performance.pos, 1e-9)
    }
    @Test fun playerFinished() { val s = player("PlayerDone", PieceRef.Drill(1, 0), 500, lesson = 1); assertTrue(s.performance.done); rule.onNodeWithText("See your score").assertIsDisplayed().performClick() }
    @Test fun keysOnScreenPlay() {
        val s = player("PlayerStart", ode, 0)
        assertEquals(setOf(64), s.wanted)
        s.heard(intArrayOf(64), 0.0)
        assertEquals(1 to 1, s.tally); assertEquals(setOf(64), s.right); assertEquals(Mark.GOOD, s.performance.marks[0])
    }

    private fun twoHands(levels: IntRange): PieceRef.OfSong {
        for (song in app.library.songs) for (v in song.versions) if (v.level in levels && v.hands == 2) {
            val ref = PieceRef.OfSong(song.id, v.name)
            if (Engraving(app.library.piece(ref)).staves.size == 2) return ref
        }
        error("none")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h600dp-land-mdpi")
class TabletScreensTest : ScreensTest(phone = false)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w854dp-h384dp-land-mdpi")
class PhoneScreensTest : ScreensTest(phone = true)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1333dp-h800dp-land-mdpi")
class LargeTabletScreensTest : ScreensTest(phone = false, size = "Large")
