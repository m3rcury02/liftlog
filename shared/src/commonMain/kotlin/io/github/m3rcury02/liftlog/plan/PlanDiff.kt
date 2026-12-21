package io.github.m3rcury02.liftlog.plan

/**
 * Compares a new plan with what the app already knows (SPEC 4). History belongs to the
 * exercise id, so this is what decides whether a lift keeps its history.
 */
data class PlanDiff(
    val kept: List<Kept>,
    val new: List<New>,
    val retired: List<Retired>,
) {
    /** Same id in old and new. */
    data class Kept(
        val id: String,
        val oldName: String,
        val newName: String,
        /** Was retired (in Past lifts) and is back in the plan (DECISIONS P7). */
        val returning: Boolean,
        /** Moved to another day or slot, e.g. "Day A 2a → Day B 1". */
        val moves: List<String>,
        /** Changed prescription, e.g. "Day A: sets 3 → 2". */
        val changes: List<String>,
    ) {
        val renamed: Boolean get() = oldName != newName
    }

    data class New(val id: String, val name: String, val possibleDuplicates: List<Known>)

    data class Retired(val id: String, val name: String)

    /** Any exercise the app already has. [archived]: a past lift, in none of the lifter's plans. */
    data class Known(val id: String, val name: String, val archived: Boolean, val load: Load? = null)

    val hasChanges: Boolean get() =
        new.isNotEmpty() || retired.isNotEmpty() ||
            kept.any { it.renamed || it.moves.isNotEmpty() || it.changes.isNotEmpty() || it.returning }

    companion object {
        /**
         * [old] is the current plan (null on the first import). [known] is every exercise the app
         * has ever seen, including retired ones and those only in history.
         */
        fun compare(old: LiftPlan?, new: LiftPlan, known: List<Known>): PlanDiff {
            val knownById = known.associateBy { it.id }
            val oldIds = old?.exercises?.map { it.id }?.toSet().orEmpty()
            val oldPlaces = old?.let { placements(it) }.orEmpty()
            val newPlaces = placements(new)

            val kept = mutableListOf<Kept>()
            val added = mutableListOf<New>()
            for (e in new.exercises) {
                val was = old?.exercise(e.id)
                val k = knownById[e.id]
                when {
                    was != null ->
                        kept +=
                            Kept(
                                id = e.id,
                                oldName = was.name,
                                newName = e.name,
                                returning = false,
                                moves = moves(oldPlaces[e.id].orEmpty(), newPlaces[e.id].orEmpty()),
                                changes =
                                    changes(oldPlaces[e.id].orEmpty(), newPlaces[e.id].orEmpty()) +
                                        exerciseChanges(was, e),
                            )
                    k != null ->
                        kept +=
                            Kept(
                                e.id,
                                k.name,
                                e.name,
                                returning = true,
                                moves = emptyList(),
                                // Its history is in the old unit: say so before it's mixed with the new one.
                                changes = if (k.load != null && k.load != e.load) listOf(loadChange(k.load, e.load)) else emptyList(),
                            )
                    else -> added += New(e.id, e.name, emptyList())
                }
            }
            val newIds = new.exercises.map { it.id }.toSet()
            val retired = old?.exercises.orEmpty().filter { it.id !in newIds }.map { Retired(it.id, it.name) }

            // Possible duplicates: a new id whose name matches a kept or retired exercise (DECISIONS P5).
            val candidates =
                buildList {
                    kept.forEach { add(Known(it.id, it.newName, archived = false)) }
                    retired.forEach { add(Known(it.id, it.name, archived = true)) }
                    known.filter { it.id !in newIds && it.id !in oldIds }.forEach { add(it) }
                }.distinctBy { it.id }
            val withDupes =
                added.map { n ->
                    val key = NameMatcher.normalize(n.name)
                    n.copy(
                        possibleDuplicates =
                            candidates.filter {
                                NameMatcher.normalize(it.name) == key &&
                                    key.isNotEmpty()
                            },
                    )
                }
            return PlanDiff(kept, withDupes, retired)
        }

        /** Where each exercise sits: day id → (label like "2a", the lift). */
        private fun placements(plan: LiftPlan): Map<String, List<Placement>> {
            val out = mutableMapOf<String, MutableList<Placement>>()
            for (d in plan.days) {
                d.blocks.forEachIndexed { bi, b ->
                    b.lifts.forEachIndexed { li, l ->
                        val label = blockLabel(bi, li, b.lifts.size)
                        out.getOrPut(l.exercise) { mutableListOf() } += Placement(d.id, d.name, label, l)
                    }
                }
            }
            return out
        }

        private data class Placement(val dayId: String, val dayName: String, val label: String, val lift: PlanLift)

        private fun where(p: Placement) = "${p.dayName} ${p.label}"

        private fun moves(old: List<Placement>, new: List<Placement>): List<String> {
            val o = old.map { it.dayId to it.label }.toSet()
            val n = new.map { it.dayId to it.label }.toSet()
            if (o == n) return emptyList()
            val from = old.joinToString(", ") { where(it) }.ifEmpty { "nowhere" }
            val to = new.joinToString(", ") { where(it) }.ifEmpty { "nowhere" }
            return listOf("$from → $to")
        }

        private fun changes(old: List<Placement>, new: List<Placement>): List<String> {
            val out = mutableListOf<String>()
            for (n in new) {
                val o = old.firstOrNull { it.dayId == n.dayId } ?: continue
                val a = o.lift
                val b = n.lift
                val parts =
                    buildList {
                        if (a.sets != b.sets) add("sets ${a.sets} → ${b.sets}")
                        if (a.reps != b.reps) add("reps ${a.repMin}–${a.repMax} → ${b.repMin}–${b.repMax}")
                        if (a.rir != b.rir) add("RIR ${a.rirRange.display} → ${b.rirRange.display}")
                        if (a.restAfterSec != b.restAfterSec) add("rest ${a.restAfterSec} s → ${b.restAfterSec} s")
                    }
                if (parts.isNotEmpty()) out += "${n.dayName}: ${parts.joinToString(", ")}"
            }
            return out
        }

        private fun exerciseChanges(a: ExerciseDef, b: ExerciseDef): List<String> =
            buildList {
                if (a.load != b.load) add(loadChange(a.load, b.load))
                if (a.incrementKg != b.incrementKg) add("increment ${a.incrementKg} → ${b.incrementKg} kg")
                if (a.barKg != b.barKg) add("bar ${a.barKg ?: 0} → ${b.barKg ?: 0} kg")
            }

        private fun loadChange(a: Load, b: Load) = "weight means ${a.name.lowercase()} → ${b.name.lowercase()}"

        /** SPEC 6.1: "1", "2a", "2b". */
        fun blockLabel(blockIndex: Int, liftIndex: Int, liftsInBlock: Int): String =
            "${blockIndex + 1}" + if (liftsInBlock > 1) "${'a' + liftIndex}" else ""
    }
}

