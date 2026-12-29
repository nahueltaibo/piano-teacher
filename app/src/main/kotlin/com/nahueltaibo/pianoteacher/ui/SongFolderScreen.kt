package com.nahueltaibo.pianoteacher.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.nahueltaibo.pianoteacher.AppState
import com.nahueltaibo.pianoteacher.Screen
import com.nahueltaibo.pianoteacher.content.Song
import com.nahueltaibo.pianoteacher.content.SongFolder
import com.nahueltaibo.pianoteacher.content.plural

@Composable
fun SongFolderScreen(app: AppState, folder: SongFolder) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(folder::choose) }
    SongFolderContent(folder, app.library.songs.filter { it.own }, { app.back() }) { try { picker.launch(null) } catch (e: ActivityNotFoundException) { folder.cannotChoose() } }
}

@Composable
fun SongFolderContent(folder: SongFolder, songs: List<Song>, onBack: () -> Unit, onChoose: () -> Unit) = Column(Modifier.fillMaxSize()) {
    val pad = pick(28, 24).dp
    Row(Modifier.fillMaxWidth().height(pick(92, 60).dp).padding(horizontal = pad), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Box(Modifier.offset(x = (-12).dp).press(CircleShape, "Back to manage profiles", onClick = onBack).size(44.dp), contentAlignment = Alignment.Center) { Icon(BACK, 22.dp, Ink, stroke = 2.4f) }
        Txt("Song folder", pick(36, 24), Modifier.offset(x = (-12).dp), weight = 700)
    }
    Row(Modifier.weight(1f).padding(start = pad, end = pad, bottom = pick(28, 16).dp), Arrangement.spacedBy(pick(28, 20).dp)) {
        Column(Modifier.width(pick(330, 280).dp), Arrangement.spacedBy(pick(12, 8).dp)) {
            val height = pick(54, 48)
            val size = pick(18, 16)
            val wide = Modifier.fillMaxWidth()
            Btn(if (folder.chosen) "Change folder" else "Choose folder", wide, height, size, fill = Green, color = White, onClick = onChoose)
            if (folder.chosen) {
                Btn("Read again", wide, height, size) { folder.refresh(all = true) }
                Btn("Stop using this folder", wide, height, size, color = Red, onClick = folder::stop)
            }
            Txt("Put MusicXML files (.musicxml, .xml or .mxl) in the folder and they join the song list. The app never changes them.", pick(15, 14), color = Soft, lineHeight = 1.45.em)
        }
        Column(Modifier.weight(1f).fillMaxHeight().background(White, RoundedCornerShape(14.dp)).padding(pick(30, 22).dp, pick(28, 18).dp), Arrangement.spacedBy(pick(14, 8).dp)) {
            val count = folder.songs.size
            Txt(if (folder.chosen) folder.name.ifEmpty { "Your folder" } else "No folder chosen", pick(24, 19), weight = 700, lines = 2)
            if (folder.trouble.isNotEmpty()) Txt(folder.trouble, pick(17, 15), weight = 600, color = Red)
            else if (folder.chosen) Txt(
                when {
                    folder.reading -> "Reading the files…"
                    count > 0 -> "$count ${plural(count, "song")} read"
                    folder.problems.isEmpty() -> "There are no MusicXML files in this folder."
                    else -> "No songs could be read."
                }, pick(17, 15), weight = 600,
            )
            val problems = folder.problems
            if (problems.isNotEmpty()) Txt("${problems.size} ${plural(problems.size, "file")} left out", pick(17, 15), weight = 600, color = Red)
            if (songs.isNotEmpty()) Txt("Songs above a player’s lesson appear with “Show harder songs”.", pick(15, 14), color = Soft)
            LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("files"), verticalArrangement = Arrangement.spacedBy(pick(12, 8).dp)) {
                items(problems) { Column { Txt(it.file, pick(16, 14), weight = 600, lines = 1); Txt(it.reason, pick(15, 14), color = Red) } }
                items(songs, { it.id }) { SongRead(it) }
            }
        }
    }
}

@Composable
private fun SongRead(song: Song) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
    Txt(song.title, pick(16, 14), Modifier.weight(1f), weight = 600, lines = 2)
    Column(Modifier.width(pick(262, 246).dp)) {
        for (v in song.versions) Txt("${v.name}, level ${v.level}, from lesson ${v.opensAt}", pick(15, 14), color = Soft, lines = 2)
    }
}

/** Where a song's page was, once its file has left the folder. */
@Composable
fun SongGone(app: AppState) = Column(Modifier.fillMaxSize().padding(pick(28, 24).dp), Arrangement.spacedBy(pick(18, 10).dp)) {
    BackLink("Songs") { app.tab(Screen.Songs) }
    Txt("This song isn’t in your folder any more.", pick(24, 19), weight = 600)
}
