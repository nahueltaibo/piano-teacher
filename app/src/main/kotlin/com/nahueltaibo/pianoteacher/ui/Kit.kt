package com.nahueltaibo.pianoteacher.ui

import kotlin.math.min
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nahueltaibo.pianoteacher.R

val Felt = Color(0xFFD9E9E1)
val Ink = Color(0xFF14302A)
val Soft = Color(0xFF48625A)
val Green = Color(0xFF1B6E52)
val Yellow = Color(0xFFF6B221)
val Pale = Color(0xFFEDF3F0)
val Ebony = Color(0xFF17332B)
val Red = Color(0xFFBF2B26)
val White = Color.White

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val Lexend = FontFamily(listOf(400, 500, 600, 700).map {
    Font(R.font.lexend, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})
val Music = FontFamily(Font(R.font.noto_music))

/** The design has two sizes: tablet, 960 by 600, and phone, 854 by 384. */
val LocalPhone = compositionLocalOf { false }
internal const val PHONE_HEIGHT = 480

/** How much larger than the design to draw, so that a screen of this size in dp is filled the way the design's is. */
internal fun fit(width: Int, height: Int): Float =
    if (height < PHONE_HEIGHT) min(width / 854f, height / 384f).coerceIn(0.8f, 1.2f) else min(width / 960f, height / 600f).coerceIn(0.8f, 1.8f)

@Composable
fun FitScreen(fontScale: Float, content: @Composable () -> Unit) {
    val screen = LocalConfiguration.current
    val scale = fit(screen.screenWidthDp, screen.screenHeightDp)
    CompositionLocalProvider(
        LocalDensity provides Density(LocalDensity.current.density * scale, fontScale),
        LocalPhone provides (screen.screenHeightDp < PHONE_HEIGHT), content = content,
    )
}

@Composable fun <T> pick(tablet: T, phone: T): T = if (LocalPhone.current) phone else tablet

@Composable
fun Txt(
    text: String, size: Int, modifier: Modifier = Modifier, weight: Int = 400, color: Color = Ink,
    lines: Int = Int.MAX_VALUE, align: TextAlign = TextAlign.Start, lineHeight: TextUnit = 1.25.em, balanced: Boolean = false,
) = BasicText(
    text, modifier,
    style = TextStyle(color = color, fontSize = size.sp, fontFamily = Lexend, fontWeight = FontWeight(weight), textAlign = align,
        lineHeight = lineHeight, lineBreak = if (balanced) LineBreak.Heading else LineBreak.Unspecified, letterSpacing = if (weight == 700 && size >= 23) (-0.02).em else TextUnit.Unspecified),
    maxLines = lines, softWrap = lines > 1, overflow = TextOverflow.Ellipsis,
)

/** An emoji centred in its box, without the space a line of text would add. */
@Composable
fun Emoji(text: String, size: Int, modifier: Modifier = Modifier) = Box(modifier, contentAlignment = Alignment.Center) {
    BasicText(text, style = TextStyle(fontSize = size.sp, lineHeight = 1.17.em), softWrap = false)
}

fun Modifier.press(shape: Shape = RoundedCornerShape(10.dp), label: String? = null, role: Role = Role.Button, onClick: () -> Unit) =
    clip(shape).clickable(onClickLabel = null, role = role, onClick = onClick).then(if (label == null) Modifier else Modifier.semantics { contentDescription = label })

@Composable
fun Btn(
    text: String, modifier: Modifier = Modifier, height: Int = 58, size: Int = 20, pad: Int = 29,
    fill: Color = White, color: Color = Ink, onClick: () -> Unit,
) = Box(modifier.press(onClick = onClick).background(fill).defaultMinSize(minHeight = height.dp).padding(horizontal = pad.dp), contentAlignment = Alignment.Center) {
    Txt(text, size, weight = 600, color = color, lines = 1)
}

/** Draws SVG paths from the design, on a 24 by 24 grid. */
@Composable
fun Icon(path: String, size: Dp, color: Color, modifier: Modifier = Modifier, stroke: Float = 0f) {
    val shape = remember(path) { svg(path) }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (stroke == 0f) drawPath(shape, color) else drawPath(shape, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

fun svg(path: String): Path = PathParser().parsePathString(path).toPath()

const val STAR = "M12 2.2l3 6.3 6.9.9-5 4.8 1.2 6.9L12 17.8l-6.1 3.3 1.2-6.9-5-4.8 6.9-.9z"
const val PLUG = "M9 3v5M15 3v5M6 8h12v3a6 6 0 0 1-12 0zM12 17v4"
const val MIC = "M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0v-5a3 3 0 0 1 3-3zM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3"
const val BACK = "M15 5l-7 7 7 7"
const val TO_START = "M5 5h3v14H5zM19 5v14L9 12z"
const val PLUS = "M12 5v14M5 12h14"
const val FOLDER = "M3 6h6l2 2.5h10V19H3z"
const val CLOSE = "M6 6l12 12M18 6L6 18"

@Composable
fun Stars(count: Int, size: Dp, off: Color, modifier: Modifier = Modifier, on: Color = Yellow, gap: Dp = 2.dp) =
    Row(modifier.semantics { contentDescription = "$count of 3 stars" }, Arrangement.spacedBy(gap)) {
        repeat(3) { Icon(STAR, size, if (it < count) on else off) }
    }

@Composable
fun BackLink(text: String, onClick: () -> Unit) = Row(
    Modifier.press(onClick = onClick, label = "Back, $text").height(44.dp).padding(end = 12.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) { Icon(BACK, 20.dp, Ink, stroke = 2.4f); Txt(text, 16, weight = 500, lines = 1) }

@Composable
fun Check(on: Boolean, size: Dp) = Box(
    Modifier.size(size).clip(RoundedCornerShape(5.dp)).background(if (on) Green else Color(0xFF6F8A80)).padding(if (on) 0.dp else 2.dp)
        .clip(RoundedCornerShape(3.5.dp)).background(if (on) Green else White),
    contentAlignment = Alignment.Center,
) { if (on) Icon("M5 12.5l4.5 4.5L19 7.5", size * 0.85f, White, stroke = 3f) }

fun keyShape(r: Int) = RoundedCornerShape(bottomStart = r.dp, bottomEnd = r.dp)

