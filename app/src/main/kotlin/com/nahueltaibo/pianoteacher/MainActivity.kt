package com.nahueltaibo.pianoteacher

import android.Manifest.permission.RECORD_AUDIO
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nahueltaibo.pianoteacher.content.AndroidFolders
import com.nahueltaibo.pianoteacher.content.AssetFiles
import com.nahueltaibo.pianoteacher.content.Library
import com.nahueltaibo.pianoteacher.content.SongFolder
import com.nahueltaibo.pianoteacher.data.Store
import com.nahueltaibo.pianoteacher.data.bringOldPlayers
import com.nahueltaibo.pianoteacher.listen.Piano
import com.nahueltaibo.pianoteacher.ui.*
import com.nahueltaibo.pianoteacher.update.Updater
import com.nahueltaibo.pianoteacher.update.androidUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainModel(application: Application) : AndroidViewModel(application) {
    val piano = Piano(application)
    /** Null in the Google Play build. */
    val updater: Updater? = androidUpdater(application, viewModelScope) { stop -> addCloseable { stop() } }
    var app by mutableStateOf<AppState?>(null)
        private set
    val folder = SongFolder(AndroidFolders(application.contentResolver), application.getSharedPreferences("settings", 0), viewModelScope) { app?.useSongs(it) }

    init {
        viewModelScope.launch {
            val library = withContext(Dispatchers.IO) { Library.load(AssetFiles(application.assets)) }
            val store = Store(application)
            withContext(Dispatchers.IO) { bringOldPlayers(application, store) }
            app = AppState(library, store, application.getSharedPreferences("settings", 0)).apply { useSongs(folder.songs) }
        }
    }
}

class MainActivity : ComponentActivity() {
    private val model: MainModel by viewModels()
    private var asked = false
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { model.piano.tryMic() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { model.app?.let { Root(it, model.piano, model.updater, model.folder, ::askForMic, ::finish) } ?: Box(Modifier.fillMaxSize().background(Felt)) }
    }

    override fun onStart() {
        super.onStart()
        model.piano.start()
        model.updater?.cameBack()
        model.folder.refresh()
        // Builds made while working on the app only look for updates when asked.
        if (!BuildConfig.DEBUG) model.updater?.checkIfDue()
    }

    override fun onStop() { model.piano.stop(); super.onStop() }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) WindowCompat.getInsetsController(window, window.decorView).run {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    /**
     * The microphone isn't needed with the cable, so nobody is asked for it until there's something to hear without one.
     * @param insist the player pressed a button for it.
     */
    private fun askForMic(insist: Boolean) {
        if (model.piano.cable || model.piano.micAllowed || (asked && !insist)) return
        // Android stops showing its question after two refusals. From then on only the settings can change it.
        val blocked = asked && insist && !shouldShowRequestPermissionRationale(RECORD_AUDIO)
        asked = true
        if (blocked) startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        else permission.launch(RECORD_AUDIO)
    }
}

@Composable
fun Root(app: AppState, piano: Piano, updater: Updater?, folder: SongFolder, askForMic: (Boolean) -> Unit, close: () -> Unit) {
    // The screens fill the display exactly, so very large text settings would push things off it.
    FitScreen(LocalDensity.current.fontScale.coerceIn(1f, 1.1f)) {
        Box(Modifier.fillMaxSize().background(Felt).imePadding()) {
            CompositionLocalProvider(LocalUpdater provides updater) {
                BackHandler { if (!app.back()) close() }
                val screen = app.screen
                key(screen) {
                    when (screen) {
                        Screen.Who -> WhoScreen(app)
                        is Screen.Profiles -> ProfilesScreen(app, screen.selected)
                        Screen.Lessons -> LessonsScreen(app, piano)
                        Screen.Songs -> SongsScreen(app, piano)
                        Screen.Progress -> ProgressScreen(app, piano)
                        Screen.Connect -> ConnectScreen(app, piano, askForMic)
                        Screen.Credits -> CreditsScreen(app)
                        Screen.Folder -> SongFolderScreen(app, folder)
                        is Screen.SongPage -> app.library.song(screen.song)?.let { SongScreen(app, it) } ?: SongGone(app)
                        is Screen.Player -> PlayerScreen(app, piano, screen) { askForMic(false) }
                        is Screen.Results -> ResultsScreen(app, screen)
                        is Screen.LessonDone -> LessonDoneScreen(app, screen)
                    }
                }
                // Never over a song being played.
                if (screen == Screen.Who || screen == Screen.Lessons || screen == Screen.Songs || screen == Screen.Progress) if (updater != null) UpdateOffer(updater, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}
