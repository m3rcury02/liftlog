package io.github.m3rcury02.liftlog.backup

import io.github.m3rcury02.liftlog.engine.LoggedSet
import io.github.m3rcury02.liftlog.engine.SessionLog
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** DECISIONS P75. */
class BackupReminderTest {
    private val today = LocalDate(2026, 12, 7)

    /** Two lifts on each of [days] dates counting back from today, one day apart. */
    private fun history(days: Int): List<SessionLog> =
        (0 until days).flatMap { i ->
            val d = LocalDate.fromEpochDays(today.toEpochDays() - i)
            listOf("squat", "row").map { SessionLog(it, d, "A", listOf(LoggedSet(50.0, 10, null)), 0) }
        }

    @Test
    fun countsWorkoutDaysNotLifts() {
        assertEquals(5, BackupReminder.workoutsSince(history(5), null))
        assertEquals(0, BackupReminder.workoutsSince(emptyList(), null))
    }

    @Test
    fun onlyWorkoutsAfterTheBackupDayCount() {
        // Backup on 4 Dec: 5, 6 and 7 Dec are after it.
        assertEquals(3, BackupReminder.workoutsSince(history(10), LocalDate(2026, 12, 4)))
    }

    @Test
    fun dueAfterSixWorkoutsWithoutABackup() {
        assertFalse(BackupReminder.due(history(5), null, null, today))
        assertTrue(BackupReminder.due(history(6), null, null, today))
        assertFalse(BackupReminder.due(history(6), today, null, today)) // just backed up
    }

    @Test
    fun notNowWaitsUntilTheSnoozeEnds() {
        val until = LocalDate(2026, 12, 14)
        assertFalse(BackupReminder.due(history(8), null, until, today))
        assertTrue(BackupReminder.due(history(8), null, until, until))
    }

    @Test
    fun restoringOntoAnEmptyPhoneCountsAsABackup() {
        // A new phone: everything on it came from the file, so the file is its last backup.
        assertEquals(5_000L, BackupReminder.afterRestore(lastBackupMs = 0, phoneHadLog = false, exportedAtMs = 5_000))
        // Never moves the last backup back.
        assertEquals(9_000L, BackupReminder.afterRestore(lastBackupMs = 9_000, phoneHadLog = false, exportedAtMs = 5_000))
    }

    @Test
    fun restoringOntoAPhoneWithItsOwnLogChangesNothing() {
        // The phone's own workouts aren't in that file.
        assertEquals(0L, BackupReminder.afterRestore(lastBackupMs = 0, phoneHadLog = true, exportedAtMs = 5_000))
        // A file without a date can't say what it holds.
        assertEquals(0L, BackupReminder.afterRestore(lastBackupMs = 0, phoneHadLog = false, exportedAtMs = null))
    }
}
