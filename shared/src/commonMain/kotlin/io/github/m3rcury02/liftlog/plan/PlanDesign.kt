package io.github.m3rcury02.liftlog.plan

import io.github.m3rcury02.liftlog.plan.LifterProfile.Activity
import io.github.m3rcury02.liftlog.plan.LifterProfile.Age
import io.github.m3rcury02.liftlog.plan.LifterProfile.Experience
import io.github.m3rcury02.liftlog.plan.LifterProfile.Goal
import io.github.m3rcury02.liftlog.plan.LifterProfile.Health
import io.github.m3rcury02.liftlog.plan.LifterProfile.Place
import io.github.m3rcury02.liftlog.plan.LifterProfile.Split

/**
 * Turns the lifter's answers into the prompt (DECISIONS P70): who they are ([about]), and for a
 * new plan, design rules with numbers ([rules]), so every AI app builds the same kind of plan
 * from the same answers instead of a generic one. The numbers follow mainstream guidance:
 * each muscle about twice a week, roughly 6–10 hard sets a week for beginners and 10–20 for
 * trained lifters, a few reps short of failure, big lifts first.
 */
object PlanDesign {
    /** "About the lifter" lines, in plain words, only for what was answered. Also shown to the lifter. */
    fun about(p: LifterProfile): List<String> =
        buildList {
            p.goal?.let { g ->
                add(
                    "Goal: ${g.prompt}." +
                        if (p.focus.isEmpty()) "" else " Most wants to improve: ${p.focus.joinToString(", ") { it.label.lowercase() }}.",
                )
            }
            if (p.goal == null &&
                p.focus.isNotEmpty()
            ) {
                add("Most wants to improve: ${p.focus.joinToString(", ") { it.label.lowercase() }}.")
            }
            when {
                p.weekdays.isNotEmpty() ->
                    add("Training days: ${weekdays(p)} (${p.weekdays.size} ${if (p.weekdays.size == 1) "day" else "days"} a week).")
                p.daysPerWeek != null -> add("Training days: ${p.daysPerWeek} a week, on different days each week.")
            }
            p.minutes?.let { add("Time per workout: about $it min, warm-up included.") }
            p.place?.let { add("Where: ${where(p)}.") }
            p.experience?.let {
                add("Experience: ${it.prompt}${if (p.returning) "; coming back after a break of a month or more" else ""}.")
            }
            if (p.experience == null && p.returning) add("Coming back after a break of a month or more.")
            p.age?.let { add("Age: ${it.label}.") }
            if (p.pain.isNotEmpty()) add("Pain or injury: ${p.pain.joinToString(", ") { it.prompt }}.")
            if (p.health.isNotEmpty()) add("Health: ${p.health.joinToString(", ") { it.prompt }}.")
            p.bodyNotes.clean()?.let { add("About their body, in their words: \"$it\"") }
            if (p.activities.isNotEmpty()) add("Rest of the week: ${p.activities.joinToString("; ") { it.prompt }}.")
            if (p.asksSplit) p.split?.let { add("Wants: ${it.prompt}.") }
            p.want.clean()?.let { add("Wants these in the plan: $it") }
            p.avoid.clean()?.let { add("Doesn't want, or can't do: $it") }
            p.notes.clean()?.let { add("Notes from the lifter: $it") }
        }

    /** The design rules for a new plan, numbered in the prompt. */
    fun rules(p: LifterProfile): List<String> =
        listOf(days(p), volume(p), reps(p), exercises(p), order(p), phases(p)) + listOfNotNull(safety(p)) + listOf(writeUp(p))

    private fun String.clean(): String? = trim().replace(Regex("\\s+"), " ").takeIf { it.isNotEmpty() }

    private fun weekdays(p: LifterProfile) = p.weekdays.sorted().joinToString(", ") { LifterProfile.dayName(it) }

    private fun where(p: LifterProfile): String {
        val kit = p.equipment.sortedBy { it.ordinal }.joinToString(", ") { it.prompt }
        return when (p.place) {
            Place.BIG_GYM, null -> Place.BIG_GYM.prompt
            Place.SMALL_GYM -> if (kit.isEmpty()) "a small local gym (they didn't say what it has)" else "a small local gym with only: $kit"
            Place.HOME -> if (kit.isEmpty()) "at home with no equipment" else "at home with only: $kit"
        }
    }

