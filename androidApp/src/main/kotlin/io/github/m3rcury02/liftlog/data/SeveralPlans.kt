package io.github.m3rcury02.liftlog.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Version 1 → 2: several plans (DECISIONS P72). Everything on the phone so far becomes the first
 * plan: its versions, sessions, cycle dates and hand edits. Only adds; no table is rebuilt and
 * nothing is dropped.
 */
internal object SeveralPlans : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `saved_plan` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
               `created_at` INTEGER NOT NULL, `is_active` INTEGER NOT NULL, `removed` INTEGER NOT NULL,
               `block_start` TEXT, `early_deload_week` TEXT, `hand_edits` TEXT NOT NULL)""",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_saved_plan_created_at` ON `saved_plan` (`created_at`)")
        db.execSQL("ALTER TABLE `plan_version` ADD COLUMN `plan_id` INTEGER REFERENCES `saved_plan`(`id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_plan_version_plan_id` ON `plan_version` (`plan_id`)")
        db.execSQL("ALTER TABLE `session` ADD COLUMN `plan_id` INTEGER REFERENCES `saved_plan`(`id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_plan_id` ON `session` (`plan_id`)")
        db.execSQL("DROP INDEX IF EXISTS `index_session_date_day_id`")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_session_date_day_id_plan_id` ON `session` (`date`, `day_id`, `plan_id`)")

        // No plan yet: nothing to move. The first plan will take the dates and any history.
        val firstImport =
            db.query("SELECT MIN(imported_at) FROM plan_version").use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }
                ?: return
        db.execSQL(
            """INSERT INTO saved_plan (id, created_at, is_active, removed, block_start, early_deload_week, hand_edits)
               VALUES (1, ?, 1, 0, (SELECT block_start FROM settings WHERE id = 1), (SELECT early_deload_week FROM settings WHERE id = 1), ?)""",
            arrayOf<Any?>(firstImport, handEdits(db)),
        )
        db.execSQL("UPDATE plan_version SET plan_id = 1")
        db.execSQL("UPDATE session SET plan_id = 1")
    }

    private fun handEdits(db: SupportSQLiteDatabase): String =
        db.query("SELECT id, user_edited_fields FROM exercise").use { c ->
            Mappers.encodeEdits(
                buildMap { while (c.moveToNext()) put(c.getString(0), Mappers.decodeList(c.getString(1)).toSet()) },
            )
        }
}
