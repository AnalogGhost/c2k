package com.hackerapps.c2k.data.model

object Programs {

    const val ID_PRE_C25K = "PRE_C25K"
    const val ID_C25K   = "C25K"
    const val ID_C210K  = "C210K"
    const val ID_B210K  = "B210K"
    const val ID_OHR    = "OHR"
    const val ID_5KI    = "5KI"
    const val ID_BHM    = "BHM"

    val PreC25K:       WorkoutPlan by lazy { buildPreC25K() }
    val C25K:          WorkoutPlan by lazy { buildC25K() }
    val C210K:         WorkoutPlan by lazy { buildC210K() }
    val B210K:         WorkoutPlan by lazy { buildB210K() }
    val OneHourRunner: WorkoutPlan by lazy { buildOneHourRunner() }
    val FiveKImprover: WorkoutPlan by lazy { buildFiveKImprover() }
    val BridgeToHalf:  WorkoutPlan by lazy { buildBridgeToHalf() }

    fun byId(id: String): WorkoutPlan = when (id) {
        ID_PRE_C25K -> PreC25K
        ID_C25K  -> C25K
        ID_C210K -> C210K
        ID_B210K -> B210K
        ID_OHR   -> OneHourRunner
        ID_5KI   -> FiveKImprover
        ID_BHM   -> BridgeToHalf
        else     -> CustomWorkout.parse(id)?.toPlan() ?: error("Unknown program: $id")
    }

    /**
     * Whether starting [id] makes it the home screen's "Continue" program. A custom workout
     * doesn't, so the card stays on the runner's program.
     */
    fun isContinuable(id: String): Boolean = !CustomWorkout.isCustom(id)

    /** Whether this version can run [id]: a built-in program or a valid custom workout. */
    fun isKnown(id: String): Boolean = all().any { it.programId == id } || CustomWorkout.parse(id) != null

    /** The programs to suggest once the program [after] is finished, the closest fit first. */
    fun nextPrograms(after: String): List<String> = when (after) {
        ID_PRE_C25K -> listOf(ID_C25K)
        ID_C25K -> listOf(ID_B210K, ID_5KI)
        ID_B210K, ID_C210K -> listOf(ID_OHR, ID_BHM, ID_5KI)
        ID_OHR -> listOf(ID_BHM)
        ID_5KI -> listOf(ID_B210K)
        else -> emptyList()
    }

    fun all(): List<WorkoutPlan> = listOf(PreC25K, C25K, C210K, B210K, OneHourRunner, FiveKImprover, BridgeToHalf)

    // ── helpers ──────────────────────────────────────────────────────────────

    private fun warmup()   = Interval(IntervalType.WARMUP,   300)
    private fun cooldown() = Interval(IntervalType.COOLDOWN, 300)
    private fun run(seconds: Int)  = Interval(IntervalType.RUN,  seconds)
    private fun walk(seconds: Int) = Interval(IntervalType.WALK, seconds)

    private fun repeatRunWalk(times: Int, runSec: Int, walkSec: Int): List<Interval> =
        buildList {
            add(warmup())
            repeat(times) { add(run(runSec)); add(walk(walkSec)) }
            add(cooldown())
        }

    private fun day(week: Int, day: Int, intervals: List<Interval>) =
        WorkoutDay(week, day, intervals)

    private fun uniformWeek(week: Int, intervals: List<Interval>): List<WorkoutDay> =
        listOf(day(week, 1, intervals), day(week, 2, intervals), day(week, 3, intervals))

    private fun continuousRun(week: Int, runSec: Int): List<WorkoutDay> =
        uniformWeek(week, buildList { add(warmup()); add(run(runSec)); add(cooldown()) })

    // ── Pre-C25K ──────────────────────────────────────────────────────────────
    // Gentler lead-in for absolute beginners who find C25K Week 1 too hard.
    // Graduates to C25K Week 1 by the final week.

    private fun buildPreC25K(): WorkoutPlan {
        val weeks = listOf(
            // W1 — 8 × (run 30s, walk 90s)
            uniformWeek(1, repeatRunWalk(8, 30, 90)),

            // W2 — 8 × (run 45s, walk 90s)
            uniformWeek(2, repeatRunWalk(8, 45, 90)),

            // W3 — 8 × (run 60s, walk 90s): matches C25K Week 1
            uniformWeek(3, repeatRunWalk(8, 60, 90))
        )
        return WorkoutPlan(ID_PRE_C25K, "5K Starter",
            "3-week starter for beginners who find Week 1 of Beginner to 5K too hard. Graduates into Beginner to 5K.", weeks,
            prerequisite = null)
    }

    // ── C25K ─────────────────────────────────────────────────────────────────

