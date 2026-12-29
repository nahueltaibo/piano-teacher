package com.nahueltaibo.pianoteacher

import com.nahueltaibo.pianoteacher.content.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OwnSongsTest {
    private fun score(notes: String = "C4 D4 E4 F4", title: String = "Test Tune", composer: String = "Ada", vararg tags: Pair<String, String>) =
        readScore("a.musicxml", scoreXml(notes, title, composer, tags.toMap()).byteInputStream())!!
    private fun waltz(file: String = "waltz.musicxml") = file to readScore(file, fixture("two-staves.musicxml").inputStream())!!
    private fun ids(vararg scores: Score) = ownSongs(scores.mapIndexed { i, s -> "$i.xml" to s }).songs.map { it.id }

    @Test fun `tags describe the song, and a melody is added`() {
        val song = ownSongs(listOf(waltz())).songs.single()
        assertEquals(listOf("Kids", "Folk"), song.subjects); assertEquals(listOf("The Made-Up Film (2001)", "Another One"), song.heardIn)
        assertEquals(listOf("Melody" to 2, "Full" to 4), song.versions.map { it.name to it.level })
        assertTrue(song.versions[0].music.left.isEmpty())
    }

    @Test fun `bad tags are ignored`() {
        val v = ownSongs(listOf("a.xml" to score(tags = arrayOf("LEVEL" to "eleven", "Version" to "x".repeat(21), "subjects" to ",Plumbing,")))).songs.single()
        assertEquals("Original", v.versions.single().name); assertEquals(1, v.versions.single().level); assertEquals(emptyList<String>(), v.subjects)
        assertEquals(1, ownSongs(listOf("a.xml" to score(tags = arrayOf("level" to "11")))).songs.single().versions.single().level)
    }

    @Test fun `files with the same title and composer are versions of one song`() {
        val own = ownSongs(listOf(
            "c.xml" to score(tags = arrayOf("version" to "easy", "level" to "3")), "b.xml" to score(tags = arrayOf("version" to "Easy", "level" to "2")),
            "a.xml" to score(tags = arrayOf("level" to "7")), "d.xml" to score(composer = "Bob"),
        ))
        assertEquals(listOf(listOf("Easy" to 2, "Original" to 7), listOf("Original" to 1)), own.songs.map { s -> s.versions.map { it.name to it.level } })
        assertEquals(listOf(Problem("c.xml", "It’s the same song and version (Easy) as b.xml.")), own.problems)
    }

    @Test fun `a file tagged melody takes the place of the made one`() {
        val tagged = score(title = "The Test Bench Waltz", composer = "Ada Example", tags = arrayOf("version" to "melody"))
        val versions = ownSongs(listOf(waltz(), "tune.xml" to tagged)).songs.single().versions
        assertEquals(listOf("Melody", "Full"), versions.map { it.name }); assertEquals(tagged.music, versions[0].music)
    }

    @Test fun `a file without a title goes by its name`() = assertEquals("My tune.v2", ownSongs(listOf("My tune.v2.musicxml" to score(title = ""))).songs.single().title)

    @Test fun `ids stay the same and never meet`() {
        assertEquals("own-test-tune-ada-" + ids(score()).single().takeLast(10), ids(score(notes = "G4", tags = arrayOf("level" to "9"))).single())
        assertEquals(ids(score()), ids(score()))
        val different = ids(score(title = "春の歌"), score(title = "冬の歌"), score(title = "春の歌", composer = "青木"), score(title = "A: B"), score(title = "A B"), score(title = "!", composer = ""), score(title = "?", composer = ""))
        assertEquals(7, different.toSet().size); assertTrue(different.all { Regex("own-[a-z0-9-]+").matches(it) })
        assertTrue(LibraryTest.library.songs.none { it.id.startsWith("own-") })
    }

    @Test fun `own songs join the library next to a public one with the same name`() {
        val before = LibraryTest.library
        val ode = before.song("ode-to-joy")!!
        val library = before.with(ownSongs(listOf(waltz(), "ode.xml" to score(title = ode.title, composer = ode.composer))).songs)
        assertEquals(before.songs.size + 2, library.songs.size)
        assertSame(ode, library.song("ode-to-joy")); assertEquals(2, library.songs.count { it.title == ode.title })
        val waltz = library.songs.single { it.title == "The Test Bench Waltz" }
        for (v in waltz.versions) {
            val usual = before.songs.flatMap { it.versions }.filter { it.level == v.level }.map { it.opensAt }.sorted()
            assertEquals(usual[usual.size / 2], v.opensAt); assertTrue(v.fits)
            assertTrue(library.piece(PieceRef.OfSong(waltz.id, v.name)).notes.isNotEmpty())
        }
        assertEquals("Ada Example, heard in The Made-Up Film", waltz.byline)
        assertEquals(PieceRef.OfSong(waltz.id, "Full"), PieceRef.parse(PieceRef.OfSong(waltz.id, "Full").key))
        assertEquals(before.songs.map { it.id }, library.with(emptyList()).songs.map { it.id })
    }

    @Test fun `a level no public song has opens with the nearest one`() {
        val easy = Song("a", "A", "", emptyList(), emptyList(), listOf(Version("Melody", 2, 1, 5, true)))
        val hard = Song("b", "B", "", emptyList(), emptyList(), listOf(Version("Full", 6, 2, 20, true)))
        val library = Library(listOf(easy, hard), emptyList(), emptyMap(), { null })
        fun opens(level: Int) = library.with(ownSongs(listOf("a.xml" to score(tags = arrayOf("level" to "$level")))).songs).songs.first { it.own }.versions[0].opensAt
        assertEquals(listOf(5, 5, 20, 20), listOf(1, 3, 5, 10).map(::opens))
    }
}
