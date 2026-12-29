package com.nahueltaibo.pianoteacher

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract.Document
import androidx.test.core.app.ApplicationProvider
import com.nahueltaibo.pianoteacher.content.*
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class FakeFolders : Folders {
    val files = sortedMapOf<String, Pair<Long, ByteArray?>>()
    var error: Exception? = null
    val kept = mutableListOf<Uri>()
    val opened = mutableListOf<String>()
    var onOpen = {}
    fun put(name: String, xml: String?, time: Long = 1) { files[name] = time to xml?.toByteArray() }

    override fun keep(folder: Uri) { kept += folder }
    override fun release(folder: Uri) { kept -= folder }
    override fun name(folder: Uri) = error?.let { throw it } ?: folder.lastPathSegment!!
    override fun list(folder: Uri) = files.map { (name, f) -> FolderFile("id:$name", name, f.second?.size?.toLong() ?: 0, f.first) }
    override fun open(folder: Uri, file: FolderFile): InputStream { opened += file.name; onOpen(); return files.getValue(file.name).second?.inputStream() ?: throw IOException() }
}

/** Answers like Android's own file provider, for one folder. */
class FakeDocuments : ContentProvider() {
    override fun query(uri: Uri, columns: Array<String>?, a: String?, b: Array<String>?, c: String?) = when (uri.path) {
        "/tree/home:Scores/document/home:Scores" -> cursor(columns!!, listOf("home:Scores", "Scores", Document.MIME_TYPE_DIR, null, 5L))
        "/tree/home:Scores/document/home:Scores/children" -> cursor(columns!!, listOf("home:Scores/a.mxl", "a.mxl", "application/zip", 7L, 9L), listOf("home:Scores/in.xml", "in.xml", Document.MIME_TYPE_DIR, null, 9L))
        else -> null
    }
    private fun cursor(columns: Array<String>, vararg rows: List<Any?>) = MatrixCursor(columns).apply { for (r in rows) addRow(columns.map { r[ALL.indexOf(it)] }) }
    override fun onCreate() = true
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, v: ContentValues?) = null
    override fun delete(uri: Uri, a: String?, b: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, a: String?, b: Array<String>?) = 0
    private companion object { val ALL = listOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SongFolderTest {
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("t", 0)
    private val folders = FakeFolders()
    private val given = mutableListOf<List<String>>()
    private fun folder() = SongFolder(folders, prefs, CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined) { given += it.map { it.title } }
    private val uri = Uri.parse("content://files/tree/Scores")
    private val other = Uri.parse("content://files/tree/Other")

    @Test fun `reads the scores and says what was left out`() {
        folders.put("a.musicxml", scoreXml(title = "One")); folders.put("b.xml", "<recipe/>"); folders.put("c.xml", "<score-partwise>")
        folders.put("d.pdf", ""); folders.put("._a.musicxml", ""); folders.put("e.musicxml", null)
        val f = folder().apply { choose(uri) }
        assertEquals("Scores", f.name); assertTrue(f.chosen); assertFalse(f.reading); assertEquals("", f.trouble)
        assertEquals(listOf(listOf("One")), given)
        assertEquals(listOf(Problem("c.xml", "The file is damaged."), Problem("e.musicxml", "It couldn’t be opened.")), f.problems)
    }

    @Test fun `reads again only what changed`() {
        folders.put("a.musicxml", scoreXml(title = "One")); folders.put("b.musicxml", scoreXml(title = "Two"))
        val f = folder().apply { choose(uri) }
        folders.opened.clear(); f.refresh()
        assertEquals(emptyList<String>(), folders.opened); assertEquals(1, given.size)
        folders.put("b.musicxml", scoreXml(title = "Six"), time = 2); f.refresh()
        assertEquals(listOf("b.musicxml"), folders.opened); assertEquals(listOf("One", "Six"), given.last())
        folders.files.remove("a.musicxml"); f.refresh(); assertEquals(listOf("Six"), given.last())
        folders.opened.clear(); f.refresh(all = true); assertEquals(listOf("b.musicxml"), folders.opened)
    }

    @Test fun `a file that couldn't be opened is tried again`() {
        folders.put("a.musicxml", null)
        val f = folder().apply { choose(uri) }
        folders.files["a.musicxml"] = 1L to scoreXml(title = "").toByteArray(); f.refresh()
        assertEquals(listOf("a"), given.last()); assertTrue(f.problems.isEmpty())
    }

    @Test fun `the folder is remembered, and only one is kept`() {
        folders.put("a.musicxml", scoreXml(title = "One"))
        folder().apply { choose(uri); choose(uri) }; assertEquals(uri, folders.kept.last())
        folders.kept.clear(); folders.kept += uri
        val f = folder(); assertTrue(f.chosen); f.refresh(); assertEquals(1, f.songs.size)
        f.choose(other); assertEquals(listOf(other), folders.kept); assertEquals("Other", f.name)
        f.stop(); assertEquals(emptyList<Uri>(), folders.kept); assertFalse(f.chosen); assertEquals(emptyList<String>(), given.last())
        assertFalse(folder().chosen)
    }

    @Test fun `a lost folder takes its songs along until it is back`() {
        folders.put("a.musicxml", scoreXml(title = "One"))
        val f = folder().apply { choose(uri) }
        folders.error = SecurityException(); f.refresh()
        assertEquals("The app isn’t allowed to read this folder any more. Choose it again.", f.trouble); assertEquals(emptyList<String>(), given.last())
        folders.error = FileNotFoundException(); f.refresh(); assertEquals("This folder can’t be found. It may have been moved or deleted.", f.trouble)
        folders.error = null; f.refresh(); assertEquals("", f.trouble); assertEquals(listOf("One"), given.last())
    }

    private class Later : CoroutineDispatcher() {
        val work = ArrayDeque<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { work += block }
        fun run() { while (work.isNotEmpty()) work.removeFirst().run() }
    }

    @Test fun `coming back doesn't interrupt reading`() {
        val later = Later()
        folders.put("a.musicxml", scoreXml(title = "One")); folders.put("b.musicxml", scoreXml(title = "Two"))
        val f = SongFolder(folders, prefs, CoroutineScope(Dispatchers.Unconfined), later) { given += it.map { it.title } }
        f.choose(uri); later.run(); folders.opened.clear()
        f.refresh(all = true)
        folders.onOpen = { folders.onOpen = {}; folders.put("c.musicxml", scoreXml(title = "Six")); f.refresh(); f.refresh() }
        later.run()
        assertEquals(listOf("a.musicxml", "b.musicxml", "c.musicxml"), folders.opened)
        assertEquals(listOf("One", "Two", "Six").sorted(), given.last().sorted()); assertFalse(f.reading)
        f.refresh(); f.refresh(all = true); folders.opened.clear(); later.run(); assertEquals("all wins over changes", 3, folders.opened.size)
        f.refresh(all = true); f.choose(other); later.run(); assertEquals("Other", f.name)
        f.refresh(); f.stop(); later.run(); assertFalse(f.reading); assertEquals(emptyList<String>(), given.last())
    }

    @Test fun `an empty folder is fine`() { val f = folder().apply { choose(uri) }; assertEquals("Scores", f.name); assertEquals("", f.trouble); assertTrue(f.songs.isEmpty()) }

    @Test fun `asks Android for the files at the top of the folder`() {
        Robolectric.buildContentProvider(FakeDocuments::class.java).create("test.files")
        val android = AndroidFolders(ApplicationProvider.getApplicationContext<Context>().contentResolver)
        val scores = Uri.parse("content://test.files/tree/home%3AScores")
        assertEquals("Scores", android.name(scores))
        assertEquals(listOf(FolderFile("home:Scores/a.mxl", "a.mxl", 7, 9)), android.list(scores))
        assertThrows(FileNotFoundException::class.java) { android.name(Uri.parse("content://test.files/tree/gone")) }
        android.keep(scores); android.release(scores); android.release(scores)
    }
}
