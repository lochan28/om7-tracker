package com.lochan.omtracker.ui

import android.hardware.camera2.CaptureRequest
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lochan.omtracker.camera.CameraUiState
import com.lochan.omtracker.core.AppSettings
import com.lochan.omtracker.core.SubjectType
import com.lochan.omtracker.core.TrackSpeed
import com.lochan.omtracker.core.VideoPreset
import com.lochan.omtracker.gimbal.GimbalLink
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Settings are one short page, with three more behind it for the things that are rarely touched. */
enum class SettingsPage(val title: String) { MAIN("Settings"), GIMBAL("Gimbal"), LIVE("Live view"), FINE("Fine-tuning") }

private val SegFill = Color(0xFF2B3037)

@Composable
fun SettingsPanel(vm: MainViewModel, s: AppSettings, page: SettingsPage, onPage: (SettingsPage?) -> Unit, onOpenLab: () -> Unit) {
    val back = { onPage(if (page == SettingsPage.MAIN) null else SettingsPage.MAIN) }
    BackHandler(onBack = back)
    val mainScroll = rememberScrollState() // coming back from a page: carry on where you were
    Column(Modifier.fillMaxSize().background(PageFill).keepTouches(), horizontalAlignment = Alignment.CenterHorizontally) {
        PageHeader(page.title, back)
        key(page) {
            val scroll = if (page == SettingsPage.MAIN) mainScroll else rememberScrollState()
            Column(
                Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth().verticalScroll(scroll).padding(start = 14.dp, end = 14.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                when (page) {
                    SettingsPage.MAIN -> MainPage(vm, s, onPage)
                    SettingsPage.GIMBAL -> GimbalPage(vm, s, onOpenLab)
                    SettingsPage.LIVE -> LivePage(vm, s)
                    SettingsPage.FINE -> FinePage(vm, s)
                }
            }
        }
    }
}

/** Back arrow and title at the top of a full-screen page. */
@Composable
fun PageHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = topSafe() + 8.dp, start = 10.dp, end = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).pressable("Back", onClick = onBack), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(22.dp)) { iconChevron(Color.White, right = false) }
        }
        Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun MainPage(vm: MainViewModel, s: AppSettings, onPage: (SettingsPage) -> Unit) {
    val set: ((AppSettings) -> AppSettings) -> Unit = { vm.updateSettings(it) }
    val gimbal by vm.gimbal.status.collectAsStateWithLifecycle()
    Group("Camera") {
        Choice("Video quality", VideoPreset.entries.filter { it.fps <= 30 || vm.engine.supports60 }.sortedBy { it.uhd }, s.video, { it.label }) { v -> set { it.copy(video = v) } }
        Toggle("Record sound", null, s.audio) { v -> set { it.copy(audio = v) } }
        Toggle("Night photo", "Tracking pauses while it's on. Main lens only", s.nightPhoto) { v -> set { it.copy(nightPhoto = v) } }
        Toggle("Volume keys take the shot", "Works with a Bluetooth remote too", s.volumeKeyShutter) { v -> set { it.copy(volumeKeyShutter = v) } }
    }
    Group("Tracking") {
        Choice("Follow", SubjectType.entries.toList(), s.subject, { if (it == SubjectType.OBJECT) "Object" else it.label }) { v -> set { it.copy(subject = v) } }
        Choice("Speed", TrackSpeed.entries.toList(), s.trackSpeed, { it.label }) { v -> set { it.copy(trackSpeed = v) } }
        Choice("Keep the subject", listOf(true, false), s.keepFraming, { if (it) "Where it was" else "In the centre" }) { v -> set { it.copy(keepFraming = v) } }
    }
    Group("Hand signs") {
        Toggle("Hand signs", "Hold for a second, up to about 3 m away. Palm: track. Both hands as an L: move to a new spot, then again to keep it", s.gestures) { v -> set { it.copy(gestures = v) } }
        Toggle("V sign takes the shot", "Starts and stops recording, or takes a photo after 3 s", s.gestureRecord) { v -> set { it.copy(gestureRecord = v) } }
    }
    Group("More") {
        PageRow("Gimbal", "Speeds and Gimbal Lab", gimbalName(gimbal.link.state)) { onPage(SettingsPage.GIMBAL) }
        PageRow("Live view", "Watch from another phone or laptop", if (s.liveView) "On" else "Off") { onPage(SettingsPage.LIVE) }
        PageRow("Fine-tuning", "The settings you rarely touch", "") { onPage(SettingsPage.FINE) }
    }
}

