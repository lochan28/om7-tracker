package com.lochan.omtracker

import com.lochan.omtracker.tracking.AimGlide
import com.lochan.omtracker.tracking.Exit
import com.lochan.omtracker.tracking.FollowLogic
import com.lochan.omtracker.tracking.FollowMode
import com.lochan.omtracker.tracking.Leap
import com.lochan.omtracker.tracking.NRect
import com.lochan.omtracker.tracking.Obs
import com.lochan.omtracker.tracking.Track
import com.lochan.omtracker.tracking.TrackManager
import com.lochan.omtracker.tracking.WBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SteadyTest {
    private fun ns(s: Float) = (s * 1e9).toLong()

    @Test
    fun aimGlidesWhenItsSourceChanges() {
        val g = AimGlide()
        assertEquals(0.5f, g.step(0.5f, 0.4f, 0, ns(0f))[0], 1e-6f)
        assertEquals("no jump on the change-over", 0.5f, g.step(0.6f, 0.4f, 1, ns(0.033f))[0], 1e-6f)
        var last = 0.5f
        for (i in 2..60) {
            val x = g.step(0.6f, 0.4f, 1, ns(i * 0.033f))[0]
            assertTrue("small steps", x >= last && x - last < 0.012f)
            last = x
        }
        assertEquals("gets there", 0.6f, last, 0.002f)
    }

    @Test
    fun aimFollowsMovementFromTheSameSourceAtOnce() {
        val g = AimGlide()
        g.step(0.5f, 0.4f, 0, ns(0f))
        assertEquals(0.55f, g.step(0.55f, 0.4f, 0, ns(0.033f))[0], 1e-6f)
    }

    @Test
    fun leapsAreToldFromFastMovement() {
        val b = WBox(0f, 0f, 10f, 25f)
        assertFalse("90°/s for one frame", Leap.isLeap(b, WBox(3f, 0f, 10f, 25f)))
        assertTrue("onto someone else", Leap.isLeap(b, WBox(14f, 0f, 10f, 25f)))
        assertTrue("onto something tiny", Leap.isLeap(b, WBox(0f, 0f, 4f, 8f)))
    }

    @Test
    fun coastsLongerOnlyWhenTheyLeftThroughTheSide() {
        assertTrue(Exit.leftFrame(NRect(0.8f, 0.2f, 1f, 0.9f), 20f))
        assertTrue(Exit.leftFrame(NRect(0f, 0.2f, 0.2f, 0.9f), -20f))
        assertFalse("moving back in", Exit.leftFrame(NRect(0.8f, 0.2f, 1f, 0.9f), -20f))
        assertFalse("hidden in the middle", Exit.leftFrame(NRect(0.4f, 0.2f, 0.6f, 0.9f), 20f))
        val f = FollowLogic()
        assertEquals(FollowMode.HOLD, f.mode(ns(1.5f), 0L))
        assertEquals(FollowMode.COAST, f.mode(ns(1.5f), 0L, Exit.COAST_NS))
        assertEquals(FollowMode.HOLD, f.mode(ns(2.2f), 0L, Exit.COAST_NS))
    }

    @Test
    fun speedCatchesUpQuicklyWhenTheyStartWalking() {
        val img = NRect(0.4f, 0.3f, 0.6f, 0.9f)
        fun obs(x: Float, t: Float) = Obs(WBox(x, 0f, 12f, 30f), img, 0.8f, "person", ns(t))
        val tr = Track(1, obs(0f, 0f), 300f)
        val dt = 1f / 30f
        for (i in 1..60) obs(0f, i * dt).let { tr.correct(it, TrackManager.trackerNoise(it.box), 0.03f) }
        for (i in 1..12) obs(30f * i * dt, (60 + i) * dt).let { tr.correct(it, TrackManager.trackerNoise(it.box), 0.03f) }
        assertTrue("most of 30°/s after 0.4 s, got ${tr.kx.v}", tr.kx.v > 20f)
        for (i in 13..60) obs(30f * i * dt, (60 + i) * dt).let { tr.correct(it, TrackManager.trackerNoise(it.box), 0.03f) }
        assertTrue("settles on it", abs(tr.kx.v - 30f) < 3f)
    }
}
