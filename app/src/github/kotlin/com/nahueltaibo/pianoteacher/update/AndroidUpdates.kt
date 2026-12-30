package com.nahueltaibo.pianoteacher.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import com.nahueltaibo.pianoteacher.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

const val NEW_APP = "ca.taibo.pianoteacher"
private const val STATUS = "com.nahueltaibo.pianoteacher.UPDATE_STATUS"

/** The updater for this device. [onClear] gets what stops it listening to Android's installer. */
fun androidUpdater(context: Context, scope: CoroutineScope, onClear: (() -> Unit) -> Unit): Updater {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val folder = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
    val installer = AndroidInstaller(context)
    onClear(installer::stop)
    return Updater(PackageInfoCompat.getLongVersionCode(info).toInt(), info.versionName.orEmpty(), BuildConfig.UPDATE_FEED, UrlHttp, installer, folder, scope, AndroidNewApp(context))
        .also { installer.onFailed = it::installFailed; installer.onAsked = it::installAsked; installer.onInstalled = it::installed }
}

private class AndroidNewApp(private val context: Context) : NewApp {
    private fun start() = context.packageManager.getLaunchIntentForPackage(NEW_APP)
    override fun installed() = start() != null
    override fun open() { start()?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

object UrlHttp : ReleaseHttp {
    override suspend fun text(url: String): String = withContext(Dispatchers.IO) { open(url).inputStream.use { it.readBytes().decodeToString() } }

    override suspend fun download(url: String, file: File, progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val from = open(url)
        val total = from.contentLengthLong
        var done = 0L
        var shown = 0L
        from.inputStream.use { input ->
            file.outputStream().use { out ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    done += n
                    if (total > 0 && done * 100 / total != shown) { shown = done * 100 / total; withContext(Dispatchers.Main) { progress(shown / 100f) } }
                }
            }
        }
        if (total > 0 && done != total) throw IOException("Got $done of $total bytes")
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20_000
        readTimeout = 60_000
        setRequestProperty("User-Agent", "PianoTeacher-Updater")
        if (responseCode !in 200..299) throw IOException("HTTP $responseCode")
    }
}

/**
 * Installs an update over this app. Android asks the player first, except from Android 12 on once
 * the app has installed a version of itself.
 */
private class AndroidInstaller(private val context: Context) : UpdateInstaller {
    var onFailed: (String) -> Unit = {}
    var onAsked: () -> Unit = {}
    var onInstalled: () -> Unit = {}
    @Volatile private var session = -1

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            // Giving up on an earlier try also gets an answer.
            if (intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != session) return
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            Log.i("Updates", "Install status $status: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
            when (status) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    onAsked()
                    // An unanswered question from an earlier try would otherwise stay on top of this one.
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                        ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }
                }
                PackageInstaller.STATUS_SUCCESS -> onInstalled()
                PackageInstaller.STATUS_FAILURE_ABORTED -> onFailed("The update wasn’t installed.")
                PackageInstaller.STATUS_FAILURE_BLOCKED -> onFailed("This device doesn’t allow the update.")
                PackageInstaller.STATUS_FAILURE_STORAGE -> onFailed("There isn’t enough space for the update.")
                else -> onFailed("The update couldn’t be installed.")
            }
        }
    }

    init { ContextCompat.registerReceiver(context, receiver, IntentFilter(STATUS), ContextCompat.RECEIVER_NOT_EXPORTED) }

    fun stop() = context.unregisterReceiver(receiver)

    override suspend fun install(file: File): String? {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(settings) }
            return "Allow Piano teacher to install apps, then try again."
        }
        withContext(Dispatchers.IO) {
            val app = context.packageManager.getPackageArchiveInfo(file.path, 0)?.packageName
            if (app != context.packageName && app != NEW_APP) throw IOException("The download is $app")
            val installer = context.packageManager.packageInstaller
            installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app)
                if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            session = id
            installer.openSession(id).use { apk ->
                apk.openWrite("update.apk", 0, file.length()).use { out -> file.inputStream().use { it.copyTo(out) }; apk.fsync(out) }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                apk.commit(PendingIntent.getBroadcast(context, id, Intent(STATUS).setPackage(context.packageName), flags).intentSender)
            }
        }
        return null
    }
}