fun gimbalName(state: GimbalLink.State): String = when (state) {
    GimbalLink.State.READY -> "OM 7"
    GimbalLink.State.CONNECTING, GimbalLink.State.SETTING_UP -> "Connecting"
    else -> "No gimbal"
}

@Composable
private fun GimbalPage(vm: MainViewModel, s: AppSettings, onOpenLab: () -> Unit) {
    val set: ((AppSettings) -> AppSettings) -> Unit = { vm.updateSettings(it) }
    val gimbal by vm.gimbal.status.collectAsStateWithLifecycle()
    val ready = gimbal.link.state == GimbalLink.State.READY
    Group("Connection") {
        PageRow("Gimbal Lab", if (ready) "Tests and the log to copy" else "Connect here. Close DJI Mimo first", if (ready) "Connected" else gimbalName(gimbal.link.state), onOpenLab)
    }
    Group("Speeds") {
        SliderRow("Top speed", s.maxSpeedDps, 20f..120f, "%.0f°/s") { v -> set { it.copy(maxSpeedDps = v) } }
        SliderRow("Joystick speed", s.joystickSpeedDps, 5f..120f, "%.0f°/s") { v -> set { it.copy(joystickSpeedDps = v) } }
    }
    Group("Directions") {
        Toggle("Flip left and right", "Set by itself by the direction check in Gimbal Lab", s.invertPan) { v -> set { it.copy(invertPan = v) } }
        Toggle("Flip up and down", "For the back camera. The selfie camera sorts itself out", s.invertTilt) { v -> set { it.copy(invertTilt = v) } }
    }
}

@Composable
private fun LivePage(vm: MainViewModel, s: AppSettings) {
    val set: ((AppSettings) -> AppSettings) -> Unit = { vm.updateSettings(it) }
    Group(null) {
        Toggle("Live view", "Watch and control from any browser on the same Wi-Fi or this phone's hotspot. The QR code is under Tools", s.liveView) { v -> set { it.copy(liveView = v) } }
        // Changing the size stops the stream; it starts again with the new one.
        Choice("Sharpness", listOf(false, true), s.liveViewHd, { if (it) "1080p" else "720p" }) { v -> if (v != s.liveViewHd) set { it.copy(liveViewHd = v, liveView = false) } }
        Note("1080p is sharper, with a little more delay and heat. Changing it turns live view off, so turn it on again after.")
    }
}

@Composable
private fun FinePage(vm: MainViewModel, s: AppSettings) {
    val set: ((AppSettings) -> AppSettings) -> Unit = { vm.updateSettings(it) }
    Group("Video files") {
        Toggle("HEVC (H.265)", "Sharper video at the same file size", s.hevc) { v -> set { it.copy(hevc = v) } }
        Toggle("High bitrate", "Bigger files, more detail", s.highBitrate) { v -> set { it.copy(highBitrate = v) } }
    }
    Group("Tracking") {
        Toggle("Follow up and down", null, s.trackTilt) { v -> set { it.copy(trackTilt = v) } }
        Toggle("Gimbal stick moves the framing", "While tracking, the OM 7 stick slides your subject around the frame", s.stickFraming) { v -> set { it.copy(stickFraming = v) } }
        SliderRow("Slack before it moves", s.deadzoneDeg, 0.5f..8f, "%.1f°") { v -> set { it.copy(deadzoneDeg = v) } }
        SliderRow("Look-ahead", s.latencyFactor, 0f..1.2f, "%.2f") { v -> set { it.copy(latencyFactor = v) } }
        Note("\"In the centre\" keeps your subject at %.2f, %.2f (eyes at %.2f for faces). To change it, open Tools, then Framing, with tracking off.".format(s.framingX, s.framingY, s.faceFramingY))
    }
    Group("On screen") {
        Toggle("Show detected objects", null, s.showDetections) { v -> set { it.copy(showDetections = v) } }
        Toggle("Tracker view", "The small picture the tracker sees, for finding bugs", s.showTrackerView) { v -> set { it.copy(showTrackerView = v) } }
    }
}

// ---------------------------------------------------------------- rows

@Composable
private fun Group(title: String?, content: @Composable () -> Unit) {
    Column {
        if (title != null) Text(title, color = SubText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(GroupFill).padding(horizontal = 16.dp, vertical = 6.dp)) { content() }
    }
}

