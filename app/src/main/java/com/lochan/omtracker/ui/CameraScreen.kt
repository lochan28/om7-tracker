package com.lochan.omtracker.ui

import android.content.res.Configuration
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lochan.omtracker.camera.CameraUiState
import com.lochan.omtracker.camera.CaptureMode
import com.lochan.omtracker.control.ZoomStops
import com.lochan.omtracker.core.AppSettings
import com.lochan.omtracker.core.VideoPreset
import com.lochan.omtracker.gimbal.GimbalController
import com.lochan.omtracker.gimbal.GimbalLink
import com.lochan.omtracker.tracking.NRect
import com.lochan.omtracker.tracking.TargetState
import com.lochan.omtracker.tracking.FollowMode
import com.lochan.omtracker.tracking.TrackStatus
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CameraScreen(vm: MainViewModel, hasCamera: Boolean, onRequestPermissions: () -> Unit, onOpenLab: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val cam by vm.engine.state.collectAsStateWithLifecycle()
    val target by vm.tracker.state.collectAsStateWithLifecycle()
    val settings by vm.settings.flow.collectAsStateWithLifecycle()
    val gimbal by vm.gimbal.status.collectAsStateWithLifecycle()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    if (hasCamera) {
        LaunchedEffect(ui.mode, ui.lensFacing, ui.lensKey, settings.nightPhoto, settings.video, settings.highBitrate, settings.hevc) { vm.bindCamera(owner, previewView) }
    }
    LaunchedEffect(ui.message) {
        if (ui.message != null) {
            delay(2500)
            vm.clearMessage()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasCamera) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            if (cam.direct) AndroidView(factory = { ctx ->
                android.view.SurfaceView(ctx).apply {
                    holder.addCallback(object : android.view.SurfaceHolder.Callback2 {
                        override fun surfaceCreated(h: android.view.SurfaceHolder) {}
                        override fun surfaceChanged(h: android.view.SurfaceHolder, f: Int, w: Int, hh: Int) = vm.engine.setDirectSurface(h.surface, w, hh)
                        // When the phone turns, Android keeps the old picture up until we've drawn one in the new shape.
                        override fun surfaceRedrawNeeded(h: android.view.SurfaceHolder) {}
                        override fun surfaceRedrawNeededAsync(h: android.view.SurfaceHolder, drawingFinished: Runnable) =
                            vm.engine.processor.afterNextPreviewFrame { drawingFinished.run() }
                        override fun surfaceDestroyed(h: android.view.SurfaceHolder) = vm.engine.setDirectSurface(null, 0, 0)
                    })
                }
            }, modifier = Modifier.fillMaxSize())
        } else {
            Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Camera, microphone and Bluetooth access are needed.", color = Color.White, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onRequestPermissions) { Text("Grant access") }
            }
        }

        val aspect = frameAspect(target, ui.mode, landscape)
        PreviewOverlay(vm, ui, target, settings, aspect, mirror = ui.lensFacing == CameraSelector.LENS_FACING_FRONT)

        ShutterBlink(cam.shots)

        var showLive by remember { mutableStateOf(false) }
        var showGallery by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        var showTools by remember { mutableStateOf(false) }
        // The choices for Pano and the timelapse modes; tapping the mode again tucks them away.
        var showOptions by remember { mutableStateOf(true) }
        val pickMode: (CaptureMode) -> Unit = { m ->
            if (m == ui.mode) showOptions = !showOptions else { showOptions = true; vm.setMode(m) }
        }
        val options = showOptions && !cam.recording && ui.busyText == null && !ui.adjustFraming && !ui.showPro && (ui.mode == CaptureMode.PANO || ui.mode.isLapse)

        // Dark towards the bottom, so the buttons read over a bright picture.
        if (!landscape) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(320.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))))

        TopBar(vm, ui, cam, gimbal, target, settings, landscape, onOpenLab, Modifier.align(Alignment.TopCenter)) { showLive = true }

        // Turning the phone: the controls for the new shape fade in instead of popping into place.
        androidx.compose.runtime.key(landscape) {
            val fade = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(Unit) { fade.animateTo(1f, androidx.compose.animation.core.tween(260)) }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) {
                if (landscape) LandscapeControls(vm, ui, cam, settings, options, pickMode, onTools = { showTools = true }, onGallery = { showGallery = true })
                else PortraitControls(vm, ui, cam, settings, options, pickMode, Modifier.align(Alignment.BottomCenter), onTools = { showTools = true }, onGallery = { showGallery = true })
            }
        }

        if (ui.showJoystick) {
            Joystick(
                onMove = { x, y -> vm.setJoystick(x, y) },
                modifier = Modifier.align(if (landscape) Alignment.BottomStart else Alignment.CenterStart)
                    .padding(start = if (!landscape) 16.dp else if (options || ui.showPro) SIDE_BAND + SIDE_PANEL + 24.dp else SIDE_BAND + 12.dp, bottom = if (landscape) 72.dp else 0.dp),
            )
        }
        if (ui.showPro) {
            ProPanel(
                vm, cam,
                if (landscape) sidePanel(ui.tracking || ui.adjustFraming) else Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
            )
        }
        if (settings.showTrackerView) TrackerView(vm, Modifier.align(Alignment.BottomEnd).padding(end = if (landscape) SIDE_BAND + 64.dp else 8.dp, bottom = if (landscape) 68.dp else 250.dp))

        if (ui.countdown > 0) {
            Text("${ui.countdown}", fontSize = 110.sp, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
        }
        ui.busyText?.let { Box(Modifier.align(Alignment.Center).offset(y = 90.dp)) { StatusChip(it, dot = Warn) } }
        ui.sign?.let {
            Text(
                it, color = Color.White, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = topSafe() + 110.dp, start = 24.dp, end = 24.dp).glass(RoundedCornerShape(24.dp), GlassFillStrong).padding(horizontal = 22.dp, vertical = 14.dp),
            )
        }
        if (showTools) {
            SheetHost({ showTools = false }) { m ->
                ToolsSheet(vm, ui, cam, settings, landscape, m, onLive = { showTools = false; vm.settings.update { it.copy(liveView = true) }; showLive = true }) { showTools = false }
            }
        }
        if (showLive) SheetHost({ showLive = false }) { m -> LiveSheet(vm, landscape, m) { showLive = false } }
        if (showGallery) GallerySheet(vm) { showGallery = false }
        if (ui.showFind) FindSheet(vm, Modifier.align(Alignment.Center))
        ui.settingsPage?.let { SettingsPanel(vm, settings, it, onPage = vm::openSettings, onOpenLab = onOpenLab) }
        // Last, so it also shows over Settings and the gallery.
        ui.message?.let { Box(Modifier.align(if (landscape) Alignment.BottomCenter else Alignment.Center).padding(bottom = if (landscape) 68.dp else 0.dp).offset(y = if (landscape) 0.dp else 150.dp)) { StatusChip(it, fill = GlassFillStrong) } }
    }
}

