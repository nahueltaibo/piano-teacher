package com.nahueltaibo.pianoteacher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.nahueltaibo.pianoteacher.AppState
import com.nahueltaibo.pianoteacher.listen.MicState
import com.nahueltaibo.pianoteacher.listen.Piano
import com.nahueltaibo.pianoteacher.music.keyName
import com.nahueltaibo.pianoteacher.play.Performance

@Composable
fun ConnectScreen(app: AppState, piano: Piano, askForMic: (Boolean) -> Unit) {
    var heard by remember { mutableStateOf(emptySet<Int>()) }
    DisposableEffect(Unit) {
        piano.expect(emptySet())
        piano.listener = { keys, _ -> heard = keys.toSet() }
        onDispose { piano.listener = null }
    }
    LaunchedEffect(Unit) { askForMic(false) }
    ConnectContent(piano.cable, piano.cableStatus, piano.mic, heard, { app.back() }, piano::tryCable) { if (piano.micAllowed) piano.tryMic() else askForMic(true) }
}

@Composable
fun ConnectContent(cable: Boolean, cableStatus: String, mic: MicState, heard: Set<Int>, onBack: () -> Unit, tryCable: () -> Unit, tryMic: () -> Unit) = Column(Modifier.fillMaxSize()) {
    val device = pick("tablet", "phone")
    val pad = pick(28, 24).dp
    Row(Modifier.padding(start = pad, top = pick(8, 0).dp)) { BackLink("Back", onBack) }
    Column(Modifier.weight(1f).padding(start = pad, end = pad, top = pick(4, 0).dp, bottom = pick(24, 10).dp), Arrangement.spacedBy(pick(20, 8).dp)) {
        Txt("How should the app hear your piano?", pick(38, 24), weight = 700)
        Row(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
            Way(PLUG, "USB cable", "Hears every key and every chord exactly, even with the piano on headphones.", cable, Modifier.weight(1f)) {
                if (cable) InUse("Connected and in use")
                else Problem(cableStatus.ifEmpty { "No piano on USB" }, trouble = false, "Try again", tryCable)
            }
            Way(MIC, "Microphone", "Nothing to plug in. Good for single notes with the piano’s speakers on. For chords, use the cable.", !cable && mic == MicState.ON, Modifier.weight(1f)) {
                when (mic) {
                    MicState.BROKEN -> Problem("This $device’s microphone isn’t working. Use the cable here.", trouble = true, "Try again", tryMic)
                    MicState.NOT_ALLOWED -> if (cable) Txt("Off while the cable is in use", 15, color = Soft) else Problem("The app isn’t allowed to use the microphone.", trouble = true, "Allow", tryMic)
                    MicState.ON -> if (cable) Txt("Off while the cable is in use", 15, color = Soft) else InUse("On and listening")
                    MicState.STARTING -> Txt("Starting…", 15, color = Soft)
                    MicState.OFF -> Txt(if (cable) "Off while the cable is in use" else "Off", 15, color = Soft)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(pick(12, 6).dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
                Txt("Press any key to check", pick(19, 16), weight = 600)
                if (heard.isNotEmpty()) Txt("Heard " + heard.sorted().joinToString(" ") { keyName(it) }, pick(16, 14))
            }
            Keyboard(Performance.KEYS, heard, emptySet(), letters = false, Modifier.fillMaxWidth().height(pick(130, 80).dp), null)
        }
    }
}

@Composable
private fun Way(icon: String, name: String, about: String, on: Boolean, modifier: Modifier, state: @Composable () -> Unit) = Column(
    modifier.fillMaxHeight().background(if (on) White else Pale, RoundedCornerShape(14.dp)).padding(pick(24, 16).dp, pick(22, 10).dp), Arrangement.spacedBy(pick(10, 4).dp),
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Icon(icon, pick(28, 22).dp, Ink, stroke = 2f); Txt(name, pick(22, 18), weight = 600) }
    Txt(about, pick(16, 14), color = Soft, lineHeight = pick(1.45, 1.3).em)
    Spacer(Modifier.weight(1f))
    state()
}

@Composable
private fun InUse(text: String) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon("M4 12.5l5.5 5.5L20 6.5", 22.dp, Green, stroke = 3f); Txt(text, pick(17, 15), weight = 600, color = Green)
}

@Composable
private fun Problem(text: String, trouble: Boolean, fix: String, onFix: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Txt(text, pick(15, 14), Modifier.weight(1f), weight = 600, color = if (trouble) Red else Ink, lineHeight = pick(1.4, 1.25).em)
    Btn(fix, height = 44, size = 15, pad = 18, onClick = onFix)
}

@Composable
fun CreditsScreen(app: AppState) = Column(Modifier.fillMaxSize().padding(horizontal = pick(28, 24).dp)) {
    val lines = remember { credits(app.library.credits()) }
    BackLink("Songs") { app.back() }
    Txt("Credits", pick(38, 24), Modifier.padding(bottom = pick(12, 6).dp), weight = 700)
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Txt("Text is set in Lexend and music signs in Noto Music, both under the SIL Open Font License 1.1.", 15) }
        items(lines) { (title, about) -> Column { if (title.isNotEmpty()) Txt(title, 15, weight = 600); Txt(about, 14, color = Soft) } }
    }
}

/** Turns CREDITS.md into a title and a line below it for each song. */
fun credits(markdown: String): List<Pair<String, String>> = markdown.lines().filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("|---") && !it.startsWith("| Song |") }.map { line ->
    if (!line.startsWith("|")) "" to line
    else line.trim('|', ' ').split(" | ").let { it[0] to it.drop(1).joinToString(". ") }
}
