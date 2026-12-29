package com.nahueltaibo.pianoteacher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nahueltaibo.pianoteacher.ANIMALS
import com.nahueltaibo.pianoteacher.AppState
import com.nahueltaibo.pianoteacher.Screen
import com.nahueltaibo.pianoteacher.data.Profile

@Composable
fun WhoScreen(app: AppState) = Column(Modifier.fillMaxSize()) {
    val pad = pick(40, 24).dp
    Row(Modifier.fillMaxWidth().height(pick(140, 84).dp).padding(horizontal = pad), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Txt("Who’s playing?", pick(46, 30), weight = 700)
        app.profiles.firstOrNull()?.let { first -> Btn("Manage profiles", height = 48, size = 16, pad = 24) { app.select(first.id) } }
    }
    BoxWithConstraints(Modifier.weight(1f).padding(start = pad, end = pad, bottom = pick(40, 20).dp)) {
        val gap = 6.dp
        val count = app.profiles.size + 1
        val key = ((maxWidth - gap * (count - 1)) / count).coerceAtLeast(150.dp)
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxHeight(), Arrangement.spacedBy(gap)) {
                for (p in app.profiles) {
                    val lesson = remember(p) { app.lessonOf(p) }
                    PersonKey(Modifier.width(key), White, p.label, if (lesson > app.library.lessons.size) "All lessons done" else "Lesson $lesson", { app.choose(p) }) {
                        Emoji(p.animal, pick(58, 38), Modifier.size(pick(96, 64).dp).background(Felt, CircleShape))
                    }
                }
                PersonKey(Modifier.width(key), Pale, "Add player", "", app::addProfile) {
                    Box(
                        Modifier.size(pick(96, 64).dp).drawBehind {
                            val w = 3.dp.toPx()
                            drawCircle(Soft, size.width / 2 - w / 2, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 2, w * 2))))
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(PLUS, pick(36, 26).dp, Ink, stroke = 2.4f) }
                }
            }
            // Black keys sit between the white ones as on a piano, starting from C.
            for (i in 1 until count) if ((i - 1) % 7 in listOf(0, 1, 3, 4, 5)) {
                val w = pick(80, 66).dp
                Box(Modifier.offset(x = (key + gap) * i - gap / 2 - w / 2).size(w, pick(140, 88).dp).background(Ebony, keyShape(9)))
            }
        }
    }
}

@Composable
private fun PersonKey(modifier: Modifier, fill: Color, name: String, below: String, onClick: () -> Unit, face: @Composable () -> Unit) = Column(
    modifier.fillMaxHeight().press(keyShape(14), onClick = onClick).background(fill).padding(horizontal = pick(18, 16).dp).padding(bottom = pick(26, 16).dp),
    Arrangement.spacedBy(pick(6, 2).dp, Alignment.Bottom),
) {
    face()
    Spacer(Modifier.height(pick(8, 4).dp))
    Txt(name, pick(23, 19), weight = 600, lines = 1)
    Txt(below, pick(15, 14), color = Soft, lines = 1)
}