/** Photo taken: the picture blinks black like a shutter, with a short buzz. Under the buttons, so they stay put. */
@Composable
private fun ShutterBlink(shots: Int) {
    val dark = remember { androidx.compose.animation.core.Animatable(0f) }
    var seen by remember { mutableStateOf(shots) }
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(shots) {
        if (shots == seen) return@LaunchedEffect
        seen = shots
        Feel.confirm(view)
        dark.snapTo(0.9f)
        delay(60)
        dark.animateTo(0f, androidx.compose.animation.core.tween(220))
    }
    Canvas(Modifier.fillMaxSize()) { if (dark.value > 0f) drawRect(Color.Black, alpha = dark.value) }
}

private fun frameAspect(t: TargetState, mode: CaptureMode, landscape: Boolean): Float {
    if (t.frameW > 0 && t.frameH > 0) return t.frameW.toFloat() / t.frameH
    val base = if (mode.isPhoto) 4f / 3f else 16f / 9f
    return if (landscape) base else 1f / base
}

// ---------------------------------------------------------------- overlay

/** How long to hold a finger on the picture before it can pick a subject. */
private const val HOLD_MS = 500L

@Composable
private fun PreviewOverlay(vm: MainViewModel, ui: MainViewModel.UiState, target: TargetState, settings: AppSettings, aspect: Float, mirror: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val mapper = remember(wPx, hPx, aspect, mirror) { PreviewMapper(wPx, hPx, aspect, mirror) }
        val adjust = ui.adjustFraming
        var sel by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        val view = androidx.compose.ui.platform.LocalView.current
        // Tap-to-focus ring: where, and a counter so tapping the same spot again replays it.
        val trackingNow by androidx.compose.runtime.rememberUpdatedState(ui.tracking)
        var ring by remember { mutableStateOf<Pair<Offset, Int>?>(null) }
        val ringAnim = remember { androidx.compose.animation.core.Animatable(1f) }
        LaunchedEffect(ring) {
            if (ring != null) {
                ringAnim.snapTo(0f)
                ringAnim.animateTo(1f, androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.LinearEasing))
            }
        }
        Canvas(
            Modifier
                .fillMaxSize()
                // Picking a subject needs a deliberate hold: after HOLD_MS the phone buzzes, then lifting picks what's
                // under the finger and sliding draws a box. A slide before the buzz does nothing. A quick tap only
                // focuses (tracking off). Two fingers at any time: pinch to zoom.
                .pointerInput(mapper, adjust) {
                    if (adjust) {
                        detectDragGestures { change, _ ->
                            mapper.toFrame(change.position)?.let { vm.setFraming(it.x, it.y) }
                        }
                        return@pointerInput
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val start = down.position
                        val slop = viewConfiguration.touchSlop
                        val readyAt = SystemClock.uptimeMillis() + HOLD_MS
                        var ready = false   // held long enough, buzzed
                        var ignore = false  // moved too early
                        var pinched = false
                        var drawing = false
                        sel = null
                        while (true) {
                            val ev = if (ready || ignore || pinched) awaitPointerEvent() else {
                                val left = readyAt - SystemClock.uptimeMillis()
                                if (left > 0) withTimeoutOrNull(left) { awaitPointerEvent() } else null
                            }
                            if (ev == null) {
                                ready = true
                                Feel.ready(view)
                                continue
                            }
                            val pressed = ev.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                pinched = true
                                drawing = false
                                sel = null
                                val z = ev.calculateZoom()
                                if (z != 1f) vm.engine.zoomBy(z)
                                ev.changes.forEach { it.consume() }
                            } else if (!pinched) {
                                val p = pressed[0].position
                                val moved = (p - start).getDistance()
                                if (!ready) {
                                    if (moved > slop) ignore = true
                                } else {
                                    if (moved > slop * 2f) drawing = true
                                    if (drawing) sel = androidx.compose.ui.geometry.Rect(minOf(start.x, p.x), minOf(start.y, p.y), maxOf(start.x, p.x), maxOf(start.y, p.y))
                                    pressed[0].consume()
                                }
                            }
                        }
                        val box = sel
                        sel = null
                        when {
                            pinched || ignore -> Unit
                            !ready -> if (!trackingNow) mapper.toFrame(start)?.let {
                                vm.onPreviewTap(it.x, it.y, start.x, start.y)
                                ring = start to ((ring?.second ?: 0) + 1)
                                Feel.tick(view)
                            }
                            drawing -> if (box != null && box.width > 24f && box.height > 24f) {
                                val rr = mapper.rect
                                fun inside(o: Offset) = Offset(o.x.coerceIn(rr.left, rr.right - 1f), o.y.coerceIn(rr.top, rr.bottom - 1f))
                                val a = mapper.toFrame(inside(box.topLeft))
                                val b = mapper.toFrame(inside(box.bottomRight))
                                if (a != null && b != null) {
                                    Feel.confirm(view)
                                    vm.onPreviewBox(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
                                }
                            }
                            else -> mapper.toFrame(start)?.let { vm.onPreviewLongPress(it.x, it.y) }
                        }
                    }
                },
        ) {
            val r = mapper.rect
            val thin = 1.dp.toPx()
            ring?.let { (c, _) ->
                val p = ringAnim.value
                if (p < 1f) {
                    val pop = 1.35f - 0.35f * minOf(p / 0.2f, 1f)
                    val a = if (p < 0.6f) 1f else 1f - (p - 0.6f) / 0.4f
                    val rad = 34.dp.toPx() * pop
                    drawCircle(Color.White.copy(alpha = a), rad, c, style = Stroke(2.dp.toPx()))
                    drawCircle(Accent.copy(alpha = a), 3.dp.toPx(), c)
                }
            }
            sel?.let { b ->
                drawRect(Accent.copy(alpha = 0.18f), b.topLeft, b.size)
                drawRect(Accent, b.topLeft, b.size, style = Stroke(2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
            }
            if (settings.grid) {
                for (i in 1..2) {
                    val x = r.left + r.width * i / 3f
                    val y = r.top + r.height * i / 3f
                    drawLine(Color.White.copy(alpha = 0.3f), Offset(x, r.top), Offset(x, r.bottom), thin)
                    drawLine(Color.White.copy(alpha = 0.3f), Offset(r.left, y), Offset(r.right, y), thin)
                }
            }
            for (d in target.detections) {
                if (d.box != target.box) drawBox(mapper, d.box, Color.White.copy(alpha = 0.45f), 1.5.dp.toPx())
            }
            target.box?.let { b ->
                val color = when (target.status) {
                    TrackStatus.TRACKING -> Accent
                    TrackStatus.LOST -> Warn
                    else -> Color.White
                }
                drawCorners(mapper, b, color, 3.dp.toPx())
            }
            if (adjust) {
                val f = (if (ui.tracking) vm.trackingCtl.framing.now(settings.framingX, if (target.label == "face") settings.faceFramingY else settings.framingY)
                else floatArrayOf(settings.framingX, settings.framingY)).let { mapper.toView(it[0], it[1]) }
                val s = 22.dp.toPx()
                drawLine(Accent, Offset(f.x - s, f.y), Offset(f.x + s, f.y), 2.dp.toPx())
                drawLine(Accent, Offset(f.x, f.y - s), Offset(f.x, f.y + s), 2.dp.toPx())
                drawCircle(Accent, s, f, style = Stroke(2.dp.toPx()))
            }
        }
        target.note?.let { if (ui.tracking) StatusChip(it, Modifier.align(Alignment.TopCenter).padding(top = topSafe() + 100.dp)) }
    }
}

