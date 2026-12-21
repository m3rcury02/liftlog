package io.github.m3rcury02.liftlog.plan

/**
 * Hand edits to the plan (SPEC 8 screen 7). Each returns a new plan that has passed the full
 * validator, or the problems that stopped it. Saving one makes a new plan version.
 */
object PlanEdits {
    sealed interface Result

    data class Ok(val plan: LiftPlan, val editedFields: Map<String, Set<String>> = emptyMap()) : Result

    data class Refused(val problems: List<String>) : Result

    /** What the Edit lift form changes: the exercise's settings and this day's prescription. */
    data class LiftForm(
        val name: String,
        val load: Load,
        val incrementKg: Double,
        val barKg: Double?,
        val sets: Int,
        val repMin: Int,
        val repMax: Int,
        val rir: String,
        val restAfterSec: Int,
        val warmup: Warmup,
        val technique: Technique,
        val cue: String?,
    ) {
        companion object {
            fun of(ex: ExerciseDef, l: PlanLift) =
                LiftForm(
                    ex.name,
                    ex.load,
                    ex.incrementKg,
                    ex.barKg,
                    l.sets,
                    l.repMin,
                    l.repMax,
                    l.rir,
                    l.restAfterSec,
                    l.warmup,
                    l.technique,
                    l.cue,
                )
        }
    }

    /** Give the plan another name, to tell it from the lifter's other plans. */
    fun rename(plan: LiftPlan, name: String): Result {
        val n = name.trim()
        return when {
            n.isEmpty() -> Refused(listOf("Give the plan a name."))
            n.length > 80 -> Refused(listOf("Keep the name to 80 characters."))
            else -> Ok(plan.copy(name = n))
        }
    }

    /** Apply the form to [exerciseId] on [dayId]. Records which fields changed (DECISIONS P9). */
    fun editLift(plan: LiftPlan, dayId: String, exerciseId: String, f: LiftForm): Result {
        val ex = plan.exercise(exerciseId) ?: return Refused(listOf("That lift isn't in the plan."))
        val day = plan.day(dayId) ?: return Refused(listOf("That day isn't in the plan."))
        val lift = day.lifts.firstOrNull { it.exercise == exerciseId } ?: return Refused(listOf("That lift isn't on ${day.name}."))
        val newEx = ex.copy(name = f.name.trim(), load = f.load, incrementKg = f.incrementKg, barKg = f.barKg?.takeIf { it > 0 })
        val newLift =
            lift.copy(
                sets = f.sets,
                reps = listOf(f.repMin, f.repMax),
                rir = f.rir.trim(),
                restAfterSec = f.restAfterSec,
                warmup = f.warmup,
                technique = f.technique,
                cue = f.cue?.trim()?.takeIf { it.isNotEmpty() },
            )
        val changed =
            buildSet {
                if (newEx.name != ex.name) add("name")
                if (newEx.load != ex.load) add("load")
                if (newEx.incrementKg != ex.incrementKg) add("increment_kg")
                if (newEx.barKg != ex.barKg) add("bar_kg")
                if (newLift.sets != lift.sets) add("$dayId.sets")
                if (newLift.reps != lift.reps) add("$dayId.reps")
                if (newLift.rir != lift.rir) add("$dayId.rir")
                if (newLift.restAfterSec != lift.restAfterSec) add("$dayId.rest_after_sec")
                if (newLift.warmup != lift.warmup) add("$dayId.warmup")
                if (newLift.technique != lift.technique) add("$dayId.technique")
                if (newLift.cue != lift.cue) add("$dayId.cue")
            }
        val next =
            plan.copy(
                exercises = plan.exercises.map { if (it.id == exerciseId) newEx else it },
                days = plan.days.map { d -> if (d.id != dayId) d else d.mapLifts { if (it.exercise == exerciseId) newLift else it } },
            )
        return checked(next, if (changed.isEmpty()) emptyMap() else mapOf(exerciseId to changed))
    }

    /** Add a lift to a day as a new block at the end, or into block [joinBlock]. */
    fun addLift(plan: LiftPlan, dayId: String, ex: ExerciseDef, lift: PlanLift, joinBlock: Int? = null): Result {
        val day = plan.day(dayId) ?: return Refused(listOf("That day isn't in the plan."))
        val exercises = if (plan.exercise(ex.id) == null) plan.exercises + ex else plan.exercises
        val blocks =
            if (joinBlock == null || joinBlock !in day.blocks.indices) {
                day.blocks + PlanBlock(listOf(lift))
            } else {
                day.blocks.mapIndexed { i, b -> if (i == joinBlock) b.copy(lifts = b.lifts + lift) else b }
            }
        return checked(plan.copy(exercises = exercises, days = plan.days.map { if (it.id == dayId) it.copy(blocks = blocks) else it }))
    }

