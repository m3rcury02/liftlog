package io.github.m3rcury02.liftlog.data

import android.content.ContentResolver
import android.net.Uri
import androidx.room.withTransaction
import io.github.m3rcury02.liftlog.backup.Backup
import io.github.m3rcury02.liftlog.backup.BackupCheck
import io.github.m3rcury02.liftlog.backup.BackupCodec
import io.github.m3rcury02.liftlog.backup.BackupLogEntry
import io.github.m3rcury02.liftlog.backup.BackupMergePlan
import io.github.m3rcury02.liftlog.backup.BackupPlan
import io.github.m3rcury02.liftlog.backup.BackupSet
import io.github.m3rcury02.liftlog.backup.BackupSettings
import io.github.m3rcury02.liftlog.engine.ProgramSettings
import java.io.File
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

/** What an import would do, for the preview (SPEC 5.1: "show what will be added"). */
data class ImportPreview(val check: BackupCheck, val merge: BackupMergePlan?)

/**
 * Backup export and import (SPEC 5.1). Import merges: nothing on the phone is overwritten or
 * deleted (DECISIONS D4, P12), and a safety copy is written first (P13).
 */
class BackupRepository(private val db: LiftLogDatabase, private val safety: SafetyCopies) {
    private val store = PlanStore(db)

    suspend fun export(now: OffsetDateTime = OffsetDateTime.now()): Backup {
        val exercises = db.exercises().all().sortedBy { it.id }.map(Mappers::backup)
        val plans = store.all()
        val active = plans.firstOrNull { it.active }
        val others = plans.filter { it != active }
        // Only a backup with several plans needs to say which plan is which.
        val ids = if (others.isEmpty()) emptyMap() else plans.associate { it.id to it.createdAt }
        val log =
            db.log().rows()
                .groupBy { it.sessionId to it.exerciseId }
                .map { (_, sets) ->
                    val sorted = sets.sortedBy { it.setIndex }
                    BackupLogEntry(
                        exercise = sorted[0].exerciseId,
                        date = sorted[0].date,
                        day = sorted[0].dayId,
                        sets = sorted.map { BackupSet(it.weightKg, it.reps, it.rir) },
                        t = sorted.maxOf { it.loggedAt },
                        plan = ids[sorted[0].planId]?.takeIf { it != active?.createdAt },
                    )
                }
                .sortedWith(compareBy<BackupLogEntry> { it.date }.thenBy { it.t })
        return Backup(
            format = if (others.isEmpty()) Backup.FORMAT else Backup.FORMAT_PLANS,
            exportedAt = now.truncatedTo(ChronoUnit.SECONDS).toString(),
            settings = dates(active?.settings ?: PlanStore.toProgram(db.settings().get())),
            exercises = exercises,
            plan = active?.plan,
            planId = ids[active?.id],
            otherPlans = others.map { BackupPlan(it.createdAt, dates(it.settings), it.removed, it.plan) },
            log = log,
        )
    }

    private fun dates(s: ProgramSettings) = BackupSettings(s.blockStart?.toString(), s.earlyDeloadWeek?.toString())

    private fun program(s: BackupSettings) = PlanStore.settings(s.blockStart, s.earlyDeloadWeek)

    suspend fun exportJson(): String = BackupCodec.encode(export())

    suspend fun writeTo(resolver: ContentResolver, uri: Uri) {
        val json = exportJson()
        resolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            ?: error("Couldn't open the file for writing.")
    }

    fun readFrom(resolver: ContentResolver, uri: Uri): String =
        resolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("Couldn't open the file.")

    suspend fun preview(text: String): ImportPreview {
        val check = BackupCodec.parse(text)
        val b = check.backup ?: return ImportPreview(check, null)
        return ImportPreview(check, BackupMergePlan.of(b, existing()))
    }

    private suspend fun existing(): BackupMergePlan.Existing {
        val rows = db.log().rows()
        val entries =
            rows.groupBy { it.sessionId to it.exerciseId }.values.groupBy(
                { it[0].exerciseId to it[0].date },
                { sets -> sets.sortedBy { it.setIndex }.map { BackupSet(it.weightKg, it.reps, it.rir) } },
            )
        val plans = store.all()
        val hasPlan = plans.isNotEmpty()
        return BackupMergePlan.Existing(
            exerciseIds = db.exercises().all().map { it.id }.toSet(),
            hasPlan = hasPlan,
            hasAnyData = hasPlan || rows.isNotEmpty() || db.settings().get() != null,
            entries = entries,
            planIds = plans.map { it.createdAt }.toSet(),
        )
    }

    /** Apply a previewed import in one transaction. */
    suspend fun apply(backup: Backup, merge: BackupMergePlan, now: Long) {
        safety.write("before-import")
        db.withTransaction {
            if (merge.adoptSettings && backup.plan == null) {
                db.settings().upsert(
                    SettingsEntity(blockStart = backup.settings.blockStart, earlyDeloadWeek = backup.settings.earlyDeloadWeek),
                )
            }
            // Before the plans, so a lift is described as it was there; the plan in use then has the last word.
            db.exercises().insertIfNew(merge.newExercises.map { Mappers.entity(it, archived = true) })
            backup.plan?.takeIf { merge.adoptPlan }?.let {
                val dates = if (merge.adoptSettings) program(backup.settings) else null
                store.add(it, "backup", now, use = true, createdAt = backup.planId ?: now, settings = dates)
            }
            for (p in merge.newPlans) {
                store.add(p.plan, "backup", now, use = false, createdAt = p.id, settings = program(p.settings), removed = p.removed)
            }
            store.syncExercises()

            val plans = store.all()
            val active = plans.firstOrNull { it.active }
            val byStamp = plans.associate { it.createdAt to it.id }
            // A one-plan backup doesn't say which plan here it belongs to: go by the name, else the plan in use.
            val unnamed =
                (
                    plans.filter { it.plan.name == backup.plan?.name }.let { l -> l.firstOrNull { it.active } ?: l.lastOrNull() }
                        ?: active
                )?.id
            for (e in merge.addEntries) {
                val planId = (e.plan ?: backup.planId)?.let { byStamp[it] } ?: unnamed
                val sessionId =
                    db.log().session(e.date, e.day, planId)?.id
                        ?: db.log().insertSession(
                            SessionEntity(date = e.date, dayId = e.day, planVersionId = null, startedAt = e.t, planId = planId),
                        )
                db.log().insertSets(
                    e.sets.mapIndexed { i, s -> SetEntryEntity(0, sessionId, e.exercise, i, s.weightKg, s.reps, s.rir, e.t) },
                )
            }
        }
    }
}

/** Automatic backups before risky operations (SPEC 10, DECISIONS P13). Keeps the last [keep]. */
class SafetyCopies(private val dir: File, private val keep: Int = 5) {
    /** Set by the container once the backup repository exists. */
    var source: (suspend () -> String?)? = null

    suspend fun write(reason: String): File? {
        val json = source?.invoke() ?: return null
        dir.mkdirs()
        val f = File(dir, "liftlog-${System.currentTimeMillis()}-$reason.json")
        f.writeText(json)
        dir.listFiles { x -> x.name.startsWith("liftlog-") && x.name.endsWith(".json") }
            ?.sortedByDescending { it.name }
            ?.drop(keep)
            ?.forEach { it.delete() }
        return f
    }

    fun list(): List<File> = dir.listFiles()?.filter { it.name.endsWith(".json") }?.sortedByDescending { it.name }.orEmpty()
}
