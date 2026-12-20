package com.hackerapps.c2k.engine

import com.hackerapps.c2k.data.model.Programs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramRecommenderTest {

    @Test
    fun someone_who_cannot_run_a_minute_starts_with_the_gentlest_program() {
        assertEquals(Programs.ID_PRE_C25K, ProgramRecommender.recommend(RunningLevel.NONE))
    }

    @Test
    fun a_minute_or_two_is_beginner_to_5k() {
        assertEquals(Programs.ID_C25K, ProgramRecommender.recommend(RunningLevel.MINUTES))
    }

    @Test
    fun a_5k_runner_gets_the_program_for_their_goal() {
        assertEquals(Programs.ID_B210K, ProgramRecommender.recommend(RunningLevel.HALF_HOUR, RunningGoal.FURTHER))
        assertEquals(Programs.ID_OHR, ProgramRecommender.recommend(RunningLevel.HALF_HOUR, RunningGoal.LONGER))
        assertEquals(Programs.ID_5KI, ProgramRecommender.recommend(RunningLevel.HALF_HOUR, RunningGoal.FASTER))
    }

    @Test
    fun an_hour_runner_bridges_to_the_half_marathon() {
        assertEquals(Programs.ID_BHM, ProgramRecommender.recommend(RunningLevel.HOUR))
    }

    @Test
    fun only_the_5k_runner_is_asked_about_a_goal() {
        assertEquals(
            listOf(RunningLevel.HALF_HOUR),
            RunningLevel.entries.filter { ProgramRecommender.needsGoal(it) }
        )
    }

    @Test
    fun every_recommendation_is_a_program_the_app_has() {
        val answers = RunningLevel.entries.flatMap { level ->
            if (ProgramRecommender.needsGoal(level)) RunningGoal.entries.map { level to it }
            else listOf(level to null)
        }
        for ((level, goal) in answers) {
            val id = ProgramRecommender.recommend(level, goal)
            assertTrue("$level/$goal → $id", Programs.all().any { it.programId == id })
        }
    }

    @Test
    fun the_picker_opens_only_for_a_brand_new_runner() {
        assertTrue(ProgramRecommender.shouldOffer(answered = false, hasSessions = false, hasProgram = false))
        assertFalse(ProgramRecommender.shouldOffer(answered = true, hasSessions = false, hasProgram = false))
        assertFalse(ProgramRecommender.shouldOffer(answered = false, hasSessions = true, hasProgram = false))
        assertFalse(ProgramRecommender.shouldOffer(answered = false, hasSessions = false, hasProgram = true))
    }
}