    /** Easier effort for beginners, teenagers, over-60s and anyone with a health condition. */
    private fun careful(p: LifterProfile) =
        p.experience == Experience.NEW || p.health.isNotEmpty() || p.age == Age.UNDER_18 || p.age == Age.AGE_60

    private fun effort(p: LifterProfile, usual: String) = if (careful(p)) "2-3" else usual

    private fun days(p: LifterProfile): String {
        val d = p.days
        val new = p.experience == Experience.NEW
        val split =
            when (d ?: 3) {
                1 -> "1 workout a week: one full-body workout."
                2 -> "2 workouts a week: two different full-body workouts (A and B)."
                3 ->
                    if (new) {
                        "3 workouts a week: three full-body workouts (A, B, C) with different exercises."
                    } else {
                        "3 workouts a week: full body each time (A, B, C), or upper / lower / full body."
                    }
                4 -> "4 workouts a week: upper / lower / upper / lower, with different exercises in the two of each."
                5 -> "5 workouts a week: upper / lower / push / pull / legs."
                6 -> "6 workouts a week: push / pull / legs twice, with different exercises in each pair."
                else -> "They picked 7 days: plan 6 workouts (push / pull / legs twice) and keep one rest day; say why in `decisions`."
            }
        return buildString {
            append("**Days.** ")
            if (d == null) append("Not given: plan 3 workouts a week and say so in `decisions`. ")
            append(split)
            if (p.asksSplit && p.split != null) {
                append(" They asked for ${p.split.prompt}: use that instead, over the same days")
                append(if (p.split == Split.BODY_PART) ", even though each muscle then gets one day a week." else ".")
            } else {
                append(" Train each muscle at least twice a week where the days allow.")
            }
            if (new && (d ?: 0) >= 5) append(" They're new and chose $d days: keep the new-lifter volume below, so each workout is short.")
            if (p.weekdays.isNotEmpty()) {
                append(" They train on ${weekdays(p)}: day A is the first of these, B the next, and so on.")
                val pairs = backToBack(p.weekdays)
                if (pairs.isNotEmpty()) {
                    append(" Don't train the same muscles hard on back-to-back days (${pairs.joinToString(", ")}).")
                }
            }
        }
    }

    /** Consecutive training days, Sunday to Monday included: "Wed–Thu". */
    internal fun backToBack(days: Set<Int>): List<String> =
        if (days.size < 2 || days.size == 7) {
            emptyList()
        } else {
            days.sorted().filter { (it % 7 + 1) in days }.map { "${LifterProfile.dayName(it)}–${LifterProfile.dayName(it % 7 + 1)}" }
        }

    private fun volume(p: LifterProfile): String {
        val range =
            when (p.experience) {
                Experience.NEW -> "6–10"
                Experience.SOME -> "10–14"
                Experience.LONG -> "12–20"
                null -> "8–12"
            }
        return buildString {
            append("**Volume.** Hard sets a week for each main muscle (chest, back, shoulders, arms, quads, hamstrings, glutes): $range. ")
            append("Count a set for the muscles that do most of the work. 2–4 sets per lift. ")
            if (p.returning) append("They're coming back after a break: the first weeks are lighter (see phases). ")
            if (p.focus.isEmpty()) {
                append("Balance the muscles evenly.")
            } else {
                append("They most want to improve ${p.focus.joinToString(", ") { it.label.lowercase() }}: ")
                append("give those the top of the range (or up to 4 sets more) and put them early in the workout; ")
                append("the other muscles the bottom of it.")
                if (LifterProfile.Focus.CORE in p.focus) append(" Add a core lift to most workouts.")
            }
        }
    }