/** Rounded brackets at the four corners: shows who is followed without boxing them in. */
private fun DrawScope.drawCorners(m: PreviewMapper, b: NRect, c: Color, stroke: Float) {
    val p1 = m.toView(b.l, b.t)
    val p2 = m.toView(b.r, b.b)
    val l = minOf(p1.x, p2.x); val t = minOf(p1.y, p2.y); val r = maxOf(p1.x, p2.x); val bt = maxOf(p1.y, p2.y)
    val arm = minOf(24.dp.toPx(), (r - l) * 0.35f, (bt - t) * 0.35f)
    val k = arm * 0.42f
    val path = Path()
    // From each corner, the brackets run inwards: [dx], [dy] say which way that is.
    fun corner(x: Float, y: Float, dx: Float, dy: Float) {
        path.moveTo(x, y + dy * arm)
        path.lineTo(x, y + dy * k)
        path.quadraticBezierTo(x, y, x + dx * k, y)
        path.lineTo(x + dx * arm, y)
    }
    corner(l, t, 1f, 1f); corner(r, t, -1f, 1f); corner(r, bt, -1f, -1f); corner(l, bt, 1f, -1f)
    drawPath(path, c, style = Stroke(stroke, cap = StrokeCap.Round))
}

private fun DrawScope.drawBox(m: PreviewMapper, b: NRect, c: Color, stroke: Float) {
    val p1 = m.toView(b.l, b.t)
    val p2 = m.toView(b.r, b.b)
    drawRect(c, Offset(minOf(p1.x, p2.x), minOf(p1.y, p2.y)), Size(abs(p2.x - p1.x), abs(p2.y - p1.y)), style = Stroke(stroke))
}

