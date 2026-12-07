package io.github.m3rcury02.liftlog.plan

/**
 * Ready-made plans that work without an AI app (DECISIONS P72). They are ordinary `liftplan/1`
 * plans: the app sends [StarterPlan.json] through the same check and review as an AI's answer,
 * so nothing about them is special once accepted. They follow the numbers [PlanDesign] gives the
 * AI: about 6–10 hard sets a week per muscle for new lifters and 10–14 after 6 months, big lifts
 * first with a `ramp` warm-up, 2–3 reps spare for beginners, a form cue on every lift and 1–3
 * swaps per exercise.
 *
 * Exercise ids are shared between the plans, so switching from one to another keeps each lift's
 * history. Never change an id once released: history belongs to it.
 */
data class StarterPlan(
    val id: String,
    /** Short title for the picker: "Full body, 3 days". */
    val title: String,
    /** Who it suits, one line. */
    val forWho: String,
    /** What it needs: "Gym", "Dumbbells at home". */
    val needs: String,
    val plan: LiftPlan,
) {
    val daysPerWeek: Int get() = plan.days.size

    /** The longest day's estimate, as the summary computes it. */
    val minutes: Int get() = plan.days.maxOf { PlanSummary.estimatedMinutes(it) }

    /** The plan as JSON, as an AI would give it. */
    val json: String by lazy { PlanValidator.encode(plan) }
}

object StarterPlans {
    /** An exercise and the one form tip that goes with it everywhere it's used. */
    private class Move(val def: ExerciseDef, val cue: String)

    private fun move(
        id: String,
        name: String,
        cue: String,
        load: Load = Load.TOTAL,
        inc: Double = 2.5,
        bar: Double? = null,
        unilateral: Boolean = false,
        swaps: List<String> = emptyList(),
    ) = Move(ExerciseDef(id, name, load, inc, bar, unilateral, swaps), cue)

    // Lower body
    private val legPress =
        move(
            "leg-press",
            "Leg press",
            "Lower until your knees bend to about 90°, then push through your whole foot.",
            inc = 5.0,
            swaps = listOf("Goblet squat", "Hack squat"),
        )
    private val gobletSquat =
        move(
            "goblet-squat",
            "Goblet squat",
            "Hold one dumbbell at your chest; sit down between your knees, chest up.",
            swaps = listOf("Leg press", "Smith machine squat"),
        )
    private val backSquat =
        move(
            "back-squat",
            "Barbell back squat",
            "Brace your belly, sit down between your heels, knees over your toes.",
            bar = 20.0,
            swaps = listOf("Hack squat", "Leg press", "Smith machine squat"),
        )
    private val legExtension =
        move(
            "leg-extension",
            "Leg extension",
            "Pause a moment at the top, then lower slowly.",
            swaps = listOf("Leg press", "Goblet squat"),
        )
    private val bulgarianSplitSquat =
        move(
            "bulgarian-split-squat",
            "Bulgarian split squat",
            "Back foot on a bench; drop straight down, front heel stays flat.",
            load = Load.PER_DUMBBELL,
            unilateral = true,
            swaps = listOf("Reverse lunge", "Leg press"),
        )
    private val dbSplitSquat =
        move(
            "db-split-squat",
            "Dumbbell split squat",
            "Long stance; drop your back knee straight down, front heel flat.",
            load = Load.PER_DUMBBELL,
            unilateral = true,
            swaps = listOf("Dumbbell reverse lunge", "Goblet squat"),
        )
    private val dbReverseLunge =
        move(
            "db-reverse-lunge",
            "Dumbbell reverse lunge",
            "Step back and drop the back knee; push through the front heel to stand.",
            load = Load.PER_DUMBBELL,
            unilateral = true,
            swaps = listOf("Dumbbell split squat", "Goblet squat"),
        )
    private val dbRdl =
        move(
            "db-romanian-deadlift",
            "Dumbbell Romanian deadlift",
            "Push your hips back with a flat back until the back of your thighs stretch.",
            load = Load.PER_DUMBBELL,
            swaps = listOf("Barbell Romanian deadlift", "Back extension"),
        )
    private val rdl =
        move(
            "romanian-deadlift",
            "Barbell Romanian deadlift",
            "Push your hips back with a flat back, bar close to your legs.",
            bar = 20.0,
            swaps = listOf("Dumbbell Romanian deadlift", "Back extension"),
        )
    private val hipThrust =
        move(
            "hip-thrust",
            "Barbell hip thrust",
            "Upper back on a bench; drive your hips up and squeeze, chin tucked.",
            bar = 20.0,
            swaps = listOf("Machine hip thrust", "Dumbbell glute bridge"),
        )
    private val dbGluteBridge =
        move(
            "db-glute-bridge",
            "Dumbbell glute bridge",
            "Dumbbell on your hips; drive up through your heels and squeeze.",
            swaps = listOf("Single-leg glute bridge"),
        )
    private val lyingLegCurl =
        move(
            "lying-leg-curl",
            "Lying leg curl",
            "Curl your heels toward your seat; lower slowly, hips stay down.",
            swaps = listOf("Seated leg curl", "Dumbbell Romanian deadlift"),
        )
    private val seatedLegCurl =
        move(
            "seated-leg-curl",
            "Seated leg curl",
            "Lean forward a little; curl all the way, then lower slowly.",
            swaps = listOf("Lying leg curl"),
        )
    private val standingCalfRaise =
        move(
            "standing-calf-raise",
            "Standing calf raise",
            "Pause in the bottom stretch, then rise all the way up.",
            inc = 5.0,
            swaps = listOf("Leg press calf raise", "Single-leg calf raise"),
        )
    private val seatedCalfRaise =
        move(
            "seated-calf-raise",
            "Seated calf raise",
            "Pause in the bottom stretch, then rise all the way up.",
            swaps = listOf("Standing calf raise"),
        )

