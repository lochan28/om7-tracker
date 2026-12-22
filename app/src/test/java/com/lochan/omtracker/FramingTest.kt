package com.lochan.omtracker

import com.lochan.omtracker.control.FollowSlack
import com.lochan.omtracker.control.Framing
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FramingTest {
    private fun Framing.at(pick: Int, x: Float, y: Float, original: Boolean = true) = spot(pick, original, x, y, 0.5f, 0.42f)
    private fun same(x: Float, y: Float, got: FloatArray) = assertArrayEquals(floatArrayOf(x, y), got, 1e-5f)

    @Test
    fun originalKeepsTheSpotWhereTrackingStarted() {
        val f = Framing()
        same(0.7f, 0.3f, f.at(1, 0.7f, 0.3f))
        same(0.7f, 0.3f, f.at(1, 0.4f, 0.5f)) // it moved: still held at the first spot
        same(0.35f, 0.4f, f.at(2, 0.35f, 0.4f)) // another subject
        same(0.8f, 0.2f, f.at(3, 0.99f, 0.02f)) // not right at the edge
    }

    @Test
    fun centredUsesTheNormalSpot() = same(0.5f, 0.42f, Framing().at(1, 0.8f, 0.3f, original = false))

    @Test
    fun stickAndHandChosenSpotsLastUntilTheNextSubject() {
        val f = Framing()
        f.at(1, 0.6f, 0.4f)
        repeat(10) { f.nudge.update(1f, 0f, 0.1f) }
        same(0.3f, 0.4f, f.at(1, 0.6f, 0.4f))
        f.set(0.25f, 0.5f)
        same(0.25f, 0.5f, f.at(1, 0.6f, 0.4f))
        f.centre()
        same(0.5f, 0.42f, f.at(1, 0.6f, 0.4f))
        f.set(0.25f, 0.5f)
        same(0.6f, 0.4f, f.at(2, 0.6f, 0.4f))
    }

    @Test
    fun lessSlackOnTheMoveAndZoomedIn() {
        val s = FollowSlack()
        assertEquals("standing", 2.5f, s.step(2.5f, 0f, 1f, 0.04f), 1e-5f)
        var walking = 0f
        repeat(75) { walking = s.step(2.5f, 20f, 1f, 0.04f) }
        assertTrue("walking: $walking", walking < 0.7f)
        repeat(100) { walking = s.step(2.5f, 0f, 1f, 0.04f) }
        assertEquals("stopped again", 2.5f, walking, 0.01f)
        val swaying = FollowSlack()
        var least = 9f
        repeat(200) { least = minOf(least, swaying.step(2.5f, if (it / 8 % 2 == 0) 12f else -12f, 1f, 0.04f)) }
        assertTrue("quick back and forth keeps its slack: $least", least > 2f)
        assertEquals(1f, FollowSlack.zoomScale(0.73f), 1e-5f)
        assertEquals(0.25f, FollowSlack.zoomScale(0.73f / 4), 1e-5f)
        assertEquals("ultra-wide", 1f, FollowSlack.zoomScale(1.1f), 1e-5f)
    }
}
