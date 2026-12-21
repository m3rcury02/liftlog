package io.github.m3rcury02.liftlog.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Every exercise ever seen (SPEC 5, DECISIONS P8). History belongs to [id]. [archived] = in none
 * of the lifter's plans ("Past lifts"). Where plans describe a lift differently, this is how the
 * plan in use does.
 */
@Entity(tableName = "exercise")
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** total | per_dumbbell | bodyweight_plus | assisted */
    val load: String,
    @ColumnInfo(name = "increment_kg") val incrementKg: Double,
    @ColumnInfo(name = "bar_kg") val barKg: Double?,
    val unilateral: Boolean,
    /** JSON list of names. */
    val swaps: String,
    val archived: Boolean,
    /** Not used since version 2: hand edits belong to a plan ([SavedPlanEntity.handEdits]). */
    @ColumnInfo(name = "user_edited_fields") val userEditedFields: String = "[]",
)

/** One of the lifter's plans (DECISIONS P72). What it says is in its current [PlanVersionEntity]. */
@Entity(tableName = "saved_plan", indices = [Index(value = ["created_at"], unique = true)])
data class SavedPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Also what identifies the plan in backups (P74), hence unique. */
    @ColumnInfo(name = "created_at") val createdAt: Long,
    /** The plan in use. Exactly one, once there is a plan. */
    @ColumnInfo(name = "is_active") val isActive: Boolean,
    /** Taken off the list by the user. Nothing is deleted. */
    val removed: Boolean = false,
    /** Monday of block 1's first week. */
    @ColumnInfo(name = "block_start") val blockStart: String? = null,
    @ColumnInfo(name = "early_deload_week") val earlyDeloadWeek: String? = null,
    /** JSON: exercise id → fields the user changed by hand (SPEC 8.7, DECISIONS P9). */
    @ColumnInfo(name = "hand_edits") val handEdits: String = "{}",
)

/** A plan as accepted. Old versions stay (SPEC 4). */
@Entity(
    tableName = "plan_version",
    indices = [Index("is_current"), Index("plan_id")],
    foreignKeys = [ForeignKey(entity = SavedPlanEntity::class, parentColumns = ["id"], childColumns = ["plan_id"])],
)
data class PlanVersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Always set. Nullable only so that version 2 could add the column without rebuilding the table. */
    @ColumnInfo(name = "plan_id") val planId: Long?,
    @ColumnInfo(name = "imported_at") val importedAt: Long,
    val name: String,
    /** The full liftplan/1 JSON. */
    val json: String,
    /** The plan's latest version. Each plan has one. */
    @ColumnInfo(name = "is_current") val isCurrent: Boolean,
    /** import | edit | backup */
    val source: String,
)

/** One day's training on one date (DECISIONS P10, P72: one per date, plan and day id). */
@Entity(
    tableName = "session",
    indices = [
        Index(value = ["date", "day_id", "plan_id"], unique = true),
        Index("plan_version_id"),
        Index("plan_id"),
    ],
    foreignKeys = [
        ForeignKey(entity = SavedPlanEntity::class, parentColumns = ["id"], childColumns = ["plan_id"]),
        ForeignKey(entity = PlanVersionEntity::class, parentColumns = ["id"], childColumns = ["plan_version_id"]),
    ],
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** "YYYY-MM-DD", the device's local date. */
    val date: String,
    @ColumnInfo(name = "day_id") val dayId: String,
    /** Null for history imported from a backup (DECISIONS P10). */
    @ColumnInfo(name = "plan_version_id") val planVersionId: Long?,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    /** The plan it was done under. Null only while there is history but no plan yet. */
    @ColumnInfo(name = "plan_id") val planId: Long? = null,
)

/** One set. Weight is per set (SPEC 5); the session's working weight is set 1's (D1). */
@Entity(
    tableName = "set_entry",
    indices = [
        Index(value = ["session_id", "exercise_id", "set_index"], unique = true),
        Index("exercise_id"),
    ],
    foreignKeys = [
        ForeignKey(entity = SessionEntity::class, parentColumns = ["id"], childColumns = ["session_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ExerciseEntity::class, parentColumns = ["id"], childColumns = ["exercise_id"]),
    ],
)
data class SetEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "set_index") val setIndex: Int,
    @ColumnInfo(name = "weight_kg") val weightKg: Double,
    val reps: Int,
    val rir: Int?,
    @ColumnInfo(name = "logged_at") val loggedAt: Long,
)

/**
 * Training-cycle dates from before there is a plan (a backup can have them without one). The
 * first plan takes them over; after that each plan has its own ([SavedPlanEntity]).
 */
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    /** Monday of block 1's first week. */
    @ColumnInfo(name = "block_start") val blockStart: String?,
    @ColumnInfo(name = "early_deload_week") val earlyDeloadWeek: String?,
)

/** A plan with its current version. */
data class SavedPlanRow(
    @Embedded val saved: SavedPlanEntity,
    @ColumnInfo(name = "version_id") val versionId: Long,
    @ColumnInfo(name = "imported_at") val importedAt: Long,
    val json: String,
    val source: String,
)

/** A set row joined with its session, for building history. */
data class SetRow(
    @ColumnInfo(name = "session_id") val sessionId: Long,
    val date: String,
    @ColumnInfo(name = "day_id") val dayId: String,
    @ColumnInfo(name = "plan_id") val planId: Long?,
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "set_index") val setIndex: Int,
    @ColumnInfo(name = "weight_kg") val weightKg: Double,
    val reps: Int,
    val rir: Int?,
    @ColumnInfo(name = "logged_at") val loggedAt: Long,
)
