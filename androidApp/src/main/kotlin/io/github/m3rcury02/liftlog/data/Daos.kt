package io.github.m3rcury02.liftlog.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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

    @Query("UPDATE exercise SET archived = 1 WHERE id NOT IN (:keep)")
    suspend fun archiveAllExcept(keep: List<String>)

    @Query("SELECT COUNT(*) FROM exercise")
    suspend fun count(): Int
}

@Dao
interface PlanDao {
    @Query("SELECT * FROM plan_version WHERE is_current = 1 LIMIT 1")
    fun observeCurrent(): Flow<PlanVersionEntity?>

    @Query("SELECT * FROM plan_version WHERE is_current = 1 LIMIT 1")
    suspend fun current(): PlanVersionEntity?

    @Query("SELECT * FROM plan_version ORDER BY id DESC")
    fun observeAll(): Flow<List<PlanVersionEntity>>

    @Query("SELECT * FROM plan_version WHERE id = :id")
    suspend fun get(id: Long): PlanVersionEntity?

    @Insert
    suspend fun insert(v: PlanVersionEntity): Long

    @Query("UPDATE plan_version SET is_current = (id = :id)")
    suspend fun makeCurrent(id: Long)

    @Query("SELECT COUNT(*) FROM plan_version")
    suspend fun count(): Int
}

@Dao
interface LogDao {
    @Query(
        """SELECT s.id AS session_id, s.date, s.day_id, e.exercise_id, e.set_index, e.weight_kg, e.reps, e.rir, e.logged_at
           FROM set_entry e JOIN session s ON s.id = e.session_id
           ORDER BY s.date, e.logged_at, e.set_index""",
    )
    fun observeRows(): Flow<List<SetRow>>

    @Query(
        """SELECT s.id AS session_id, s.date, s.day_id, e.exercise_id, e.set_index, e.weight_kg, e.reps, e.rir, e.logged_at
           FROM set_entry e JOIN session s ON s.id = e.session_id
           ORDER BY s.date, e.logged_at, e.set_index""",
    )
    suspend fun rows(): List<SetRow>

    @Query("SELECT * FROM session WHERE date = :date AND day_id = :dayId")
    suspend fun session(date: String, dayId: String): SessionEntity?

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
