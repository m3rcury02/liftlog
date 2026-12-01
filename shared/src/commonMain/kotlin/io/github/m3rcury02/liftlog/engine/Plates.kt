package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.engine.Format.num
import io.github.m3rcury02.liftlog.engine.Format.roundHalfUp
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.plan.Load

/** Plates per side for lifts with a bar (SPEC 6.5, prototype platesHTML). */
object Plates {
    val SIZES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    sealed interface Result

    /** Draw these plates on each side; [text] reads "Each side: 20 + 5 on a 20 kg bar". */
    data class Loaded(val perSide: List<Double>, val barKg: Double, val text: String) : Result

    /** Nothing to draw, just a line of text. */
    data class Message(val text: String) : Result

    private fun r3(x: Double) = (x * 1000).roundHalfUp() / 1000

    /** Null when the lift has no bar or the weight isn't a number. */
    fun forWeight(ex: ExerciseDef, weightKg: Double?): Result? {
        val bar = ex.barKg ?: return null
        if (bar <= 0 || ex.load != Load.TOTAL || weightKg == null) return null
        if (weightKg < bar) return Message("Lighter than the empty ${num(bar)} kg bar")
        var side = r3((weightKg - bar) / 2)
        val used = mutableListOf<Double>()
        for (p in SIZES) {
            while (side >= p - 1e-6) {
                used += p
                side = r3(side - p)
            }
        }
        if (side > 0.001) return Message("${num(weightKg)} kg can’t be loaded evenly with standard plates")
        if (used.isEmpty()) return Message("Just the empty ${num(bar)} kg bar")
        return Loaded(used, bar, "Each side: ${used.joinToString(" + ") { num(it) }} on a ${num(bar)} kg bar")
    }
}
