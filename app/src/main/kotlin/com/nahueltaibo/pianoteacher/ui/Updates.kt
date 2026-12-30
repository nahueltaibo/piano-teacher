package com.nahueltaibo.pianoteacher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.nahueltaibo.pianoteacher.update.UpdateState
import com.nahueltaibo.pianoteacher.update.Updater

val LocalUpdater = staticCompositionLocalOf<Updater?> { null }

fun updateText(state: UpdateState): String = when (state) {
    UpdateState.Idle, UpdateState.UpToDate -> ""
    UpdateState.Checking -> "Checking for updates…"
    UpdateState.CheckFailed -> "Couldn’t check for updates. Try again with internet."
    UpdateState.Moved -> "Piano teacher is a new app now. Your progress moves there when you first open it."
    is UpdateState.Available -> "Version ${state.release.version} is ready to install."
    is UpdateState.Downloading -> "Downloading ${state.release.version}: ${(state.done * 100).toInt()}%"
    is UpdateState.Installing -> "Installing ${state.release.version}…"
    is UpdateState.Failed -> state.message
}

private fun updateButton(state: UpdateState) = when (state) {
    is UpdateState.Failed -> "Try again"
    UpdateState.Moved -> "Open it"
    else -> "Update"
}

/** A card that offers a newer version of the app, or says how installing it is going. */
@Composable
fun UpdateOffer(updater: Updater, modifier: Modifier = Modifier) {
    val state = updater.state
    val moved = state is UpdateState.Moved
    if (updater.offer == null && !moved) return
    Row(
        modifier.padding(16.dp).widthIn(max = 640.dp).shadow(8.dp, RoundedCornerShape(14.dp)).background(Ink).padding(start = 22.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Txt(updateText(state), 16, Modifier.weight(1f, fill = false).padding(vertical = 12.dp), weight = 600, color = White)
        if (!updater.busy) {
            Btn(updateButton(state), height = 44, size = 16, pad = 22, fill = Yellow, onClick = updater::update)
            if (!moved) Box(Modifier.press(CircleShape, "Not now", onClick = updater::close).size(44.dp), contentAlignment = Alignment.Center) { Icon(CLOSE, 20.dp, White, stroke = 2.4f) }
        }
    }
}

/** The version in use, and a button that looks for a newer one. */
@Composable
fun VersionLine(updater: Updater, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(14.dp, Alignment.End), Alignment.CenterVertically) {
    val state = updater.state
    val text = updateText(state).ifEmpty { "Version ${updater.version}" + if (state == UpdateState.UpToDate) " is the latest." else "" }
    Txt(text, 14, Modifier.weight(1f, fill = false), color = Soft, lines = 2)
    if (!updater.busy) {
        if (state is UpdateState.Available || state is UpdateState.Failed || state is UpdateState.Moved) Btn(updateButton(state), height = 44, size = 15, pad = 18, onClick = updater::update)
        else Btn("Check for updates", height = 44, size = 15, pad = 18, onClick = updater::check)
    }
}
