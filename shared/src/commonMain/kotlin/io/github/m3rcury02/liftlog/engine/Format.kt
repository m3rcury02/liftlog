package io.github.m3rcury02.liftlog.engine

import kotlin.math.max
import kotlin.math.roundToLong

/** Number formatting and rounding, as the prototype does it (reference: num, roundTo, fmtClock). */
object Format {
    /** "52.5", "50", "1.25": at most 2 decimals, no trailing zeros. */
    fun num(n: Double): String {
        val r = (n * 100).roundToLong()
        val whole = r / 100
        val frac = kotlin.math.abs(r % 100)
        val sign = if (r < 0 && whole == 0L) "-" else ""
        return when {
            frac == 0L -> "$sign$whole"
            frac % 10 == 0L -> "$sign$whole.${frac / 10}"
            else -> "$sign$whole.${frac.toString().padStart(2, '0')}"
        }
    }

    /** Round to the nearest step, then to 2 decimals. */
    fun roundTo(x: Double, step: Double): Double = ((x / step).roundHalfUp() * step * 100).roundHalfUp() / 100.0

    /** "1:30". */
    fun clock(sec: Int): String {
        val s = max(0, sec)
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }

    /**
     * A typed weight (prototype parseWeight): up to 4 digits and 3 decimals, comma or dot, at
     * most 1000 kg. Null if it isn't one.
     */
    fun parseWeight(raw: String?): Double? {
        val s = raw.orEmpty().trim().replace(',', '.')
        if (!Regex("""^\d{1,4}(\.\d{0,3})?$""").matches(s)) return null
        val n = s.toDouble()
        return if (n <= 1000) (n * 1000).roundHalfUp() / 1000 else null
    }

    /** JavaScript's Math.round: halves go up (towards +∞). */
    fun Double.roundHalfUp(): Double = kotlin.math.floor(this + 0.5)
}