    private fun buildC25K(): WorkoutPlan {
        val weeks = listOf(
            // W1 — 8 × (run 60s, walk 90s)
            uniformWeek(1, repeatRunWalk(8, 60, 90)),

            // W2 — 6 × (run 90s, walk 120s)
            uniformWeek(2, repeatRunWalk(6, 90, 120)),

            // W3 — 2 × (run 90s, walk 90s, run 3min, walk 3min)
            uniformWeek(3, buildList {
                add(warmup())
                repeat(2) {
                    add(run(90));  add(walk(90))
                    add(run(180)); add(walk(180))
                }
                add(cooldown())
            }),

            // W4 — run 3min, walk 90s, run 5min, walk 2.5min, run 3min, walk 90s, run 5min
            uniformWeek(4, buildList {
                add(warmup())
                add(run(180)); add(walk(90))
                add(run(300)); add(walk(150))
                add(run(180)); add(walk(90))
                add(run(300))
                add(cooldown())
            }),

            // W5 — three distinct days
            listOf(
                day(5, 1, repeatRunWalk(3, 300, 180)),
                day(5, 2, buildList {
                    add(warmup())
                    repeat(2) { add(run(480)); add(walk(300)) }
                    add(cooldown())
                }),
                day(5, 3, buildList { add(warmup()); add(run(1200)); add(cooldown()) })
            ),

            // W6 — three distinct days
            listOf(
                // D1: run 5min, walk 3min, run 8min, walk 3min, run 5min
                day(6, 1, buildList {
                    add(warmup())
                    add(run(300)); add(walk(180))
                    add(run(480)); add(walk(180))
                    add(run(300))
                    add(cooldown())
                }),
                day(6, 2, buildList {
                    add(warmup())
                    repeat(2) { add(run(600)); add(walk(180)) }
                    add(cooldown())
                }),
                day(6, 3, buildList { add(warmup()); add(run(1320)); add(cooldown()) })
            ),

            continuousRun(7, 1500),   // 25 min
            continuousRun(8, 1680),   // 28 min
            continuousRun(9, 1800)    // 30 min
        )
        return WorkoutPlan(ID_C25K, "Beginner to 5K",
            "9-week program to run 5K. Start here — no fitness required.", weeks,
            prerequisite = null)
    }

    // ── C210K ─────────────────────────────────────────────────────────────────

    private fun buildC210K(): WorkoutPlan {
        val weeks = C25K.weeks.toMutableList() + listOf(
            // W10 — 3 × (run 10min, walk 2min)
            uniformWeek(10, repeatRunWalk(3, 600, 120)),

            // W11 — 2 × (run 15min, walk 3min)
            uniformWeek(11, buildList {
                add(warmup())
                repeat(2) { add(run(900)); add(walk(180)) }
                add(cooldown())
            }),

            // W12 — run 40min, walk 5min, run 10min
            uniformWeek(12, buildList {
                add(warmup()); add(run(2400)); add(walk(300)); add(run(600)); add(cooldown())
            }),

            continuousRun(13, 3000),   // 50 min
            continuousRun(14, 3600)    // 60 min
        )
        return WorkoutPlan(ID_C210K, "Beginner to 10K",
            "14-week program to run 10K. Continues where Beginner to 5K ends.", weeks,
            prerequisite = "After completing Beginner to 5K")
    }

    // ── B210K — Bridge to 10K ─────────────────────────────────────────────────
    // For runners who finished C25K and want to build to 10K distance before
    // starting C210K. Begins at 30-min running and graduates to a full 60-min run.

    private fun buildB210K(): WorkoutPlan {
        val weeks = listOf(
            // W1 — 3 × (run 10min, walk 90s): re-establish the habit
            uniformWeek(1, repeatRunWalk(3, 600, 90)),

            // W2 — run 15min, walk 2min, run 15min
            uniformWeek(2, buildList {
                add(warmup()); add(run(900)); add(walk(120)); add(run(900)); add(cooldown())
            }),

            // W3 — run 20min, walk 2min, run 15min
            uniformWeek(3, buildList {
                add(warmup()); add(run(1200)); add(walk(120)); add(run(900)); add(cooldown())
            }),

            // W4 — run 25min, walk 2min, run 20min
            uniformWeek(4, buildList {
                add(warmup()); add(run(1500)); add(walk(120)); add(run(1200)); add(cooldown())
            }),

            // W5 — run 30min, walk 2min, run 20min
            uniformWeek(5, buildList {
                add(warmup()); add(run(1800)); add(walk(120)); add(run(1200)); add(cooldown())
            }),

            continuousRun(6, 3600)   // 60 min — 10K pace for most runners
        )
        return WorkoutPlan(ID_B210K, "Bridge to 10K",
            "6-week bridge for Beginner to 5K graduates not ready to jump straight to Beginner to 10K.", weeks,
            prerequisite = "After completing Beginner to 5K")
    }

    // ── One Hour Runner ───────────────────────────────────────────────────────
    // 13-week program from 30 min to 60 min continuous running.
    // Suitable after completing C25K or B210K.