// ---------------------------------------------------------------- top bar

/** Room beside the picture when the phone is on its side: Track and Tools go left, the shutter right. */
private val SIDE_BAND = 88.dp

/** Width of the panels that sit at the left of the picture when the phone is on its side, clear of its middle. */
private val SIDE_PANEL = 320.dp

/** Under the top row, at the left; [chips]: leave room for Move and Centre below. */
@Composable
private fun BoxScope.sidePanel(chips: Boolean): Modifier =
    Modifier.align(Alignment.BottomStart).padding(start = SIDE_BAND + 12.dp, top = topSafe() + 60.dp, bottom = if (chips) 68.dp else 12.dp).width(SIDE_PANEL)

@Composable
private fun TopBar(
    vm: MainViewModel,
    ui: MainViewModel.UiState,
    cam: CameraUiState,
    gimbal: GimbalController.Status,
    target: TargetState,
    settings: AppSettings,
    landscape: Boolean,
    onOpenLab: () -> Unit,
    modifier: Modifier,
    onLive: () -> Unit,
) {
    val side = if (landscape) SIDE_BAND + 12.dp else 12.dp
    // Only when there's something to say: tracking state, live view, a crash log.
    val notes: @Composable () -> Unit = {
        if (ui.adjustFraming) StatusChip("Drag to where your subject should sit", dot = Accent)
        else if (ui.tracking) {
            val (label, dot) = when (target.status) {
                TrackStatus.TRACKING -> (if (target.follow == FollowMode.COAST) "Following, out of sight" else "Following ${target.label}") to Accent
                TrackStatus.LOST -> "Holding, looking for it" to Warn
                TrackStatus.SEARCHING -> "Looking for a subject" to Warn
                TrackStatus.IDLE -> "Tracking on" to Accent
            }
            StatusChip(label, dot = dot)
        }
        val live by vm.liveView.state.collectAsStateWithLifecycle()
        if (live.running) StatusChip(if (live.url == null) "Live view: no Wi-Fi" else if (live.viewers > 0) "Live, ${live.viewers} watching" else "Live view on", dot = if (live.url == null) Warn else if (live.viewers > 0) RecRed else Ok, onClick = onLive, desc = "Live view: show the QR code")
        if (ui.crashed) StatusChip("Crash log ready", fill = Danger.copy(alpha = 0.85f), onClick = onOpenLab)
    }
    Column(modifier.fillMaxWidth().padding(top = topSafe()).padding(horizontal = side, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Upright, the two ends share the room equally, so the middle stays centred and nothing is pushed off the screen.
            // On its side, everything but the gear lines up from the left, so the picture stays clear.
            Row(
                if (landscape) Modifier.weight(1f).horizontalScroll(rememberScrollState()) else Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val name = gimbalName(gimbal.link.state)
                val dot = when (gimbal.link.state) {
                    GimbalLink.State.READY -> Ok
                    GimbalLink.State.CONNECTING, GimbalLink.State.SETTING_UP -> Warn
                    else -> Color(0xFF9CA3AF)
                }
                StatusChip(name, dot = dot, onClick = { vm.openSettings(SettingsPage.GIMBAL) }, desc = "Gimbal: $name")
                if (landscape) {
                    if (cam.recording) RecordingPill(cam, vm) else QualityChip(vm, ui, cam, settings)
                    notes()
                }
            }
            if (!landscape) { if (cam.recording) RecordingPill(cam, vm) else QualityChip(vm, ui, cam, settings) }
            Row(if (landscape) Modifier else Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                if (!cam.recording) GlassIconButton("Settings", size = 44.dp, onClick = { vm.openSettings(SettingsPage.MAIN) }) { iconGear(it) }
            }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!landscape) notes()
            val live by vm.liveView.state.collectAsStateWithLifecycle()
            live.error?.let { StatusChip(it, fill = Danger.copy(alpha = 0.85f)) }
            cam.error?.let { StatusChip(it, fill = Danger.copy(alpha = 0.85f)) }
        }
    }
}