@Composable
fun ProfilesScreen(app: AppState, selected: Long) = Column(Modifier.fillMaxSize()) {
    val cur = app.profiles.find { it.id == selected } ?: return@Column
    val pad = pick(28, 24).dp
    Row(Modifier.fillMaxWidth().height(pick(92, 60).dp).padding(horizontal = pad), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Box(Modifier.offset(x = (-12).dp).press(CircleShape, "Back to who’s playing") { app.who() }.size(44.dp), contentAlignment = Alignment.Center) { Icon(BACK, 22.dp, Ink, stroke = 2.4f) }
        Txt("Manage profiles", pick(36, 24), Modifier.offset(x = (-12).dp), weight = 700)
        LocalUpdater.current?.let { VersionLine(it, Modifier.weight(1f)) }
    }
    Row(Modifier.weight(1f).padding(start = pad, end = pad, bottom = pick(28, 16).dp), Arrangement.spacedBy(pick(28, 20).dp)) {
        Column(Modifier.width(pick(330, 280).dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(pick(6, 4).dp)) {
            val height = pick(68, 52).dp
            for (p in app.profiles) Row(
                Modifier.fillMaxWidth().press { app.select(p.id) }.semantics { this.selected = p.id == cur.id }.height(height).background(if (p.id == cur.id) Yellow else White).padding(horizontal = 16.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) { Emoji(p.animal, pick(36, 28)); Txt(p.label, pick(20, 17), weight = 600, lines = 1) }
            Row(
                Modifier.fillMaxWidth().press(onClick = app::addProfile).height(height).background(Pale).padding(horizontal = pick(21, 18).dp),
                Arrangement.spacedBy(pick(22, 18).dp), Alignment.CenterVertically,
            ) { Icon(PLUS, 24.dp, Ink, stroke = 2.4f); Txt("Add player", pick(20, 17), weight = 600) }
            Row(
                Modifier.fillMaxWidth().press { app.open(Screen.Folder) }.height(height).background(Pale).padding(horizontal = pick(21, 18).dp),
                Arrangement.spacedBy(pick(22, 18).dp), Alignment.CenterVertically,
            ) { Icon(FOLDER, 24.dp, Ink, stroke = 2.4f); Txt("Song folder", pick(20, 17), weight = 600) }
        }
        Box(Modifier.weight(1f).fillMaxHeight().background(White, RoundedCornerShape(14.dp)).padding(pick(30, 22).dp, pick(28, 18).dp)) {
            key(cur.id) {
                var asking by remember { mutableStateOf(false) }
                if (asking) DeleteProfile(cur, { app.delete(cur) }, { asking = false })
                else EditProfile(app, cur) { asking = true }
            }
        }
    }
}

@Composable
private fun EditProfile(app: AppState, cur: Profile, onDelete: () -> Unit) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(pick(26, 14).dp)) {
    val phone = LocalPhone.current
    var name by remember { mutableStateOf(cur.name) }
    val focus = LocalFocusManager.current
    val field = @Composable { m: Modifier ->
        BasicTextField(
            name, { name = it.take(20); app.edit(cur.copy(name = name)) }, m.semantics { contentDescription = "Name" }, singleLine = true,
            textStyle = TextStyle(color = Ink, fontSize = pick(22, 18).sp, fontFamily = Lexend, fontWeight = FontWeight(500)), cursorBrush = SolidColor(Green),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().height(pick(58, 48).dp).border(2.dp, Color(0xFF6F8A80), RoundedCornerShape(10.dp)).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                    if (name.isEmpty()) Txt("Type a name", pick(22, 18), weight = 500, color = Soft)
                    inner()
                }
            },
        )
    }
    if (phone) Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { Txt("Name", 16, weight = 600); field(Modifier.weight(1f)) }
    else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Txt("Name", 18, weight = 600); field(Modifier.fillMaxWidth()) }
    Column(verticalArrangement = Arrangement.spacedBy(pick(12, 8).dp)) {
        for (line in ANIMALS.chunked(5)) Row(horizontalArrangement = Arrangement.spacedBy(pick(12, 8).dp)) {
            for ((animal, label) in line) Emoji(animal, pick(58, 40), Modifier.weight(1f).press(RoundedCornerShape(12.dp), label) { app.edit(cur.copy(name = name, animal = animal)) }
                .semantics { selected = cur.animal == animal }.height(pick(98, 66).dp).background(if (cur.animal == animal) Yellow else Pale))
        }
    }
    Spacer(Modifier.weight(1f))
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Btn("Done", height = pick(54, 48), size = pick(18, 16), pad = 34, fill = Green, color = White) { app.who() }
        if (app.profiles.size > 1) Btn("Delete profile", height = pick(54, 48), size = pick(18, 16), pad = 22, color = Red, onClick = onDelete)
    }
}

@Composable
private fun DeleteProfile(cur: Profile, onDelete: () -> Unit, onKeep: () -> Unit) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(pick(22, 14).dp, Alignment.CenterVertically)) {
    Txt("Delete ${cur.label}?", pick(28, 22), weight = 700)
    Txt("Their lessons, scores and XP are deleted too. You can’t undo this.", pick(18, 16))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Btn("Delete profile", height = pick(54, 48), size = pick(18, 16), pad = 22, fill = Red, color = White, onClick = onDelete)
        Btn("Keep it", height = pick(54, 48), size = pick(18, 16), pad = 22, fill = Pale, onClick = onKeep)
    }
}
