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
            entries = b.log.groupBy({ it.exercise to it.date }, { it.sets }),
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
                e.copy(entries = e.entries + (k to listOf(listOf(BackupSet(50.0, 11, null)))))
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

    @Test
    fun theSameLiftInTwoWorkoutsOnOneDateIsKeptTwice() {
        val e = backup.log.first()
        val twice = backup.copy(log = listOf(e, e.copy(day = "Z", sets = listOf(BackupSet(20.0, 12)))))
        val m = BackupMergePlan.of(twice, empty)
        assertEquals(2, m.addEntries.size)
        assertTrue(m.clashes.isEmpty())
        assertTrue(BackupMergePlan.of(twice, existingFrom(twice)).run { nothingToAdd && clashes.isEmpty() && duplicates == 2 })
    }

    @Test
    fun plansThePhoneDoesntHaveAreAdded() {
        val travel = BackupPlan(2000, plan = backup.plan!!.copy(name = "Travel"))
        val two = backup.copy(format = Backup.FORMAT_PLANS, planId = 1000, otherPlans = listOf(travel))

        // An empty phone: the plan in use becomes the first, and the other is saved next to it.
        val fresh = BackupMergePlan.of(two, empty)
        assertTrue(fresh.adoptPlan)
        assertEquals(listOf(travel), fresh.newPlans)

        // A phone with other plans gets both, and there's nothing left to offer for review.
        val phone = existingFrom(backup).copy(planIds = setOf(1))
        val m = BackupMergePlan.of(two, phone)
        assertEquals(listOf(1000L, 2000L), m.newPlans.map { it.id })
        assertFalse(m.adoptPlan || m.offersPlan || m.nothingToAdd)

        // Importing twice adds nothing; the plan in use can still be reviewed against the backup's.
        val again = BackupMergePlan.of(two, phone.copy(planIds = setOf(1, 1000, 2000)))
        assertTrue(again.nothingToAdd && again.offersPlan)
    }
}