/** What's being shot; for video, a tap goes to the next quality. */
@Composable
private fun QualityChip(vm: MainViewModel, ui: MainViewModel.UiState, cam: CameraUiState, settings: AppSettings) {
    val label = cam.videoLabel.removeSuffix(" HEVC").ifEmpty { "…" }
    if (ui.mode != CaptureMode.VIDEO && ui.mode != CaptureMode.DYNAMIC_ZOOM) { StatusChip(label); return }
    StatusChip(label, onClick = {
        val all = VideoPreset.entries.filter { it.fps <= 30 || vm.engine.supports60 }
        val next = all[(all.indexOf(settings.video) + 1) % all.size]
        vm.updateSettings { it.copy(video = next) }
        vm.toast(if (next.uhd && cam.direct && abs(cam.lensFactor - 1f) > 0.1f) "4K is for the main lens. This one films in 1080p" else "Video in ${next.label}")
    }, desc = "Quality $label. Tap to change")
}

@Composable
private fun RecordingPill(cam: CameraUiState, vm: MainViewModel) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(cam.recordStartMs) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    val secs = ((now - cam.recordStartMs) / 1000).coerceAtLeast(0)
    val blink = (now / 500) % 2 == 0L
    val text = if (cam.lapse) {
        val frames = vm.engine.processor.lapseFrames
        "%d:%02d, %d frames, %.1f s".format(secs / 60, secs % 60, frames, frames / 30f)
    } else {
        "%d:%02d".format(secs / 60, secs % 60)
    }
    StatusChip(text, dot = if (blink) Color.White else Color.White.copy(alpha = 0.3f), fill = RecRed.copy(alpha = 0.9f))
}

// ---------------------------------------------------------------- controls

/** The modes along the bottom. The three timelapses share one, and are picked just above the shutter. */
private val MODES = listOf(CaptureMode.PANO to "Pano", CaptureMode.PHOTO to "Photo", CaptureMode.VIDEO to "Video", CaptureMode.TIMELAPSE to "Timelapse", CaptureMode.DYNAMIC_ZOOM to "Dolly")

@Composable
private fun ZoomChips(vm: MainViewModel, cam: CameraUiState, vertical: Boolean) {
    val factors = remember(cam.direct, cam.lensFactor) { vm.engine.sideLenses().map { it.factor } }
    val stops = ZoomStops.stops(cam.minZoom, cam.maxZoom, factors) // the same stops a quick push of the zoom slider jumps between
    val sel = stops.indexOfFirst { abs(cam.zoom - it) < 0.05f }
    val labels = stops.mapIndexed { i, z ->
        when {
            i == sel -> if (z < 1f) "%.1f×".format(z) else "${z.roundToInt()}×"
            sel < 0 && i == stops.indexOfLast { it <= cam.zoom } -> "%.1f×".format(cam.zoom) // between stops: show the real zoom here
            z < 1f -> ".%d".format((z * 10).roundToInt())
            else -> "${z.roundToInt()}"
        }
    }
    val hl = if (sel >= 0) sel else stops.indexOfLast { it <= cam.zoom }.coerceAtLeast(0)
    ZoomBar(labels, hl, vertical, stops.map { "Zoom %.1f times".format(it) }) { i -> vm.engine.setZoom(stops[i], switchLens = true) }
}

