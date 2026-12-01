package io.github.m3rcury02.liftlog.backup

import io.github.m3rcury02.liftlog.plan.JsonEdit
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.plan.list
import io.github.m3rcury02.liftlog.plan.o
import io.github.m3rcury02.liftlog.readRepoFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupCodecTest {
    private val real = readRepoFile("examples/history-backup.json")

    @Test
    fun realHistoryParses() {
        val r = BackupCodec.parse(real)
        assertTrue(r.ok, r.errors.toString())
        val b = r.backup!!
        assertEquals(28, b.exercises.size)
        assertEquals(3, b.exercises.count { it.archived })
        assertEquals(53, b.log.size)
        assertEquals(142, b.log.sumOf { it.sets.size })
        assertEquals("2026-09-28", b.settings.blockStart)
        assertNull(b.settings.earlyDeloadWeek)
        val plan = PlanValidator.validateJson(readRepoFile("examples/current-plan.liftplan.json")).plan
        assertEquals(plan, b.plan)
        assertEquals(null, b.log.first().sets.first().rir)
    }

    @Test
    fun roundTrip() {
        val b = BackupCodec.parse(real).backup!!
        val again = BackupCodec.parse(BackupCodec.encode(b))
        assertTrue(again.ok, again.errors.toString())
        assertEquals(b, again.backup)
    }

    private fun errors(edit: (MutableMap<String, Any?>) -> Unit) = BackupCodec.parse(JsonEdit.edit(real, edit)).errors

    @Test
    fun unknownKeyIsAnError() {
        val e = errors { it.list("log")[0].o()["notes"] = "felt good" }
        assertEquals("log[0].notes", e.single().path)
    }

    @Test
    fun logMustReferenceAKnownExercise() {
        val e = errors { it.list("log")[0].o()["exercise"] = "squat" }
        assertEquals("log[0].exercise", e.single().path)
    }

    @Test
    fun datesAreChecked() {
        val e =
            errors {
                it.list("log")[0].o()["date"] = "2026-13-01"
                it["settings"].o()["block_start"] = "28/09/2026"
            }
        assertEquals(setOf("log[0].date", "settings.block_start"), e.map { it.path }.toSet())
    }

    @Test
    fun setValuesAreChecked() {
        val e =
            errors {
                val s = it.list("log")[0].o().list("sets")
                s[0].o()["reps"] = 0
                s[1].o()["rir"] = 12
                s[2].o()["weight_kg"] = -5
            }
        assertEquals(3, e.size, e.toString())
    }

    @Test
    fun aBrokenPlanInsideIsReportedWithItsPath() {
        val e = errors { it["plan"].o().list("days")[0].o()["id"] = "TOO-LONG-ID" }
        assertEquals("plan.days[0].id", e.single().path)
    }

    @Test
    fun notABackup() {
        assertTrue(
            BackupCodec.parse(
                """{"format":"liftplan/1"}""",
            ).errors.single().message.contains("isn't a Restbell backup"),
        )
        assertTrue(BackupCodec.parse("hello").errors.single().message.contains("isn't a Restbell backup"))
    }

    @Test
    fun rirMayBeAbsentOrNull() {
        val r =
            BackupCodec.parse(
                JsonEdit.edit(real) {
                    it.list("log")[0].o().list("sets")[0].o().remove("rir")
                },
            )
        assertTrue(r.ok, r.errors.toString())
        assertNull(r.backup!!.log[0].sets[0].rir)
    }
}
