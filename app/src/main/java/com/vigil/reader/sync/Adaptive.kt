package com.vigil.reader.sync

import com.vigil.reader.data.ScheduleInput
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * Per-source check frequency.
 *
 * A source is checked at roughly half of its own median posting gap, never more often than the
 * base interval and never less often than [maxIntervalMin]. Sources that keep returning nothing
 * new slow down further; anything new resets them. Failing sources back off exponentially.
 */
object Adaptive {
    const val DAY = 24 * 60

    fun maxIntervalMin(base: Int): Int = min(DAY, maxOf(base, base * 12))

    fun intervalMin(
        base: Int,
        adaptive: Boolean,
        postIntervalMin: Int,
        unchangedStreak: Int,
        ttlMin: Int,
        overrideMin: Int,
        priority: Boolean,
        errorCount: Int,
    ): Int {
        val b = if (base <= 0) 60 else base
        if (errorCount > 0) return min(DAY, (b * 2.0.pow(min(errorCount, 6))).toInt())
        if (overrideMin > 0) return overrideMin
        if (priority || !adaptive) return b
        val max = maxIntervalMin(b)
        var t = if (postIntervalMin > 0) postIntervalMin / 2.0 else b.toDouble()
        if (unchangedStreak > 0) t *= 1.0 + 0.5 * min(unchangedStreak, 8)
        t = t.coerceAtLeast(b.toDouble()).coerceAtLeast(min(ttlMin, max).toDouble())
        return t.coerceAtMost(max.toDouble()).toInt()
    }

    fun intervalMin(base: Int, adaptive: Boolean, s: ScheduleInput) =
        intervalMin(base, adaptive, s.postIntervalMin, s.unchangedStreak, s.ttlMin, s.intervalOverrideMin, s.priority, s.errorCount)

    /** ±10 % jitter spreads sources evenly so checks never bunch up into spikes. */
    fun jitterMs(intervalMin: Int, random: Random = Random): Long {
        val ms = intervalMin * 60_000L
        return ms + ((random.nextDouble() - 0.5) * 0.2 * ms).toLong()
    }

    /** Median gap between posts in minutes, from publish dates (any order). */
    fun medianGapMin(dates: List<Long>): Int {
        val d = dates.filter { it > 0 }.sortedDescending().take(20)
        if (d.size < 3) return 0
        val gaps = d.zipWithNext { a, b -> (a - b) / 60_000.0 }.filter { it > 0 }.sorted()
        if (gaps.isEmpty()) return 0
        return gaps[gaps.size / 2].toInt().coerceIn(1, 60 * DAY)
    }

    /** Projected checks per hour for the whole subscription list. */
    fun checksPerHour(base: Int, adaptive: Boolean, inputs: List<ScheduleInput>): Double =
        inputs.sumOf { 60.0 / intervalMin(base, adaptive, it) }
}
