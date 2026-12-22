package com.lochan.omtracker

import com.lochan.omtracker.tracking.GestureGate
import com.lochan.omtracker.tracking.HandShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class HandsTest {
    private fun ms(v: Int) = v * 1_000_000L

    /** An upright right hand, wrist at (0, 0), fingers up; each finger straight or folded, thumb out or in. */
    private fun hand(index: Boolean, middle: Boolean, rest: Boolean, thumbOut: Boolean, turn: Double = 0.0, mirror: Boolean = false): Pair<FloatArray, FloatArray> {
        val x = FloatArray(21)
        val y = FloatArray(21)
        fun put(i: Int, px: Float, py: Float) {
            val mx = if (mirror) -px else px
            x[i] = (mx * cos(turn) - py * sin(turn)).toFloat()
            y[i] = (mx * sin(turn) + py * cos(turn)).toFloat()
        }
        put(0, 0f, 0f); put(1, -25f, -20f); put(2, -40f, -45f)
        if (thumbOut) { put(3, -70f, -50f); put(4, -98f, -54f) } else { put(3, -25f, -65f); put(4, -5f, -72f) }
        listOf(5 to index, 9 to middle, 13 to rest, 17 to rest).forEachIndexed { k, (b, up) ->
            val fx = -30f + 20f * k
            put(b, fx, -95f)
            if (up) { put(b + 1, fx, -135f); put(b + 2, fx, -160f); put(b + 3, fx, -182f) }
            else { put(b + 1, fx, -125f); put(b + 2, fx, -100f); put(b + 3, fx, -80f) }
        }
        return x to y
    }

    private fun isL(h: Pair<FloatArray, FloatArray>) = HandShape.isL(h.first, h.second)

    @Test
    fun findsAnLEitherHandAnyTurn() {
        for (mirror in listOf(false, true)) for (turn in listOf(0.0, 1.57, 3.14, -1.57, 0.5))
            assertTrue("mirror $mirror turn $turn", isL(hand(true, false, false, true, turn, mirror)))
    }

    @Test
    fun otherSignsAreNotAnL() {
        assertFalse("palm", isL(hand(true, true, true, true)))
        assertFalse("V", isL(hand(true, true, false, false)))
        assertFalse("pointing", isL(hand(true, false, false, false)))
        assertFalse("fist", isL(hand(false, false, false, false)))
        assertFalse("thumb up", isL(hand(false, false, false, true)))
    }

    @Test
    fun aHeldSignCountsOnceUntilTheHandGoesDown() {
        val g = GestureGate()
        val fired = (0..40).mapNotNull { i -> g.step("Victory", ms(i * 250)) }
        assertEquals("held for 10 s", listOf("Victory"), fired)
        // One missed look doesn't count as taking the hand down.
        assertNull(g.step(null, ms(10_250)))
        assertNull((0..6).mapNotNull { g.step("Victory", ms(10_500 + it * 250)) }.firstOrNull())
        // Down for a second, then shown again: counts again.
        for (i in 0..3) assertNull(g.step(null, ms(12_250 + i * 250)))
        assertFalse(g.busy)
        assertEquals(listOf("Victory"), (0..6).mapNotNull { g.step("Victory", ms(13_250 + it * 250)) })
    }

    @Test
    fun aPassingHandDoesNothing() {
        val g = GestureGate()
        assertNull(g.step("Open_Palm", ms(0)))
        assertNull(g.step("Open_Palm", ms(250)))
        for (i in 2..6) assertNull(g.step(null, ms(i * 250)))
        assertFalse(g.busy)
        // Forgives one missed look, and works when looks are a second apart (hot phone).
        assertNull(g.step("Open_Palm", ms(3000)))
        assertNull(g.step(null, ms(4000)))
        assertNull(g.step("Open_Palm", ms(5000)))
        assertEquals("Open_Palm", g.step("Open_Palm", ms(6000)))
    }

    @Test
    fun oneSignRightAfterAnother() {
        val g = GestureGate()
        assertEquals(listOf("Open_Palm"), (0..3).mapNotNull { g.step("Open_Palm", ms(it * 250)) })
        assertEquals(listOf("Victory"), (4..9).mapNotNull { g.step("Victory", ms(it * 250)) })
    }
}
