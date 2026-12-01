package io.github.m3rcury02.liftlog.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * SPEC 5.1 / 10: migrations must never drop data. Every schema version gets a fixture here: create
 * the database at that version with real-looking rows, migrate to the latest, and check every
 * row is still there. Add a `vN` block when the version is bumped.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MigrationTest {
    private val name = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), LiftLogDatabase::class.java)

    private val latest = 1

    @Test
    fun version1SchemaMatchesTheExportedSchema() {
        helper.createDatabase(name, 1).close()
        helper.runMigrationsAndValidate(name, latest, true, *LiftLogDatabase.MIGRATIONS).close()
    }

    @Test
    fun dataFromEveryVersionSurvivesToTheLatest() =
        runBlocking {
            helper.createDatabase(name, 1).apply {
                execSQL(
                    "INSERT INTO exercise (id, name, load, increment_kg, bar_kg, unilateral, swaps, archived, user_edited_fields) " +
                        "VALUES ('hack-squat', 'Hack squat', 'total', 2.5, NULL, 0, '[]', 0, '[]')",
                )
                execSQL(
                    "INSERT INTO plan_version (id, imported_at, name, json, is_current, source) VALUES (1, 1, 'Plan', '{}', 1, 'import')",
                )
                execSQL("INSERT INTO session (id, date, day_id, plan_version_id, started_at) VALUES (1, '2026-09-29', 'A', 1, 1)")
                execSQL(
                    "INSERT INTO set_entry (session_id, exercise_id, set_index, weight_kg, reps, rir, logged_at) " +
                        "VALUES (1, 'hack-squat', 0, 50.0, 8, NULL, 1)",
                )
                execSQL("INSERT INTO settings (id, block_start, early_deload_week) VALUES (1, '2026-09-28', NULL)")
                close()
            }
            helper.runMigrationsAndValidate(name, latest, true, *LiftLogDatabase.MIGRATIONS).close()

            // Open with Room exactly as the app does.
            val db =
                Room.databaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, LiftLogDatabase::class.java, name)
                    .addMigrations(*LiftLogDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()
            assertEquals(1, db.exercises().count())
            assertEquals(1, db.log().setCount())
            assertEquals("2026-09-28", db.settings().get()!!.blockStart)
            db.close()
        }
}
