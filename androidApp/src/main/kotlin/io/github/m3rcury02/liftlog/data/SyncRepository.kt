package io.github.m3rcury02.liftlog.data

import androidx.room.withTransaction
import io.github.m3rcury02.liftlog.backup.BackupLogEntry
import io.github.m3rcury02.liftlog.backup.BackupSet
import io.github.m3rcury02.liftlog.backup.BackupSettings
import io.github.m3rcury02.liftlog.sync.EntryKey
import io.github.m3rcury02.liftlog.sync.SyncActive
import io.github.m3rcury02.liftlog.sync.SyncCodec
import io.github.m3rcury02.liftlog.sync.SyncDoc
import io.github.m3rcury02.liftlog.sync.SyncEntry
import io.github.m3rcury02.liftlog.sync.SyncExercise
import io.github.m3rcury02.liftlog.sync.SyncMerge
import io.github.m3rcury02.liftlog.sync.SyncPlan
import io.github.m3rcury02.liftlog.sync.SyncRead
import java.io.File

/**
 * Brings the database and the copies in Google Drive together (DECISIONS P87). What changes is
 * decided by [SyncMerge]; this reads the phone's side and writes the outcome, in one transaction.
 * Before anything on the phone is changed or taken out, a safety copy is written.
 *
 * [last] is the note of the last sync: without it nothing breaks, the next sync just counts as
 * this phone's first.
 */
class SyncRepository(private val db: LiftLogDatabase, private val safety: SafetyCopies, private val last: File) {
    private val store = PlanStore(db)

    /** Merge [copies] into the phone. Returns what the copy in Google Drive should now be. */
    suspend fun merge(copies: List<SyncDoc>, now: Long): SyncDoc {
        val before = readLast()
        val doc =
            db.withTransaction {
                val phone = phone()
                val r = SyncMerge.merge(phone, before, copies, now)
                write(phone, r.doc, r.sameAs, r.doubles, now)
                r.doc
            }
        writeLast(doc)
        return doc
    }

    /** Forget the last sync: the next one is with another account, or with an empty one. */
    fun forget() {
        last.delete()
    }

    private fun readLast(): SyncDoc? =
        last.takeIf { it.exists() }?.let { f -> runCatching { (SyncCodec.parse(f.readText()) as? SyncRead.Ok)?.doc }.getOrNull() }

    /** Whole or not at all: a half-written note would be unreadable. */
    private fun writeLast(doc: SyncDoc) {
        last.parentFile?.mkdirs()
        val new = File(last.path + ".new")
        new.writeText(SyncCodec.encode(doc))
        if (!new.renameTo(last)) error("Couldn't save the note of the last sync.")
    }

    /** Everything on the phone. `changed` is when a set was logged or a plan version was saved. */
    internal suspend fun phone(): SyncDoc {
        val plans = store.all()
        val stamps = plans.associate { it.id to it.createdAt }
        return SyncDoc(
            active = plans.firstOrNull { it.active }?.let { SyncActive(it.createdAt, 0) },
            plans =
                plans.map { p ->
                    SyncPlan(
                        id = p.createdAt,
                        // A restored backup can be of any age, so the shared copy's version goes first.
                        changed = if (p.source == "backup") 0 else p.importedAt,
                        settings = dates(p),
                        removed = p.removed,
                        handEdits = p.handEdits.filterValues { it.isNotEmpty() },
                        plan = p.plan,
                    )
                },
            exercises = db.exercises().all().map { SyncExercise(0, Mappers.backup(it).copy(archived = false)) },
            log =
                db.log().rows().groupBy { it.sessionId to it.exerciseId }.map { (_, rows) ->
                    val sets = rows.sortedBy { it.setIndex }
                    val f = sets[0]
                    val t = sets.maxOf { it.loggedAt }
                    val values = sets.map { BackupSet(it.weightKg, it.reps, it.rir) }
                    SyncEntry(t, BackupLogEntry(f.exerciseId, f.date, f.dayId, values, t, f.planId?.let(stamps::getValue)))
                },
        )
    }

    private fun dates(p: SavedPlan) = BackupSettings(p.settings.blockStart?.toString(), p.settings.earlyDeloadWeek?.toString())

