package io.github.m3rcury02.liftlog.data

import androidx.room.withTransaction
import io.github.m3rcury02.liftlog.engine.ProgramSettings
import io.github.m3rcury02.liftlog.engine.SessionLog
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.PlanValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

/** One of the lifter's plans, as it is now (DECISIONS P72). */
data class SavedPlan(
    val id: Long,
    /** Epoch ms when it was added. The same on every phone, so backups use it to name the plan. */
    val createdAt: Long,
    /** The plan in use. */
    val active: Boolean,
    /** Taken off the list, but kept. */
    val removed: Boolean,
    val settings: ProgramSettings,
    /** Fields changed by hand, per exercise (SPEC 8.7, DECISIONS P9). */
    val handEdits: Map<String, Set<String>>,
    val plan: LiftPlan,
    val versionId: Long,
    val importedAt: Long,
    val source: String,
)

/**
 * Writing plans, shared by [PlanRepository] and [BackupRepository]. Call it inside a transaction.
 * Nothing here deletes a plan, a version or a log.
 */
internal class PlanStore(private val db: LiftLogDatabase) {
    suspend fun all(): List<SavedPlan> = db.plans().saved().mapNotNull(::decode)

    fun decode(r: SavedPlanRow): SavedPlan? =
        PlanValidator.validateJson(r.json).plan?.let {
            SavedPlan(
                id = r.saved.id,
                createdAt = r.saved.createdAt,
                active = r.saved.isActive,
                removed = r.saved.removed,
                settings = settings(r.saved.blockStart, r.saved.earlyDeloadWeek),
                handEdits = Mappers.decodeEdits(r.saved.handEdits),
                plan = it,
                versionId = r.versionId,
                importedAt = r.importedAt,
                source = r.source,
            )
        }

    /**
     * Save a plan next to the others, and put it in use if [use] or if it's the first. The first
     * plan takes over what was there before it: the history, and the cycle dates unless
     * [settings] brings its own.
     */
    suspend fun add(
        plan: LiftPlan,
        source: String,
        now: Long,
        use: Boolean,
        createdAt: Long = now,
        settings: ProgramSettings? = null,
        removed: Boolean = false,
        handEdits: Map<String, Set<String>> = emptyMap(),
    ): Long {
        val first = db.plans().savedCount() == 0
        val dates = settings ?: if (first) toProgram(db.settings().get()) else ProgramSettings()
        var stamp = createdAt
        while (db.plans().createdAt(stamp) > 0) stamp++
        val planId =
            db.plans().insertSaved(
                SavedPlanEntity(
                    createdAt = stamp,
                    isActive = false,
                    removed = removed,
                    blockStart = dates.blockStart?.toString(),
                    earlyDeloadWeek = dates.earlyDeloadWeek?.toString(),
                    handEdits = Mappers.encodeEdits(handEdits),
                ),
            )
        addVersion(planId, plan, source, now)
        if (first) db.log().giveSessionsTo(planId)
        if (use || first) activate(planId) else syncExercises()
        return planId
    }

    /** A new current version of a plan. Returns the version's id. */
    suspend fun addVersion(planId: Long, plan: LiftPlan, source: String, now: Long): Long {
        val v =
            PlanVersionEntity(
                planId = planId,
                importedAt = now,
                name = plan.name,
                json = PlanValidator.encode(plan),
                isCurrent = false,
                source = source,
            )
        return db.plans().insert(v).also { db.plans().makeCurrent(it, planId) }
    }

    suspend fun activate(planId: Long) {
        db.plans().activate(planId)
        db.plans().savedPlan(planId)?.takeIf { it.removed }?.let { db.plans().updateSaved(it.copy(removed = false)) }
        syncExercises()
    }

