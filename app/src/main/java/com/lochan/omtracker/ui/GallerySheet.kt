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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
    Column(
        // Swallows taps, so nothing behind it reacts.
        Modifier.fillMaxSize().background(Color(0xF20E1013)).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}
            .padding(horizontal = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = topSafe()).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Photos and videos", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
            GlassIconButton("Close", size = 44.dp, onClick = onClose) { iconClose(it) }
        }
        LazyVerticalGrid(
            GridCells.Adaptive(110.dp), Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (items.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Nothing here yet. What you shoot with OM Tracker shows up here.", color = Color.LightGray, textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp))
            }
            items(items, key = { it.uri.toString() }) { m ->
                val thumb = mediaThumb(m)
                val label = (if (m.video) "Video from " else "Photo from ") + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(m.addedS * 1000))
                Box(
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF2A3138))
                        .semantics { contentDescription = label }
                        .clickable { if (!open(context, m)) { vm.toast("Couldn't open this one"); vm.gallery.refresh() } },
                ) {
                    thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    if (m.video) {
                        val s = m.durationMs / 1000
                        Text(
                            "▶ %d:%02d".format(s / 60, s % 60), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            if (!readAll) item(span = { GridItemSpan(maxLineSpan) }) {
                TextButton(onClick = { ask.launch(readPermissions) }) { Text("Older ones missing? Allow photo and video access", color = Accent) }
            }
        }
    }
}
