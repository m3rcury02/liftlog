package io.github.m3rcury02.liftlog.plan

import io.github.m3rcury02.liftlog.readRepoFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlanDiffTest {
    private val old = PlanValidator.validateJson(Plans.minimal).plan!!

    private fun plan(edit: (MutableMap<String, Any?>) -> Unit): LiftPlan {
        val r = PlanValidator.validateJson(JsonEdit.edit(Plans.minimal, edit))
        assertTrue(r.ok, r.errors.toString())
        return r.plan!!
    }

    private fun known(p: LiftPlan) = p.exercises.map { PlanDiff.Known(it.id, it.name, archived = false) }

    @Test
    fun samePlanChangesNothing() {
        val d = PlanDiff.compare(old, old, known(old))
        assertEquals(3, d.kept.size)
        assertTrue(d.new.isEmpty() && d.retired.isEmpty())
        assertFalse(d.hasChanges)
    }

    @Test
    fun firstImportIsAllNew() {
        val d = PlanDiff.compare(null, old, emptyList())
        assertEquals(3, d.new.size)
        assertTrue(d.kept.isEmpty())
    }

    @Test
    fun renamedMovedAndChangedAreFlagged() {
        val new =
            plan {
                it.list("exercises")[1].o()["name"] = "Wide-grip pulldown"
                // Move lat pulldown out of the superset to Day B, and change leg curl's sets and rest.
                val dayA = it.list("days")[0].o().list("blocks")
                val lat = dayA[0].o().list("lifts").removeAt(1)
                it.list("days")[1].o().list("blocks") += mutableMapOf<String, Any?>("lifts" to mutableListOf(lat))
                dayA[1].o().list("lifts")[0].o()["sets"] = 3
                dayA[1].o().list("lifts")[0].o()["rest_after_sec"] = 75
            }
        val d = PlanDiff.compare(old, new, known(old))
        val lat = d.kept.first { it.id == "lat-pulldown" }
        assertTrue(lat.renamed)
        assertEquals(listOf("Day A 1b → Day B 2"), lat.moves)
        val curl = d.kept.first { it.id == "leg-curl" }
        assertEquals(listOf("Day A: sets 2 → 3, rest 60 s → 75 s"), curl.changes)
        val squat = d.kept.first { it.id == "hack-squat" }
        assertEquals(listOf("Day A 1a, Day B 1 → Day A 1, Day B 1"), squat.moves) // now straight sets on A
    }

    @Test
    fun newAndRetired() {
        val new =
            plan {
                val ex = it.list("exercises")
                ex[2] =
                    mutableMapOf<String, Any?>(
                        "id" to "seated-leg-curl",
                        "name" to "Seated leg curl",
                        "load" to "total",
                        "increment_kg" to 5,
                    )
                it.lift(0, 1, 0)["exercise"] = "seated-leg-curl"
            }
        val d = PlanDiff.compare(old, new, known(old))
        assertEquals(listOf("seated-leg-curl"), d.new.map { it.id })
        assertEquals(listOf("leg-curl"), d.retired.map { it.id })
        assertTrue(d.new.single().possibleDuplicates.isEmpty()) // "seated leg curl" ≠ "leg curl"
    }

    @Test
    fun possibleDuplicateIgnoresDumbbellCableAndPunctuation() {
        val new =
            plan {
                val ex = it.list("exercises")
                ex[2] =
                    mutableMapOf<String, Any?>(
                        "id" to "db-leg-curl",
                        "name" to "DB Leg-Curl",
                        "load" to "total",
                        "increment_kg" to 5,
                    )
                it.lift(0, 1, 0)["exercise"] = "db-leg-curl"
            }
        val d = PlanDiff.compare(old, new, known(old))
        val dupes = d.new.single().possibleDuplicates
        assertEquals(listOf("leg-curl"), dupes.map { it.id })
        assertTrue(dupes.single().archived) // it's being retired by this plan
    }

    @Test
    fun duplicateOfAnExerciseOnlyInHistory() {
        val new =
            plan {
                it.list("exercises") +=
                    mutableMapOf<String, Any?>(
                        "id" to "bench",
                        "name" to "Bench Press",
                        "load" to "total",
                        "increment_kg" to 2.5,
                    )
                it.list("days")[1].o().list("blocks") +=
                    mutableMapOf<String, Any?>(
                        "lifts" to
                            mutableListOf<Any?>(
                                mutableMapOf<String, Any?>(
                                    "exercise" to "bench",
                                    "sets" to 3,
                                    "reps" to mutableListOf<Any?>(6, 8),
                                    "rir" to "2",
                                    "rest_after_sec" to 120,
                                ),
                            ),
                    )
            }
        val history = known(old) + PlanDiff.Known("bench-press", "Bench press", archived = true)
        val d = PlanDiff.compare(old, new, history)
        assertEquals(listOf("bench-press"), d.new.single().possibleDuplicates.map { it.id })
    }

    @Test
    fun retiredIdComesBack() {
        val history = known(old) + PlanDiff.Known("bench-press", "Bench press", archived = true)
        val new =
            plan {
                it.list("exercises") +=
                    mutableMapOf<String, Any?>(
                        "id" to "bench-press",
                        "name" to "Bench press",
                        "load" to "total",
                        "increment_kg" to 2.5,
                    )
                it.list("days")[1].o().list("blocks") +=
                    mutableMapOf<String, Any?>(
                        "lifts" to
                            mutableListOf<Any?>(
                                mutableMapOf<String, Any?>(
                                    "exercise" to "bench-press",
                                    "sets" to 3,
                                    "reps" to mutableListOf<Any?>(6, 8),
                                    "rir" to "2",
                                    "rest_after_sec" to 120,
                                ),
                            ),
                    )
            }
        val d = PlanDiff.compare(old, new, history)
        assertTrue(d.kept.first { it.id == "bench-press" }.returning)
        assertTrue(d.new.isEmpty())
    }

    @Test
    fun realPlanNameCollision() {
        // DECISIONS P5: two different lifts in the real plan normalise to the same name.
        assertEquals(
            NameMatcher.normalize("DB overhead triceps extension"),
            NameMatcher.normalize("Overhead cable triceps extension"),
        )
        assertEquals("lateral raise behind body", NameMatcher.normalize("Cable lateral raise (behind body)"))
    }

    @Test
    fun remapGivesTheNewLiftTheOldId() {
        val new =
            plan {
                val ex = it.list("exercises")
                ex[2] =
                    mutableMapOf<String, Any?>(
                        "id" to "db-leg-curl",
                        "name" to "DB Leg-Curl",
                        "load" to "total",
                        "increment_kg" to 5,
                    )
                it.lift(0, 1, 0)["exercise"] = "db-leg-curl"
            }
        assertNull(PlanRemap.blockedReason(new, "db-leg-curl", "leg-curl"))
        val remapped = PlanRemap.apply(new, "db-leg-curl", "leg-curl")
        assertNotNull(remapped.exercise("leg-curl"))
        assertNull(remapped.exercise("db-leg-curl"))
        assertEquals("leg-curl", remapped.days[0].blocks[1].lifts[0].exercise)
        assertTrue(PlanValidator.validateJson(PlanValidator.encode(remapped)).ok)
        assertFalse(PlanDiff.compare(old, remapped, known(old)).retired.any { it.id == "leg-curl" })
    }

    @Test
    fun remapIsBlockedWhenBothAreOnTheSameDay() {
        val new =
            plan {
                it.list("exercises") +=
                    mutableMapOf<String, Any?>(
                        "id" to "hack-squat-2",
                        "name" to "Hack Squat",
                        "load" to "total",
                        "increment_kg" to 2.5,
                    )
                it.list("days")[0].o().list("blocks") +=
                    mutableMapOf<String, Any?>(
                        "lifts" to
                            mutableListOf<Any?>(
                                mutableMapOf<String, Any?>(
                                    "exercise" to "hack-squat-2",
                                    "sets" to 2,
                                    "reps" to mutableListOf<Any?>(6, 8),
                                    "rir" to "2",
                                    "rest_after_sec" to 120,
                                ),
                            ),
                    )
            }
        val reason = PlanRemap.blockedReason(new, "hack-squat-2", "hack-squat")
        assertNotNull(reason)
        assertTrue(reason.contains("Day A"))
    }

    @Test
    fun realPlanAgainstItself() {
        val p = PlanValidator.validateJson(readRepoFile("examples/current-plan.liftplan.json")).plan!!
        assertFalse(PlanDiff.compare(p, p, known(p)).hasChanges)
    }

    @Test
    fun blockLabels() {
        assertEquals("1", PlanDiff.blockLabel(0, 0, 1))
        assertEquals("2a", PlanDiff.blockLabel(1, 0, 2))
        assertEquals("3c", PlanDiff.blockLabel(2, 2, 3))
    }

    @Test
    fun aKnownLiftInANewPlanSaysWhenItsWeightMeansSomethingElse() {
        // Adding a plan next to the others: nothing to compare with, but the history is there.
        fun known(load: Load?) = PlanDiff.Known("hack-squat", "Hack squat", archived = false, load = load)
        val same = PlanDiff.compare(null, old, listOf(known(Load.TOTAL))).kept.single()
        assertTrue(same.returning)
        assertTrue(same.changes.isEmpty())
        val other = PlanDiff.compare(null, old, listOf(known(Load.PER_DUMBBELL))).kept.single()
        assertEquals(listOf("weight means per_dumbbell → total"), other.changes)
    }
}