    /**
     * Bring the exercise table in line with the plans: every lift is there, described as in the
     * plan in use, and only lifts in none of the plans are past lifts. Their history stays.
     */
    suspend fun syncExercises() {
        val plans = all()
        val kept = plans.filterNot { it.removed }.flatMap { p -> p.plan.exercises.map { it.id } }.toSet()
        plans.firstOrNull { it.active }?.let { p -> db.exercises().upsert(p.plan.exercises.map { Mappers.entity(it, archived = false) }) }
        val lifts = plans.flatMap { it.plan.exercises }.distinctBy { it.id }
        db.exercises().insertIfNew(lifts.map { Mappers.entity(it, archived = it.id !in kept) })
        db.exercises().upsert(db.exercises().all().filter { it.archived == (it.id in kept) }.map { it.copy(archived = it.id !in kept) })
    }

    companion object {
        fun toProgram(e: SettingsEntity?) = settings(e?.blockStart, e?.earlyDeloadWeek)

        fun settings(blockStart: String?, earlyDeloadWeek: String?) =
            ProgramSettings(
                blockStart = blockStart?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                earlyDeloadWeek = earlyDeloadWeek?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            )
    }
}

/** Plans and their versions (SPEC 4, DECISIONS P72). Accepting a plan never deletes anything. */
class PlanRepository(private val db: LiftLogDatabase, private val safety: SafetyCopies) {
    private val store = PlanStore(db)

    /** Every plan, oldest first, removed ones too. */
    val all: Flow<List<SavedPlan>> = db.plans().observeSaved().map { rows -> rows.mapNotNull(store::decode) }

    /** The plan in use. */
    val current: Flow<SavedPlan?> = all.map { l -> l.firstOrNull { it.active } }

    /** The versions of the plan in use, newest first. */
    val versions: Flow<List<PlanVersionEntity>> = db.plans().observeVersions()

    val exercises: Flow<List<ExerciseEntity>> = db.exercises().observeAll()

    suspend fun allNow(): List<SavedPlan> = store.all()

    suspend fun currentPlan(): SavedPlan? = allNow().firstOrNull { it.active }

    suspend fun version(id: Long): LiftPlan? = db.plans().get(id)?.let { PlanValidator.validateJson(it.json).plan }

    /**
     * Save [plan] as a new version of the plan in use, or as the first plan. Lifts that end up in
     * none of the plans move to Past lifts; their history stays. [handEdits] are the hand-edited
     * fields from now on; null keeps them as they are.
     */
    suspend fun accept(plan: LiftPlan, source: String, now: Long, handEdits: Map<String, Set<String>>? = null): Long {
        safety.write("before-plan")
        return db.withTransaction {
            val active = db.plans().active()
            if (active == null) {
                val id = store.add(plan, source, now, use = true, handEdits = handEdits.orEmpty())
                return@withTransaction store.all().first { it.id == id }.versionId
            }
            if (handEdits != null) db.plans().updateSaved(active.copy(handEdits = Mappers.encodeEdits(handEdits)))
            store.addVersion(active.id, plan, source, now).also { store.syncExercises() }
        }
    }

    /** Save a plan next to the others. Returns the plan's id. */
    suspend fun addPlan(plan: LiftPlan, source: String, now: Long, use: Boolean, settings: ProgramSettings? = null): Long {
        safety.write("before-plan")
        return db.withTransaction { store.add(plan, source, now, use, settings = settings) }
    }

    /** Put another plan in use. [startCycle]: its training cycle starts on that Monday; null keeps its dates. */
    suspend fun switchTo(planId: Long, startCycle: LocalDate? = null) =
        db.withTransaction {
            val p = db.plans().savedPlan(planId) ?: return@withTransaction
            if (startCycle != null) db.plans().updateSaved(p.copy(blockStart = startCycle.toString(), earlyDeloadWeek = null))
            store.activate(planId)
        }

    /** Take a plan off the list, or put it back. The plan in use can't be taken off. */
    suspend fun setRemoved(planId: Long, removed: Boolean) =
        db.withTransaction {
            val p = db.plans().savedPlan(planId) ?: return@withTransaction
            if (p.isActive) return@withTransaction
            db.plans().updateSaved(p.copy(removed = removed))
            store.syncExercises()
        }

    /** Give any of the plans another name. */
    suspend fun rename(planId: Long, plan: LiftPlan, now: Long) =
        db.withTransaction {
            store.addVersion(planId, plan, "rename", now)
            store.syncExercises()
        }