    // Chest
    private val dbBench =
        move(
            "db-bench-press",
            "Dumbbell bench press",
            "Lower slowly to the sides of your chest, elbows a little tucked.",
            load = Load.PER_DUMBBELL,
            swaps = listOf("Machine chest press", "Push-up"),
        )
    private val benchPress =
        move(
            "bench-press",
            "Barbell bench press",
            "Squeeze your shoulder blades together; touch low on the chest, then press.",
            bar = 20.0,
            swaps = listOf("Dumbbell bench press", "Machine chest press"),
        )
    private val machineChestPress =
        move(
            "machine-chest-press",
            "Machine chest press",
            "Handles at mid-chest height; press out, lower slowly.",
            swaps = listOf("Dumbbell bench press", "Push-up"),
        )
    private val inclineDbPress =
        move(
            "incline-db-press",
            "Incline dumbbell press",
            "Bench at a low incline; lower to your upper chest, elbows a little tucked.",
            load = Load.PER_DUMBBELL,
            swaps = listOf("Incline machine press", "Incline barbell press"),
        )
    private val dbFloorPress =
        move(
            "db-floor-press",
            "Dumbbell floor press",
            "Lie on the floor, knees bent; lower until your upper arms touch the floor.",
            load = Load.PER_DUMBBELL,
            swaps = listOf("Push-up", "Dumbbell bench press"),
        )
    private val pushUp =
        move(
            "push-up",
            "Push-up",
            "Body straight like a plank. Too easy at 15? Wear a loaded backpack.",
            load = Load.BODYWEIGHT_PLUS,
            swaps = listOf("Incline push-up (hands on a table)", "Knee push-up"),
        )

