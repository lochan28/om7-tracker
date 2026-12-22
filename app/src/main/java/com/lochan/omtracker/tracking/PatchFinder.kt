package com.lochan.omtracker.tracking

import android.graphics.Bitmap
import com.lochan.omtracker.core.AppLog
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Looks for a thing the detector has no name for (a box drawn on the screen) anywhere in the picture, by sliding
 * small saved pictures of it over a shrunken frame. Only a suggestion: a fingerprint check decides.
 * [remember] runs on the tracker thread and [find] on the worker; the saved pictures are never changed once stored.
 */
class PatchFinder {
    @Volatile private var saved: List<Mat> = emptyList() // the first view and the latest one

    fun clear() { saved = emptyList() }

    private fun shrink(bmp: Bitmap): Mat {
        val rgba = Mat()
        Utils.bitmapToMat(bmp, rgba)
        val bgr = Mat()
        Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
        rgba.release()
        val k = LONG_SIDE / maxOf(bmp.width, bmp.height)
        val small = Mat()
        Imgproc.resize(bgr, small, Size(bmp.width * k, bmp.height * k), 0.0, 0.0, Imgproc.INTER_AREA)
        bgr.release()
        return small
    }

    fun remember(bmp: Bitmap, box: NRect) {
        try {
            val img = shrink(bmp)
            val x = (box.l * img.cols()).toInt().coerceIn(0, img.cols() - 1)
            val y = (box.t * img.rows()).toInt().coerceIn(0, img.rows() - 1)
            val w = (box.w * img.cols()).toInt().coerceAtMost(img.cols() - x)
            val h = (box.h * img.rows()).toInt().coerceAtMost(img.rows() - y)
            if (w >= MIN_SIDE && h >= MIN_SIDE) {
                val view = img.submat(Rect(x, y, w, h))
                val patch = view.clone()
                view.release()
                // A plain patch (blank wall, clear sky) would match anywhere.
                val mean = MatOfDouble()
                val dev = MatOfDouble()
                Core.meanStdDev(patch, mean, dev)
                if (dev.toArray().max() >= 8.0) saved = listOfNotNull(saved.firstOrNull(), patch)
                mean.release()
                dev.release()
            }
            img.release()
        } catch (t: Throwable) {
            AppLog.w("Finder", "Couldn't save a view", t)
        }
    }

    /** The best-looking place for it in [bmp], or null if nothing comes close. */
    fun find(bmp: Bitmap): NRect? {
        val patches = saved
        if (patches.isEmpty()) return null
        return try {
            val img = shrink(bmp)
            var best = MIN_MATCH
            var at: NRect? = null
            for (p in patches) for (k in SCALES) {
                val w = (p.cols() * k).toInt()
                val h = (p.rows() * k).toInt()
                if (w < MIN_SIDE || h < MIN_SIDE || w >= img.cols() || h >= img.rows()) continue
                val t = Mat()
                Imgproc.resize(p, t, Size(w.toDouble(), h.toDouble()))
                val map = Mat()
                Imgproc.matchTemplate(img, t, map, Imgproc.TM_CCOEFF_NORMED)
                val m = Core.minMaxLoc(map)
                if (m.maxVal > best && m.maxVal <= 1.001) {
                    best = m.maxVal
                    val x = m.maxLoc.x.toFloat()
                    val y = m.maxLoc.y.toFloat()
                    at = NRect(x / img.cols(), y / img.rows(), (x + w) / img.cols(), (y + h) / img.rows())
                }
                t.release()
                map.release()
            }
            img.release()
            at
        } catch (t: Throwable) {
            AppLog.w("Finder", "Looking for it failed", t)
            null
        }
    }

    companion object {
        private const val LONG_SIDE = 320.0
        private const val MIN_SIDE = 10
        private const val MIN_MATCH = 0.55
        private val SCALES = doubleArrayOf(0.8, 1.0, 1.25)
    }
}
