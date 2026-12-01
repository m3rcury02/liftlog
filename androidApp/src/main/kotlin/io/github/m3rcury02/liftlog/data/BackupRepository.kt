package io.github.m3rcury02.liftlog.data

import android.content.ContentResolver
import android.net.Uri
import androidx.room.withTransaction
import io.github.m3rcury02.liftlog.backup.Backup
import io.github.m3rcury02.liftlog.backup.BackupCheck
import io.github.m3rcury02.liftlog.backup.BackupCodec
import io.github.m3rcury02.liftlog.backup.BackupLogEntry
import io.github.m3rcury02.liftlog.backup.BackupMergePlan
import io.github.m3rcury02.liftlog.backup.BackupSet
import io.github.m3rcury02.liftlog.backup.BackupSettings
import io.github.m3rcury02.liftlog.plan.PlanValidator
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
    suspend fun export(now: OffsetDateTime = OffsetDateTime.now()): Backup {
        val exercises = db.exercises().all().sortedBy { it.id }.map(Mappers::backup)
        val plan = db.plans().current()?.json?.let { PlanValidator.validateJson(it).plan }
        val settings = db.settings().get()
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
                    )
                }
                .sortedWith(compareBy<BackupLogEntry> { it.date }.thenBy { it.t })
        return Backup(
            exportedAt = now.truncatedTo(ChronoUnit.SECONDS).toString(),
            settings = BackupSettings(settings?.blockStart, settings?.earlyDeloadWeek),
            exercises = exercises,
            plan = plan,
            log = log,
        )
    }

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
            rows.groupBy { it.sessionId to it.exerciseId }.values.associate { sets ->
                val s = sets.sortedBy { it.setIndex }
                (s[0].exerciseId to s[0].date) to s.map { BackupSet(it.weightKg, it.reps, it.rir) }
            }
        val hasPlan = db.plans().current() != null
        return BackupMergePlan.Existing(
            exerciseIds = db.exercises().all().map { it.id }.toSet(),
            hasPlan = hasPlan,
            hasAnyData = hasPlan || rows.isNotEmpty() || db.settings().get() != null,
            entries = entries,
        )
    }

    /** Apply a previewed import in one transaction. */
    suspend fun apply(backup: Backup, merge: BackupMergePlan, now: Long) {
        safety.write("before-import")
        db.withTransaction {
            if (merge.adoptPlan && backup.plan != null) {
                val plan = backup.plan!!
                db.exercises().upsert(plan.exercises.map { Mappers.entity(it, archived = false) })
                val id =
                    db.plans().insert(
                        PlanVersionEntity(
                            importedAt = now,
                            name = plan.name,
                            json = PlanValidator.encode(plan),
                            isCurrent = false,
                            source = "backup",
                        ),
                    )
                db.plans().makeCurrent(id)
            }
            val inPlan =
                db.plans().current()?.json?.let {
                    PlanValidator.validateJson(it).plan
                }?.exercises?.map { it.id }?.toSet().orEmpty()
            db.exercises().insertIfNew(merge.newExercises.map { Mappers.entity(it, archived = it.id !in inPlan) })
            if (merge.adoptPlan) db.exercises().archiveAllExcept(inPlan.toList())

            if (merge.adoptSettings) {
                db.settings().upsert(
                    SettingsEntity(blockStart = backup.settings.blockStart, earlyDeloadWeek = backup.settings.earlyDeloadWeek),
                )
            }
            for (e in merge.addEntries) {
                val sessionId =
                    db.log().session(e.date, e.day)?.id
                        ?: db.log().insertSession(SessionEntity(date = e.date, dayId = e.day, planVersionId = null, startedAt = e.t))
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
