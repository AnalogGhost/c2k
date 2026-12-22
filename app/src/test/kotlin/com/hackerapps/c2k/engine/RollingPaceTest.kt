package com.hackerapps.c2k.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RollingPaceTest {

    /** Fixes once a second at a steady [metersPerSecond], from [startSeconds] for [seconds]. */
    private fun RollingPace.run(metersPerSecond: Float, seconds: Int, startSeconds: Int = 0, startMeters: Float = 0f): Float {
        var meters = startMeters
        for (s in 0..seconds) {
            if (s > 0) meters += metersPerSecond
            add((startSeconds + s) * 1000L, meters)
        }
        return meters
    }

    @Test
    fun aSteadyRunGivesItsPace() {
        val pace = RollingPace()
        pace.run(metersPerSecond = 1000f / 360f, seconds = 20)   // 6:00 per km
        assertEquals(360, pace.secondsPerKm())
    }

    @Test
    fun nothingUntilFiveSecondsOfFixes() {
        val pace = RollingPace()
        pace.run(metersPerSecond = 3f, seconds = 4)
        assertNull(pace.secondsPerKm())
        pace.add(5_000, 15f)
        assertEquals(333, pace.secondsPerKm())
    }

    @Test
    fun aJumpyFixDoesNotSwingTheNumber() {
        val pace = RollingPace()
        val meters = pace.run(metersPerSecond = 2.5f, seconds = 15)   // 6:40 per km
        // One fix that places the runner 6 m ahead of where they are, then back on track.
        pace.add(16_000, meters + 2.5f + 6f)
        pace.add(17_000, meters + 5f)
        assertEquals(400, pace.secondsPerKm())
    }

    @Test
    fun onlyTheLastFifteenSecondsCount() {
        val pace = RollingPace()
        val meters = pace.run(metersPerSecond = 2f, seconds = 60)             // a walk, 8:20 per km
        pace.run(metersPerSecond = 3f, seconds = 15, startSeconds = 60, startMeters = meters)
        assertEquals(333, pace.secondsPerKm())                                // the run since, 5:33
    }

    @Test
    fun standingStillShowsNothing() {
        val pace = RollingPace()
        pace.run(metersPerSecond = 0.2f, seconds = 20)
        assertNull(pace.secondsPerKm())
    }

    @Test
    fun resetForgetsTheTimeBeforeAPause() {
        val pace = RollingPace()
        val meters = pace.run(metersPerSecond = 3f, seconds = 20)
        pace.reset()
        assertNull(pace.secondsPerKm())
        // After the pause, the same pace again once there are five seconds of new fixes.
        pace.run(metersPerSecond = 3f, seconds = 5, startSeconds = 200, startMeters = meters)
        assertEquals(333, pace.secondsPerKm())
    }

    @Test
    fun aFixFromBeforeTheLastStartsAgain() {
        val pace = RollingPace()
        pace.run(metersPerSecond = 3f, seconds = 20)
        pace.add(10_000, 100f)
        assertNull(pace.secondsPerKm())
    }

    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("5:07", RollingPace.format(307))
        assertEquals("12:00", RollingPace.format(720))
        assertEquals("0:59", RollingPace.format(59))
    }
}
