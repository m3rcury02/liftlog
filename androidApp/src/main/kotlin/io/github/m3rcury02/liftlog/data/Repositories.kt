package io.github.m3rcury02.liftlog.data

import androidx.room.withTransaction
import io.github.m3rcury02.liftlog.engine.ProgramSettings
import io.github.m3rcury02.liftlog.engine.SessionLog
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.PlanValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

/** The current plan and the version it came from. */
data class CurrentPlan(val versionId: Long, val plan: LiftPlan, val importedAt: Long, val source: String)

/** Plans and their versions (SPEC 4). Accepting a plan never deletes anything. */
class PlanRepository(private val db: LiftLogDatabase, private val safety: SafetyCopies) {
    val current: Flow<CurrentPlan?> = db.plans().observeCurrent().map { it?.let(::decode) }

    val versions: Flow<List<PlanVersionEntity>> = db.plans().observeAll()

    val exercises: Flow<List<ExerciseEntity>> = db.exercises().observeAll()

    suspend fun currentPlan(): CurrentPlan? = db.plans().current()?.let(::decode)

    suspend fun version(id: Long): LiftPlan? = db.plans().get(id)?.let(::decode)?.plan

    private fun decode(v: PlanVersionEntity): CurrentPlan? =
        PlanValidator.validateJson(v.json).plan?.let { CurrentPlan(v.id, it, v.importedAt, v.source) }

    /**
     * Make [plan] the current plan as a new version. Exercises in it are added or updated (and
     * un-archived); exercises not in it move to Past lifts. Their history stays.
     * [userEdited] maps exercise id → JSON list of hand-edited fields to store (SPEC 8.7).
     */
    suspend fun accept(plan: LiftPlan, source: String, now: Long, userEdited: Map<String, String> = emptyMap()): Long {
        safety.write("before-plan")
        return db.withTransaction {
            val existing = db.exercises().all().associateBy { it.id }
            db.exercises().upsert(
                plan.exercises.map { e ->
                    Mappers.entity(e, archived = false, userEdited = userEdited[e.id] ?: existing[e.id]?.userEditedFields ?: "[]")
                },
            )
            db.exercises().archiveAllExcept(plan.exercises.map { it.id })
            val id =
                db.plans().insert(
                    PlanVersionEntity(
                        importedAt = now,
                        name = plan.name,
                        json = PlanValidator.encode(plan),
                        isCurrent = false,
                        source = source,
                    ),
                )
            db.plans().makeCurrent(id)
            id
        }
    }

    /** Fields the user changed by hand, per exercise (SPEC 8.7, DECISIONS P9). */
    suspend fun userEdited(): Map<String, Set<String>> =
        db.exercises().all().associate { it.id to Mappers.decodeList(it.userEditedFields).toSet() }.filterValues { it.isNotEmpty() }

    /** Save a hand edit as a new version, remembering which fields were changed by hand. */
    suspend fun saveEdit(plan: LiftPlan, edited: Map<String, Set<String>>, now: Long): Long {
        val before = userEdited()
        val merged =
            (before.keys + edited.keys).associateWith { id ->
                Mappers.encodeList(((before[id] ?: emptySet()) + (edited[id] ?: emptySet())).sorted())
            }
        return accept(plan, "edit", now, merged)
    }

    /**
     * Accept an import, resolving hand edits: [userEdited] is what the flags should be afterwards
     * (fields where the new plan's value was taken are dropped).
     */
    suspend fun acceptImport(plan: LiftPlan, now: Long, userEdited: Map<String, Set<String>>): Long {
        val all = db.exercises().all().map { it.id }.toSet() + plan.exercises.map { it.id }
        return accept(plan, "import", now, all.associateWith { Mappers.encodeList((userEdited[it] ?: emptySet()).sorted()) })
    }

    /** Make an old version current again (as a new version, so history of versions is kept). */
    suspend fun restore(versionId: Long, now: Long): Long? {
        val plan = version(versionId) ?: return null
        return accept(plan, "restore", now)
    }
}

/** Logging and history (SPEC 5: session, set_entry). */
class LogRepository(private val db: LiftLogDatabase) {
    /** Every session of every exercise, oldest first. */
    val history: Flow<List<SessionLog>> = db.log().observeRows().map(Mappers::sessions)

    suspend fun historyNow(): List<SessionLog> = Mappers.sessions(db.log().rows())

    /**
     * Save one set. A new set gets [now] as its time; correcting a saved set keeps its time, so a
     * correction doesn't count as the most recent set (prototype keepT).
     */
    suspend fun saveSet(
        exerciseId: String,
        date: LocalDate,
        dayId: String,
        setIndex: Int,
        weightKg: Double,
        reps: Int,
        rir: Int?,
        now: Long,
        planVersionId: Long?,
    ) = db.withTransaction {
        val sessionId = sessionFor(date, dayId, planVersionId, now)
        val existing = db.log().sets(sessionId, exerciseId).firstOrNull { it.setIndex == setIndex }
        db.log().upsertSet(
            SetEntryEntity(
                id = existing?.id ?: 0,
                sessionId = sessionId,
                exerciseId = exerciseId,
                setIndex = setIndex,
                weightKg = weightKg,
                reps = reps,
                rir = rir,
                loggedAt = existing?.loggedAt ?: now,
            ),
        )
    }

    /** Replace a whole entry's sets (history edit). */
    suspend fun replaceEntry(exerciseId: String, date: LocalDate, dayId: String, sets: List<Triple<Double, Int, Int?>>, now: Long) =
        db.withTransaction {
            val s = db.log().session(date.toString(), dayId) ?: return@withTransaction
            val old = db.log().sets(s.id, exerciseId)
            val t = old.maxOfOrNull { it.loggedAt } ?: now
            db.log().deleteSets(s.id, exerciseId)
            db.log().insertSets(
                sets.mapIndexed { i, (w, r, q) ->
                    SetEntryEntity(
                        0,
                        s.id,
                        exerciseId,
                        i,
                        w,
                        r,
                        q,
                        old.getOrNull(i)?.loggedAt ?: t,
                    )
                },
            )
            db.log().deleteSessionIfEmpty(s.id)
        }

    /** Delete one exercise's entry from one session (user action in History). */
    suspend fun deleteEntry(exerciseId: String, date: LocalDate, dayId: String) =
        db.withTransaction {
            val s = db.log().session(date.toString(), dayId) ?: return@withTransaction
            db.log().deleteSets(s.id, exerciseId)
            db.log().deleteSessionIfEmpty(s.id)
        }

    private suspend fun sessionFor(date: LocalDate, dayId: String, planVersionId: Long?, now: Long): Long =
        db.log().session(date.toString(), dayId)?.id
            ?: db.log().insertSession(SessionEntity(date = date.toString(), dayId = dayId, planVersionId = planVersionId, startedAt = now))
}

/** Block start and early deload (SPEC 5: settings). */
class SettingsRepository(private val db: LiftLogDatabase) {
    val settings: Flow<ProgramSettings> = db.settings().observe().map(::toProgram)

    suspend fun now(): ProgramSettings = toProgram(db.settings().get())

    suspend fun save(s: ProgramSettings) {
        db.settings().upsert(SettingsEntity(blockStart = s.blockStart?.toString(), earlyDeloadWeek = s.earlyDeloadWeek?.toString()))
    }

    private fun toProgram(e: SettingsEntity?) =
        ProgramSettings(
            blockStart = e?.blockStart?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            earlyDeloadWeek = e?.earlyDeloadWeek?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        )
}
