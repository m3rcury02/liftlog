package io.github.m3rcury02.liftlog.plan

import io.github.m3rcury02.liftlog.plan.LifterProfile.Age
import io.github.m3rcury02.liftlog.plan.LifterProfile.Experience
import io.github.m3rcury02.liftlog.plan.LifterProfile.Goal
import io.github.m3rcury02.liftlog.plan.LifterProfile.Health
import io.github.m3rcury02.liftlog.plan.LifterProfile.Split
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** DECISIONS P70: the lifter's answers become rules with numbers. */
class PlanDesignTest {
    private fun prompt(p: LifterProfile) = (PlanDesign.about(p) + PlanDesign.rules(p)).joinToString("\n")

    @Test
    fun nothingAnsweredStillGivesAPlan() {
        assertTrue(PlanDesign.about(LifterProfile()).isEmpty())
        val p = prompt(LifterProfile())
        listOf(
            "Not given: plan 3 workouts a week",
            ": 8–12.",
            "about 60 min (time not given)",
            "assume a normal gym",
            "Goal not given",
            "If an answer is missing, choose what suits most people like them",
        ).forEach { assertTrue(p.contains(it), it) }
        assertFalse(p.contains("**Safety.**"))
    }

    @Test
    fun backToBackDaysAreNamed() {
        assertEquals(listOf("Mon–Tue", "Sun–Mon"), PlanDesign.backToBack(setOf(1, 2, 7)))
        assertEquals(emptyList(), PlanDesign.backToBack(setOf(1, 3, 5)))
        assertEquals(emptyList(), PlanDesign.backToBack((1..7).toSet())) // every day: nothing to avoid
        val p = prompt(LifterProfile(weekdays = setOf(1, 2, 4, 5)))
        assertTrue(p.contains("Training days: Mon, Tue, Thu, Fri (4 days a week)."))
        assertTrue(p.contains("4 workouts a week: upper / lower"))
        assertTrue(p.contains("back-to-back days (Mon–Tue, Thu–Fri)"))
    }

    @Test
    fun aTrainedLifterComingBackGetsAnEasyStartAndEasyWeeks() {
        val p = prompt(LifterProfile(goal = Goal.MUSCLE, experience = Experience.LONG, returning = true))
        assertTrue(p.contains("coming back after a break"))
        assertTrue(p.contains(": 12–20."))
        assertTrue(p.contains("\"Easy start\" 2 weeks (sets \"cap2\", rir \"3\""))
        assertTrue(p.contains("\"Build\" 4 weeks (sets \"base\", rir null, techniques true"))
        assertTrue(p.contains("`later_blocks`: \"Build\" 4 weeks"))
        assertTrue(p.contains("Effort (`rir`) \"1-2\""))
        assertTrue(p.contains("Techniques (`drop`, `myo`, `partials`) only on the last set"))
    }

    @Test
    fun aHealthConditionMakesEverythingCareful() {
        val p = prompt(LifterProfile(goal = Goal.STRENGTH, experience = Experience.SOME, health = setOf(Health.BLOOD_PRESSURE)))
        assertTrue(p.contains("Health: high blood pressure."))
        assertTrue(p.contains("6–8 reps, effort \"2-3\"")) // no sets under 6 reps with a health condition
        assertFalse(p.contains("effort \"2\","))
        assertTrue(p.contains("No techniques"))
        assertTrue(p.contains("techniques false, hold_load false), \"Easy week\""))
        assertTrue(p.contains("check with a doctor before starting"))
    }

    @Test
    fun theSplitIsAskedOnlyOfTrainedLifters() {
        val new = prompt(LifterProfile(experience = Experience.NEW, split = Split.PPL))
        assertFalse(new.contains("push, pull and legs days"))
        val some = prompt(LifterProfile(experience = Experience.SOME, split = Split.PPL, daysPerWeek = 3))
        assertTrue(some.contains("Wants: push, pull and legs days."))
        assertTrue(some.contains("They asked for push, pull and legs days: use that instead"))
        assertTrue(some.contains("Training days: 3 a week, on different days each week."))
    }

    @Test
    fun focusAgeAndTheRestOfTheWeekShapeThePlan() {
        val p =
            prompt(
                LifterProfile(
                    focus = setOf(LifterProfile.Focus.CHEST, LifterProfile.Focus.CORE),
                    age = Age.AGE_60,
                    activities = setOf(LifterProfile.Activity.DESK, LifterProfile.Activity.SPORT),
                    want = "Bench press",
                    avoid = "No  deadlifts\n",
                    bodyNotes = "Doctor said no heavy squats",
                ),
            )
        listOf(
            "Most wants to improve: chest, belly / core.",
            "give those the top of the range",
            "Add a core lift to most workouts.",
            "Age 60+: joint-friendly",
            "Sits most of the day",
            "keep leg volume moderate",
            "Wants these in the plan: Bench press",
            "Doesn't want, or can't do: No deadlifts",
            "About their body, in their words: \"Doctor said no heavy squats\"",
            "What they wrote about their body comes first",
            "effort \"2-3\"", // over 60
        ).forEach { assertTrue(p.contains(it), it) }
    }

    @Test
    fun aSmallGymUsesOnlyWhatItHas() {
        val p = prompt(LifterProfile(place = LifterProfile.Place.SMALL_GYM, equipment = setOf(LifterProfile.Equipment.CABLE)))
        assertTrue(p.contains("Where: a small local gym with only: a cable machine (lat pulldown, cable row)."))
        assertTrue(p.contains("Use only what they listed under Where"))
        val bodyweight = prompt(LifterProfile(place = LifterProfile.Place.HOME))
        assertTrue(bodyweight.contains("at home with no equipment"))
        assertTrue(bodyweight.contains("Bodyweight only"))
    }

    @Test
    fun savedAnswersSurviveAndBadOnesAreDropped() {
        val p =
            LifterProfile(
                goal = Goal.HEALTH,
                weekdays = setOf(2, 4),
                equipment = setOf(LifterProfile.Equipment.BANDS),
                returning = true,
                notes = "hi",
            )
        assertEquals(p, LifterProfile.decode(LifterProfile.encode(p)))
        assertEquals(LifterProfile(), LifterProfile.decode("not json"))
        assertEquals(LifterProfile(), LifterProfile.decode(null))
        assertEquals(LifterProfile(minutes = 45), LifterProfile.decode("{\"minutes\":45,\"later\":true}"))
        assertTrue(LifterProfile().isEmpty)
        assertFalse(p.isEmpty)
    }
}
