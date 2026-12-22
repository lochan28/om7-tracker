package com.lochan.omtracker.tracking

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/*
 * Small helpers that keep following steady: no aim jumps, no box leaps, and a sensible glide when the subject
 * leaves the picture. Pure Kotlin, unit-tested.
 */

/**
 * The spot we aim at can come from the face, the pose or just the box, and these don't quite agree. When the
 * source changes, the aim starts from where it was and glides over instead of jumping.
 */
class AimGlide(private val tauS: Float = 0.35f) {
    private var source = -1
    private var offX = 0f
    private var offY = 0f
    private var outX = 0f
    private var outY = 0f
    private var lastNs = 0L

    fun reset() { source = -1 }

    fun step(x: Float, y: Float, from: Int, tNs: Long): FloatArray {
        val dt = ((tNs - lastNs) / 1e9f).coerceIn(0f, 0.5f)
        lastNs = tNs
        if (source == -1) {
            offX = 0f
            offY = 0f
        } else if (from != source) {
            offX = outX - x
            offY = outY - y
        } else {
            val k = exp(-dt / tauS)
            offX *= k
            offY *= k
        }
        source = from
        outX = x + offX
        outY = y + offY
        return floatArrayOf(outX, outY)
    }
}

object Leap {
    /** Too far from the prediction, or too different in size, to be the same thing one frame later. */
    fun isLeap(expected: WBox, seen: WBox): Boolean {
        if (abs(seen.x - expected.x) > 0.5f * expected.w + 4f) return true
        if (abs(seen.y - expected.y) > 0.5f * expected.h + 4f) return true
        val ratio = max(seen.h, 0.1f) / max(expected.h, 0.1f)
        return ratio > 2f || ratio < 0.5f
    }
}

/** What to do when the subject walks out of the side of the picture: keep turning after it a while longer. */
object Exit {
    const val COAST_NS = 1_800_000_000L
    /** Full speed for this long after the last sighting, then slow down gently. */
    const val FULL_SPEED_NS = 500_000_000L
    private const val SLOW_TAU_S = 0.8f

    /** Last seen in image box [b] at the side it was moving toward ([vx] deg/s, + = right). */
    fun leftFrame(b: NRect, vx: Float): Boolean =
        (vx > 4f && (b.r > 0.97f || b.cx > 0.88f)) || (vx < -4f && (b.l < 0.03f || b.cx < 0.12f))

    /** How much of the speed is left after another [dtS] of slowing down. */
    fun slowing(dtS: Float): Float = exp(-dtS / SLOW_TAU_S)
}
