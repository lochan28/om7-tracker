package com.lochan.omtracker.camera

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import com.lochan.omtracker.core.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Everything the app has saved (Movies/OMTracker and Pictures/OMTracker), newest first, read from the phone's own
 * media library so it's still there after a restart. Follows new and deleted files by itself. Files from before a
 * reinstall belong to "another app" as far as Android is concerned: they show up only with photo and video access.
 */
class Gallery(context: Context) {
    data class Item(val uri: Uri, val video: Boolean, val mime: String, val addedS: Long, val durationMs: Long)

    private val resolver = context.applicationContext.contentResolver
    private val thread = HandlerThread("gallery").apply { start() }
    private val handler = Handler(thread.looper)
    private val _items = MutableStateFlow<List<Item>>(emptyList())
    val items: StateFlow<List<Item>> = _items

    private val load = Runnable {
        try {
            _items.value = (query(true) + query(false)).sortedByDescending { it.addedS }
        } catch (t: Throwable) {
            AppLog.w("Gallery", "Couldn't read the photos and videos", t)
        }
    }

    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    init {
        resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        resolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
        handler.post(load)
    }

    /** Reads the list again, once things have been quiet for a moment (saving a file reports several changes). */
    fun refresh() {
        handler.removeCallbacks(load)
        handler.postDelayed(load, 250)
    }

    fun close() {
        resolver.unregisterContentObserver(observer)
        thread.quitSafely()
    }

    private fun query(video: Boolean): List<Item> {
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val cols = listOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.DATE_ADDED) +
            if (video) listOf(MediaStore.Video.VideoColumns.DURATION) else emptyList()
        val folder = if (video) "Movies/OMTracker/%" else "Pictures/OMTracker/%"
        val out = ArrayList<Item>()
        resolver.query(
            base, cols.toTypedArray(),
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0", arrayOf(folder), null,
        )?.use { c ->
            while (c.moveToNext()) out += Item(
                ContentUris.withAppendedId(base, c.getLong(0)), video,
                c.getString(1) ?: if (video) "video/mp4" else "image/jpeg", c.getLong(2), if (video) c.getLong(3) else 0L,
            )
        }
        return out
    }
}