@Composable
private fun ModeStrip(ui: MainViewModel.UiState, onPick: (CaptureMode) -> Unit, modifier: Modifier = Modifier, stretch: Boolean = true, pad: Dp = 12.dp) {
    BoxWithConstraints(modifier) {
        // All five fit on one line; with very large text the row scrolls instead.
        Row(Modifier.horizontalScroll(rememberScrollState()).widthIn(min = if (stretch) maxWidth else 0.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            MODES.forEach { (m, name) ->
                val on = m == ui.mode || (m == CaptureMode.TIMELAPSE && ui.mode.isLapse)
                Box(
                    Modifier.height(44.dp).pressable("$name mode", selected = on, role = androidx.compose.ui.semantics.Role.Tab, haptic = Feel::tick) { onPick(if (on) ui.mode else m) }
                        .drawBehind { if (on) drawRect(Color.White, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx())) }
                        .padding(horizontal = pad),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(name, color = if (on) Color.White else Color(0xFFC4CACF), fontSize = 16.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

/** What to choose before a pano or a timelapse, right where it's shot. */
@Composable
private fun ModeOptions(vm: MainViewModel, mode: CaptureMode, s: AppSettings, modifier: Modifier = Modifier) {
    val set: ((AppSettings) -> AppSettings) -> Unit = { vm.updateSettings(it) }
    Column(
        modifier.widthIn(max = 460.dp).fillMaxWidth().glass(RoundedCornerShape(24.dp), GlassFillStrong).keepTouches().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (mode.isLapse) {
            Seg(listOf(CaptureMode.TIMELAPSE, CaptureMode.HYPERLAPSE, CaptureMode.MOTIONLAPSE), mode, {
                when (it) { CaptureMode.HYPERLAPSE -> "Hyperlapse"; CaptureMode.MOTIONLAPSE -> "Motionlapse"; else -> "Timelapse" }
            }) { vm.setMode(it) }
        }
        when (mode) {
            CaptureMode.HYPERLAPSE -> {
                OptionLabel("Speed", "10 min makes a ${duration(600f / s.hyperlapseFactor)} clip")
                Seg(listOf(2, 5, 10, 15, 30), s.hyperlapseFactor, { "$it×" }) { v -> set { it.copy(hyperlapseFactor = v) } }
            }
            CaptureMode.TIMELAPSE, CaptureMode.MOTIONLAPSE -> {
                val filmed = if (mode == CaptureMode.MOTIONLAPSE) s.motionDurationMin * 60f else 600f
                OptionLabel("A photo every", "${duration(filmed)} makes a ${duration(filmed / s.lapseIntervalS / 30f)} clip")
                Seg(listOf(0.5f, 1f, 2f, 3f, 5f, 10f), s.lapseIntervalS, { if (it < 1f) "$it s" else "${it.roundToInt()} s" }) { v -> set { it.copy(lapseIntervalS = v) } }
                if (mode == CaptureMode.MOTIONLAPSE) {
                    OptionLabel("Gimbal turns", "")
                    Seg(listOf(-1, 1), s.motionDirection, { if (it < 0) "Left" else "Right" }) { v -> set { it.copy(motionDirection = v) } }
                    SliderRow("How far", s.motionAngleDeg, 10f..300f, "%.0f°") { v -> set { it.copy(motionAngleDeg = v) } }
                    SliderRow("For how long", s.motionDurationMin, 0.5f..30f, "%.1f min") { v -> set { it.copy(motionDurationMin = v) } }
                }
            }
            CaptureMode.PANO -> {
                OptionLabel("Photos", "Needs the gimbal")
                Seg(listOf(3, 5, 7, 9, 12), s.panoShots, { "$it" }) { v -> set { it.copy(panoShots = v) } }
                SliderRow("How wide", s.panoAngleDeg, 60f..300f, "%.0f°") { v -> set { it.copy(panoAngleDeg = v) } }
            }
            else -> {}
        }
    }
}

@Composable
private fun OptionLabel(title: String, hint: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(hint, color = SubText, fontSize = 15.sp)
    }
}

/** "10 s", "10 min" or "1 min 20 s". */
private fun duration(seconds: Float): String {
    val t = seconds.roundToInt()
    return when {
        t < 60 -> "$t s"
        t % 60 == 0 -> "${t / 60} min"
        else -> "${t / 60} min ${t % 60} s"
    }
}

/** Last photo or clip as a small rounded thumbnail; tap to open it. */
@Composable
private fun GalleryButton(vm: MainViewModel, onGallery: () -> Unit) {
    val items by vm.gallery.items.collectAsStateWithLifecycle()
    val thumb = mediaThumb(items.firstOrNull())
    // A new photo or clip has landed here: the thumbnail pops.
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    val newest = items.firstOrNull()?.uri
    var shown by remember { mutableStateOf(newest) }
    LaunchedEffect(newest) {
        val fresh = shown != null && newest != null && newest != shown
        shown = newest
        if (fresh) {
            pop.snapTo(1.3f)
            pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 300f))
        }
    }
    Box(
        Modifier.size(48.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.pressable("Open your photos and videos", onClick = onGallery).clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF3A434C)).border(2.dp, Color.White, RoundedCornerShape(14.dp)),
    ) {
        thumb?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
    }
}

@Composable
private fun FlipButton(vm: MainViewModel) {
    GlassIconButton("Switch front or back camera", size = 48.dp, onClick = { vm.switchCamera() }) { iconFlip(it) }
}

@Composable
private fun TrackButton(vm: MainViewModel, ui: MainViewModel.UiState) =
    NamedButton("Track", ui.tracking, "Tracking", onClick = { vm.toggleTracking() }) { iconTarget(it) }

@Composable
private fun ToolsButton(onTools: () -> Unit) = NamedButton("Tools", false, onClick = onTools) { iconTools(it) }

/** Move your subject to another spot in the frame ("Done" when it's there). */
@Composable
private fun MoveChip(vm: MainViewModel, ui: MainViewModel.UiState) {
    val on = ui.adjustFraming
    StatusChip(
        if (on) "Done" else "Move", fill = if (on) Accent else GlassFill, textColor = if (on) Ink else Color.White,
        onClick = { vm.toggleAdjustFraming() }, desc = if (on) "Done moving the framing" else "Move your subject in the frame",
    )
}

@Composable
private fun CentreChip(vm: MainViewModel) = StatusChip("Centre", onClick = { vm.recenter() }, desc = "Back to the normal framing")

@Composable
private fun PortraitControls(
    vm: MainViewModel, ui: MainViewModel.UiState, cam: CameraUiState, settings: AppSettings, options: Boolean,
    onMode: (CaptureMode) -> Unit, modifier: Modifier, onTools: () -> Unit, onGallery: () -> Unit,
) {
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (options) ModeOptions(vm, ui.mode, settings, Modifier.padding(horizontal = 12.dp).heightIn(max = 400.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ui.tracking || ui.adjustFraming) MoveChip(vm, ui)
            ZoomChips(vm, cam, vertical = false)
            if (ui.tracking) CentreChip(vm)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            // While recording, what can't be used steps aside; the rest stays where it was.
            if (cam.recording) Spacer(Modifier.size(48.dp)) else GalleryButton(vm, onGallery)
            TrackButton(vm, ui)
            GlassShutter(ui.mode.isPhoto, cam.recording, ui.busyText != null) { vm.onShutter() }
            ToolsButton(onTools)
            if (cam.recording) Spacer(Modifier.size(48.dp)) else FlipButton(vm)
        }
        if (cam.recording) Spacer(Modifier.height(44.dp)) else ModeStrip(ui, onMode, Modifier.fillMaxWidth().padding(horizontal = 8.dp))
    }
}

@Composable
private fun LandscapeControls(
    vm: MainViewModel, ui: MainViewModel.UiState, cam: CameraUiState, settings: AppSettings, options: Boolean,
    onMode: (CaptureMode) -> Unit, onTools: () -> Unit, onGallery: () -> Unit,
) {
    Box(Modifier.fillMaxSize().navigationBarsPadding()) {
        Column(Modifier.align(Alignment.CenterStart).width(SIDE_BAND), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
            TrackButton(vm, ui)
            ToolsButton(onTools)
        }
        Column(
            Modifier.align(Alignment.CenterEnd).width(SIDE_BAND).fillMaxHeight().padding(vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
        ) {
            if (cam.recording) Spacer(Modifier.size(48.dp)) else FlipButton(vm)
            GlassShutter(ui.mode.isPhoto, cam.recording, ui.busyText != null) { vm.onShutter() }
            if (cam.recording) Spacer(Modifier.size(48.dp)) else GalleryButton(vm, onGallery)
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = SIDE_BAND + 12.dp)) { ZoomChips(vm, cam, vertical = true) }
        Row(Modifier.align(Alignment.BottomStart).padding(start = SIDE_BAND + 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ui.tracking || ui.adjustFraming) MoveChip(vm, ui)
            if (ui.tracking) CentreChip(vm)
        }
        if (!cam.recording) {
            Box(Modifier.align(Alignment.BottomEnd).padding(end = SIDE_BAND + 12.dp, bottom = 12.dp).glass(RoundedCornerShape(22.dp)).padding(horizontal = 4.dp)) {
                ModeStrip(ui, onMode, stretch = false, pad = 9.dp)
            }
        }
        if (options) ModeOptions(vm, ui.mode, settings, sidePanel(ui.tracking))
    }
}

// ---------------------------------------------------------------- tools

/** Darkens the picture behind a sheet; a tap outside or the back gesture closes it. */
@Composable
private fun SheetHost(onClose: () -> Unit, sheet: @Composable (Modifier) -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).pointerInput(Unit) { detectTapGestures { onClose() } })
        sheet(Modifier.align(Alignment.BottomCenter))
    }
}

