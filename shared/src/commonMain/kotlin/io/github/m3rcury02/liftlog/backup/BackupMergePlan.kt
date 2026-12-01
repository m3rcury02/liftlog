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
) {
    data class Clash(val exerciseId: String, val exerciseName: String, val date: String)

    val setsToAdd: Int get() = addEntries.sumOf { it.sets.size }

    val nothingToAdd: Boolean get() = newExercises.isEmpty() && addEntries.isEmpty() && !adoptPlan

    /** What the phone already has, as far as merging needs to know. */
    data class Existing(
        val exerciseIds: Set<String>,
        val hasPlan: Boolean,
        val hasAnyData: Boolean,
        /** (exercise id, date) → that entry's sets on the phone. */
        val entries: Map<Pair<String, String>, List<BackupSet>>,
    )

    companion object {
        fun of(backup: Backup, existing: Existing): BackupMergePlan {
            val names = backup.exercises.associate { it.id to it.name }
            val add = mutableListOf<BackupLogEntry>()
            val clashes = mutableListOf<Clash>()
            var dupes = 0
            val seen = existing.entries.toMutableMap()
            for (e in backup.log) {
                val key = e.exercise to e.date
                val mine = seen[key]
                when {
                    mine == null -> {
                        add += e
                        seen[key] = e.sets
                    }
                    sameSets(mine, e.sets) -> dupes++
                    else -> clashes += Clash(e.exercise, names[e.exercise] ?: e.exercise, e.date)
                }
            }
            return BackupMergePlan(
                newExercises = backup.exercises.filter { it.id !in existing.exerciseIds },
                addEntries = add,
                duplicates = dupes,
                clashes = clashes,
                adoptPlan = !existing.hasPlan && backup.plan != null,
                adoptSettings = !existing.hasAnyData,
                offersPlan = existing.hasPlan && backup.plan != null,
            )
        }

        /** Exact duplicate: same weight, reps and RIR on every set, in order. */
        fun sameSets(a: List<BackupSet>, b: List<BackupSet>): Boolean =
            a.size == b.size && a.zip(b).all { (x, y) -> x.weightKg == y.weightKg && x.reps == y.reps && x.rir == y.rir }
    }
}