@Composable
private fun Note(text: String) = Text(text, color = SubText, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))

@Composable
private fun RowText(title: String, subtitle: String?, modifier: Modifier) {
    Column(modifier.padding(end = 14.dp)) {
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        if (!subtitle.isNullOrEmpty()) Text(subtitle, color = SubText, fontSize = 14.sp)
    }
}

/** A row that opens another page. */
@Composable
private fun PageRow(title: String, subtitle: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).pressable("$title, $value", onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RowText(title, subtitle, Modifier.weight(1f))
        if (value.isNotEmpty()) Text(value, color = SubText, fontSize = 16.sp, modifier = Modifier.padding(end = 6.dp))
        Canvas(Modifier.size(16.dp)) { iconChevron(SubText, right = true) }
    }
}

@Composable
fun Toggle(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RowText(title, subtitle, Modifier.weight(1f))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Ink, checkedTrackColor = Accent, uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFF4A5058), uncheckedBorderColor = Color(0xFF4A5058),
            ),
        )
    }
}

@Composable
fun <T> Choice(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Seg(options, selected, label, fill = SegFill, onPick = onSelect)
    }
}

@Composable
fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, format: String, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(format.format(value), color = SubText, fontSize = 15.sp)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

// ---------------------------------------------------------------- pro controls

@Composable
fun ProPanel(vm: MainViewModel, cam: CameraUiState, modifier: Modifier) {
    val m = cam.manual
    val caps = cam.caps
    Column(
        modifier.widthIn(max = 440.dp).fillMaxWidth().glass(RoundedCornerShape(24.dp), GlassFillStrong).keepTouches().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Pro", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.applyManual(com.lochan.omtracker.camera.ManualControls()); vm.engine.setEv(0) }) { Text("All auto") }
            TextButton(onClick = { vm.togglePro() }) { Text("Done") }
        }
        if (cam.evMax > cam.evMin) {
            SliderRow("Exposure", cam.evIndex.toFloat(), cam.evMin.toFloat()..cam.evMax.toFloat(), "%+.0f") { v -> vm.engine.setEv(v.roundToInt()) }
        }
        if (caps != null) {
            val iso = m.iso
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SliderRow("ISO", (iso ?: caps.isoMin).toFloat(), caps.isoMin.toFloat()..caps.isoMax.toFloat(), if (iso == null) "Auto" else "%.0f") { v ->
                        vm.applyManual(m.copy(iso = v.roundToInt(), shutterNs = m.shutterNs ?: 16_666_667L))
                    }
                }
            }
            val minS = caps.expMinNs.coerceAtLeast(125_000L).toDouble()
            val maxS = minOf(caps.expMaxNs, 33_333_333L).toDouble()
            val cur = (m.shutterNs ?: 16_666_667L).toDouble().coerceIn(minS, maxS)
            val pos = ((ln(cur) - ln(minS)) / (ln(maxS) - ln(minS))).toFloat()
            SliderRow("Shutter", pos, 0f..1f, if (m.shutterNs == null) "Auto" else "1/" + (1e9 / cur).roundToInt()) { p ->
                val ns = exp(ln(minS) + p * (ln(maxS) - ln(minS))).roundToLong()
                vm.applyManual(m.copy(shutterNs = ns, iso = m.iso ?: 200))
            }
            if (caps.minFocusDiopters > 0f) {
                SliderRow("Focus", m.focusDiopters ?: 0f, 0f..caps.minFocusDiopters, if (m.focusDiopters == null) "Auto" else "%.1f D") { v ->
                    vm.applyManual(m.copy(focusDiopters = v))
                }
            }
        }
        Choice(
            "White balance",
            listOf(
                CaptureRequest.CONTROL_AWB_MODE_AUTO,
                CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
                CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
                CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT,
                CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT,
            ),
            m.awbMode,
            {
                when (it) {
                    CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT -> "Sun"
                    CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT -> "Cloud"
                    CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT -> "Bulb"
                    CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT -> "Tube"
                    else -> "Auto"
                }
            },
        ) { v -> vm.applyManual(m.copy(awbMode = v)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (m.iso != null || m.shutterNs != null) StatusChip("Exposure auto", fill = TileFill, onClick = { vm.applyManual(m.copy(iso = null, shutterNs = null)) })
            if (m.focusDiopters != null) StatusChip("Focus auto", fill = TileFill, onClick = { vm.applyManual(m.copy(focusDiopters = null)) })
        }
    }
}