/** Everything that isn't needed for every shot, each with what it's set to. */
@Composable
private fun ToolsSheet(
    vm: MainViewModel, ui: MainViewModel.UiState, cam: CameraUiState, s: AppSettings, landscape: Boolean, modifier: Modifier,
    onLive: () -> Unit, onClose: () -> Unit,
) {
    val live by vm.liveView.state.collectAsStateWithLifecycle()
    val manual = cam.manual != com.lochan.omtracker.camera.ManualControls() || cam.evIndex != 0
    val onOff = { on: Boolean -> if (on) "On" else "Off" }
    val tiles: List<@Composable (Modifier) -> Unit> = listOf(
        { m -> ToolTile("Framing", "Set the spot", ui.adjustFraming, m, onClick = { onClose(); vm.toggleAdjustFraming() }) { iconFrame(it) } },
        { m -> ToolTile("Centre", if (ui.tracking) "Normal framing" else "Gimbal forward", false, m, onClick = { onClose(); vm.recenter() }) { iconCentre(it) } },
        { m -> ToolTile("Joystick", if (ui.showJoystick) "On" else "On screen", ui.showJoystick, m, onClick = { onClose(); vm.toggleJoystick() }) { iconStick(it) } },
        { m -> ToolTile("Find", "By name", false, m, onClick = { onClose(); vm.showFind(true) }) { iconSearch(it) } },
        { m -> ToolTile("Hand signs", onOff(s.gestures), s.gestures, m, onClick = { vm.updateSettings { it.copy(gestures = !it.gestures) } }) { iconHand(it) } },
        { m -> ToolTile("Live view", onOff(live.running), live.running, m, onClick = onLive) { iconLive(it) } },
        { m ->
            ToolTile("Timer", if (s.countdownS == 0) "Off" else "${s.countdownS} s", s.countdownS > 0, m, onClick = {
                val steps = listOf(0, 3, 5, 10)
                vm.updateSettings { it.copy(countdownS = steps[(steps.indexOf(it.countdownS) + 1) % steps.size]) }
            }) { iconTimer(it) }
        },
        { m -> ToolTile("Pro", if (manual) "Changed" else "Auto", ui.showPro || manual, m, onClick = { onClose(); vm.togglePro() }) { iconSliders(it) } },
        { m -> ToolTile("Grid", onOff(s.grid), s.grid, m, onClick = { vm.updateSettings { it.copy(grid = !it.grid) } }) { iconGrid(it) } },
    )
    val perRow = if (landscape) 5 else 3
    BottomSheet("Tools", modifier, onClose) {
        tiles.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { it(Modifier.weight(1f)) }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ---------------------------------------------------------------- joystick, tracker view

@Composable
fun Joystick(onMove: (Float, Float) -> Unit, modifier: Modifier = Modifier) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            .size(128.dp)
            .background(Panel, CircleShape)
            .pointerInput(Unit) {
                val r = size.width / 2f
                detectDragGestures(
                    onDragEnd = { knob = Offset.Zero; onMove(0f, 0f) },
                    onDragCancel = { knob = Offset.Zero; onMove(0f, 0f) },
                ) { change, drag ->
                    change.consume()
                    val n = knob + drag
                    val len = n.getDistance()
                    knob = if (len > r) n * (r / len) else n
                    onMove(knob.x / r, -knob.y / r)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }.size(44.dp).background(Color.White.copy(alpha = 0.85f), CircleShape))
    }
}

