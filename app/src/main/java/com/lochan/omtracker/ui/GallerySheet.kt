package com.lochan.omtracker.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lochan.omtracker.camera.Gallery
import com.lochan.omtracker.core.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

private val thumbs = LruCache<String, ImageBitmap>(90)

/** The picture for a saved photo or video, loaded in the background; null until it's there (or if it's gone). */
@Composable
fun mediaThumb(item: Gallery.Item?): ImageBitmap? {
    val context = LocalContext.current
    val key = item?.uri?.toString()
    val thumb by produceState(key?.let { thumbs.get(it) }, key) {
        value = key?.let { thumbs.get(it) }
        if (item == null || value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            try { context.contentResolver.loadThumbnail(item.uri, Size(320, 320), null).asImageBitmap() } catch (t: Throwable) { null }
        }?.also { thumbs.put(item.uri.toString(), it) }
    }
    return thumb
}

private val readPermissions = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

private fun canReadAll(context: Context) = readPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

private fun open(context: Context, item: Gallery.Item): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(item.uri, item.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    true
} catch (t: Throwable) {
    AppLog.w("Gallery", "Couldn't open ${item.uri}: ${t.message}")
    false
}

private fun dayOf(item: Gallery.Item): LocalDate = Instant.ofEpochSecond(item.addedS).atZone(ZoneId.systemDefault()).toLocalDate()

private fun dayName(day: LocalDate): String {
    val today = LocalDate.now()
    return when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
    }
}

/** All photos and videos taken with the app, newest first. Tapping one opens it in the phone's own viewer. */
@Composable
fun GallerySheet(vm: MainViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val items by vm.gallery.items.collectAsStateWithLifecycle()
    var readAll by remember { mutableStateOf(canReadAll(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        readAll = canReadAll(context)
        vm.gallery.refresh()
    }
    LaunchedEffect(Unit) { vm.gallery.refresh() }
    BackHandler(onBack = onClose)
    var show by rememberSaveable { mutableStateOf("All") }
    val days = remember(items, show) {
        items.filter { show == "All" || it.video == (show == "Videos") }.groupBy { dayOf(it) }.toList()
    }
    Column(Modifier.fillMaxSize().background(PageFill).keepTouches()) {
        PageHeader("Photos and videos", onClose)
        LazyVerticalGrid(
            GridCells.Adaptive(110.dp), Modifier.weight(1f).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Seg(listOf("All", "Photos", "Videos"), show, { it }, Modifier.widthIn(max = 280.dp)) { show = it } }
            }
            if (days.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    if (items.isEmpty()) "Nothing here yet. What you shoot with OM Tracker shows up here." else "No ${show.lowercase()} yet.",
                    color = SubText, textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp),
                )
            }
            days.forEach { (day, ofDay) ->
                item(key = "day $day", span = { GridItemSpan(maxLineSpan) }) {
                    Text(dayName(day), color = SubText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp))
                }
                items(ofDay, key = { it.uri.toString() }) { m ->
                    val thumb = mediaThumb(m)
                    val label = (if (m.video) "Video from " else "Photo from ") + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(m.addedS * 1000))
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(TileFill)
                            .semantics { contentDescription = label }
                            .clickable { if (!open(context, m)) { vm.toast("Couldn't open this one"); vm.gallery.refresh() } },
                    ) {
                        thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        if (m.video) {
                            val s = m.durationMs / 1000
                            Text(
                                "▶ %d:%02d".format(s / 60, s % 60), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
            if (!readAll) item(span = { GridItemSpan(maxLineSpan) }) {
                TextButton(onClick = { ask.launch(readPermissions) }) { Text("Older ones missing? Allow photo and video access", color = Accent) }
            }
        }
    }
}
