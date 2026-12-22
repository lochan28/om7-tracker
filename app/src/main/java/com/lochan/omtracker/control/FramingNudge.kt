package com.lochan.omtracker.control

import kotlin.math.abs
import kotlin.math.sign

/**
 * Joystick framing: while tracking, the handle's stick slides the framing point, so the subject drifts around the
 * frame (stick right = camera pans right = subject moves left, like the gimbal's own pan). Held offsets stay
 * until [reset]; they're kept inside ±[limit] of the saved framing point.
 */
class FramingNudge(private val ratePerSec: Float = 0.30f, private val limit: Float = 0.30f) {
    var offX = 0f; private set
    var offY = 0f; private set

    /** [x], [y]: stick position, -1..1 (right and up positive). */
    fun update(x: Float, y: Float, dt: Float) {
        offX = (offX - shape(x) * ratePerSec * dt).coerceIn(-limit, limit)
        offY = (offY + shape(y) * ratePerSec * dt).coerceIn(-limit, limit)
    }

    fun reset() { offX = 0f; offY = 0f }

    private fun shape(v: Float): Float {
        val a = abs(v)
        return if (a < DEAD) 0f else sign(v) * ((a - DEAD) / (1f - DEAD)).let { it * it }
    }

    companion object { const val DEAD = 0.15f }
}

/**
 * Where the subject sits in the picture while it's followed, as DJI does it. "Original": where it was when tracking
 * started. "Centred": the normal spot from the settings. A spot chosen by hand while tracking wins over both, and
 * all of it lasts until another subject is picked, also through losing sight of the subject.
 */
class Framing {
    val nudge = FramingNudge()
    private var pick = 0
    private var spot: FloatArray? = null

    /** The spot to hold for the subject numbered [pick] (goes up with each new choice), now at [aimX], [aimY]. */
    fun spot(pick: Int, original: Boolean, aimX: Float, aimY: Float, normalX: Float, normalY: Float): FloatArray {
        if (pick != this.pick) {
            this.pick = pick
            nudge.reset()
            // Not right at the edge, where a small step would take it out of the picture.
            spot = if (original) floatArrayOf(aimX.coerceIn(0.2f, 0.8f), aimY.coerceIn(0.2f, 0.75f)) else null
        }
        return now(normalX, normalY)
    }

    fun now(normalX: Float, normalY: Float): FloatArray {
        val s = spot
        return floatArrayOf(
            ((s?.get(0) ?: normalX) + nudge.offX).coerceIn(0.1f, 0.9f),
            ((s?.get(1) ?: normalY) + nudge.offY).coerceIn(0.1f, 0.9f),
        )
    }

    /** Chosen by hand while tracking. */
    fun set(x: Float, y: Float) {
        nudge.reset()
        spot = floatArrayOf(x.coerceIn(0.1f, 0.9f), y.coerceIn(0.1f, 0.9f))
    }

    /** Back to the normal spot. */
    fun centre() {
        nudge.reset()
        spot = null
    }
}