    // Back
    private val latPulldown =
        move(
            "lat-pulldown",
            "Lat pulldown",
            "Pull to your upper chest leading with the elbows; don't lean far back.",
            swaps = listOf("Assisted pull-up", "Machine pulldown"),
        )
    private val assistedPullUp =
        move(
            "assisted-pull-up",
            "Assisted pull-up",
            "Start from a dead hang and pull your chest to the bar. Log the assistance.",
            load = Load.ASSISTED,
            inc = 5.0,
            swaps = listOf("Lat pulldown", "Pull-up"),
        )
    private val seatedCableRow =
        move(
            "seated-cable-row",
            "Seated cable row",
            "Sit tall; pull to your belly and squeeze your shoulder blades together.",
            swaps = listOf("Machine row", "Chest-supported row"),
        )
    private val oneArmDbRow =
        move(
            "one-arm-db-row",
            "One-arm dumbbell row",
            "One hand and knee on a bench, flat back; pull the dumbbell to your hip.",
            load = Load.PER_DUMBBELL,
            unilateral = true,
            swaps = listOf("Seated cable row", "Machine row"),
        )
    private val dbBentOverRow =
        move(
            "db-bent-over-row",
            "Dumbbell bent-over row",
            "Hinge forward with a flat back; pull both dumbbells to your hips.",
            load = Load.PER_DUMBBELL,
            swaps = listOf("One-arm dumbbell row"),
        )
    private val dbReverseFly =
        move(
            "db-reverse-fly",
            "Dumbbell reverse fly",
            "Bend forward, elbows soft; open your arms out to the sides.",
            load = Load.PER_DUMBBELL,
            inc = 1.0,
            swaps = listOf("Band pull-apart"),
        )

    // Shoulders and arms
    private val dbShoulderPress =
        move(
            "db-shoulder-press",
            "Dumbbell shoulder press",
            "Seated with your back supported; press up without arching your lower back.",
            load = Load.PER_DUMBBELL,
            swaps = listOf("Machine shoulder press"),
        )
    private val dbLateralRaise =
        move(
            "db-lateral-raise",
            "Dumbbell lateral raise",
            "Raise out to the sides to shoulder height, leading with the elbows.",
            load = Load.PER_DUMBBELL,
            inc = 1.0,
            swaps = listOf("Cable lateral raise", "Machine lateral raise"),
        )
    private val cableLateralRaise =
        move(
            "cable-lateral-raise",
            "Cable lateral raise",
            "Cable low and across your body; raise out to the side to shoulder height.",
            unilateral = true,
            swaps = listOf("Dumbbell lateral raise"),
        )
    private val tricepsPushdown =
        move(
            "triceps-pushdown",
            "Cable triceps pushdown",
            "Elbows pinned to your sides; straighten your arms fully.",
            swaps = listOf("Dumbbell overhead triceps extension", "Bench dip"),
        )
    private val overheadCableTriceps =
        move(
            "overhead-cable-triceps",
            "Overhead cable triceps extension",
            "Face away from the cable; lower deep behind your head, then straighten.",
            swaps = listOf("Dumbbell overhead triceps extension"),
        )
    private val dbOverheadTriceps =
        move(
            "db-overhead-triceps",
            "Dumbbell overhead triceps extension",
            "One dumbbell in both hands; lower behind your head, elbows forward.",
            swaps = listOf("Close-grip push-up"),
        )
    private val dbCurl =
        move(
            "db-curl",
            "Dumbbell curl",
            "Elbows still at your sides; lower slowly all the way.",
            load = Load.PER_DUMBBELL,
            swaps = listOf("Cable curl", "Barbell curl"),
        )
    private val hammerCurl =
        move(
            "hammer-curl",
            "Hammer curl",
            "Thumbs up, elbows still; lower slowly.",
            load = Load.PER_DUMBBELL,
            swaps = listOf("Cable rope curl", "Dumbbell curl"),
        )

