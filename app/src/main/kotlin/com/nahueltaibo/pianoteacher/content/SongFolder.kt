package com.nahueltaibo.pianoteacher.content

import android.content.ContentResolver
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.FileNotFoundException
import java.io.InputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class FolderFile(val id: String, val name: String, val size: Long, val modified: Long)

/** Reaches folders the player picked. Everything but [release] throws when a folder can't be read. */
interface Folders {
    /** Keeps the permission to read a folder after a restart. */
    fun keep(folder: Uri)
    fun release(folder: Uri)
    fun name(folder: Uri): String
    fun list(folder: Uri): List<FolderFile>
    fun open(folder: Uri, file: FolderFile): InputStream
}

class AndroidFolders(private val resolver: ContentResolver) : Folders {
    override fun keep(folder: Uri) = resolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    override fun release(folder: Uri) { runCatching { resolver.releasePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }

    override fun name(folder: Uri): String {
        val uri = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        return query(uri, Document.COLUMN_DISPLAY_NAME) { it.getString(0) }.firstOrNull() ?: throw FileNotFoundException()
    }

    override fun list(folder: Uri): List<FolderFile> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        return query(uri, Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_MIME_TYPE) {
            if (it.getString(4) == Document.MIME_TYPE_DIR) null else FolderFile(it.getString(0), it.getString(1).orEmpty(), it.getLong(2), it.getLong(3))
        }
    }

    override fun open(folder: Uri, file: FolderFile): InputStream =
        resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(folder, file.id)) ?: throw FileNotFoundException()

    private fun <T : Any> query(uri: Uri, vararg columns: String, row: (android.database.Cursor) -> T?): List<T> =
        (resolver.query(uri, columns, null, null, null) ?: throw FileNotFoundException()).use { c -> buildList { while (c.moveToNext()) row(c)?.let(::add) } }
}

private const val SETTING = "songFolder"
private const val NO_ACCESS = "The app isn’t allowed to read this folder any more. Choose it again."
private const val GONE = "This folder can’t be found. It may have been moved or deleted."

/** The folder with the family's own scores. Files are only read, and only again when they change. */
class SongFolder(
    private val folders: Folders, private val prefs: SharedPreferences, private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO, private val onSongs: (List<OwnSong>) -> Unit,
) {
    /** @param score null when the file is no use, and [problem] says why unless it isn't meant to be a score. */
    private class Read(val file: FolderFile, val score: Score?, val problem: String?)
    private class Result(val name: String, val files: List<Read>, val own: OwnSongs?)

    private var folder = prefs.getString(SETTING, null)?.let(Uri::parse)
    private var files = emptyList<Read>()
    private var job: Job? = null
    private var readingAll = false
    private var again = false

    var chosen by mutableStateOf(folder != null)
        private set
    var name by mutableStateOf("")
        private set
    var reading by mutableStateOf(false)
        private set
    var songs by mutableStateOf(emptyList<OwnSong>())
        private set
    var problems by mutableStateOf(emptyList<Problem>())
        private set
    /** What is wrong with the folder itself. */
    var trouble by mutableStateOf("")
        private set

    fun choose(picked: Uri) {
        try { folders.keep(picked) } catch (e: SecurityException) { trouble = "This folder can’t be used. Choose another one."; return }
        job?.cancel()
        job = null
        val old = folder
        if (old != null && old != picked) folders.release(old)
        if (old != picked) { name = ""; clear() }
        folder = picked
        chosen = true
        prefs.edit().putString(SETTING, "$picked").apply()
        refresh(all = true)
    }

    fun stop() {
        job?.cancel()
        folder?.let(folders::release)
        folder = null
        prefs.edit().remove(SETTING).apply()
        chosen = false; reading = false; name = ""; trouble = ""
        clear()
    }

    fun cannotChoose() { trouble = "This device has no app for choosing folders." }

    /** Looks for changes. @param all reads every file, for places that don't say when a file changed. */
    fun refresh(all: Boolean = false) {
        val from = folder ?: return
        // What is being read is kept, and changes since then are looked for afterwards.
        if (job?.isActive == true && (readingAll || !all)) { again = true; return }
        job?.cancel()
        reading = true
        readingAll = all
        job = scope.launch {
            do {
                again = false
                look(from, readingAll)
                readingAll = false
            } while (again)
            reading = false
        }
    }

    private suspend fun look(from: Uri, all: Boolean) {
        val before = files
        val result = withContext(io) {
            runCatching {
                val name = folders.name(from)
                val known = if (all) emptyMap() else before.filter { it.problem != UNOPENED }.associateBy { it.file }
                val files = folders.list(from).filter { f -> !f.name.startsWith(".") && ENDINGS.any { f.name.endsWith(it, true) } }.sortedBy { it.name }
                    .map { ensureActive(); known[it] ?: read(from, it) }
                // The same files make the same songs.
                Result(name, files, if (files == before) null else ownSongs(files.mapNotNull { f -> f.score?.let { f.file.name to it } }))
            }
        }
        currentCoroutineContext().ensureActive()
        result.onSuccess {
            trouble = ""
            name = it.name
            val own = it.own ?: return
            files = it.files
            problems = (it.files.mapNotNull { f -> f.problem?.let { p -> Problem(f.file.name, p) } } + own.problems).sortedBy { p -> p.file.lowercase() }
            songs = own.songs
            onSongs(songs)
        }.onFailure {
            trouble = if (it is SecurityException) NO_ACCESS else GONE
            clear()
        }
    }

    private fun read(folder: Uri, file: FolderFile): Read = try {
        Read(file, folders.open(folder, file).use { readScore(file.name, it) }, null)
    } catch (e: BadScore) {
        Read(file, null, e.message)
    } catch (e: OutOfMemoryError) {
        Read(file, null, "It’s too long.")
    } catch (e: Exception) {
        Read(file, null, UNOPENED)
    }

    private fun clear() {
        files = emptyList(); problems = emptyList()
        if (songs.isNotEmpty()) { songs = emptyList(); onSongs(songs) }
    }

    private companion object {
        val ENDINGS = listOf(".musicxml", ".xml", ".mxl")
        const val UNOPENED = "It couldn’t be opened."
    }
}
