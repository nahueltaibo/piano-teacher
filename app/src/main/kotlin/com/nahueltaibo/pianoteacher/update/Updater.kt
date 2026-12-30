package com.nahueltaibo.pianoteacher.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/** A published version. [code] is its versionCode, [apk] downloads it with no sign-in. */
data class Release(val version: String, val code: Int, val apk: String)

/** "v1.2.3" as the versionCode CI gives it, or null for other tags. The release workflow does the same sum. */
fun versionCodeOf(tag: String): Int? {
    val parts = Regex("""v?(\d{1,3})\.(\d{1,3})\.(\d{1,3})""").matchEntire(tag)?.groupValues?.drop(1)?.map(String::toInt) ?: return null
    return parts[0] * 1_000_000 + parts[1] * 1_000 + parts[2]
}

/** Reads GitHub's answer for its latest release. @return null when there is nothing in it to install. */
fun parseRelease(json: String): Release? {
    val root = JSONObject(json)
    if (root.optBoolean("draft") || root.optBoolean("prerelease")) return null
    val tag = root.optString("tag_name")
    val code = versionCodeOf(tag) ?: return null
    val assets = root.optJSONArray("assets") ?: return null
    val apk = (0 until assets.length()).map(assets::getJSONObject).firstOrNull { it.optString("name").endsWith(".apk") } ?: return null
    return Release(tag.removePrefix("v"), code, apk.optString("browser_download_url").ifEmpty { return null })
}

/** Both throw on a network or HTTP error. */
interface ReleaseHttp {
    suspend fun text(url: String): String
    suspend fun download(url: String, file: File, progress: (Float) -> Unit)
}

/** The app under its new name, ca.taibo.pianoteacher. To Android that's another app, so it installs next to this one. */
interface NewApp {
    fun installed(): Boolean
    fun open()
}

fun interface UpdateInstaller {
    /** @return what the player has to do first, or null once Android has the update. */
    suspend fun install(file: File): String?
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    /** The app with the new name is on the device. This one has nothing left to do. */
    data object Moved : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val done: Float) : UpdateState
    data class Installing(val release: Release, val file: File) : UpdateState
    /** @param file the update, when it was downloaded already, so trying again only installs it. */
    data class Failed(val release: Release, val message: String, val file: File?) : UpdateState
}

/** Finds newer versions of the app on GitHub and installs the one the player accepts. */
class Updater(
    private val installed: Int,
    val version: String,
    private val feed: String,
    private val http: ReleaseHttp,
    private val installer: UpdateInstaller,
    private val folder: File,
    private val scope: CoroutineScope,
    private val newApp: NewApp? = null,
    private val now: () -> Long = System::currentTimeMillis,
) {
    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set
    private var closed by mutableStateOf<Int?>(null)
    private var checkedAt: Long? = null
    private var job: Job? = null
    private var asking = false

    val busy get() = state is UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Installing

    /** The version to offer on the main screens, until the player closes the offer. */
    val offer get() = when (val s = state) {
        is UpdateState.Available -> s.release.takeIf { it.code != closed }
        is UpdateState.Failed -> s.release.takeIf { it.code != closed }
        is UpdateState.Downloading -> s.release
        is UpdateState.Installing -> s.release
        else -> null
    }

    fun close() { closed = offer?.code }

    /** Checks when the last check is hours old. Call it whenever the app comes to the front. */
    fun checkIfDue() {
        val last = checkedAt
        if (newApp?.installed() == true || last == null || now() - last >= CHECK_EVERY) check()
    }

    fun check() {
        if (busy) return
        if (newApp?.installed() == true) { state = UpdateState.Moved; return }
        val before = state
        state = UpdateState.Checking
        job = scope.launch {
            state = try {
                val release = parseRelease(http.text(feed))
                checkedAt = now()
                if (release != null && release.code > installed) UpdateState.Available(release) else UpdateState.UpToDate
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Being offline is normal here, and doesn't undo an update found earlier.
                if (before is UpdateState.Available || before is UpdateState.Failed) before else UpdateState.CheckFailed
            }
        }
    }

    /** Downloads and installs the update found, or carries on from where it failed. */
    fun update() {
        val s = state
        if (s is UpdateState.Moved) { newApp?.open(); return }
        val release = (s as? UpdateState.Available)?.release ?: (s as? UpdateState.Failed)?.release ?: return
        val ready = (s as? UpdateState.Failed)?.file
        state = if (ready == null) UpdateState.Downloading(release, 0f) else UpdateState.Installing(release, ready)
        job = scope.launch {
            val file = ready ?: File(folder, "update.apk")
            if (ready == null) try {
                http.download(release.apk, file) { state = UpdateState.Downloading(release, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state = UpdateState.Failed(release, "The download stopped. Check the internet connection.", null)
                return@launch
            }
            state = UpdateState.Installing(release, file)
            asking = false
            val problem = try {
                installer.install(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "The update couldn’t be installed."
            }
            if (problem != null) state = UpdateState.Failed(release, problem, file)
        }
    }

    /** Android gave up on an install it was doing, or the player said no to it. */
    fun installFailed(message: String) {
        val s = state as? UpdateState.Installing ?: return
        state = UpdateState.Failed(s.release, message, s.file)
    }

    /** An update of this app ends it, so hearing about an install means the new app is there. */
    fun installed() {
        state = UpdateState.Moved
        newApp?.open()
    }

    /** Android is asking the player to confirm the install. */
    fun installAsked() { asking = true }

    /** The app came back to the front. A question left unanswered never gets an answer, so the update is offered again. */
    fun cameBack() { if (asking) installFailed("The update wasn’t installed.") }

    private companion object { const val CHECK_EVERY = 6 * 60 * 60 * 1000L }
}