    // Core
    private val cableCrunch =
        move(
            "cable-crunch",
            "Cable crunch",
            "Kneel with the rope by your head; curl your ribs toward your hips.",
            swaps = listOf("Crunch", "Dead bug"),
        )
    private val hangingKneeRaise =
        move(
            "hanging-knee-raise",
            "Hanging knee raise",
            "Hang still; curl your knees up toward your chest without swinging.",
            load = Load.BODYWEIGHT_PLUS,
            swaps = listOf("Cable crunch", "Lying leg raise"),
        )
    private val deadBug =
        move(
            "dead-bug",
            "Dead bug",
            "Lower back pressed to the floor; slowly reach out one arm and the other leg.",
            load = Load.BODYWEIGHT_PLUS,
            swaps = listOf("Crunch", "Bird dog"),
        )

    private fun lift(
        m: Move,
        sets: Int,
        reps: IntRange,
        rir: String,
        rest: Int,
        warmup: Warmup = Warmup.NONE,
    ) = m to PlanLift(m.def.id, sets, listOf(reps.first, reps.last), rir, rest, warmup = warmup, cue = m.cue)

    private fun day(id: String, name: String, vararg lifts: Pair<Move, PlanLift>) = Triple(id, name, lifts.toList())

    private fun plan(
        name: String,
        notes: String,
        days: List<Triple<String, String, List<Pair<Move, PlanLift>>>>,
        schedule: BlockSchedule? = null,
    ): LiftPlan =
        LiftPlan(
            name = name,
            notes = notes,
            exercises = days.flatMap { (_, _, lifts) -> lifts.map { it.first.def } }.distinctBy { it.id },
            // Straight sets only: one lift per block is the easiest to follow.
            days = days.map { (id, n, lifts) -> PlanDay(id, n, lifts.map { PlanBlock(listOf(it.second)) }) },
            blockSchedule = schedule,
        )

    private const val START_LIGHT =
        "Starting weights: in week 1, pick a weight you can lift for the bottom of the rep range with 2–3 reps to spare, " +
            "even if it feels easy. Restbell adds weight once you reach the top of the range on every set."

    private const val PAIN = "If a lift hurts, stop it and do one of its swaps instead."

    val fullBody3 =
        StarterPlan(
            id = "full-body-3",
            title = "Full body, 3 days",
            forWho = "New to the gym, or back after a long break.",
            needs = "Gym",
            plan =
                plan(
                    "3-day full body for beginners",
                    "Train 3 days a week with a rest day between, for example Mon: A · Wed: B · Fri: C. " +
                        "$START_LIGHT Learn each movement before you chase weight. $PAIN",
                    listOf(
                        day(
                            "A",
                            "Full body A",
                            lift(legPress, 3, 8..12, "2-3", 120, Warmup.RAMP),
                            lift(dbBench, 3, 8..12, "2-3", 120, Warmup.LIGHT),
                            lift(latPulldown, 3, 8..12, "2-3", 90),
                            lift(lyingLegCurl, 2, 10..15, "2-3", 75),
                            lift(dbLateralRaise, 2, 12..20, "2-3", 60),
                            lift(cableCrunch, 2, 10..15, "2-3", 60),
                        ),
                        day(
                            "B",
                            "Full body B",
                            lift(gobletSquat, 3, 8..12, "2-3", 120, Warmup.RAMP),
                            lift(seatedCableRow, 3, 8..12, "2-3", 90),
                            lift(dbShoulderPress, 3, 8..12, "2-3", 90),
                            lift(dbRdl, 3, 8..12, "2-3", 120),
                            lift(tricepsPushdown, 2, 10..15, "2-3", 60),
                            lift(dbCurl, 2, 10..15, "2-3", 60),
                        ),
                        day(
                            "C",
                            "Full body C",
                            lift(legPress, 3, 8..12, "2-3", 120, Warmup.RAMP),
                            lift(machineChestPress, 3, 8..12, "2-3", 90),
                            lift(oneArmDbRow, 3, 8..12, "2-3", 90),
                            lift(lyingLegCurl, 2, 10..15, "2-3", 75),
                            lift(dbLateralRaise, 2, 12..20, "2-3", 60),
                            lift(cableCrunch, 2, 10..15, "2-3", 60),
                        ),
                    ),
                ),
        )

