package com.hackerapps.c2k

import com.hackerapps.c2k.data.model.CustomWorkout
import com.hackerapps.c2k.data.model.IntervalType
import com.hackerapps.c2k.data.model.Programs
import com.hackerapps.c2k.data.prefs.MAX_CUSTOM_WORKOUTS
import com.hackerapps.c2k.data.prefs.decodeCustomWorkouts
import com.hackerapps.c2k.data.prefs.encodeCustomWorkouts
import com.hackerapps.c2k.data.prefs.withSaved
import com.hackerapps.c2k.engine.CelebrationTrigger
import com.hackerapps.c2k.engine.WorkoutState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomWorkoutTest {

    private val workout = CustomWorkout(runSeconds = 180, walkSeconds = 60, repeats = 8)

    @Test
    fun `the id round-trips every field`() {
        val variants = listOf(
            workout,
            workout.copy(warmup = false),
            workout.copy(cooldown = false),
            CustomWorkout(runSeconds = 3600, walkSeconds = 0, repeats = 1, warmup = false, cooldown = false)
        )
        for (w in variants) assertEquals(w, CustomWorkout.parse(w.id))
        assertEquals("CUSTOM_180_60_8_11", workout.id)
    }

    @Test
    fun `ids that are not valid custom workouts do not parse`() {
        listOf(
            "C25K", "CUSTOM_", "CUSTOM_180_60_8", "CUSTOM_180_60_8_12", "CUSTOM_180_60_8_111",
            "CUSTOM_x_60_8_11", "CUSTOM_5_60_8_11", "CUSTOM_180_60_31_11", "CUSTOM_180_0_3_11"
        ).forEach { assertNull(it, CustomWorkout.parse(it)) }
    }

    @Test
    fun `intervals follow the pattern`() {
        val types = workout.intervals.map { it.type }
        assertEquals(IntervalType.WARMUP, types.first())
        assertEquals(IntervalType.COOLDOWN, types.last())
        assertEquals(8, types.count { it == IntervalType.RUN })
        assertEquals(8, types.count { it == IntervalType.WALK })
        assertEquals(300 + 8 * 240 + 300, workout.totalSeconds)
    }

    @Test
    fun `a workout without a walk is one continuous run`() {
        val run = CustomWorkout(runSeconds = 1800, walkSeconds = 0, repeats = 1, warmup = false, cooldown = false)
        assertEquals(listOf(IntervalType.RUN), run.intervals.map { it.type })
        assertEquals("Run 30:00", run.englishName)
    }

    @Test
    fun `byId builds a one-day plan for a custom id`() {
        val plan = Programs.byId(workout.id)
        assertEquals(1, plan.totalWeeks)
        assertEquals(workout.intervals, plan.weeks[0][0].intervals)
        assertTrue(Programs.isKnown(workout.id))
        assertFalse(Programs.isKnown("CUSTOM_nope"))
        assertFalse(Programs.all().any { CustomWorkout.isCustom(it.programId) })
    }

    @Test
    fun `finishing a custom workout is not a program celebration`() {
        val done = WorkoutState.Completed(sessionId = 1, elapsedSessionSeconds = 2000)
        assertNull(CelebrationTrigger.celebration(done, workout.toPlan(), 1, 1, weekThreeCelebrated = false))
    }

    @Test
    fun `steps move through the list and stop at the ends`() {
        val steps = CustomWorkout.RUN_STEPS
        assertEquals(90, CustomWorkout.step(steps, 60, up = true))
        assertEquals(45, CustomWorkout.step(steps, 60, up = false))
        assertEquals(15, CustomWorkout.step(steps, 15, up = false))
        assertEquals(3600, CustomWorkout.step(steps, 3600, up = true))
        // A value between steps moves to the neighbouring step.
        assertEquals(90, CustomWorkout.step(steps, 70, up = true))
        assertEquals(60, CustomWorkout.step(steps, 70, up = false))
    }

    @Test
    fun `clock formats minutes and hours`() {
        assertEquals("0:15", CustomWorkout.clock(15))
        assertEquals("1:30", CustomWorkout.clock(90))
        assertEquals("1:00:00", CustomWorkout.clock(3600))
    }

    @Test
    fun `saved workouts skip anything unreadable and duplicates`() {
        assertEquals(emptyList<CustomWorkout>(), decodeCustomWorkouts(null))
        assertEquals(listOf(workout), decodeCustomWorkouts("${workout.id},junk,${workout.id}"))
    }

    @Test
    fun `saving puts the workout first, moves a repeat up and keeps the newest 20`() {
        val other = workout.copy(repeats = 3)
        assertEquals(listOf(workout), withSaved(emptyList(), workout))
        assertEquals(listOf(other, workout), withSaved(listOf(workout), other))
        assertEquals(listOf(workout, other), withSaved(listOf(other, workout), workout))
        val many = (1..MAX_CUSTOM_WORKOUTS).map { workout.copy(repeats = it) }
        val saved = withSaved(many, workout.copy(repeats = 25))
        assertEquals(MAX_CUSTOM_WORKOUTS, saved.size)
        assertEquals(25, saved.first().repeats)
        assertFalse(saved.any { it.repeats == MAX_CUSTOM_WORKOUTS })
        assertEquals(saved, decodeCustomWorkouts(encodeCustomWorkouts(saved)))
    }

    @Test
    fun `the skip warm-up settings leave a custom workout's own switches alone`() {
        val day = workout.toPlan().workoutDay(1, 1, skipWarmup = true, skipCooldown = true)
        assertEquals(IntervalType.WARMUP, day.intervals.first().type)
        assertEquals(IntervalType.COOLDOWN, day.intervals.last().type)
        val program = Programs.C25K.workoutDay(1, 1, skipWarmup = true, skipCooldown = true)
        assertEquals(IntervalType.RUN, program.intervals.first().type)
    }

    @Test
    fun `a custom workout doesn't take over the Continue card`() {
        assertFalse(Programs.isContinuable(workout.id))
        assertTrue(Programs.isContinuable(Programs.ID_C25K))
    }
}
