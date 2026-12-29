package com.nahueltaibo.pianoteacher

import com.nahueltaibo.pianoteacher.content.*
import com.nahueltaibo.pianoteacher.music.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Runs on the real songs and lessons, so a bad content build fails here. */
class LibraryTest {
    private val library = Companion.library

    @Test fun `loads every lesson and song`() {
        assertEquals(9, library.units.size); assertEquals(38, library.lessons.size); assertTrue(library.songs.size >= 517)
        assertEquals("Up to high C", library.lessons[10].title)
    }

    @Test fun `every version has playable notes`() {
        for (s in library.songs) for (v in s.versions) {
            val p = library.piece(PieceRef.OfSong(s.id, v.name))
            assertTrue("${s.id} ${v.name}", p.notes.isNotEmpty() && p.end > 0 && p.bpm > 0)
            assertEquals("${s.id} ${v.name}", p.notes.size, accidentals(p).size)
            assertTrue("${s.id} ${v.name}", barLines(p).zipWithNext().all { (a, b) -> b > a })
        }
    }

    @Test fun `every lesson has pieces that load`() {
        for (l in library.lessons) { assertTrue(l.pieces.isNotEmpty()); l.pieces.forEach { assertTrue(library.piece(it).notes.isNotEmpty()) } }
        assertEquals(listOf("Drill 1", "Drill 2", "Largo from the New World Symphony"), library.lessons[10].pieces.map { library.piece(it).title }.map { it.substringBefore(" (") })
    }

    @Test fun `players see only what they have reached`() {
        assertEquals(0, library.rows(SongFilter(), 2).size)
        assertEquals(listOf("Hot Cross Buns"), library.rows(SongFilter(), 3).map { it.song.title })
        val ode = library.rows(SongFilter(), 11).first { it.song.id == "ode-to-joy" }
        assertEquals(listOf("Melody"), ode.versions.map { it.name })
        assertTrue(library.rows(SongFilter(harder = true), 11).first { it.song.id == "ode-to-joy" }.versions.size > 1)
    }

    @Test fun `playable songs come before harder ones, which are in lesson order`() {
        val r = library.rows(SongFilter(harder = true), 11)
        assertEquals(library.songs.size, r.size)
        val opens = r.map { if (it.opensAt <= 11) 0 else it.opensAt }
        assertEquals(opens.sorted(), opens)
    }

    @Test fun `filters by subject, level, hands and film`() {
        val all = SongFilter(harder = true)
        assertTrue(library.rows(all.copy(subject = "Jazz"), 1).all { "Jazz" in it.song.subjects })
        assertTrue(library.rows(all.copy(levels = 2), 1).all { r -> r.versions.any { it.level in 3..4 } })
        assertTrue(library.rows(all.copy(hands = 1, levels = 1), 1).all { r -> r.versions.any { it.level <= 2 && it.hands == 1 } })
        assertTrue(library.rows(all.copy(query = "space odyssey"), 1).any { it.song.id == "also-sprach-zarathustra" })
        assertTrue("accents do not matter", library.rows(all.copy(query = "fur elise"), 1).any { it.song.id == "fur-elise" })
    }

    @Test fun `the path says what each lesson opens`() {
        assertEquals("", library.opensText(lesson = 2, current = 1))
        assertEquals("Opens 1 song", library.opensText(3, 1))
        assertEquals("3 new songs", library.opensText(11, 11))
        assertEquals("20 new versions", library.opensText(16, 11))
    }

    companion object {
        val library by lazy { Library.load(FileFiles(File("../content"))) }
    }
}

class FileFiles(private val root: File) : ContentFiles {
    override fun read(path: String) = File(root, path).takeIf { it.exists() }?.readText()
    override fun list(folder: String) = File(root, folder).list()?.toList().orEmpty()
}