    /**
     * Remove a lift from a day. An exercise no longer on any day leaves the plan (it moves to
     * Past lifts; its history stays). A day can't be left empty.
     */
    fun removeLift(plan: LiftPlan, dayId: String, exerciseId: String): Result {
        val day = plan.day(dayId) ?: return Refused(listOf("That day isn't in the plan."))
        if (day.lifts.size <= 1) return Refused(listOf("${day.name} needs at least one lift."))
        val blocks = day.blocks.map { b -> b.copy(lifts = b.lifts.filter { it.exercise != exerciseId }) }.filter { it.lifts.isNotEmpty() }
        val days = plan.days.map { if (it.id == dayId) it.copy(blocks = blocks) else it }
        val stillUsed = days.any { d -> d.lifts.any { it.exercise == exerciseId } }
        val exercises = if (stillUsed) plan.exercises else plan.exercises.filter { it.id != exerciseId }
        return checked(plan.copy(exercises = exercises, days = days))
    }

    /** Move a lift up (-1) or down (+1) within its block. */
    fun moveLift(plan: LiftPlan, dayId: String, exerciseId: String, dir: Int): Result =
        editDay(plan, dayId) { d ->
            d.copy(
                blocks =
                    d.blocks.map { b ->
                        val i = b.lifts.indexOfFirst { it.exercise == exerciseId }
                        val j = i + dir
                        if (i < 0 || j !in b.lifts.indices) b else b.copy(lifts = b.lifts.swap(i, j))
                    },
            )
        }

    /** Move a block up (-1) or down (+1) within its day. */
    fun moveBlock(plan: LiftPlan, dayId: String, blockIndex: Int, dir: Int): Result =
        editDay(plan, dayId) { d ->
            val j = blockIndex + dir
            if (blockIndex !in d.blocks.indices || j !in d.blocks.indices) d else d.copy(blocks = d.blocks.swap(blockIndex, j))
        }

    /** Take a lift out of its superset into a block of its own, right after it. */
    fun splitLift(plan: LiftPlan, dayId: String, exerciseId: String): Result =
        editDay(plan, dayId) { d ->
            val bi = d.blocks.indexOfFirst { b -> b.lifts.any { it.exercise == exerciseId } }
            if (bi < 0 || d.blocks[bi].lifts.size < 2) return@editDay d
            val b = d.blocks[bi]
            val lift = b.lifts.first { it.exercise == exerciseId }
            val rest = b.copy(lifts = b.lifts - lift)
            d.copy(blocks = d.blocks.take(bi) + rest + PlanBlock(listOf(lift)) + d.blocks.drop(bi + 1))
        }

    /** Join a lift's block onto the block above it (makes a superset, tri-set or circuit). */
    fun joinBlockAbove(plan: LiftPlan, dayId: String, blockIndex: Int): Result =
        editDay(plan, dayId) { d ->
            if (blockIndex <= 0 || blockIndex !in d.blocks.indices) return@editDay d
            val merged = d.blocks[blockIndex - 1].copy(lifts = d.blocks[blockIndex - 1].lifts + d.blocks[blockIndex].lifts)
            d.copy(blocks = d.blocks.take(blockIndex - 1) + merged + d.blocks.drop(blockIndex + 1))
        }

    private fun editDay(plan: LiftPlan, dayId: String, f: (PlanDay) -> PlanDay): Result {
        if (plan.day(dayId) == null) return Refused(listOf("That day isn't in the plan."))
        return checked(plan.copy(days = plan.days.map { if (it.id == dayId) f(it) else it }))
    }

    /** Every edit goes through the same validator as an import. */
    private fun checked(plan: LiftPlan, edited: Map<String, Set<String>> = emptyMap()): Result {
        val r = PlanValidator.validateJson(PlanValidator.encode(plan))
        return if (r.ok) {
            Ok(r.plan!!, edited)
        } else {
            Refused(
                r.errors.map {
                    it.message.replaceFirstChar { c -> c.uppercase() } + " (" +
                        it.path +
                        ")"
                },
            )
        }
    }

    private fun PlanDay.mapLifts(f: (PlanLift) -> PlanLift) = copy(blocks = blocks.map { b -> b.copy(lifts = b.lifts.map(f)) })

    private fun <T> List<T>.swap(i: Int, j: Int): List<T> =
        toMutableList().also {
            val t = it[i]
            it[i] = it[j]
            it[j] = t
        }
}

