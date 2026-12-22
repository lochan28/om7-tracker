package com.lochan.omtracker.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------- glass look

/** Behind controls that sit on the picture: dark enough to read over a bright sky. */
val GlassFill = Color(0xBD1E2228)
val GlassFillStrong = Color(0xEB101317)
val RecRed = Color(0xFFFF3B30)
val Ok = Color(0xFF34D399)

fun Modifier.glass(shape: Shape = RoundedCornerShape(28.dp), fill: Color = GlassFill): Modifier =
    this.clip(shape).background(fill, shape)

/** Panels over the picture keep their touches, so a finger between two buttons can't pick a subject behind them. */
fun Modifier.keepTouches(): Modifier = this.pointerInput(Unit) { detectTapGestures { } }

// ---------------------------------------------------------------- feel: light ticks for taps, firmer for record

object Feel {
    fun tick(v: View) { v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    /** Held long enough: you can pick now. Stronger than a tick. */
    fun ready(v: View) { v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
    fun tap(v: View) { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
    fun confirm(v: View) {
        if (android.os.Build.VERSION.SDK_INT >= 30) v.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        else v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
    fun reject(v: View) {
        if (android.os.Build.VERSION.SDK_INT >= 30) v.performHapticFeedback(HapticFeedbackConstants.REJECT)
        else v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
}

/** Clickable that shrinks a little while pressed and ticks on tap, so every control feels physical. */
@Composable
fun Modifier.pressable(label: String?, role: Role = Role.Button, selected: Boolean? = null, haptic: (View) -> Unit = Feel::tap, onClick: () -> Unit): Modifier {
    val view = LocalView.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.55f, stiffness = 900f), label = "press")
    val base = this.scale(s).let { if (label != null) it.semantics { contentDescription = label } else it }
    val click = { haptic(view); onClick() }
    return if (selected != null) base.selectable(selected, interactionSource = src, indication = null, role = role, onClick = click)
    else base.clickable(interactionSource = src, indication = null, role = role, onClick = click)
}

// ---------------------------------------------------------------- building blocks

/** Round glass button holding an icon; [active] fills it with the accent. */
@Composable
fun GlassIconButton(label: String, active: Boolean = false, size: Dp = 48.dp, onClick: () -> Unit, icon: DrawScope.(Color) -> Unit) {
    val bg by animateColorAsState(if (active) Accent else GlassFill, label = "bg")
    val fg = if (active) Ink else Color.White
    Box(
        Modifier.size(size).pressable(label, onClick = onClick).clip(CircleShape).background(bg, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) { icon(fg) }
    }
}

/**
 * Height of the phone's status bar even while it's hidden. The clock and icons still show for a few seconds when the app
 * opens or starts recording, and they take the taps, so buttons at the top stay below them.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun topSafe(): androidx.compose.ui.unit.Dp =
    with(androidx.compose.ui.platform.LocalDensity.current) { WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp() }

/** Rounded label on the picture: an optional coloured dot, short text, optional tap (then it's tall enough for a thumb). */
@Composable
fun StatusChip(text: String, modifier: Modifier = Modifier, dot: Color? = null, fill: Color = GlassFill, textColor: Color = Color.White, onClick: (() -> Unit)? = null, desc: String? = null) {
    val h = if (onClick != null) 44.dp else 36.dp
    val m = modifier.height(h)
    val shape = RoundedCornerShape(h / 2)
    Row(
        (if (onClick != null) m.pressable(desc ?: text, onClick = onClick) else m).glass(shape, fill).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (dot != null) Box(Modifier.size(8.dp).background(dot, CircleShape))
        Text(text, color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Round button with its name underneath: Track and Tools, either side of the shutter. */
@Composable
fun NamedButton(text: String, active: Boolean, desc: String = text, onClick: () -> Unit, icon: DrawScope.(Color) -> Unit) {
    val bg by animateColorAsState(if (active) Accent else GlassFill, label = "named")
    val fg = if (active) Ink else Color.White
    Column(
        Modifier.width(56.dp).pressable(desc, selected = active, role = Role.Switch, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(52.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) { Canvas(Modifier.size(24.dp)) { icon(fg) } }
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A tile in the Tools sheet: icon, name, and what it's set to. */
@Composable
fun ToolTile(text: String, sub: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit, icon: DrawScope.(Color) -> Unit) {
    val bg by animateColorAsState(if (active) Accent else TileFill, label = "tile")
    val fg = if (active) Ink else Color.White
    Column(
        modifier.height(100.dp).pressable("$text, $sub", onClick = onClick).clip(RoundedCornerShape(18.dp)).background(bg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Canvas(Modifier.size(26.dp)) { icon(fg) }
        Text(text, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(sub, color = if (active) Ink else SubText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Wide button inside sheets. */
@Composable
fun WideButton(text: String, modifier: Modifier = Modifier, active: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.height(50.dp).pressable(text, onClick = onClick).clip(RoundedCornerShape(25.dp)).background(if (active) Accent else TileFill).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (active) Ink else Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Panel that sits on the bottom edge, with a title and a close button. */
@Composable
fun BottomSheet(title: String, modifier: Modifier = Modifier, onClose: () -> Unit, content: @Composable () -> Unit) {
    Column(
        modifier.widthIn(max = 640.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(SheetFill).keepTouches()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            GlassIconButton("Close", size = 44.dp, onClick = onClose) { iconClose(it) }
        }
        content()
    }
}

/** One choice out of a few, side by side; the chosen one is a white pill. Longer words get more room. */
@Composable
fun <T> Seg(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, fill: Color = TileFill, onPick: (T) -> Unit) {
    Row(modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), fill).padding(3.dp)) {
        options.forEach { o ->
            val on = o == selected
            val bg by animateColorAsState(if (on) Color.White else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(label(o).length.coerceAtLeast(4).toFloat()).height(40.dp).pressable(label(o), selected = on, role = Role.RadioButton, haptic = Feel::tick) { onPick(o) }
                    .clip(RoundedCornerShape(20.dp)).background(bg),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(o), color = if (on) Color(0xFF111111) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** The shutter: white ring; red dot for video that turns into a rounded square while recording, white for photo. */
@Composable
fun GlassShutter(photo: Boolean, recording: Boolean, busy: Boolean, size: Dp = 76.dp, onClick: () -> Unit) {
    val stop = recording || busy
    val inner by animateDpAsState(if (stop) size * 0.36f else size - 18.dp, spring(dampingRatio = 0.6f, stiffness = 500f), label = "inner")
    val corner by animateDpAsState(if (stop) 8.dp else size / 2, label = "corner")
    val color by animateColorAsState(if (photo && !stop) Color.White else RecRed, label = "c")
    Box(
        Modifier.size(size).pressable(
            if (stop) "Stop" else if (photo) "Take photo" else "Record",
            haptic = Feel::confirm,
            onClick = onClick,
        ).border(4.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(inner).background(color, RoundedCornerShape(corner)))
    }
}

/** The zoom stops: the one in use is a white disc. */
@Composable
fun ZoomBar(items: List<String>, selected: Int, vertical: Boolean, descs: List<String> = items, onPick: (Int) -> Unit) {
    val content: @Composable () -> Unit = {
        items.forEachIndexed { i, t ->
            val on = i == selected
            val bg by animateColorAsState(if (on) Color.White else Color.Transparent, label = "seg")
            Box(
                Modifier.size(44.dp).pressable(descs[i], selected = on, role = Role.RadioButton, haptic = Feel::tick) { onPick(i) }
                    .clip(CircleShape).background(bg),
                contentAlignment = Alignment.Center,
            ) {
                Text(t, color = if (on) Color(0xFF111111) else Color.White, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
    val m = Modifier.glass(RoundedCornerShape(24.dp)).padding(2.dp)
    if (vertical) Column(m) { content() } else Row(m) { content() }
}

// ---------------------------------------------------------------- icons (drawn, so they scale and tint cleanly)

private fun DrawScope.sw() = size.minDimension * 0.1f

fun DrawScope.iconTarget(c: Color) {
    drawCircle(c, size.minDimension * 0.4f, style = Stroke(sw()))
    drawCircle(c, size.minDimension * 0.13f)
}

fun DrawScope.iconSliders(c: Color) {
    val w = size.width; val h = size.height; val s = sw()
    listOf(0.22f to 0.65f, 0.5f to 0.3f, 0.78f to 0.55f).forEach { (y, x) ->
        drawLine(c, Offset(w * 0.08f, h * y), Offset(w * 0.92f, h * y), s, StrokeCap.Round)
        drawCircle(c, s * 1.5f, Offset(w * x, h * y))
    }
}

fun DrawScope.iconFrame(c: Color) {
    val w = size.width; val h = size.height; val s = sw(); val k = 0.3f
    fun l(a: Offset, b: Offset) = drawLine(c, a, b, s, StrokeCap.Round)
    val p = 0.1f
    l(Offset(w * p, h * p), Offset(w * (p + k), h * p)); l(Offset(w * p, h * p), Offset(w * p, h * (p + k)))
    l(Offset(w * (1 - p), h * p), Offset(w * (1 - p - k), h * p)); l(Offset(w * (1 - p), h * p), Offset(w * (1 - p), h * (p + k)))
    l(Offset(w * p, h * (1 - p)), Offset(w * (p + k), h * (1 - p))); l(Offset(w * p, h * (1 - p)), Offset(w * p, h * (1 - p - k)))
    l(Offset(w * (1 - p), h * (1 - p)), Offset(w * (1 - p - k), h * (1 - p))); l(Offset(w * (1 - p), h * (1 - p)), Offset(w * (1 - p), h * (1 - p - k)))
    drawCircle(c, s * 1.2f, Offset(w / 2, h / 2))
}

fun DrawScope.iconTools(c: Color) {
    val w = size.width; val g = w * 0.36f; val s = sw()
    listOf(0.1f to 0.1f, 0.54f to 0.1f, 0.1f to 0.54f, 0.54f to 0.54f).forEach { (x, y) ->
        drawRoundRect(c, Offset(w * x, w * y), Size(g, g), androidx.compose.ui.geometry.CornerRadius(w * 0.09f), style = Stroke(s))
    }
}

fun DrawScope.iconSearch(c: Color) {
    val w = size.width; val s = sw()
    drawCircle(c, w * 0.29f, Offset(w * 0.42f, w * 0.42f), style = Stroke(s))
    drawLine(c, Offset(w * 0.64f, w * 0.64f), Offset(w * 0.9f, w * 0.9f), s, StrokeCap.Round)
}

/** Waves going out both ways from a dot. */
fun DrawScope.iconLive(c: Color) {
    val w = size.width; val s = sw()
    drawCircle(c, w * 0.09f)
    listOf(0.26f, 0.45f).forEach { r ->
        val o = Offset(w * (0.5f - r), w * (0.5f - r)); val z = Size(w * r * 2, w * r * 2)
        drawArc(c, -45f, 90f, false, o, z, style = Stroke(s, cap = StrokeCap.Round))
        drawArc(c, 135f, 90f, false, o, z, style = Stroke(s, cap = StrokeCap.Round))
    }
}

fun DrawScope.iconTimer(c: Color) {
    val w = size.width; val s = sw(); val m = Offset(w * 0.5f, w * 0.57f)
    drawCircle(c, w * 0.34f, m, style = Stroke(s))
    drawLine(c, m, Offset(w * 0.5f, w * 0.38f), s, StrokeCap.Round)
    drawLine(c, m, Offset(w * 0.62f, w * 0.64f), s, StrokeCap.Round)
    drawLine(c, Offset(w * 0.4f, w * 0.08f), Offset(w * 0.6f, w * 0.08f), s, StrokeCap.Round)
}

fun DrawScope.iconGrid(c: Color) {
    val w = size.width; val s = sw() * 0.8f; val a = w * 0.12f; val b = w * 0.88f
    drawRoundRect(c, Offset(a, a), Size(b - a, b - a), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), style = Stroke(s))
    listOf(1, 2).forEach { i ->
        val p = a + (b - a) * i / 3
        drawLine(c, Offset(p, a), Offset(p, b), s)
        drawLine(c, Offset(a, p), Offset(b, p), s)
    }
}

/** Chevron: points left for "back", right for "opens a page". */
fun DrawScope.iconChevron(c: Color, right: Boolean) {
    val w = size.width; val s = sw()
    val tip = if (right) 0.66f else 0.34f; val end = 1f - tip
    drawLine(c, Offset(w * end, w * 0.2f), Offset(w * tip, w * 0.5f), s, StrokeCap.Round)
    drawLine(c, Offset(w * tip, w * 0.5f), Offset(w * end, w * 0.8f), s, StrokeCap.Round)
}

fun DrawScope.iconFlip(c: Color) {
    val s = sw()
    drawArc(c, 200f, 140f, false, Offset(size.width * 0.12f, size.height * 0.12f), Size(size.width * 0.76f, size.height * 0.76f), style = Stroke(s, cap = StrokeCap.Round))
    drawArc(c, 20f, 140f, false, Offset(size.width * 0.12f, size.height * 0.12f), Size(size.width * 0.76f, size.height * 0.76f), style = Stroke(s, cap = StrokeCap.Round))
    val w = size.width; val h = size.height
    drawLine(c, Offset(w * 0.86f, h * 0.18f), Offset(w * 0.86f, h * 0.4f), s, StrokeCap.Round)
    drawLine(c, Offset(w * 0.86f, h * 0.4f), Offset(w * 0.64f, h * 0.4f), s, StrokeCap.Round)
    drawLine(c, Offset(w * 0.14f, h * 0.82f), Offset(w * 0.14f, h * 0.6f), s, StrokeCap.Round)
    drawLine(c, Offset(w * 0.14f, h * 0.6f), Offset(w * 0.36f, h * 0.6f), s, StrokeCap.Round)
}

fun DrawScope.iconCentre(c: Color) {
    val w = size.width; val h = size.height; val s = sw()
    drawCircle(c, size.minDimension * 0.3f, style = Stroke(s))
    drawLine(c, Offset(w / 2, 0f), Offset(w / 2, h * 0.25f), s, StrokeCap.Round)
    drawLine(c, Offset(w / 2, h * 0.75f), Offset(w / 2, h), s, StrokeCap.Round)
    drawLine(c, Offset(0f, h / 2), Offset(w * 0.25f, h / 2), s, StrokeCap.Round)
    drawLine(c, Offset(w * 0.75f, h / 2), Offset(w, h / 2), s, StrokeCap.Round)
}

fun DrawScope.iconStick(c: Color) {
    val w = size.width; val h = size.height; val s = sw()
    drawCircle(c, size.minDimension * 0.42f, style = Stroke(s))
    drawCircle(c, size.minDimension * 0.18f, Offset(w * 0.6f, h * 0.42f))
}

fun DrawScope.iconGear(c: Color) {
    val s = sw(); val cx = size.width / 2; val cy = size.height / 2; val r = size.minDimension * 0.28f
    drawCircle(c, r, style = Stroke(s))
    drawCircle(c, r * 0.4f, style = Stroke(s))
    for (i in 0 until 8) {
        val a = Math.toRadians(i * 45.0)
        val x0 = cx + (r * 1.05f) * Math.cos(a).toFloat(); val y0 = cy + (r * 1.05f) * Math.sin(a).toFloat()
        val x1 = cx + (r * 1.55f) * Math.cos(a).toFloat(); val y1 = cy + (r * 1.55f) * Math.sin(a).toFloat()
        drawLine(c, Offset(x0, y0), Offset(x1, y1), s * 1.4f, StrokeCap.Round)
    }
}

fun DrawScope.iconClose(c: Color) {
    val w = size.width; val h = size.height; val s = sw()
    drawLine(c, Offset(w * 0.2f, h * 0.2f), Offset(w * 0.8f, h * 0.8f), s, StrokeCap.Round)
    drawLine(c, Offset(w * 0.8f, h * 0.2f), Offset(w * 0.2f, h * 0.8f), s, StrokeCap.Round)
}

/** A V sign. */
fun DrawScope.iconHand(c: Color) {
    val w = size.width; val h = size.height; val s = sw() * 1.4f
    drawLine(c, Offset(w * 0.42f, h * 0.6f), Offset(w * 0.24f, h * 0.1f), s, StrokeCap.Round)
    drawLine(c, Offset(w * 0.58f, h * 0.6f), Offset(w * 0.76f, h * 0.1f), s, StrokeCap.Round)
    drawCircle(c, w * 0.2f, Offset(w * 0.5f, h * 0.72f), style = Stroke(sw()))
}