    private fun buildOneHourRunner(): WorkoutPlan {
        val runDurations = listOf(
            1980,   // W1  — 33 min
            2100,   // W2  — 35 min
            2220,   // W3  — 37 min
            2400,   // W4  — 40 min
            2580,   // W5  — 43 min
            2700,   // W6  — 45 min
            2820,   // W7  — 47 min
            3000,   // W8  — 50 min
            3120,   // W9  — 52 min
            3300,   // W10 — 55 min
            3420,   // W11 — 57 min
            3480,   // W12 — 58 min
            3600    // W13 — 60 min
        )
        val weeks = runDurations.mapIndexed { i, secs -> continuousRun(i + 1, secs) }
        return WorkoutPlan(ID_OHR, "One Hour Runner",
            "13-week progression from 30 to 60 minutes of continuous running.", weeks,
            prerequisite = "After completing Bridge to 10K or Beginner to 5K")
    }

    // ── 5K Improver ──────────────────────────────────────────────────────────
    // 8-week program for runners who can complete 5K and want to improve speed
    // and stamina. Weeks 1-4 use short intervals to build leg turnover;
    // weeks 5-8 shift to longer continuous efforts.

    private fun buildFiveKImprover(): WorkoutPlan {
        val weeks = listOf(
            // W1 — 5 × (run 3min, walk 90s): short hard efforts
            uniformWeek(1, repeatRunWalk(5, 180, 90)),

            // W2 — 4 × (run 5min, walk 2min)
            uniformWeek(2, repeatRunWalk(4, 300, 120)),

            // W3 — 3 × (run 7min, walk 2min)
            uniformWeek(3, repeatRunWalk(3, 420, 120)),

            // W4 — 2 × (run 10min, walk 3min) + run 5min
            uniformWeek(4, buildList {
                add(warmup())
                repeat(2) { add(run(600)); add(walk(180)) }
                add(run(300))
                add(cooldown())
            }),

            // W5 — run 15min, walk 3min, run 12min
            uniformWeek(5, buildList {
                add(warmup()); add(run(900)); add(walk(180)); add(run(720)); add(cooldown())
            }),

            // W6 — 2 × (run 15min, walk 3min)
            uniformWeek(6, repeatRunWalk(2, 900, 180)),

            // W7 — run 20min, walk 3min, run 12min
            uniformWeek(7, buildList {
                add(warmup()); add(run(1200)); add(walk(180)); add(run(720)); add(cooldown())
            }),

            // W8 — run 30min continuous: target 5K race effort
            continuousRun(8, 1800)
        )
        return WorkoutPlan(ID_5KI, "5K Improver",
            "8-week speed and stamina program for runners who can already complete 5K.", weeks,
            prerequisite = "For runners who can already complete 5K")
    }

    // ── Bridge to Half Marathon ──────────────────────────────────────────────
    // 12 weeks for runners who can already run for 60 minutes (issue #55). Two shorter
    // continuous runs and one long run a week. The long run has a 1-minute walk after every
    // 9 minutes of running and builds to 2 hours in week 10, then tapers over weeks 11-12 so
    // a runner could race at the end. Weeks 4 and 8 are lighter. No long run is more than 10%
    // longer than the longest of the previous 30 days: single-run spikes beyond that went with
    // more overuse injuries in Frandsen et al., BJSM 2025. Time-based like every other program,
    // so it promises time on feet, not a race distance.

    /** A long run of [minutes] in total: run 9 / walk 1 blocks, ending on a 5–14 minute run. */
    private fun longRun(minutes: Int): List<Interval> = buildList {
        add(warmup())
        val blocks = (minutes - 5) / 10
        repeat(blocks) { add(run(540)); add(walk(60)) }
        add(run((minutes - blocks * 10) * 60))
        add(cooldown())
    }

    private fun shortRun(minutes: Int): List<Interval> =
        listOf(warmup(), run(minutes * 60), cooldown())

    private fun buildBridgeToHalf(): WorkoutPlan {
        // (day 1, day 2, long run) in minutes, excluding warm-up and cool-down.
        val schedule = listOf(
            Triple(30, 30, 65),
            Triple(30, 35, 70),
            Triple(35, 35, 77),
            Triple(30, 30, 60),    // lighter
            Triple(35, 40, 84),
            Triple(40, 40, 92),
            Triple(40, 40, 100),
            Triple(30, 30, 75),    // lighter
            Triple(40, 45, 110),
            Triple(40, 40, 120),   // longest
            Triple(30, 35, 75),    // taper
            Triple(30, 30, 60)     // taper
        )
        val weeks = schedule.mapIndexed { i, (d1, d2, long) ->
            val week = i + 1
            listOf(day(week, 1, shortRun(d1)), day(week, 2, shortRun(d2)), day(week, 3, longRun(long)))
        }
        return WorkoutPlan(ID_BHM, "Bridge to Half Marathon",
            "12-week bridge from a 60-minute run to a 2-hour long run, the base for a first half marathon.", weeks,
            prerequisite = "For runners who can run for 60 minutes")
    }
}
