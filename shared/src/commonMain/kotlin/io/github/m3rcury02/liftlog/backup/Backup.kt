package io.github.m3rcury02.liftlog.backup

import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.Load
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The backup file, `liftlog-backup/1` (SPEC 5.1, DECISIONS P11): everything the app knows, in
 * one JSON file. `examples/history-backup.json` is the lifter's real history and must always
 * import cleanly.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Backup(
    @EncodeDefault val format: String = FORMAT,
    @SerialName("exported_at") val exportedAt: String? = null,
    val settings: BackupSettings = BackupSettings(),
    /** Every exercise ever seen; retired ones have `archived: true`. */
    val exercises: List<BackupExercise>,
    /** The current plan. */
    val plan: LiftPlan? = null,
    /** One entry per exercise per session. */
    val log: List<BackupLogEntry>,
) {
    companion object {
        const val FORMAT = "liftlog-backup/1"
    }
}

@Serializable
data class BackupSettings(
    /** Monday of block 1's first week, "YYYY-MM-DD". */
    @SerialName("block_start") val blockStart: String? = null,
    @SerialName("early_deload_week") val earlyDeloadWeek: String? = null,
)

@Serializable
data class BackupExercise(
    val id: String,
    val name: String,
    val load: Load,
    @SerialName("increment_kg") val incrementKg: Double,
    @SerialName("bar_kg") val barKg: Double? = null,
    val unilateral: Boolean = false,
    val swaps: List<String> = emptyList(),
    val archived: Boolean = false,
)

@Serializable
data class BackupLogEntry(
    val exercise: String,
    /** "YYYY-MM-DD", the device's local date. */
    val date: String,
    /** The plan day id it was done under. */
    val day: String,
    val sets: List<BackupSet>,
    /** Epoch ms of the entry's latest set. */
    val t: Long,
)

@Serializable
data class BackupSet(
    @SerialName("weight_kg") val weightKg: Double,
    val reps: Int,
    val rir: Int? = null,
)
