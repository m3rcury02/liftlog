package io.github.m3rcury02.liftlog.backup

import io.github.m3rcury02.liftlog.engine.SessionLog
import kotlinx.datetime.LocalDate

/**
 * When to remind the lifter to save a backup file (DECISIONS P75). Restbell keeps everything on
 * the phone and Android's cloud backup is off (P37), so a lost, broken or reset phone loses the
 * whole log unless a backup file exists somewhere else. The reminder comes after a few workouts
 * since the last backup, never more than once a week if dismissed.
 */
object BackupReminder {
    /** About two weeks of training at three workouts a week. */
    const val AFTER_WORKOUTS = 6

    /** "Not now" hides it for this many days. */
    const val SNOOZE_DAYS = 7

    /** Days with something logged after [lastBackup] (all of them if there's never been a backup). */
    fun workoutsSince(history: List<SessionLog>, lastBackup: LocalDate?): Int =
        history.filter { lastBackup == null || it.date > lastBackup }.map { it.date }.toSet().size

    fun due(history: List<SessionLog>, lastBackup: LocalDate?, snoozedUntil: LocalDate?, today: LocalDate): Boolean =
        (snoozedUntil == null || today >= snoozedUntil) && workoutsSince(history, lastBackup) >= AFTER_WORKOUTS
}