/** Name matching for possible duplicates (SPEC 4, DECISIONS P5). */
object NameMatcher {
    private val ignored = setOf("db", "dumbbell", "dumbbells", "cable")

    fun normalize(name: String): String =
        name.lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .split(' ')
            .filter { it.isNotEmpty() && it !in ignored }
            .joinToString(" ")
}

/** "Treat as the same lift": give a new exercise an existing id (DECISIONS P6). */
object PlanRemap {
    /** Why the remap can't be done, or null if it can. */
    fun blockedReason(plan: LiftPlan, newId: String, oldId: String): String? {
        if (plan.exercise(newId) == null) return "\"$newId\" isn't in this plan."
        if (plan.exercise(oldId) == null) return null
        val clash =
            plan.days.firstOrNull { d ->
                d.lifts.any { it.exercise == newId } &&
                    d.lifts.any { it.exercise == oldId }
            }
        return clash?.let { "Both are on ${it.name}, and a lift can appear only once per day. Keep them separate." }
    }

    fun apply(plan: LiftPlan, newId: String, oldId: String): LiftPlan {
        require(blockedReason(plan, newId, oldId) == null) { blockedReason(plan, newId, oldId)!! }
        val oldAlreadyThere = plan.exercise(oldId) != null
        val exercises =
            if (oldAlreadyThere) {
                plan.exercises.filter { it.id != newId }
            } else {
                plan.exercises.map { if (it.id == newId) it.copy(id = oldId) else it }
            }
        val days =
            plan.days.map { d ->
                d.copy(
                    blocks =
                        d.blocks.map { b ->
                            b.copy(lifts = b.lifts.map { if (it.exercise == newId) it.copy(exercise = oldId) else it })
                        },
                )
            }
        return plan.copy(exercises = exercises, days = days)
    }
}