    private suspend fun write(phone: SyncDoc, doc: SyncDoc, sameAs: Map<Long, Long>, doubles: Set<EntryKey>, now: Long) {
        val target = doc.log.associateBy { it.key }
        val gone = doc.deleted.map { it.key }.toSet() + doubles
        val changesPlans = doc.plans.any { p -> phone.plans.any { it.id == p.id && it.copy(changed = p.changed) != p } }
        val changesLog = phone.log.any { e -> target[e.key]?.let { it.entry != e.entry } ?: true }
        if (sameAs.isNotEmpty() || changesPlans || changesLog) safety.write("before-sync")

        for ((mine, theirs) in sameAs) {
            store.all().firstOrNull { it.createdAt == mine }?.let { p ->
                db.plans().updateSaved(db.plans().savedPlan(p.id)!!.copy(createdAt = theirs))
            }
        }
        db.exercises().insertIfNew(doc.exercises.map { Mappers.entity(it.exercise, archived = true) })
        for (p in doc.plans) writePlan(p, now)
        writeExercises(doc)
        // Also puts it back on the list, should it have been taken off.
        store.all().firstOrNull { it.createdAt == doc.active?.plan }?.takeIf { !it.active || it.removed }?.let { store.activate(it.id) }
        store.syncExercises()

        // Read again: a first plan took over the history from before it.
        val here = phone().log.associateBy { it.key }
        val planIds = store.all().associate { it.createdAt to it.id }
        for (e in here.values) if (e.key !in target && e.key in gone) removeEntry(e.key, planIds)
        for (e in doc.log) if (here[e.key]?.entry != e.entry) writeEntry(e.entry, planIds)
    }

    private suspend fun writePlan(p: SyncPlan, now: Long) {
        val mine = store.all().firstOrNull { it.createdAt == p.id }
        val settings = PlanStore.settings(p.settings.blockStart, p.settings.earlyDeloadWeek)
        if (mine == null) {
            store.add(p.plan, "sync", now, use = false, createdAt = p.id, settings = settings, removed = p.removed, handEdits = p.handEdits)
            return
        }
        // The version that was there stays, like after any other change to a plan.
        if (mine.plan != p.plan) store.addVersion(mine.id, p.plan, "sync", now)
        val row = db.plans().savedPlan(mine.id)!!
        val new =
            row.copy(
                removed = p.removed,
                blockStart = p.settings.blockStart,
                earlyDeloadWeek = p.settings.earlyDeloadWeek,
                handEdits = Mappers.encodeEdits(p.handEdits),
            )
        if (new != row) db.plans().updateSaved(new)
    }

    private suspend fun writeExercises(doc: SyncDoc) {
        val here = db.exercises().all().associateBy { it.id }
        db.exercises().upsert(
            doc.exercises.mapNotNull { e ->
                val old = here.getValue(e.exercise.id)
                Mappers.entity(e.exercise, old.archived).copy(userEditedFields = old.userEditedFields).takeIf { it != old }
            },
        )
    }

    private suspend fun removeEntry(key: EntryKey, planIds: Map<Long, Long>) {
        val s = db.log().session(key.date, key.day, key.plan?.let(planIds::getValue)) ?: return
        db.log().deleteSets(s.id, key.exercise)
        db.log().deleteSessionIfEmpty(s.id)
    }

    private suspend fun writeEntry(e: BackupLogEntry, planIds: Map<Long, Long>) {
        val planId = e.plan?.let(planIds::getValue)
        val sessionId =
            db.log().session(e.date, e.day, planId)?.id
                ?: db.log().insertSession(
                    SessionEntity(date = e.date, dayId = e.day, planVersionId = null, startedAt = e.t, planId = planId),
                )
        val old = db.log().sets(sessionId, e.exercise).associate { it.setIndex to it.loggedAt }
        db.log().deleteSets(sessionId, e.exercise)
        db.log().insertSets(
            e.sets.mapIndexed { i, s ->
                // Only the entry's latest time travels; it belongs to the last set.
                val t = if (i == e.sets.lastIndex) e.t else minOf(old[i] ?: e.t, e.t)
                SetEntryEntity(0, sessionId, e.exercise, i, s.weightKg, s.reps, s.rir, t)
            },
        )
    }
}
