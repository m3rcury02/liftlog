package io.github.m3rcury02.liftlog.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercise ORDER BY name")
    fun observeAll(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercise")
    suspend fun all(): List<ExerciseEntity>

    @Query("SELECT * FROM exercise WHERE id = :id")
    suspend fun get(id: String): ExerciseEntity?

    @Upsert
    suspend fun upsert(rows: List<ExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(rows: List<ExerciseEntity>)

    @Query("SELECT COUNT(*) FROM exercise")
    suspend fun count(): Int
}

@Dao
interface PlanDao {
    /** Every plan with its current version, oldest first, removed ones too. */
    @Query(SAVED_PLANS)
    fun observeSaved(): Flow<List<SavedPlanRow>>

    @Query(SAVED_PLANS)
    suspend fun saved(): List<SavedPlanRow>

    @Query("SELECT * FROM saved_plan WHERE is_active = 1 LIMIT 1")
    suspend fun active(): SavedPlanEntity?

    @Query("SELECT * FROM saved_plan WHERE id = :planId")
    suspend fun savedPlan(planId: Long): SavedPlanEntity?

    @Query("SELECT COUNT(*) FROM saved_plan")
    suspend fun savedCount(): Int

    @Query("SELECT COUNT(*) FROM saved_plan WHERE created_at = :createdAt")
    suspend fun createdAt(createdAt: Long): Int

    @Insert
    suspend fun insertSaved(p: SavedPlanEntity): Long

    @Update
    suspend fun updateSaved(p: SavedPlanEntity)

    @Query("UPDATE saved_plan SET is_active = (id = :planId)")
    suspend fun activate(planId: Long)

    /** The versions of the plan in use, newest first. */
    @Query(
        """SELECT v.* FROM plan_version v JOIN saved_plan p ON p.id = v.plan_id
           WHERE p.is_active = 1 ORDER BY v.id DESC""",
    )
    fun observeVersions(): Flow<List<PlanVersionEntity>>

    @Query("SELECT * FROM plan_version WHERE id = :id")
    suspend fun get(id: Long): PlanVersionEntity?

    @Insert
    suspend fun insert(v: PlanVersionEntity): Long

    /** Make this version its plan's current one. */
    @Query("UPDATE plan_version SET is_current = (id = :id) WHERE plan_id = :planId")
    suspend fun makeCurrent(id: Long, planId: Long)

    /** How many versions there are, of all plans. */
    @Query("SELECT COUNT(*) FROM plan_version")
    suspend fun count(): Int

    companion object {
        private const val SAVED_PLANS =
            """SELECT p.*, v.id AS version_id, v.imported_at, v.json, v.source
               FROM saved_plan p JOIN plan_version v ON v.plan_id = p.id AND v.is_current = 1
               ORDER BY p.created_at"""
    }
}

@Dao
interface LogDao {
    @Query(
        """SELECT s.id AS session_id, s.date, s.day_id, s.plan_id, e.exercise_id, e.set_index, e.weight_kg, e.reps, e.rir, e.logged_at
           FROM set_entry e JOIN session s ON s.id = e.session_id
           ORDER BY s.date, e.logged_at, e.set_index""",
    )
    fun observeRows(): Flow<List<SetRow>>

    @Query(
        """SELECT s.id AS session_id, s.date, s.day_id, s.plan_id, e.exercise_id, e.set_index, e.weight_kg, e.reps, e.rir, e.logged_at
           FROM set_entry e JOIN session s ON s.id = e.session_id
           ORDER BY s.date, e.logged_at, e.set_index""",
    )
    suspend fun rows(): List<SetRow>

    /** `IS`, not `=`: a session from before there was a plan has none. */
    @Query("SELECT * FROM session WHERE date = :date AND day_id = :dayId AND plan_id IS :planId")
    suspend fun session(date: String, dayId: String, planId: Long?): SessionEntity?

    /** Sessions from before there was a plan belong to the first one. */
    @Query("UPDATE session SET plan_id = :planId WHERE plan_id IS NULL")
    suspend fun giveSessionsTo(planId: Long)

    @Insert
    suspend fun insertSession(s: SessionEntity): Long

    @Query("SELECT * FROM set_entry WHERE session_id = :sessionId AND exercise_id = :exerciseId ORDER BY set_index")
    suspend fun sets(sessionId: Long, exerciseId: String): List<SetEntryEntity>

    @Upsert
    suspend fun upsertSet(s: SetEntryEntity)

    @Insert
    suspend fun insertSets(rows: List<SetEntryEntity>)

    @Query("DELETE FROM set_entry WHERE session_id = :sessionId AND exercise_id = :exerciseId")
    suspend fun deleteSets(sessionId: Long, exerciseId: String)

    @Query("DELETE FROM set_entry WHERE session_id = :sessionId AND exercise_id = :exerciseId AND set_index = :setIndex")
    suspend fun deleteSet(sessionId: Long, exerciseId: String, setIndex: Int)

    @Query("DELETE FROM session WHERE id = :sessionId AND NOT EXISTS (SELECT 1 FROM set_entry WHERE session_id = :sessionId)")
    suspend fun deleteSessionIfEmpty(sessionId: Long)

    @Query("SELECT COUNT(*) FROM set_entry")
    suspend fun setCount(): Int

    @Query("SELECT COUNT(*) FROM session")
    suspend fun sessionCount(): Int

    @Query("SELECT COUNT(*) FROM (SELECT DISTINCT session_id, exercise_id FROM set_entry)")
    suspend fun entryCount(): Int
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = 1")
    fun observe(): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = 1")
    suspend fun get(): SettingsEntity?

    @Upsert
    suspend fun upsert(s: SettingsEntity)
}
