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

    private val latest = 2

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
                        "VALUES ('hack-squat', 'Hack squat', 'total', 2.5, NULL, 0, '[]', 0, '[\"A.sets\",\"name\"]'), " +
                        "('old-lift', 'Old lift', 'total', 2.5, NULL, 0, '[]', 1, '[]')",
                )
                execSQL(
                    "INSERT INTO plan_version (id, imported_at, name, json, is_current, source) " +
                        "VALUES (1, 700, 'Plan', '{}', 0, 'import'), (2, 900, 'Plan', '{}', 1, 'edit')",
                )
                execSQL(
                    "INSERT INTO session (id, date, day_id, plan_version_id, started_at) " +
                        "VALUES (1, '2026-09-29', 'A', 1, 1), (2, '2026-09-28', 'B', NULL, 1)",
                )
                execSQL(
                    "INSERT INTO set_entry (session_id, exercise_id, set_index, weight_kg, reps, rir, logged_at) " +
                        "VALUES (1, 'hack-squat', 0, 50.0, 8, NULL, 1)",
                )
                execSQL("INSERT INTO settings (id, block_start, early_deload_week) VALUES (1, '2026-09-28', '2026-11-16')")
                close()
            }
            helper.runMigrationsAndValidate(name, latest, true, *LiftLogDatabase.MIGRATIONS).apply {
                query("PRAGMA foreign_key_check").use { assertEquals("broken references", 0, it.count) }
                close()
            }

            val db = openAsTheAppDoes()
            assertEquals(2, db.exercises().count())
            assertEquals(1, db.log().setCount())
            assertEquals(2, db.log().sessionCount())
            assertEquals(2, db.plans().count())
            assertEquals("2026-09-28", db.settings().get()!!.blockStart)

            // Version 2: what was there is now the first plan, dates, hand edits and history included.
            val plan = db.plans().active()!!
            assertEquals(SavedPlanEntity(1, 700, true, false, "2026-09-28", "2026-11-16", plan.handEdits), plan)
            assertEquals(mapOf("hack-squat" to setOf("A.sets", "name")), Mappers.decodeEdits(plan.handEdits))
            assertEquals(2L, db.plans().saved().single().versionId)
            assertEquals(listOf(1L, 1L), listOf(1L, 2L).map { db.plans().get(it)!!.planId })
            assertEquals(1L, db.log().session("2026-09-29", "A", 1)!!.id)
            assertEquals(2L, db.log().session("2026-09-28", "B", 1)!!.id)
            db.close()
        }

    /** A phone with history but no plan (a backup without one): the first plan takes it over later. */
    @Test
    fun version1WithoutAPlanStaysWithoutOne() =
        runBlocking {
            helper.createDatabase(name, 1).apply {
                execSQL("INSERT INTO session (id, date, day_id, plan_version_id, started_at) VALUES (1, '2026-09-29', 'A', NULL, 1)")
                execSQL("INSERT INTO settings (id, block_start, early_deload_week) VALUES (1, '2026-09-28', NULL)")
                close()
            }
            helper.runMigrationsAndValidate(name, latest, true, *LiftLogDatabase.MIGRATIONS).close()
            val db = openAsTheAppDoes()
            assertEquals(0, db.plans().savedCount())
            assertEquals(1L, db.log().session("2026-09-29", "A", null)!!.id)
            assertEquals("2026-09-28", db.settings().get()!!.blockStart)
            db.close()
        }

    private fun openAsTheAppDoes(): LiftLogDatabase =
        Room.databaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, LiftLogDatabase::class.java, name)
            .addMigrations(*LiftLogDatabase.MIGRATIONS)
            .allowMainThreadQueries()
            .build()
}