    val fullBody2 =
        StarterPlan(
            id = "full-body-2",
            title = "Full body, 2 days",
            forWho = "Busy weeks: two workouts cover everything.",
            needs = "Gym",
            plan =
                plan(
                    "2-day full body",
                    "Train 2 days a week with at least two rest days between, for example Mon: A · Thu: B. " +
                        "$START_LIGHT Short on time? Skip the last lift of the day, never the first. $PAIN",
                    listOf(
                        day(
                            "A",
                            "Full body A",
                            lift(legPress, 3, 8..12, "2-3", 120, Warmup.RAMP),
                            lift(dbBench, 3, 8..12, "2-3", 120, Warmup.LIGHT),
                            lift(latPulldown, 3, 8..12, "2-3", 90),
                            lift(dbRdl, 3, 8..12, "2-3", 120),
                            lift(dbLateralRaise, 2, 12..20, "1-2", 60),
                            lift(dbCurl, 2, 10..15, "1-2", 60),
                        ),
                        day(
                            "B",
                            "Full body B",
                            lift(gobletSquat, 3, 8..12, "2-3", 120, Warmup.RAMP),
                            lift(seatedCableRow, 3, 8..12, "2-3", 90),
                            lift(dbShoulderPress, 3, 8..12, "2-3", 90),
                            lift(lyingLegCurl, 3, 10..15, "1-2", 75),
                            lift(tricepsPushdown, 2, 10..15, "1-2", 60),
                            lift(cableCrunch, 2, 10..15, "1-2", 60),
                        ),
                    ),
                ),
        )

    val upperLower4 =
        StarterPlan(
            id = "upper-lower-4",
            title = "Upper / lower, 4 days",
            forWho = "6+ months of regular training; wants more each week.",
            needs = "Gym with barbells",
            plan =
                plan(
                    "4-day upper / lower",
                    "Train 4 days a week, for example Mon: Upper A · Tue: Lower A · Thu: Upper B · Fri: Lower B. " +
                        "$START_LIGHT Every 5–6 weeks comes an easy week with half the sets: after your first workout, " +
                        "set the week you started in All lifts → Training cycle, so it comes on time. $PAIN",
                    listOf(
                        day(
                            "UA",
                            "Upper A",
                            lift(benchPress, 3, 6..10, "1-2", 150, Warmup.RAMP),
                            lift(seatedCableRow, 3, 8..12, "1-2", 120),
                            lift(dbShoulderPress, 3, 8..12, "1-2", 120),
                            lift(latPulldown, 3, 8..12, "1-2", 120),
                            lift(dbLateralRaise, 3, 12..20, "1-2", 60),
                            lift(tricepsPushdown, 2, 10..15, "1-2", 60),
                            lift(dbCurl, 2, 10..15, "1-2", 60),
                        ),
                        day(
                            "LA",
                            "Lower A",
                            lift(backSquat, 3, 6..10, "1-2", 180, Warmup.RAMP),
                            lift(rdl, 3, 8..10, "1-2", 150),
                            lift(legExtension, 3, 10..15, "1-2", 75),
                            lift(lyingLegCurl, 3, 10..15, "1-2", 75),
                            lift(standingCalfRaise, 3, 10..15, "1-2", 60),
                            lift(cableCrunch, 2, 10..15, "1-2", 60),
                        ),
                        day(
                            "UB",
                            "Upper B",
                            lift(inclineDbPress, 3, 8..12, "1-2", 150, Warmup.RAMP),
                            lift(assistedPullUp, 3, 6..10, "1-2", 150),
                            lift(machineChestPress, 3, 8..12, "1-2", 120),
                            lift(oneArmDbRow, 3, 8..12, "1-2", 90),
                            lift(cableLateralRaise, 3, 12..20, "1-2", 60),
                            lift(overheadCableTriceps, 2, 10..15, "1-2", 60),
                            lift(hammerCurl, 2, 10..15, "1-2", 60),
                        ),
                        day(
                            "LB",
                            "Lower B",
                            lift(legPress, 3, 8..12, "1-2", 150, Warmup.RAMP),
                            lift(hipThrust, 3, 8..12, "1-2", 120),
                            lift(bulgarianSplitSquat, 2, 8..12, "1-2", 90),
                            lift(seatedLegCurl, 3, 10..15, "1-2", 75),
                            lift(seatedCalfRaise, 3, 12..20, "1-2", 60),
                            lift(hangingKneeRaise, 2, 8..15, "1-2", 60),
                        ),
                    ),
                    BlockSchedule(
                        firstBlock =
                            listOf(
                                Phase("Build", 4, SetsRule.BASE, null, techniques = false),
                                Phase("Easy week", 1, SetsRule.HALF, "3-4", techniques = false, holdLoad = true),
                            ),
                        laterBlocks =
                            listOf(
                                Phase("Build", 5, SetsRule.BASE, null, techniques = false),
                                Phase("Easy week", 1, SetsRule.HALF, "3-4", techniques = false, holdLoad = true),
                            ),
                    ),
                ),
        )

