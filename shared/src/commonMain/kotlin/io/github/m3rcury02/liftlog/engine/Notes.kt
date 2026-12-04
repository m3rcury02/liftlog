package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.engine.Format.clock
import io.github.m3rcury02.liftlog.engine.Format.num
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.plan.PlanBlock
import io.github.m3rcury02.liftlog.plan.Rir
import io.github.m3rcury02.liftlog.plan.SetsRule
import io.github.m3rcury02.liftlog.plan.Technique
import io.github.m3rcury02.liftlog.plan.Warmup
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** One row of the notes under an open lift: label and text, [warn] for the Stalled row. */
data class Note(val label: String, val text: String, val warn: Boolean = false)

/**
 * The lift status line: chips, then text with one bold part, e.g.
 * [Add weight] **52.5 kg** · aim for 6+ reps each set.
 */
data class Status(val chips: List<Chip>, val before: String, val bold: String? = null, val after: String = "") {
    val text: String get() = before + (bold ?: "") + after
}

data class Chip(val kind: Kind, val text: String) {
    enum class Kind { UP, HOLD, HEAVY, FIRST, LIVE, DONE }
}

/**
 * The words the app shows, ported from the prototype (SPEC 6.5: notesHTML, warmupText,
 * techText, effortText, statusHTML), then rewritten in plain English for people new to the
 * gym (DECISIONS P65): "reps spare" instead of RIR, "easy week" next to deload, no "failure".
 */
object Notes {
    private fun perDb(ex: ExerciseDef) = if (ex.load == Load.PER_DUMBBELL) ", per dumbbell" else ""

    private fun bar(ex: ExerciseDef) = ex.barKg?.takeIf { it > 0 } ?: 0.0

    /** A share of the working weight, rounded to the increment, never below the bar. */
    private fun atPct(ex: ExerciseDef, w: Double, f: Double) = max(bar(ex), Format.roundTo(w * f, ex.incrementKg))

    private fun kgTxt(ex: ExerciseDef, kg: Double) = if (bar(ex) > 0 && kg == bar(ex)) "Bar" else "${num(kg)} kg"

    private fun loaded(ex: ExerciseDef, w: Double?) = ex.load.isLoaded && w != null && w > 0

    /** SPEC 6.5 warm-ups, recalculated as the weight changes. Empty for `none`. */
    fun warmupText(ex: ExerciseDef, kind: Warmup, weightKg: Double?): String {
        val w = weightKg
        return when (kind) {
            Warmup.NONE -> ""
            Warmup.RAMP -> {
                if (!loaded(ex, w)) {
                    return if (ex.load == Load.ASSISTED) {
                        "Two easier sets with more assistance: 8 reps, then 3–4."
                    } else {
                        "Two warm-up sets: 8 reps at about half your working weight, then 3–4 at about three-quarters. " +
                            "Rest 45–60 s between them."
                    }
                }
                val a = atPct(ex, w!!, 0.5)
                val b = atPct(ex, w, 0.75)
                if (!(a > 0 && a < b && b < w)) {
                    "Two warm-up sets: 8 reps at about half your working weight, then 3–4 at about three-quarters."
                } else {
                    "${kgTxt(ex, a)} × 8, then ${kgTxt(ex, b)} × 3–4${perDb(ex)}. Rest 45–60 s between them."
                }
            }
            Warmup.LIGHT -> {
                if (!loaded(ex, w)) {
                    return if (ex.load == Load.ASSISTED) {
                        "One easy set of 6–8 with more assistance."
                    } else {
                        "One light set of 6–8 at about 60% of your working weight."
                    }
                }
                val v = atPct(ex, w!!, 0.6)
                val ok = v > 0 && v < w
                if (ok) "One light set: ${kgTxt(ex, v)} × 6–8${perDb(ex)}." else "One light set of 6–8 at about 60% of your working weight."
            }
        }
    }