@Composable
private fun TrackerView(vm: MainViewModel, modifier: Modifier) {
    val frame by vm.tracker.debugFrame.collectAsStateWithLifecycle()
    val status by vm.tracker.modelStatus.collectAsStateWithLifecycle()
    Column(modifier.background(Panel, RoundedCornerShape(8.dp)).padding(6.dp)) {
        Text("Tracker view", color = Color.White, fontSize = 10.sp)
        frame?.let { Image(it.asImageBitmap(), contentDescription = "What the tracker sees", modifier = Modifier.size(160.dp)) }
        Text(status, color = Color.White.copy(alpha = 0.7f), fontSize = 9.sp, modifier = Modifier.width(160.dp))
        Text(vm.trackingCtl.debug, color = Accent, fontSize = 9.sp)
    }
}

/** "Track by name": type what to follow; Mirage finds it in the picture. */
@Composable
private fun FindSheet(vm: MainViewModel, modifier: Modifier) {
    var text by remember { mutableStateOf("") }
    Column(
        modifier.padding(16.dp).widthIn(max = 420.dp).fillMaxWidth().glass(RoundedCornerShape(24.dp), GlassFillStrong).keepTouches().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Find by name", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Type what to follow, like \"red mug\", \"guitar\" or \"dog\". The app finds it, follows it, and looks for it again if it's lost.", color = SubText, fontSize = 15.sp)
        androidx.compose.material3.OutlinedTextField(
            value = text, onValueChange = { text = it }, singleLine = true, label = { Text("What to track") },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { vm.trackByName(text) }),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WideButton("Cancel", Modifier.weight(1f)) { vm.showFind(false) }
            WideButton("Find", Modifier.weight(1f), active = true) { vm.trackByName(text) }
        }
    }
}

/** Live view: QR code of the page's link, the link, who's watching, and a stop button. */
@Composable
private fun LiveSheet(vm: MainViewModel, landscape: Boolean, modifier: Modifier, onClose: () -> Unit) {
    val live by vm.liveView.state.collectAsStateWithLifecycle()
    val url = live.url
    val qr = remember(url) { url?.let { com.lochan.omtracker.stream.Qr.bitmap(it, 600)?.asImageBitmap() } }
    val code: @Composable () -> Unit = {
        if (live.running && live.error == null && qr != null) Image(qr, "QR code for $url", Modifier.size(200.dp).clip(RoundedCornerShape(20.dp)))
    }
    val about: @Composable () -> Unit = {
        val error = live.error
        Text(error ?: if (!live.running) "Starting…" else url ?: "No Wi-Fi", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (live.running && error == null) {
            Text(
                if (url == null) "Join a Wi-Fi network or turn on this phone's hotspot, and the QR code shows up here" else if (live.viewers > 0) "${live.viewers} watching" else "Scan with a phone or laptop on the same Wi-Fi, or on this phone's hotspot",
                color = SubText, fontSize = 15.sp, textAlign = TextAlign.Center,
            )
        }
        WideButton("Stop live view", Modifier.fillMaxWidth()) {
            vm.settings.update { it.copy(liveView = false) }
            onClose()
        }
    }
    BottomSheet("Live view", modifier, onClose) {
        if (landscape) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                code()
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { about() }
            }
        } else {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { code(); about() }
        }
    }
}