    val homeDumbbells3 =
        StarterPlan(
            id = "home-dumbbells-3",
            title = "Home dumbbells, 3 days",
            forWho = "Training at home with a pair of adjustable dumbbells.",
            needs = "Dumbbells at home",
            plan =
                plan(
                    "3-day home dumbbell plan",
                    "Train 3 days a week with a rest day between, for example Mon: A · Wed: B · Fri: C. You need a pair of " +
                        "dumbbells you can load and some floor space; a bench helps but isn't needed. $START_LIGHT " +
                        "Can't go heavier yet? Do more reps: the ranges are wide on purpose. $PAIN",
                    listOf(
                        day(
                            "A",
                            "Home A",
                            lift(gobletSquat, 3, 8..15, "2-3", 90, Warmup.RAMP),
                            lift(dbFloorPress, 3, 8..15, "2-3", 90),
                            lift(oneArmDbRow, 3, 8..15, "2-3", 90),
                            lift(dbRdl, 3, 8..15, "2-3", 90),
                            lift(dbLateralRaise, 2, 12..20, "2-3", 60),
                            lift(deadBug, 2, 10..16, "2-3", 60),
                        ),
                        day(
                            "B",
                            "Home B",
                            lift(dbSplitSquat, 3, 8..15, "2-3", 90, Warmup.LIGHT),
                            lift(pushUp, 3, 5..15, "2-3", 90),
                            lift(dbShoulderPress, 3, 8..15, "2-3", 90),
                            lift(dbGluteBridge, 3, 10..20, "2-3", 75),
                            lift(dbReverseFly, 2, 12..20, "2-3", 60),
                            lift(dbCurl, 2, 10..15, "2-3", 60),
                            lift(dbOverheadTriceps, 2, 10..15, "2-3", 60),
                        ),
                        day(
                            "C",
                            "Home C",
                            lift(dbReverseLunge, 3, 8..15, "2-3", 90, Warmup.LIGHT),
                            lift(pushUp, 3, 5..15, "2-3", 90),
                            lift(dbBentOverRow, 3, 8..15, "2-3", 90),
                            lift(dbRdl, 3, 8..15, "2-3", 90),
                            lift(dbLateralRaise, 2, 12..20, "2-3", 60),
                            lift(deadBug, 2, 10..16, "2-3", 60),
                        ),
                    ),
                ),
        )

    /** In the order the picker shows them: the gentlest first. */
    val all: List<StarterPlan> = listOf(fullBody3, fullBody2, upperLower4, homeDumbbells3)

    fun byId(id: String): StarterPlan? = all.firstOrNull { it.id == id }
}
