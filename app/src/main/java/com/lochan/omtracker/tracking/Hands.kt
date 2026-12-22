package com.lochan.omtracker.tracking

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot

/** Hand shapes from MediaPipe's 21 hand points, for signs its gesture model doesn't know. */
object HandShape {
    /**
     * An "L": thumb and index finger out at roughly a right angle, the other three fingers folded.
     * [x], [y]: the 21 points in units with square pixels.
     */
    fun isL(x: FloatArray, y: FloatArray): Boolean {
        if (x.size < 21 || y.size < 21) return false
        fun d(a: Int, b: Int) = hypot(x[a] - x[b], y[a] - y[b])
        val palm = d(WRIST, INDEX_BASE)
        if (palm < 1e-6f) return false
        val index = d(WRIST, INDEX_TIP) > 1.2f * d(WRIST, INDEX_MID) && d(INDEX_BASE, INDEX_TIP) > 0.6f * palm
        val folded = listOf(10 to 12, 14 to 16, 18 to 20).all { (mid, tip) -> d(WRIST, tip) < 1.1f * d(WRIST, mid) }
        val thumb = d(THUMB_BASE, THUMB_TIP) > 0.45f * palm
        if (!index || !folded || !thumb) return false
        val ax = x[THUMB_TIP] - x[THUMB_BASE]
        val ay = y[THUMB_TIP] - y[THUMB_BASE]
        val bx = x[INDEX_TIP] - x[INDEX_BASE]
        val by = y[INDEX_TIP] - y[INDEX_BASE]
        val cos = (ax * bx + ay * by) / (hypot(ax, ay) * hypot(bx, by))
        return abs(Math.toDegrees(acos(cos.coerceIn(-1f, 1f)).toDouble()) - 85.0) < 40.0
    }

    private const val WRIST = 0
    private const val THUMB_BASE = 2
    private const val THUMB_TIP = 4
    private const val INDEX_BASE = 5
    private const val INDEX_MID = 6
    private const val INDEX_TIP = 8
}

/**
 * Turns a stream of recognised hand signs into single events: a sign counts once it was held for about a second,
 * and doesn't count again until the hand was taken down. A missed look or two in between is forgiven.
 */
class GestureGate(private val holdNs: Long = 700_000_000L, private val minSeen: Int = 3) {
    private var name: String? = null
    private var since = 0L
    private var seen = 0
    private var missed = 0
    private var fired: String? = null
    private var firedSeen = 0L
    private var firedMissed = 0

    /** A sign is being shown (or was just used): look more often. */
    val busy: Boolean get() = name != null || fired != null

    /** [sign]: what this look at the picture showed, or null. Returns the sign when it counts. */
    fun step(sign: String?, tNs: Long): String? {
        if (fired != null) {
            if (sign == fired) {
                firedSeen = tNs
                firedMissed = 0
                return null
            }
            if (++firedMissed >= 3 && tNs - firedSeen >= RELEASE_NS) fired = null
        }
        if (sign == null) {
            if (++missed > 1) name = null
            return null
        }
        if (sign != name) {
            name = sign
            since = tNs
            seen = 0
        }
        missed = 0
        seen++
        if (seen < minSeen || tNs - since < holdNs) return null
        fired = sign
        firedSeen = tNs
        firedMissed = 0
        name = null
        return sign
    }

    fun reset() {
        name = null
        fired = null
        missed = 0
    }

    private companion object { const val RELEASE_NS = 700_000_000L }
}