    /** Fields the user changed by hand in the plan in use, per exercise (SPEC 8.7, DECISIONS P9). */
    suspend fun userEdited(): Map<String, Set<String>> = db.plans().active()?.let { Mappers.decodeEdits(it.handEdits) }.orEmpty()

    /** Save a hand edit as a new version, remembering which fields were changed by hand. */
    suspend fun saveEdit(plan: LiftPlan, edited: Map<String, Set<String>>, now: Long): Long {
        val before = userEdited()
        return accept(plan, "edit", now, (before.keys + edited.keys).associateWith { before[it].orEmpty() + edited[it].orEmpty() })
    }

    /**
     * Accept an import, resolving hand edits: [userEdited] is what the flags should be afterwards
     * (fields where the new plan's value was taken are dropped).
     */
    suspend fun acceptImport(plan: LiftPlan, now: Long, userEdited: Map<String, Set<String>>): Long =
        accept(plan, "import", now, userEdited)

    /** Make an old version current again (as a new version, so history of versions is kept). */
    suspend fun restore(versionId: Long, now: Long): Long? {
        val plan = version(versionId) ?: return null
        return accept(plan, "restore", now)
    }
}

/**
 * Logging and history (SPEC 5: session, set_entry). A session belongs to the plan it's done under;
 * where a function takes a `planId`, null means the plan in use.
 */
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
        planId: Long? = null,
    ) = db.withTransaction {
        val sessionId = sessionFor(date, dayId, planId ?: activePlan(), planVersionId, now)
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
    suspend fun replaceEntry(
        exerciseId: String,
        date: LocalDate,
        dayId: String,
        sets: List<Triple<Double, Int, Int?>>,
        now: Long,
        planId: Long? = null,
    ) =
        db.withTransaction {
            val s = db.log().session(date.toString(), dayId, planId ?: activePlan()) ?: return@withTransaction
            val old = db.log().sets(s.id, exerciseId)
            val t = old.maxOfOrNull { it.loggedAt } ?: now
            db.log().deleteSets(s.id, exerciseId)
            db.log().insertSets(
                sets.mapIndexed { i, (w, r, q) -> SetEntryEntity(0, s.id, exerciseId, i, w, r, q, old.getOrNull(i)?.loggedAt ?: t) },
            )
            db.log().deleteSessionIfEmpty(s.id)
        }

    /** Delete one exercise's entry from one session (user action in History). */
    suspend fun deleteEntry(exerciseId: String, date: LocalDate, dayId: String, planId: Long? = null) =
        db.withTransaction {
            val s = db.log().session(date.toString(), dayId, planId ?: activePlan()) ?: return@withTransaction
            db.log().deleteSets(s.id, exerciseId)
            db.log().deleteSessionIfEmpty(s.id)
        }

    private suspend fun activePlan(): Long? = db.plans().active()?.id

    private suspend fun sessionFor(date: LocalDate, dayId: String, planId: Long?, planVersionId: Long?, now: Long): Long =
        db.log().session(date.toString(), dayId, planId)?.id
            ?: db.log().insertSession(
                SessionEntity(date = date.toString(), dayId = dayId, planVersionId = planVersionId, startedAt = now, planId = planId),
            )
}

/** Block start and early deload of the plan in use (SPEC 5: settings; one set per plan, P72). */
class SettingsRepository(private val db: LiftLogDatabase) {
    suspend fun now(): ProgramSettings =
        db.plans().active()?.let { PlanStore.settings(it.blockStart, it.earlyDeloadWeek) } ?: PlanStore.toProgram(db.settings().get())

    suspend fun save(s: ProgramSettings) =
        db.withTransaction {
            val start = s.blockStart?.toString()
            val deload = s.earlyDeloadWeek?.toString()
            val active = db.plans().active()
            if (active != null) {
                db.plans().updateSaved(active.copy(blockStart = start, earlyDeloadWeek = deload))
            } else {
                db.settings().upsert(SettingsEntity(blockStart = start, earlyDeloadWeek = deload))
            }
        }
}
