package com.hackerapps.c2k.engine

/**
 * The runner's pace over the last few seconds, for the workout screen. It comes from the distance
 * covered across a time window rather than from each GPS fix's own speed, which jumps around from
 * one fix to the next, so the number can be read at a glance and holds steady.
 */
class RollingPace(
    private val windowMillis: Long = WINDOW_MILLIS,
    private val minSpanMillis: Long = MIN_SPAN_MILLIS
) {
    private data class Sample(val atMillis: Long, val totalMeters: Float)

    private val samples = ArrayDeque<Sample>()

    /** A fix: when it was recorded and the workout's distance so far. */
    fun add(atMillis: Long, totalDistanceMeters: Float) {
        val last = samples.lastOrNull()
        // A fix from before the last one (out of order, or the clock moved back) starts again.
        if (last != null && atMillis < last.atMillis) samples.clear()
        samples.addLast(Sample(atMillis, totalDistanceMeters))
        // Keep one sample at or before the window's start, so the span covers the whole window.
        while (samples.size > 2 && samples[1].atMillis <= atMillis - windowMillis) samples.removeFirst()
    }

    /** Forgets the fixes so far: after a pause, the time spent standing still mustn't count. */
    fun reset() = samples.clear()

    /** Seconds per km, or null with too little to go on or when the runner is all but still. */
    fun secondsPerKm(): Int? {
        val first = samples.firstOrNull() ?: return null
        val last = samples.last()
        val span = last.atMillis - first.atMillis
        if (span < minSpanMillis) return null
        val meters = last.totalMeters - first.totalMeters
        val metersPerSecond = meters / (span / 1000f)
        if (metersPerSecond < MIN_SPEED_MPS) return null
        return Math.round(1000f / metersPerSecond)
    }

    companion object {
        const val WINDOW_MILLIS = 15_000L
        const val MIN_SPAN_MILLIS = 5_000L

        /** Below about 33 minutes per km: standing, not walking. */
        const val MIN_SPEED_MPS = 0.5f

        /** "5:07" for 307 seconds per km. */
        fun format(secondsPerKm: Int): String = "%d:%02d".format(secondsPerKm / 60, secondsPerKm % 60)
    }
}
