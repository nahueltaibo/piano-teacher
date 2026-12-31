package com.nahueltaibo.pianoteacher

import android.os.Looper
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.nahueltaibo.pianoteacher.content.PieceRef
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The whole app, from the first start to a finished lesson, played on the screen's keys. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h600dp-land-mdpi")
class AppFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun tap(text: String) { rule.onNodeWithText(text).performClick(); settle() }
    private fun settle() = repeat(8) { shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(32) }
    private fun shows(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun until(what: String, met: () -> Boolean) {
        repeat(3000) { if (met()) return; shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(32); Thread.sleep(1) }
        fail("Never happened: $what")
    }

    @Test fun `first start to a finished lesson`() {
        rule.mainClock.autoAdvance = false
        until("the app loads") { shows("Who’s playing?") }
        tap("Add player")
        rule.onNode(hasSetTextAction()).performTextInput("Ana")
        settle()
        tap("Done"); tap("Ana"); tap("Start lesson 1")
        until("the music is ready") { shows("Learn") }
        // Lesson 1 only uses middle C, the first key on the screen.
        fun play() = until("the piece ends") {
            if (rule.onAllNodesWithContentDescription("C").fetchSemanticsNodes().isNotEmpty()) rule.onAllNodesWithContentDescription("C")[0].performClick()
            shows("See your score")
        }
        // Perform doesn't wait, so each key is pressed when its note gets to the line.
        fun perform(drill: Int) {
            rule.onNodeWithText("Play it in Perform").performClick(); until("the music is ready") { shows("Learn") }
            val piece = LibraryTest.library.piece(PieceRef.Drill(1, drill))
            val times = piece.steps.map { (it.beat + 4) / (piece.bpm / 60 * 0.8) }.toMutableList()
            val start = rule.mainClock.currentTime
            until("the piece ends") {
                if (times.isNotEmpty() && rule.mainClock.currentTime - start >= times[0] * 1000) { rule.onAllNodesWithContentDescription("C")[0].performClick(); times.removeAt(0) }
                shows("See your score")
            }
        }
        play(); tap("See your score"); assertTrue(shows("100% right")); assertFalse(shows("Next"))
        perform(0); tap("See your score"); assertTrue(shows("100% right"))
        tap("Next"); until("the music is ready") { shows("Learn") }
        play(); tap("See your score"); assertFalse(shows("Lesson 1 done"))
        perform(1); tap("See your score"); assertTrue(shows("Lesson 1 done"))
        tap("See the path"); assertTrue(shows("Start lesson 2"))
        tap("Progress"); assertTrue(shows("Beat your best"))
        rule.activity.onBackPressedDispatcher.onBackPressed(); settle()
        assertTrue(shows("Who’s playing?")); assertTrue(shows("Lesson 2"))
    }
}
