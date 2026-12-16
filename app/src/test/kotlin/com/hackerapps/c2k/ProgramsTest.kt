package com.hackerapps.c2k

import com.hackerapps.c2k.data.model.IntervalType
import com.hackerapps.c2k.data.model.Programs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramsTest {

    @Test
    fun pre_c25k_has_3_weeks() {
        assertEquals(3, Programs.PreC25K.totalWeeks)
    }

    @Test
    fun pre_c25k_week1_run_duration_is_30s() {
        val runIntervals = Programs.PreC25K.weeks[0][0].intervals
            .filter { it.type == IntervalType.RUN }
        runIntervals.forEach { assertEquals(30, it.durationSeconds) }
    }

    @Test
    fun pre_c25k_week3_run_duration_is_60s() {
        val runIntervals = Programs.PreC25K.weeks[2][0].intervals
            .filter { it.type == IntervalType.RUN }
        runIntervals.forEach { assertEquals(60, it.durationSeconds) }
    }

    @Test
    fun c25k_has_9_weeks() {
        assertEquals(9, Programs.C25K.totalWeeks)
    }

    @Test
    fun c25k_each_week_has_3_days() {
        Programs.C25K.weeks.forEachIndexed { i, week ->
            assertEquals("Week ${i + 1} should have 3 days", 3, week.size)
        }
    }

    @Test
    fun c25k_week1_day1_has_warmup_and_cooldown() {
        val intervals = Programs.C25K.weeks[0][0].intervals
        assertEquals(IntervalType.WARMUP, intervals.first().type)
        assertEquals(IntervalType.COOLDOWN, intervals.last().type)
    }

    @Test
    fun c25k_week1_has_8_run_walk_pairs() {
        val intervals = Programs.C25K.weeks[0][0].intervals
            .filter { it.type == IntervalType.RUN || it.type == IntervalType.WALK }
        assertEquals(16, intervals.size) // 8 run + 8 walk
    }

    @Test
    fun c25k_week1_run_duration_is_60s() {
        val runIntervals = Programs.C25K.weeks[0][0].intervals
            .filter { it.type == IntervalType.RUN }
        runIntervals.forEach { assertEquals(60, it.durationSeconds) }
    }

    @Test
    fun c25k_week9_is_30_min_run() {
        val runIntervals = Programs.C25K.weeks[8][0].intervals
            .filter { it.type == IntervalType.RUN }
        assertEquals(1, runIntervals.size)
        assertEquals(1800, runIntervals[0].durationSeconds)
    }

    @Test
    fun c210k_has_14_weeks() {
        assertEquals(14, Programs.C210K.totalWeeks)
    }

    @Test
    fun c210k_week14_is_60_min_run() {
        val runIntervals = Programs.C210K.weeks[13][0].intervals
            .filter { it.type == IntervalType.RUN }
        assertEquals(1, runIntervals.size)
        assertEquals(3600, runIntervals[0].durationSeconds)
    }

    @Test
    fun c210k_first_9_weeks_match_c25k() {
        (0 until 9).forEach { wi ->
            (0 until 3).forEach { di ->
                val c25kDay = Programs.C25K.weeks[wi][di]
                val c210kDay = Programs.C210K.weeks[wi][di]
                assertEquals(
                    "Week ${wi + 1} Day ${di + 1} interval count mismatch",
                    c25kDay.intervals.size,
                    c210kDay.intervals.size
                )
                assertEquals(
                    "Week ${wi + 1} Day ${di + 1} duration mismatch",
                    c25kDay.totalDurationSeconds,
                    c210kDay.totalDurationSeconds
                )
            }
        }
    }

    @Test
    fun all_days_have_positive_duration() {
        Programs.all().forEach { plan ->
            plan.weeks.forEachIndexed { wi, week ->
                week.forEachIndexed { di, day ->
                    assertTrue(
                        "${plan.programId} W${wi + 1}D${di + 1} must have positive duration",
                        day.totalDurationSeconds > 0
                    )
                }
            }
        }
    }

    @Test
    fun b210k_has_6_weeks() {
        assertEquals(6, Programs.B210K.totalWeeks)
    }

    @Test
    fun b210k_week6_is_60_min_run() {
        val runs = Programs.B210K.weeks[5][0].intervals.filter { it.type == IntervalType.RUN }
        assertEquals(1, runs.size)
        assertEquals(3600, runs[0].durationSeconds)
    }

    @Test
    fun ohr_has_13_weeks() {
        assertEquals(13, Programs.OneHourRunner.totalWeeks)
    }

    @Test
    fun ohr_week1_is_33_min_run() {
        val runs = Programs.OneHourRunner.weeks[0][0].intervals.filter { it.type == IntervalType.RUN }
        assertEquals(1, runs.size)
        assertEquals(1980, runs[0].durationSeconds)
    }

    @Test
    fun ohr_week13_is_60_min_run() {
        val runs = Programs.OneHourRunner.weeks[12][0].intervals.filter { it.type == IntervalType.RUN }
        assertEquals(1, runs.size)
        assertEquals(3600, runs[0].durationSeconds)
    }

    @Test
    fun five_k_improver_has_8_weeks() {
        assertEquals(8, Programs.FiveKImprover.totalWeeks)
    }

    @Test
    fun five_k_improver_week8_is_30_min_run() {
        val runs = Programs.FiveKImprover.weeks[7][0].intervals.filter { it.type == IntervalType.RUN }
        assertEquals(1, runs.size)
        assertEquals(1800, runs[0].durationSeconds)
    }

    @Test
    fun bridge_to_half_has_12_weeks() {
        assertEquals(12, Programs.BridgeToHalf.totalWeeks)
    }

    @Test
    fun bridge_to_half_short_days_are_continuous_runs() {
        Programs.BridgeToHalf.weeks.forEach { week ->
            week.take(2).forEach { day ->
                assertEquals(
                    "W${day.week}D${day.day}",
                    listOf(IntervalType.WARMUP, IntervalType.RUN, IntervalType.COOLDOWN),
                    day.intervals.map { it.type }
                )
            }
        }
    }

    @Test
    fun bridge_to_half_long_runs_walk_1_minute_every_9() {
        val longRuns = Programs.BridgeToHalf.weeks.map { it[2] }
        val totals = longRuns.map { day ->
            day.intervals.filter { it.type == IntervalType.RUN || it.type == IntervalType.WALK }.sumOf { it.durationSeconds } / 60
        }
        assertEquals(listOf(65, 70, 77, 60, 84, 92, 100, 75, 110, 120, 75, 60), totals)
        longRuns.forEach { day ->
            val middle = day.intervals.drop(1).dropLast(1)
            assertEquals(IntervalType.WARMUP, day.intervals.first().type)
            assertEquals(IntervalType.COOLDOWN, day.intervals.last().type)
            assertEquals("long run ends on a run, W${day.week}", IntervalType.RUN, middle.last().type)
            middle.dropLast(1).forEach {
                assertEquals("W${day.week}", if (it.type == IntervalType.RUN) 540 else 60, it.durationSeconds)
            }
            assertTrue("W${day.week}", middle.last().durationSeconds in 300..840)
        }
    }

    @Test
    fun bridge_to_half_peaks_at_2_hours_in_week_10_then_tapers() {
        val longest = Programs.BridgeToHalf.weeks.map { it[2].totalDurationSeconds }
        assertEquals(9, longest.indexOf(longest.max()))
        assertEquals((120 + 10) * 60, longest[9])
        assertTrue(longest[10] < longest[9] && longest[11] < longest[10])
    }

    // Frandsen et al., BJSM 2025: a single run more than 10% longer than the longest of the
    // previous 30 days went with more overuse injuries. The plan's first long run starts from
    // the 60-minute run its prerequisite asks for.
    @Test
    fun bridge_to_half_no_long_run_jumps_more_than_10_percent_over_the_last_30_days() {
        val longRuns = listOf(60 * 60) + Programs.BridgeToHalf.weeks.map { week ->
            week[2].intervals.filter { it.type == IntervalType.RUN || it.type == IntervalType.WALK }.sumOf { it.durationSeconds }
        }
        for (i in 1 until longRuns.size) {
            val previous = longRuns.subList(maxOf(0, i - 4), i).max()
            assertTrue("week $i: ${longRuns[i] / 60} min after ${previous / 60}", longRuns[i] <= previous * 1.1)
        }
    }

    @Test
    fun all_programs_each_week_has_3_days() {
        Programs.all().forEach { plan ->
            plan.weeks.forEachIndexed { i, week ->
                assertEquals("${plan.programId} week ${i + 1} should have 3 days", 3, week.size)
            }
        }
    }

    @Test
    fun all_intervals_have_non_empty_announcements() {
        Programs.all().forEach { plan ->
            plan.weeks.forEach { week ->
                week.forEach { day ->
                    day.intervals.forEach { interval ->
                        assertTrue(
                            "Empty announcement in ${plan.programId}",
                            interval.announcement.isNotBlank()
                        )
                    }
                }
            }
        }
    }
}
