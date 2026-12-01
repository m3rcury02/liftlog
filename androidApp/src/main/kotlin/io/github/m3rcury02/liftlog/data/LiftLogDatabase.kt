package io.github.m3rcury02.liftlog.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * The app's database (SPEC 5). Schema changes: bump [version], export the schema (automatic,
 * into androidApp/schemas), add a [Migration] to [MIGRATIONS] and a test in MigrationTest.
 * Never destructive (SPEC 10).
 */
@Database(
    entities = [ExerciseEntity::class, PlanVersionEntity::class, SessionEntity::class, SetEntryEntity::class, SettingsEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class LiftLogDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao

    abstract fun plans(): PlanDao

    abstract fun log(): LogDao

    abstract fun settings(): SettingsDao

    companion object {
        const val NAME = "liftlog.db"

        /** Every migration, oldest first. There are none yet: version 1 is the first schema. */
        val MIGRATIONS: Array<Migration> = arrayOf()

        fun build(context: Context): LiftLogDatabase =
            Room.databaseBuilder(context.applicationContext, LiftLogDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