    /** The last-set technique text (SPEC 6.5, DECISIONS P20). Empty for `none`. */
    fun techniqueText(lift: EffectiveLift, weightKg: Double?, program: Program?): String {
        val ex = lift.exercise
        val main =
            when (lift.technique) {
                Technique.NONE -> return ""
                Technique.DROP -> {
                    val w = weightKg
                    var to: Double? = null
                    if (loaded(ex, w)) {
                        val v = atPct(ex, w!!, 0.725)
                        if (v > 0 && v < w) to = v
                    }
                    "Last set: when you can’t do another rep, lower ${if (to == null) {
                        "the weight by 25–30%"
                    } else {
                        "the weight to about ${num(
                            to,
                        )} kg${perDb(ex)}"
                    }} " +
                        "and keep going until you can’t again. Log the main set only."
                }
                Technique.MYO -> "Last set: after it, rest 15–20 s and do 3–5 more reps. Do that 3–4 times. Log the main set only."
                Technique.PARTIALS ->
                    "Optional, last set: when full reps get too hard, keep going with half reps in the bottom half. " +
                        "Log the full reps only."
            }
        if (lift.techniqueOn) return main
        val info = lift.phase
        if (info != null && info.isDeload) return "Skip it this week (easy week)."
        val startWeek = info?.let { program?.firstTechniqueWeekInBlock(it) }
        return if (startWeek !=
            null
        ) {
            "Starts in week $startWeek of the cycle. $main"
        } else {
            "Not used in this cycle. $main"
        }
    }

    /** SPEC 6.5 effort, from the RIR target, in "reps spare" words. */
    fun effortText(rir: Rir): String {
        fun more(n: Int) = "$n more " + if (n == 1) "rep" else "reps"
        return when {
            rir.hi == 0 -> "Do every set until you can’t do one more rep"
            rir.lo == 0 -> "Stop when you could do at most ${more(rir.hi)}. On the last set, keep going until you can’t do one more"
            rir.lo == rir.hi -> "Stop each set when you could still do ${more(rir.lo)}"
            else -> "Stop each set when you could still do ${rir.lo}–${rir.hi} more reps"
        }
    }

    /** The effort target in a few words, for the lift row: "leave 1–2 reps", "go to your limit". */
    fun effortShort(rir: Rir): String =
        when {
            rir.hi == 0 -> "go to your limit"
            rir.lo == rir.hi -> "leave ${rir.lo} " + if (rir.lo == 1) "rep" else "reps"
            else -> "leave ${rir.display} reps"
        }

    /** First-time hint (prototype startHint). */
    fun startHint(lift: EffectiveLift): String {
        val ex = lift.exercise
        if (ex.load == Load.BODYWEIGHT_PLUS) return "Start at bodyweight and log your reps."
        val r = lift.rir
        val how =
            when {
                r.hi == 0 -> "before you can’t do another"
                r.lo == 0 -> "at or just before your limit"
                else -> "with ${r.display} reps to spare"
            }
        return "Pick ${if (ex.load == Load.ASSISTED) "the assistance" else "a weight"} that lets you do about ${lift.repMin} reps $how."
    }

    /** "About 1½ min": half-minute rounding, at least 1 (prototype halfMin). */
    fun halfMin(sec: Int): String {
        val m = max(1.0, Format.run { (sec / 30.0).roundHalfUp() } / 2)
        return "${floor(m).toInt()}" + if (m % 1 != 0.0) "½" else ""
    }

    /** "M:SS after every set", the partners, and the cycle time for blocks of 2+ lifts. */
    fun restText(lift: EffectiveLift, block: PlanBlock?, names: (String) -> String): String {
        val others = block?.lifts?.filter { it.exercise != lift.id }.orEmpty()
        val partners = others.map { names(it.exercise) }
        val turn =
            when {
                partners.size == 1 -> " Take turns with ${partners[0]}."
                partners.size > 1 -> " Take turns with ${partners.dropLast(1).joinToString(", ")} and ${partners.last()}."
                else -> ""
            }
        val cycle = if (others.isEmpty()) 0 else lift.restSec + others.sumOf { it.restAfterSec + 45 }
        return "${clock(lift.restSec)} after every set. The timer starts when you tap Done.$turn" +
            if (cycle > 0) " About ${halfMin(cycle)} min between sets of this lift." else ""
    }

    fun stallText(lift: EffectiveLift, last: SessionLog?): String {
        val ex = lift.exercise
        val w = last?.workingWeight
        val lighter =
            if (w != null && ex.load.isLoaded && w > 0) {
                "drop to about ${num(
                    max(0.0, min(Format.roundTo(w * 0.9, ex.incrementKg), w - ex.incrementKg)),
                )} kg${perDb(ex)} (10% less)"
            } else {
                "make it about 10% easier"
            }
        return "No extra rep or weight in your last 3 sessions. First make sure you really push close to your limit. " +
            "Then $lighter and build back up" +
            (ex.swaps.firstOrNull()?.let { ", or swap to $it" } ?: "") + "."
    }

    val TECHNIQUE_LABEL =
        mapOf(
            Technique.DROP to "Drop set",
            Technique.MYO to "Myo-reps",
            Technique.PARTIALS to "Partials",
        )

    /** The notes under an open lift, in SPEC 6.5 order: Stuck, Warm-up, Effort, Tip, One side, Rest, technique, Swaps. */
    fun forLift(
        lift: EffectiveLift,
        suggestion: Suggestion,
        stalled: Boolean,
        block: PlanBlock?,
        weightKg: Double?,
        program: Program?,
        names: (String) -> String,
    ): List<Note> =
        buildList {
            val ex = lift.exercise
            if (stalled) add(Note("Stuck", stallText(lift, suggestion.last), warn = true))
            val warm = if (suggestion.today == null) warmupText(ex, lift.lift.warmup, weightKg) else ""
            if (warm.isNotEmpty()) add(Note("Warm-up", warm))
            add(Note("Effort", effortText(lift.rir)))
            lift.lift.cue?.let { add(Note("Tip", it)) }
            if (ex.unilateral) {
                add(
                    Note(
                        "One side at a time",
                        "Do your left side first, then the same reps on the right. Log the left side’s reps.",
                    ),
                )
            }
            add(Note("Rest", restText(lift, block, names)))
            TECHNIQUE_LABEL[lift.technique]?.let { add(Note(it, techniqueText(lift, weightKg, program))) }
            if (ex.swaps.isNotEmpty()) add(Note("Can’t do it? Swap for", ex.swaps.joinToString(" or ")))
        }

    /** The lift's status line (prototype statusHTML). */
    fun status(lift: EffectiveLift, s: Suggestion, stalled: Boolean): Status {
        val ex = lift.exercise
        val flags =
            buildList {
                if (stalled) add(Chip(Chip.Kind.HEAVY, "Stuck"))
                if (s.hadRepsToSpare && s.today == null) add(Chip(Chip.Kind.LIVE, "Had reps to spare"))
            }
        val assisted = ex.load == Load.ASSISTED
        val range = "${lift.repMin}–${lift.repMax}"
        val today = s.today
        if (today != null && today.sets.isNotEmpty()) {
            val n = today.sets.size
            val chip =
                if (n <
                    lift.sets
                ) {
                    Chip(Chip.Kind.LIVE, "$n of ${lift.sets} sets")
                } else {
                    Chip(Chip.Kind.DONE, "Done today")
                }
            return Status(listOf(chip) + flags, Weights.sessionText(ex.load, today))
        }
        return when (s) {
            is Suggestion.FirstTime -> Status(listOf(Chip(Chip.Kind.FIRST, "First time")), startHint(lift))
            is Suggestion.Deload -> {
                val rir = (lift.phase?.phase?.rirRange ?: lift.rir).display
                Status(
                    listOf(Chip(Chip.Kind.HOLD, "Easy week")),
                    "",
                    Weights.label(ex.load, s.weightKg),
                    " · ${lift.sets} ${if (lift.sets == 1) "set" else "sets"}, stop $rir reps short",
                )
            }
            is Suggestion.AddWeight ->
                if (assisted && s.last.workingWeight == 0.0) {
                    Status(
                        listOf(Chip(Chip.Kind.UP, "Add weight")),
                        "You no longer need assistance. Switch “Weight means” to bodyweight under Edit lift.",
                    )
                } else {
                    Status(
                        listOf(Chip(Chip.Kind.UP, if (assisted) "Less assistance" else "Add weight")) + flags,
                        "",
                        Weights.label(ex.load, s.weightKg),
                        " · aim for ${lift.repMin}+ reps each set",
                    )
                }
            is Suggestion.TooHeavy ->
                when {
                    ex.load == Load.BODYWEIGHT_PLUS && s.last.workingWeight == 0.0 ->
                        Status(
                            listOf(Chip(Chip.Kind.HEAVY, "Too hard")),
                            "Switch “Weight means” to assistance under Edit lift, then use a machine or band to reach ${lift.repMin} reps.",
                        )
                    assisted ->
                        Status(
                            listOf(Chip(Chip.Kind.HEAVY, "More assistance")),
                            "Use ",
                            Weights.label(ex.load, s.weightKg),
                            " so you can do $range reps",
                        )
                    else ->
                        Status(
                            listOf(Chip(Chip.Kind.HEAVY, "Too heavy")),
                            "Go down to ",
                            Weights.label(ex.load, s.weightKg),
                            " so you can do $range reps",
                        )
                }
            is Suggestion.SameWeight ->
                Status(
                    listOf(Chip(Chip.Kind.HOLD, if (assisted) "Same assistance" else "Same weight")) + flags,
                    "",
                    Weights.label(ex.load, s.weightKg),
                    " · aim ${s.aim.joinToString(" · ")} reps",
                )
        }
    }

    /**
     * Block header (prototype blockHTML), saying how to do the block: "Rest 2:30 after every
     * set", "Superset: take turns, 1a → 1b · rest 1:30 after every set".
     */
    fun blockHeader(day: io.github.m3rcury02.liftlog.plan.PlanDay, blockIndex: Int): String {
        val b = day.blocks[blockIndex]
        val order = b.lifts.joinToString(" → ") { Order.labelOf(day, it.exercise) }
        val kind =
            when (b.lifts.size) {
                1 -> ""
                2 -> "Superset: take turns, $order"
                3 -> "Tri-set: take turns, $order"
                else -> "Circuit: take turns, $order"
            }
        val timers = b.lifts.map { it.restAfterSec }
        val before = timers.dropLast(1)
        val lastT = timers.last()
        val rest =
            when {
                timers.all { it == timers[0] } -> "rest ${clock(timers[0])} after every set"
                before.all { it == before[0] } ->
                    "rest ${clock(
                        before[0],
                    )} between lifts, ${clock(lastT)} after ${Order.labelOf(day, b.lifts.last().exercise)}"
                else -> "rest after every set"
            }
        return if (kind.isEmpty()) rest.replaceFirstChar { it.uppercase() } else "$kind · $rest"
    }

    /** The phase banner (prototype phaseText, generated from the phase fields: DECISIONS P19). */
    fun phaseBanner(info: PhaseInfo?, program: Program): Pair<String, String>? {
        info ?: return null
        val ph = info.phase
        val wk = if (info.block > 1) "Cycle ${info.block} · week ${info.week}" else "Week ${info.week}"
        val head = if (info.week == 0) "${ph.name} week" else "$wk · ${ph.name}"
        return head to phaseBody(info, program)
    }

    fun phaseBody(info: PhaseInfo, program: Program): String {
        val ph = info.phase
        val noTech = "No drop sets, myo-reps or partials"
        if (ph.holdLoad) {
            val sets =
                when (ph.sets) {
                    SetsRule.HALF -> "half the sets"
                    SetsRule.CAP2 -> "2 sets for lifts that usually have 3 or more"
                    SetsRule.BASE -> "all the sets"
                }
            val rir = ph.rirRange?.let { "stop ${it.display} reps short" } ?: "each lift’s usual effort"
            return "An easy week to recover: $sets, $rir, same weights." + if (ph.techniques) "" else " $noTech."
        }
        val parts = mutableListOf<String>()
        when (ph.sets) {
            SetsRule.CAP2 -> parts += "2 sets for lifts that usually have 3 or more."
            SetsRule.HALF -> parts += "Half the sets."
            SetsRule.BASE -> Unit
        }
        val rir = ph.rirRange
        when {
            rir != null && ph.techniques ->
                parts +=
                    "Stop ${rir.display} reps short on every set, with the last-set extras."
            rir != null -> parts += "Stop ${rir.display} reps short on every set."
            ph.techniques -> parts += "Each lift’s usual effort, with the last-set extras."
            else -> parts += "Each lift’s usual effort."
        }
        if (!ph.techniques) parts += if (program.firstTechniqueWeekInBlock(info) != null) "$noTech yet." else "$noTech."
        program.weeksToNextDeload(info)?.let { left ->
            parts += if (left == 1) "Easy week next week." else "Easy week in $left weeks."
        }
        return parts.joinToString(" ")
    }

    /**
     * The program block card's next milestones (prototype programHTML): "Full targets from
     * 26 Oct · next deload: week of 23 Nov." Null when there's nothing to say.
     */
    fun scheduleLine(program: Program, today: kotlinx.datetime.LocalDate, short: (kotlinx.datetime.LocalDate) -> String): String? {
        val ph = program.phaseAt(today) ?: return null
        if (ph.isDeload) return null
        val lines = mutableListOf<String>()
        program.nextWeekWhere(today) { it != null && !it.isDeload && it.phase.name != ph.phase.name }?.let {
            lines += "${program.phaseAt(it)!!.phase.name} from ${short(it)}"
        }
        program.nextWeekWhere(today) { it?.isDeload == true }?.let { lines += "next easy week: week of ${short(it)}" }
        if (lines.isEmpty()) return null
        return lines.joinToString(" · ").replaceFirstChar { it.uppercase() } + "."
    }

    /** "Same weight, +3 reps since 29 Sep" for All lifts (prototype changeInfo). */
    fun changeSince(
        load: Load,
        sessions: List<SessionLog>,
        short: (kotlinx.datetime.LocalDate) -> String,
    ): Pair<String, Int> {
        val es = sessions.sortedWith(History.order)
        if (es.isEmpty()) return "No log yet" to 0
        val f = es.first()
        val l = es.last()
        if (es.size == 1) return "First logged ${short(f.date)}" to 0
        val since = " since ${short(f.date)}"
        val dw = Format.run { ((l.workingWeight - f.workingWeight) * 100).roundHalfUp() / 100 }
        if (load == Load.ASSISTED && dw != 0.0) {
            return if (dw <
                0
            ) {
                "${num(-dw)} kg less assistance$since" to 1
            } else {
                "${num(dw)} kg more assistance$since" to -1
            }
        }
        if (dw > 0) return "+${num(dw)} kg$since" to 1
        if (dw < 0) return "−${num(-dw)} kg$since" to -1
        val dr = l.reps.sum() - f.reps.sum()
        return when {
            dr > 0 -> "Same weight, +$dr reps$since" to 1
            dr < 0 -> "Same weight, −${-dr} reps$since" to -1
            else -> "No change$since" to 0
        }
    }
}
