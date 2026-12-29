package com.nahueltaibo.pianoteacher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nahueltaibo.pianoteacher.AppState
import com.nahueltaibo.pianoteacher.Screen
import com.nahueltaibo.pianoteacher.listen.MicState
import com.nahueltaibo.pianoteacher.listen.Piano

/** The bar with the three main screens, on top of each of them. */
@Composable
fun Header(app: AppState, piano: Piano) {
    val pad = pick(28, 24)
    val tabPad = pick(18, 14)
    Row(
        Modifier.fillMaxWidth().height(pick(68, 48).dp).background(White).padding(horizontal = pad.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        Row(Modifier.offset(x = (-tabPad).dp)) {
            for ((name, screen) in listOf("Lessons" to Screen.Lessons, "Songs" to Screen.Songs, "Progress" to Screen.Progress)) {
                val on = app.screen == screen
                Box(
                    Modifier.fillMaxHeight().clickable(role = Role.Tab) { app.tab(screen) }.semantics { selected = on }
                        .drawBehind { if (on) drawRect(Green, Offset(0f, size.height - 5.dp.toPx()), Size(size.width, 5.dp.toPx())) }
                        .padding(horizontal = tabPad.dp),
                    contentAlignment = Alignment.Center,
                ) { Txt(name, pick(17, 15), weight = if (on) 600 else 500, color = if (on) Ink else Soft, lines = 1) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(pick(24, 16).dp), verticalAlignment = Alignment.CenterVertically) {
            val mic = !piano.cable && piano.mic == MicState.ON
            Row(Modifier.press { app.open(Screen.Connect) }.height(44.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Icon(if (mic) MIC else PLUG, 20.dp, Ink, stroke = 2f)
                Txt(if (piano.cable) "Piano connected" else if (mic) "Mic on" else "Connect piano", 14, weight = 500, lines = 1)
            }
            Txt("${app.progress.xp} XP", 14, weight = 600, lines = 1)
            val p = app.profile
            Emoji(p?.animal.orEmpty(), 26, Modifier.press(CircleShape, "${p?.label}, change player") { app.who() }.size(44.dp).background(Yellow))
        }
    }
}
