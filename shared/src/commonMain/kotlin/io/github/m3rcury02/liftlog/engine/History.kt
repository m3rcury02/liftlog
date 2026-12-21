package io.github.m3rcury02.liftlog.engine

import io.github.m3rcury02.liftlog.backup.Backup
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus

data class LoggedSet(val weightKg: Double, val reps: Int, val rir: Int?)

/**
 * One exercise in one session, as the engine sees history: what the prototype called an entry.
 * History belongs to [exerciseId], never to a plan, day or position (SPEC 4).
 */
data class SessionLog(
    val exerciseId: String,
    val date: LocalDate,
    /** The plan day id it was done under. */
    val dayId: String,
    val sets: List<LoggedSet>,
    /** Epoch ms of the latest set logged (not changed by corrections). */
    val t: Long,
    /** The saved plan it was done under, which says what [dayId] means. Null: before there was a plan. */
    val planId: Long? = null,
) {
    /** Set 1's weight is the session's working weight (DECISIONS D1). */
    val workingWeight: Double get() = sets.firstOrNull()?.weightKg ?: 0.0

    val reps: List<Int> get() = sets.map { it.reps }

    val rir: List<Int?> get() = sets.map { it.rir }
}

/** One plan's training-cycle dates (SPEC 5: settings; one set per plan, DECISIONS P72). */
data class ProgramSettings(
    /** Monday of block 1's first week. */
    val blockStart: LocalDate? = null,
    /** Monday of a "Deload this week" (SPEC 6.4). */
    val earlyDeloadWeek: LocalDate? = null,
)

object History {
    /** Oldest first: by date, then by time (prototype normLog). */
    val order: Comparator<SessionLog> = compareBy<SessionLog> { it.date }.thenBy { it.t }

    fun fromBackup(b: Backup): List<SessionLog> =
        b.log.map { e ->
            SessionLog(
                e.exercise,
                LocalDate.parse(e.date),
                e.day,
                e.sets.map {
                    LoggedSet(it.weightKg, it.reps, it.rir)
                },
                e.t,
                e.plan ?: b.planId,
            )
        }.sortedWith(order)
}

object Dates {
    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    private fun yearSuffix(d: LocalDate, today: LocalDate) = if (d.year != today.year) " ${d.year}" else ""

    /** "Today", "Yesterday", "Mon 16 Nov" (prototype fmtDay). */
    fun day(d: LocalDate, today: LocalDate): String =
        when {
            d == today -> "Today"
            d == today.minus(1, DateTimeUnit.DAY) -> "Yesterday"
            else -> "${WEEKDAYS[d.dayOfWeek.isoDayNumber - 1]} ${d.day} ${MONTHS[d.month.ordinal]}${yearSuffix(d, today)}"
        }

    /** "16 Nov" (prototype fmtShort). */
    fun short(d: LocalDate, today: LocalDate): String = "${d.day} ${MONTHS[d.month.ordinal]}${yearSuffix(d, today)}"

    /** Weeks start on Monday (SPEC 2). */
    fun mondayOf(d: LocalDate): LocalDate = d.minus(d.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)

    /** Whole weeks from a's week to b's week (prototype weeksBetween). */
    fun weeksBetween(a: LocalDate, b: LocalDate): Int = mondayOf(a).daysUntil(mondayOf(b)).floorDiv(7)
}
