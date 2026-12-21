package io.github.m3rcury02.liftlog.data

import io.github.m3rcury02.liftlog.backup.BackupExercise
import io.github.m3rcury02.liftlog.engine.LoggedSet
import io.github.m3rcury02.liftlog.engine.SessionLog
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.plan.Load
import kotlinx.datetime.LocalDate
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

internal object Mappers {
    private val strings = ListSerializer(String.serializer())
    private val edits = MapSerializer(String.serializer(), strings)

    fun loadName(l: Load): String =
        when (l) {
            Load.TOTAL -> "total"
            Load.PER_DUMBBELL -> "per_dumbbell"
            Load.BODYWEIGHT_PLUS -> "bodyweight_plus"
            Load.ASSISTED -> "assisted"
        }

    fun load(s: String): Load =
        when (s) {
            "per_dumbbell" -> Load.PER_DUMBBELL
            "bodyweight_plus" -> Load.BODYWEIGHT_PLUS
            "assisted" -> Load.ASSISTED
            else -> Load.TOTAL
        }

    fun encodeList(l: List<String>): String = Json.encodeToString(strings, l)

    fun decodeList(s: String): List<String> = runCatching { Json.decodeFromString(strings, s) }.getOrDefault(emptyList())

    /** Hand edits: exercise id → fields. */
    fun encodeEdits(m: Map<String, Set<String>>): String =
        Json.encodeToString(edits, m.filterValues { it.isNotEmpty() }.toSortedMap().mapValues { it.value.sorted() })

    fun decodeEdits(s: String): Map<String, Set<String>> =
        runCatching { Json.decodeFromString(edits, s) }.getOrDefault(emptyMap()).mapValues { it.value.toSet() }

    fun entity(e: ExerciseDef, archived: Boolean) =
        ExerciseEntity(
            id = e.id,
            name = e.name,
            load = loadName(e.load),
            incrementKg = e.incrementKg,
            barKg = e.barKg,
            unilateral = e.unilateral,
            swaps = encodeList(e.swaps),
            archived = archived,
        )

    fun entity(e: BackupExercise, archived: Boolean) =
        ExerciseEntity(
            id = e.id,
            name = e.name,
            load = loadName(e.load),
            incrementKg = e.incrementKg,
            barKg = e.barKg,
            unilateral = e.unilateral,
            swaps = encodeList(e.swaps),
            archived = archived,
        )

    fun def(e: ExerciseEntity) = ExerciseDef(e.id, e.name, load(e.load), e.incrementKg, e.barKg, e.unilateral, decodeList(e.swaps))

    fun backup(e: ExerciseEntity) =
        BackupExercise(
            e.id,
            e.name,
            load(e.load),
            e.incrementKg,
            e.barKg,
            e.unilateral,
            decodeList(e.swaps),
            e.archived,
        )

    /** Set rows → one [SessionLog] per exercise per session, oldest first. */
    fun sessions(rows: List<SetRow>): List<SessionLog> =
        rows
            .groupBy { it.sessionId to it.exerciseId }
            .map { (_, sets) ->
                val sorted = sets.sortedBy { it.setIndex }
                val f = sorted.first()
                SessionLog(
                    exerciseId = f.exerciseId,
                    date = LocalDate.parse(f.date),
                    dayId = f.dayId,
                    sets = sorted.map { LoggedSet(it.weightKg, it.reps, it.rir) },
                    t = sorted.maxOf { it.loggedAt },
                    planId = f.planId,
                )
            }
            .sortedWith(compareBy<SessionLog> { it.date }.thenBy { it.t })
}
