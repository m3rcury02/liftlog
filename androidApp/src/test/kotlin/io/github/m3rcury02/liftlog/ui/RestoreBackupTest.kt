package io.github.m3rcury02.liftlog.ui

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.ui.settings.lastBackupDate
import io.github.m3rcury02.liftlog.ui.settings.noteRestoredBackup
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.OffsetDateTime

/** Restoring a backup and the backup reminder (DECISIONS P75). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RestoreBackupTest {
    private lateinit var db: LiftLogDatabase
    private lateinit var container: AppContainer
    private val file = File(System.getProperty("liftlog.repoRoot"), "examples/history-backup.json")

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db)
        container.prefs.lastBackupAt = 0
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun restoringOntoANewPhoneCountsAsTheLastBackup() {
        val backup = runBlocking { container.backups.preview(file.readText()) }.check.backup!!
        noteRestoredBackup(container, backup, phoneHadLog = false)
        assertEquals(OffsetDateTime.parse(backup.exportedAt).toInstant().toEpochMilli(), container.prefs.lastBackupAt)
        assertEquals("2026-11-19T06:12:57+00:00", backup.exportedAt)
    }

    @Test
    fun restoringOntoAPhoneWithItsOwnLogDoesNot() {
        val backup = runBlocking { container.backups.preview(file.readText()) }.check.backup!!
        noteRestoredBackup(container, backup, phoneHadLog = true)
        assertNull(lastBackupDate(container))
    }
}