    private fun reps(p: LifterProfile): String =
        "**Reps, effort and rest.** " +
            when (p.goal) {
                Goal.MUSCLE ->
                    "6–10 reps for big lifts (squats, presses, rows, pulldowns, hip hinges), 10–15 for small ones (curls, raises, " +
                        "extensions; 12–20 for calves and lateral raises). Effort (`rir`) \"${effort(p, "1-2")}\". Rest 120–180 s " +
                        "after big lifts, 60–90 s after small ones."
                Goal.STRENGTH ->
                    "Pick 3–4 main lifts the equipment allows (a squat or leg press, a bench or other press, a hip hinge, an " +
                        "overhead press or a row): ${strengthReps(p)} reps, effort " +
                        "\"${effort(p, "2")}\", rest 180–240 s, each with a `ramp` warm-up. Everything else 6–12 reps, effort " +
                        "\"${effort(p, "1-2")}\", rest 90–120 s."
                Goal.FIT ->
                    "Keep 1–2 heavier big lifts in each workout (6–10 reps) so they keep their muscle; the rest 10–15 reps. Save " +
                        "time with supersets of lifts for different muscles (rest 45–60 s after each). Effort \"${effort(p, "1-2")}\"."
                Goal.HEALTH ->
                    "Mostly machines, dumbbells and other stable lifts, 8–15 reps, effort \"2-3\", rest 60–120 s. Cover legs, " +
                        "pushing, pulling and core every week."
                null ->
                    "Goal not given: aim for general muscle and strength, 6–12 reps, effort \"${effort(p, "1-2")}\", rest 90–150 s."
            }

    /** Main strength lifts: heavy, but never under 6 reps for teenagers or with a health condition. */
    private fun strengthReps(p: LifterProfile) =
        when {
            p.health.isNotEmpty() || p.age == Age.UNDER_18 -> "6–8"
            p.experience == Experience.NEW || p.age == Age.AGE_60 -> "5–8"
            else -> "3–6"
        }

    private fun exercises(p: LifterProfile): String =
        buildString {
            append("**Exercises.** ")
            append(
                when (p.place) {
                    null -> "Where they train isn't given: assume a normal gym with dumbbells, barbells, cables and common machines. "
                    Place.BIG_GYM -> "Any common gym equipment. "
                    Place.SMALL_GYM ->
                        if (p.equipment.isEmpty()) {
                            "Assume a small gym: dumbbells, a barbell, a bench and a few machines; no rare machines. "
                        } else {
                            "Use only what they listed under Where, and bodyweight. Nothing else, even if it would be better. "
                        }
                    Place.HOME ->
                        if (p.equipment.isEmpty()) {
                            "Bodyweight only: use `load` \"bodyweight_plus\" (added weight 0 at first) and harder variations to progress. "
                        } else {
                            "Use only what they listed under Where, and bodyweight. Nothing else, even if it would be better. "
                        }
                },
            )
            append("Use common names gym staff know (\"Lat pulldown\", \"Dumbbell bench press\", \"Leg press\"). ")
            if (p.experience == Experience.NEW) {
                append("They're new: easy-to-learn lifts that are safe without a spotter (machines, dumbbells, cables, goblet squats); ")
                append("barbell squats and deadlifts only if they asked for them. ")
            }
            append("Give every exercise 1–3 `swaps` for the same muscles with the same equipment, for a busy machine or a lift that ")
            append("doesn't feel right. ")
            p.want.clean()?.let { append("Include the lifts they want if they're safe for them. ") }
            p.avoid.clean()?.let { append("Never use the lifts they don't want or can't do. ") }
            val cueAll = p.experience == Experience.NEW || p.returning || p.goal == Goal.HEALTH || p.age in setOf(Age.AGE_50, Age.AGE_60)
            append(
                if (cueAll) {
                    "Give every lift a `cue`: the one form tip that matters most. "
                } else {
                    "Add a `cue` (one form tip) where it helps. "
                },
            )
            append(
                if (techniques(p)) {
                    "Techniques (`drop`, `myo`, `partials`) only on the last set of 1–2 small lifts per workout, never on big lifts."
                } else {
                    "No techniques: `technique` \"none\" everywhere."
                },
            )
        }

    private fun techniques(p: LifterProfile) = p.experience == Experience.LONG && p.goal != Goal.HEALTH && !careful(p) && p.pain.isEmpty()

    private fun order(p: LifterProfile): String {
        val minutes = p.minutes ?: 60
        return "**Order and time.** Big lifts first, then smaller ones, core last. A `ramp` warm-up on each workout's first big " +
            "lift, otherwise `none`. Each workout must fit about $minutes min" +
            (if (p.minutes == null) " (time not given)" else "") +
            " by the app's estimate: all rest timers + 45 s per set + 3 min per `ramp` and 1 min per `light` warm-up. Check every " +
            "day; if one is over, cut sets or pair lifts for different muscles as supersets."
    }