/**
 * Hand-edited fields on the next import (SPEC 8 screen 7): where a new plan disagrees with a
 * value the user set by hand, offer "keep mine" or "take the new plan's".
 */
object UserEdits {
    data class Conflict(val exerciseId: String, val field: String, val label: String, val mine: String, val theirs: String)

    fun conflicts(current: LiftPlan, incoming: LiftPlan, edited: Map<String, Set<String>>): List<Conflict> {
        val out = mutableListOf<Conflict>()
        for ((id, fields) in edited) {
            val a = current.exercise(id) ?: continue
            val b = incoming.exercise(id) ?: continue
            for (f in fields.sorted()) {
                val mine = value(current, a, f) ?: continue
                val theirs = value(incoming, b, f) ?: continue
                if (mine != theirs) out += Conflict(id, f, label(current, b.name, f), mine, theirs)
            }
        }
        return out
    }

    /** The incoming plan with the user's value put back for each field in [keepMine]. */
    fun keepMine(current: LiftPlan, incoming: LiftPlan, keepMine: List<Conflict>): LiftPlan =
        keepMine.fold(incoming) { p, c ->
            val mine = current.exercise(c.exerciseId)!!
            if (!c.field.contains('.')) {
                p.copy(
                    exercises =
                        p.exercises.map { e ->
                            if (e.id != c.exerciseId) {
                                e
                            } else {
                                when (c.field) {
                                    "name" -> e.copy(name = mine.name)
                                    "load" -> e.copy(load = mine.load)
                                    "increment_kg" -> e.copy(incrementKg = mine.incrementKg)
                                    "bar_kg" -> e.copy(barKg = mine.barKg)
                                    else -> e
                                }
                            }
                        },
                )
            } else {
                val (dayId, f) = c.field.split('.', limit = 2)
                val my = current.day(dayId)?.lifts?.firstOrNull { it.exercise == c.exerciseId } ?: return@fold p
                p.copy(
                    days =
                        p.days.map { d ->
                            if (d.id != dayId) {
                                d
                            } else {
                                d.copy(
                                    blocks =
                                        d.blocks.map { b ->
                                            b.copy(
                                                lifts =
                                                    b.lifts.map { l ->
                                                        if (l.exercise != c.exerciseId) {
                                                            l
                                                        } else {
                                                            when (f) {
                                                                "sets" -> l.copy(sets = my.sets)
                                                                "reps" -> l.copy(reps = my.reps)
                                                                "rir" -> l.copy(rir = my.rir)
                                                                "rest_after_sec" -> l.copy(restAfterSec = my.restAfterSec)
                                                                "warmup" -> l.copy(warmup = my.warmup)
                                                                "technique" -> l.copy(technique = my.technique)
                                                                "cue" -> l.copy(cue = my.cue)
                                                                else -> l
                                                            }
                                                        }
                                                    },
                                            )
                                        },
                                )
                            }
                        },
                )
            }
        }

    private fun value(plan: LiftPlan, e: ExerciseDef, field: String): String? {
        if (!field.contains('.')) {
            return when (field) {
                "name" -> e.name
                "load" -> e.load.name.lowercase()
                "increment_kg" -> "${e.incrementKg} kg"
                "bar_kg" -> "${e.barKg ?: 0} kg"
                else -> null
            }
        }
        val (dayId, f) = field.split('.', limit = 2)
        val l = plan.day(dayId)?.lifts?.firstOrNull { it.exercise == e.id } ?: return null
        return when (f) {
            "sets" -> "${l.sets}"
            "reps" -> "${l.repMin}–${l.repMax}"
            "rir" -> l.rirRange.display
            "rest_after_sec" -> "${l.restAfterSec} s"
            "warmup" -> l.warmup.name.lowercase()
            "technique" -> l.technique.name.lowercase()
            "cue" -> l.cue ?: "(none)"
            else -> null
        }
    }

    private fun label(plan: LiftPlan, name: String, field: String): String {
        if (!field.contains('.')) {
            return "$name · " +
                when (field) {
                    "increment_kg" -> "weight jump"
                    "bar_kg" -> "bar weight"
                    "load" -> "weight means"
                    else -> field
                }
        }
        val (dayId, f) = field.split('.', limit = 2)
        val what =
            when (f) {
                "rest_after_sec" -> "rest"
                "rir" -> "RIR"
                "warmup" -> "warm-up"
                else -> f
            }
        return "$name · $what on ${plan.day(dayId)?.name ?: "Day $dayId"}"
    }
}
