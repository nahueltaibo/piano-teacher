package com.nahueltaibo.pianoteacher

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.nahueltaibo.pianoteacher.content.PieceRef
import com.nahueltaibo.pianoteacher.data.*
import com.nahueltaibo.pianoteacher.play.Mode
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OldAppTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val store = Store(context)
    private val prefs = context.getSharedPreferences("settings", 0)

    class OldApp : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = when (uri.lastPathSegment) {
            "profile" -> table("id", "name", "animal")(listOf(listOf(3, "Ana", "🦊"), listOf(5, "Leo", "🐼")))
            "play" -> table("id", "profile", "piece", "mode", "percent", "xp", "at")(listOf(listOf(9, 3, PieceRef.Drill(4, 1).key, "LEARN", 85, 10, 1L)))
            "lesson" -> table("profile", "number", "stars", "xp")(listOf(listOf(lessonOf, 1, 3, 40)))
            "day" -> table("profile", "day", "seconds")(listOf(listOf(3, "2026-12-29", 120)))
            else -> table("name", "value")(listOf(listOf("perform:3", "true"), listOf("speed:3", "60")))
        }
        private fun table(vararg names: String) = { rows: List<List<Any>> -> MatrixCursor(names).apply { rows.forEach { addRow(it) } } }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
        override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    }

    private fun oldApp(lesson: Long = 3) { lessonOf = lesson; Robolectric.setupContentProvider(OldApp::class.java, "com.nahueltaibo.pianoteacher.handover") }

    @Test fun `everyone moves with their progress and settings`() {
        oldApp()
        bringOldPlayers(context, store)
        assertEquals(listOf(Profile(3, "Ana", "🦊"), Profile(5, "Leo", "🐼")), store.profiles())
        val ana = store.progress(3)
        assertEquals(listOf(Play(PieceRef.Drill(4, 1), Mode.LEARN, 85)), ana.plays)
        assertEquals(50, ana.xp); assertEquals(mapOf(1 to 3), ana.lessonStars); assertEquals(120, ana.seconds[LocalDate.of(2026, 12, 29)])
        assertTrue(prefs.getBoolean("perform:3", false)); assertEquals(60, prefs.getInt("speed:3", 0))
        assertEquals(6, store.addProfile("New", "🐶"))
    }

    @Test fun `someone who already plays here is left alone`() {
        store.addProfile("Eva", "🐸"); oldApp()
        bringOldPlayers(context, store)
        assertEquals(listOf("Eva"), store.profiles().map { it.name })
    }

    @Test fun `without the old app it starts empty`() {
        bringOldPlayers(context, store)
        assertTrue(store.profiles().isEmpty())
    }

    @Test fun `a copy that fails halfway leaves nothing behind`() {
        oldApp(lesson = 99)
        bringOldPlayers(context, store)
        assertTrue(store.profiles().isEmpty()); assertFalse(prefs.contains("speed:3"))
    }

    private companion object { var lessonOf = 3L }
}