    private fun phases(p: LifterProfile): String {
        if (p.experience == Experience.NEW && !p.returning) {
            return "**Phases.** No `block_schedule`: beginners progress steadily without one."
        }
        val tech = techniques(p)
        val build = if (p.experience == Experience.LONG) 4 else 5
        return buildString {
            append("**Phases.** Use a `block_schedule` with phases named in plain words. `first_block`: ")
            if (p.returning) append("\"Easy start\" 2 weeks (sets \"cap2\", rir \"3\", techniques false, hold_load false), ")
            append("\"Build\" 4 weeks (sets \"base\", rir null, techniques $tech, hold_load false), ")
            append("\"Easy week\" 1 week (sets \"half\", rir \"3-4\", techniques false, hold_load true). ")
            append("`later_blocks`: \"Build\" $build weeks and \"Easy week\" 1 week, the same way.")
        }
    }

    private fun safety(p: LifterProfile): String? {
        val lines =
            buildList {
                if (p.pain.isNotEmpty()) {
                    add("Pain or injury. " + p.pain.joinToString(" ") { it.advice.replaceFirstChar(Char::uppercase) + "." })
                    add("Never load a painful area hard. Choose from what their equipment allows, with swaps that avoid it.")
                }
                p.bodyNotes.clean()?.let { add("What they wrote about their body comes first: follow it.") }
                if (p.health.isNotEmpty()) {
                    add(
                        "Health (${p.health.joinToString(", ") { it.prompt }}): keep the plan careful: effort \"2-3\" or easier, no " +
                            "techniques, no sets under 6 reps, rest at least 90 s after big lifts, no holding the breath on hard reps, " +
                            "and follow common exercise advice for it.",
                    )
                    if (Health.PREGNANT in p.health) {
                        add("Pregnancy: no lying flat on the back for long, no heavy lifts from the floor, nothing that risks a fall.")
                    }
                }
                when (p.age) {
                    Age.UNDER_18 -> add("A teenager: technique first, no sets under 6 reps, no techniques.")
                    Age.AGE_40 -> add("Age 40+: a `ramp` warm-up on each workout's first lift.")
                    Age.AGE_50 -> add("Age 50+: joint-friendly choices (machines, dumbbells, cables over heavy barbell lifts), core work.")
                    Age.AGE_60 ->
                        add(
                            "Age 60+: joint-friendly machines and dumbbells, core work, lifts that help daily life (box squats, " +
                                "step-ups at a safe height, rows), nothing that risks a fall.",
                        )
                    else -> Unit
                }
                if (Activity.DESK in p.activities) add("Sits most of the day: include upper-back (rows, face pulls) and glute work.")
                if (Activity.PHYSICAL in p.activities) add("Physical work: keep leg and lower-back sets at the bottom of the range.")
                if (Activity.SPORT in p.activities || Activity.CARDIO in p.activities) {
                    add("Sport, running or cycling: keep leg volume moderate.")
                }
                if (p.pain.isNotEmpty() || p.health.isNotEmpty() || p.bodyNotes.isNotBlank()) {
                    add(
                        "Add to `warnings`: pain during a lift means stop it and use a swap; sharp or lasting pain needs a doctor or " +
                            "physiotherapist" + (if (p.health.isNotEmpty()) "; check with a doctor before starting." else "."),
                    )
                }
            }
        return if (lines.isEmpty()) null else "**Safety.** " + lines.joinToString(" ")
    }

    private fun writeUp(p: LifterProfile): String =
        buildString {
            append("**Write-up.** Name the plan simply, like \"3-day full body for muscle\". In `notes`: ")
            if (p.weekdays.isNotEmpty()) append("their week (\"Mon: A · Wed: B …\"), ")
            append("how to pick a starting weight (light enough to do the bottom of the rep range with the effort's reps to spare; ")
            append("start light in week 1), and 2–4 short tips for their goal")
            if (p.goal == Goal.FIT) append(" (fat loss comes mostly from eating a little less, protein at each meal, and walking more)")
            append(". In `decisions`: your main choices and why, one short sentence each. ")
            append("If an answer is missing, choose what suits most people like them and say so in `decisions`. ")
            append("In `warnings`: where their answers and these rules couldn't all be met (too little time for the sets, say), ")
            append("and what you'd ask a trainer to look at in person.")
        }
}
