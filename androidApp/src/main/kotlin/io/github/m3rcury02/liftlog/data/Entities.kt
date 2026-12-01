package io.github.m3rcury02.liftlog.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Every exercise ever seen (SPEC 5, DECISIONS P8). History belongs to [id]. [archived] = not in
 * the current plan ("Past lifts").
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
    /** JSON list of fields the user changed by hand (SPEC 8.7, DECISIONS P9). */
    @ColumnInfo(name = "user_edited_fields") val userEditedFields: String = "[]",
)

/** A plan as accepted. Old versions stay (SPEC 4). */
@Entity(tableName = "plan_version", indices = [Index("is_current")])
data class PlanVersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "imported_at") val importedAt: Long,
    val name: String,
    /** The full liftplan/1 JSON. */
    val json: String,
    @ColumnInfo(name = "is_current") val isCurrent: Boolean,
    /** import | edit | backup */
    val source: String,
)

/** One day's training on one date (DECISIONS P10: one per date and day id). */
@Entity(
    tableName = "session",
    indices = [Index(value = ["date", "day_id"], unique = true), Index("plan_version_id")],
    foreignKeys = [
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

/** The program settings row (SPEC 5; sound settings are on the phone, DECISIONS P36). */
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    /** Monday of block 1's first week. */
    @ColumnInfo(name = "block_start") val blockStart: String?,
    @ColumnInfo(name = "early_deload_week") val earlyDeloadWeek: String?,
)

/** A set row joined with its session, for building history. */
data class SetRow(
    @ColumnInfo(name = "session_id") val sessionId: Long,
    val date: String,
    @ColumnInfo(name = "day_id") val dayId: String,
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "set_index") val setIndex: Int,
    @ColumnInfo(name = "weight_kg") val weightKg: Double,
    val reps: Int,
    val rir: Int?,
    @ColumnInfo(name = "logged_at") val loggedAt: Long,
)
