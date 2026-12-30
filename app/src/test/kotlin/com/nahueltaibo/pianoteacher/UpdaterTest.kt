package com.nahueltaibo.pianoteacher

import com.nahueltaibo.pianoteacher.update.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException

class UpdaterTest {
    private var feed: String? = release("v1.1.7")
    private var downloads = 0
    private var offline = false
    private var problem: String? = null
    private val installed = mutableListOf<File>()
    private var time = 0L

    private val http = object : ReleaseHttp {
        override suspend fun text(url: String) = feed ?: throw IOException("offline")
        override suspend fun download(url: String, file: File, progress: (Float) -> Unit) {
            downloads++
            if (offline) throw IOException("offline")
            assertEquals("https://example.com/piano-teacher.apk", url)
            progress(0.5f)
        }
    }
    private var hasNewApp = false
    private var opened = 0
    private val newApp = object : NewApp {
        override fun installed() = hasNewApp
        override fun open() { opened++ }
    }
    private val updater = Updater(1_001_006, "1.1.6", "feed", http, { installed += it; problem }, File("updates"), CoroutineScope(Dispatchers.Unconfined), newApp) { time }

    private fun release(tag: String, asset: String = "piano-teacher.apk", more: String = "") =
        """{"tag_name":"$tag"$more,"assets":[{"name":"notes.txt","browser_download_url":"https://example.com/notes.txt"},{"name":"$asset","browser_download_url":"https://example.com/$asset"}]}"""

    @Test fun `version codes grow with the version`() {
        assertEquals(1_001_007, versionCodeOf("v1.1.7"))
        assertTrue(versionCodeOf("v1.2.0")!! > versionCodeOf("v1.1.999")!!)
        for (tag in listOf("", "latest", "v1.1", "v1.1.1000", "v1.1.7-beta")) assertNull(tag, versionCodeOf(tag))
    }

    @Test fun `only a published release with an apk counts`() {
        assertEquals(Release("1.1.7", 1_001_007, "https://example.com/piano-teacher.apk"), parseRelease(release("v1.1.7")))
        assertNull(parseRelease(release("v1.1.7", more = ""","draft":true""")))
        assertNull(parseRelease(release("v1.1.7", more = ""","prerelease":true""")))
        assertNull(parseRelease(release("v1.1.7", asset = "piano-teacher.zip")))
    }

    @Test fun `a newer version is offered, downloaded and installed`() {
        updater.check()
        assertEquals("1.1.7", updater.offer?.version)
        updater.update()
        assertEquals(1, installed.size)
        assertTrue(updater.state is UpdateState.Installing)
    }

    @Test fun `the same or an older version is not offered`() {
        for (tag in listOf("v1.1.6", "v1.0.9")) {
            feed = release(tag); updater.check()
            assertEquals(UpdateState.UpToDate, updater.state); assertNull(updater.offer)
        }
    }

    @Test fun `closing hides that version but not the next one`() {
        updater.check(); updater.close()
        assertNull(updater.offer)
        updater.check(); assertNull(updater.offer)
        feed = release("v1.1.8"); updater.check()
        assertEquals("1.1.8", updater.offer?.version)
    }

    @Test fun `being offline shows no offer and keeps one found before`() {
        val online = feed
        feed = null; updater.check()
        assertEquals(UpdateState.CheckFailed, updater.state); assertNull(updater.offer)
        feed = online; updater.check()
        feed = null; updater.check()
        assertEquals("1.1.7", updater.offer?.version)
    }

    @Test fun `a failed download starts again`() {
        offline = true
        updater.check(); updater.update()
        assertTrue(updater.state is UpdateState.Failed); assertTrue(installed.isEmpty())
        offline = false; updater.update()
        assertEquals(2, downloads); assertEquals(1, installed.size)
    }

    @Test fun `after allowing installs it doesn't download again`() {
        problem = "Allow it first"
        updater.check(); updater.update()
        assertEquals("Allow it first", (updater.state as UpdateState.Failed).message)
        problem = null; updater.update()
        assertEquals(1, downloads); assertEquals(2, installed.size)
        updater.installFailed("The player said no")
        assertEquals("The player said no", (updater.state as UpdateState.Failed).message)
    }

    @Test fun `leaving Android's question unanswered offers the update again`() {
        updater.check(); updater.update()
        updater.cameBack()
        assertTrue(updater.state is UpdateState.Installing)
        updater.installAsked(); updater.cameBack()
        assertTrue(updater.state is UpdateState.Failed)
        updater.update()
        assertEquals(1, downloads); assertEquals(2, installed.size)
    }

    @Test fun `once the new app is installed it opens that one and stops looking for updates`() {
        updater.check(); updater.update()
        updater.installAsked(); updater.cameBack()
        hasNewApp = true; updater.installed()
        assertEquals(UpdateState.Moved, updater.state); assertEquals(1, opened)
        updater.update()
        assertEquals(2, opened); assertEquals(1, installed.size)
        updater.checkIfDue()
        assertEquals(UpdateState.Moved, updater.state)
    }

    @Test fun `it checks again only after hours, or when the last check failed`() {
        feed = null; updater.checkIfDue()
        feed = release("v1.1.6"); updater.checkIfDue()
        assertEquals(UpdateState.UpToDate, updater.state)
        feed = release("v1.1.7"); time += 60_000; updater.checkIfDue()
        assertEquals(UpdateState.UpToDate, updater.state)
        time += 6 * 60 * 60 * 1000L; updater.checkIfDue()
        assertEquals("1.1.7", updater.offer?.version)
    }
}
