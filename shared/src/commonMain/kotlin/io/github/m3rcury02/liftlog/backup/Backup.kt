package io.github.m3rcury02.liftlog.backup

import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.Load
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The backup file (SPEC 5.1, DECISIONS P11): everything the app knows, in one JSON file.
 * `examples/history-backup.json` is the lifter's real history and must always import cleanly.
 *
 * `liftlog-backup/1` holds one plan. `liftlog-backup/2` adds [planId], [otherPlans] and each log
 * entry's plan; it's written only when there is more than one plan, so a one-plan backup still
 * opens in older versions of the app (DECISIONS P74).
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Backup(
    @EncodeDefault val format: String = FORMAT,
    @SerialName("exported_at") val exportedAt: String? = null,
    val settings: BackupSettings = BackupSettings(),
    /** Every exercise ever seen; retired ones have `archived: true`. */
    val exercises: List<BackupExercise>,
    /** The plan in use. [settings] are its training-cycle dates. */
    val plan: LiftPlan? = null,
    /** [plan]'s id, when there are others (see [BackupPlan.id]). */
    @SerialName("plan_id") val planId: Long? = null,
    /** The lifter's other plans. */
    @SerialName("other_plans") val otherPlans: List<BackupPlan> = emptyList(),
    /** One entry per exercise per session. */
    val log: List<BackupLogEntry>,
) {
    companion object {
        const val FORMAT = "liftlog-backup/1"

        /** More than one plan. */
        const val FORMAT_PLANS = "liftlog-backup/2"
    }
}

/** A saved plan that isn't the one in use. */
@Serializable
data class BackupPlan(
    /** Epoch ms when the plan was added. It identifies the plan, so importing twice adds it once. */
    val id: Long,
    val settings: BackupSettings = BackupSettings(),
    /** Taken off the list by the user, but kept. */
    val removed: Boolean = false,
    val plan: LiftPlan,
)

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
    /** The id of the plan it was done under, when that isn't the one in use. */
    val plan: Long? = null,
)

@Serializable
data class BackupSet(
    @SerialName("weight_kg") val weightKg: Double,
    val reps: Int,
    val rir: Int? = null,
)
