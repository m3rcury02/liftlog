package io.github.m3rcury02.liftlog.backup

/**
 * What importing a backup would do (SPEC 5.1, DECISIONS D4, P12). Pure: the app shows this as
 * the import preview, then applies it in one transaction. Nothing on the phone is ever
 * overwritten or deleted.
 */
data class BackupMergePlan(
    /** Exercises the phone doesn't know yet. */
    val newExercises: List<BackupExercise>,
    /** Log entries to add. */
    val addEntries: List<BackupLogEntry>,
    /** Entries already on the phone with exactly the same sets: skipped. */
    val duplicates: Int,
    /** Same exercise and date on both, different sets: the phone's version is kept. */
    val clashes: List<Clash>,
    /** The phone has no plan yet, so the backup's plan becomes the first version. */
    val adoptPlan: Boolean,
    /** The phone is empty, so the backup's block settings are used. */
    val adoptSettings: Boolean,
    /** The backup has a plan the phone could import through the normal diff. */
    val offersPlan: Boolean,
    /** Saved plans the phone doesn't have: added to its list, not put in use (DECISIONS P74). */
    val newPlans: List<BackupPlan> = emptyList(),
) {
    data class Clash(val exerciseId: String, val exerciseName: String, val date: String)

    val setsToAdd: Int get() = addEntries.sumOf { it.sets.size }

    val nothingToAdd: Boolean get() = newExercises.isEmpty() && addEntries.isEmpty() && !adoptPlan && newPlans.isEmpty()

    /** What the phone already has, as far as merging needs to know. */
    data class Existing(
        val exerciseIds: Set<String>,
        val hasPlan: Boolean,
        val hasAnyData: Boolean,
        /** (exercise id, date) → its entries on the phone. More than one: done in two workouts that day. */
        val entries: Map<Pair<String, String>, List<List<BackupSet>>>,
        /** The phone's saved plans, removed ones too ([BackupPlan.id]). */
        val planIds: Set<Long> = emptySet(),
    )

    companion object {
        fun of(backup: Backup, existing: Existing): BackupMergePlan {
            val names = backup.exercises.associate { it.id to it.name }
            val add = mutableListOf<BackupLogEntry>()
            val clashes = mutableListOf<Clash>()
            var dupes = 0
            // Within the file, the same lift can be there twice on one date: in two workouts.
            val taken = mutableMapOf<List<Any?>, List<BackupSet>>()
            for (e in backup.log) {
                val workout = listOf(e.exercise, e.date, e.day, e.plan)
                val mine = existing.entries[e.exercise to e.date] ?: listOfNotNull(taken[workout])
                when {
                    mine.isEmpty() -> {
                        add += e
                        taken[workout] = e.sets
                    }
                    mine.any { sameSets(it, e.sets) } -> dupes++
                    else -> clashes += Clash(e.exercise, names[e.exercise] ?: e.exercise, e.date)
                }
            }
            // A plan with an id is added as it is. One without (an older backup) could be a version of
            // a plan already here, so it's offered for review instead.
            val inUse =
                backup.plan?.takeIf { existing.hasPlan }?.let { p -> backup.planId?.let { BackupPlan(it, backup.settings, plan = p) } }
            val newPlans = (listOfNotNull(inUse) + backup.otherPlans).filter { it.id !in existing.planIds }
            return BackupMergePlan(
                newExercises = backup.exercises.filter { it.id !in existing.exerciseIds },
                addEntries = add,
                duplicates = dupes,
                clashes = clashes,
                adoptPlan = !existing.hasPlan && backup.plan != null,
                adoptSettings = !existing.hasAnyData,
                offersPlan = existing.hasPlan && backup.plan != null && newPlans.none { it.id == backup.planId },
                newPlans = newPlans,
            )
        }

        /** Exact duplicate: same weight, reps and RIR on every set, in order. */
        fun sameSets(a: List<BackupSet>, b: List<BackupSet>): Boolean =
            a.size == b.size && a.zip(b).all { (x, y) -> x.weightKg == y.weightKg && x.reps == y.reps && x.rir == y.rir }
    }
}
