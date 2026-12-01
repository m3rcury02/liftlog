package io.github.m3rcury02.liftlog.backup

import io.github.m3rcury02.liftlog.readRepoFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupMergeTest {
    private val backup = BackupCodec.parse(readRepoFile("examples/history-backup.json")).backup!!
    private val empty = BackupMergePlan.Existing(emptySet(), hasPlan = false, hasAnyData = false, entries = emptyMap())

    private fun existingFrom(b: Backup) =
        BackupMergePlan.Existing(
            exerciseIds = b.exercises.map { it.id }.toSet(),
            hasPlan = b.plan != null,
            hasAnyData = true,
            entries = b.log.associate { (it.exercise to it.date) to it.sets },
        )

    @Test
    fun emptyPhoneTakesEverything() {
        val m = BackupMergePlan.of(backup, empty)
        assertEquals(28, m.newExercises.size)
        assertEquals(53, m.addEntries.size)
        assertEquals(142, m.setsToAdd)
        assertTrue(m.adoptPlan && m.adoptSettings)
        assertFalse(m.offersPlan)
        assertEquals(0, m.duplicates)
    }

    @Test
    fun importingTwiceAddsNothing() {
        val m = BackupMergePlan.of(backup, existingFrom(backup))
        assertTrue(m.nothingToAdd)
        assertEquals(53, m.duplicates)
        assertTrue(m.clashes.isEmpty())
        assertFalse(m.adoptPlan || m.adoptSettings)
        assertTrue(m.offersPlan)
    }

    @Test
    fun clashesKeepThePhonesVersion() {
        val phone =
            existingFrom(backup).let { e ->
                val k = "hack-squat" to "2026-10-13"
                e.copy(entries = e.entries + (k to listOf(BackupSet(50.0, 11, null))))
            }
        val m = BackupMergePlan.of(backup, phone)
        assertEquals(listOf(BackupMergePlan.Clash("hack-squat", "Hack squat", "2026-10-13")), m.clashes)
        assertEquals(52, m.duplicates)
        assertTrue(m.addEntries.isEmpty())
    }

    @Test
    fun rirMakesADifference() {
        assertFalse(BackupMergePlan.sameSets(listOf(BackupSet(50.0, 10, null)), listOf(BackupSet(50.0, 10, 1))))
        assertTrue(BackupMergePlan.sameSets(listOf(BackupSet(50.0, 10, 2)), listOf(BackupSet(50.0, 10, 2))))
    }

    @Test
    fun aBackupDuplicatingItselfAddsOnce() {
        val doubled = backup.copy(log = backup.log + backup.log.first())
        assertEquals(53, BackupMergePlan.of(doubled, empty).addEntries.size)
    }
}
