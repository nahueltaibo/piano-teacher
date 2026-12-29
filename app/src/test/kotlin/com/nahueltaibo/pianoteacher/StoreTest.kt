package com.nahueltaibo.pianoteacher

import androidx.test.core.app.ApplicationProvider
import com.nahueltaibo.pianoteacher.content.PieceRef
import com.nahueltaibo.pianoteacher.data.*
import com.nahueltaibo.pianoteacher.play.Mode
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StoreTest {
    private val store = Store(ApplicationProvider.getApplicationContext())
    private val today = LocalDate.of(2026, 12, 29)
    private val ode = PieceRef.OfSong("ode-to-joy", "Melody")

    @Test fun `each player has their own progress`() {
        val a = store.addProfile("Ana", "🦊"); val b = store.addProfile("Leo", "🐼")
        store.savePlay(a, ode, Mode.LEARN, 90, 38); store.addSeconds(a, today, 120); store.passLesson(a, 1, 3, 40)
        val pa = store.progress(a); val pb = store.progress(b)
        assertEquals(78, pa.xp); assertEquals(2, pa.lesson); assertEquals(mapOf(1 to 3), pa.lessonStars); assertEquals(120, pa.seconds[today])
        assertEquals(90, pa.best(ode)); assertEquals(0, pb.xp); assertEquals(1, pb.lesson); assertNull(pb.best(ode))
    }

    @Test fun `keeps every try in order`() {
        val a = store.addProfile("Ana", "🦊")
        listOf(70, 88, 82).forEach { store.savePlay(a, ode, Mode.LEARN, it, 1) }
        val p = store.progress(a)
        assertEquals(listOf(70, 88, 82), p.plays.filter { it.piece == ode }.map { it.percent }); assertEquals(88, p.best(ode))
    }

    @Test fun `passing a lesson again keeps the best stars and does not skip ahead`() {
        val a = store.addProfile("Ana", "🦊")
        store.passLesson(a, 1, 3, 40); store.passLesson(a, 1, 2, 40)
        assertEquals(mapOf(1 to 3), store.progress(a).lessonStars); assertEquals(2, store.progress(a).lesson)
    }

    @Test fun `drill scores are remembered`() {
        val a = store.addProfile("Ana", "🦊"); val drill = PieceRef.Drill(4, 1)
        store.savePlay(a, drill, Mode.LEARN, 85, 10); assertEquals(85, store.progress(a).best(drill))
    }

    @Test fun `renames and deletes a profile with its progress`() {
        val a = store.addProfile("", "🦊"); store.updateProfile(a, "Ana", "🐯")
        assertEquals(listOf(Profile(a, "Ana", "🐯")), store.profiles())
        store.savePlay(a, ode, Mode.LEARN, 90, 38); store.deleteProfile(a)
        assertTrue(store.profiles().isEmpty()); assertEquals(0, store.progress(a).xp)
    }
}
