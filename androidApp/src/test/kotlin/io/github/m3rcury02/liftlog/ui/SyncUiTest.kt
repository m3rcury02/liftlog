package io.github.m3rcury02.liftlog.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.data.TestPlans
import io.github.m3rcury02.liftlog.permissions.OnboardingScreen
import io.github.m3rcury02.liftlog.sync.Access
import io.github.m3rcury02.liftlog.sync.FakeDrive
import io.github.m3rcury02.liftlog.sync.FakeGoogle
import io.github.m3rcury02.liftlog.sync.SyncException
import io.github.m3rcury02.liftlog.sync.SyncProblem
import io.github.m3rcury02.liftlog.ui.theme.LiftLogTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Backing up to Google Drive, from the screens (DECISIONS P87). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp")
class SyncUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val google = FakeGoogle()
    private val drive = FakeDrive()
    private val databases = mutableListOf<LiftLogDatabase>()

    private fun phone(withLog: Boolean): AppContainer {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db =
            Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build().also {
                databases += it
            }
        val c = AppContainer(context, db, google, drive)
        c.prefs.batteryGuideShown = true
        if (withLog) {
            runBlocking {
                val p = c.backups.preview(TestPlans.realBackup)
                c.backups.apply(p.check.backup!!, p.merge!!, now = 50)
            }
        }
        return c
    }

    @After
    fun tearDown() = databases.forEach { it.close() }

    private fun waitFor(text: String) =
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun openSettings(c: AppContainer) = compose.setContent { LiftLogTheme { AppRoot(c, startScreen = Screens.SETTINGS) } }

    @Test
    fun signInSyncSignOutAndDelete() {
        openSettings(phone(withLog = true))
        compose.onNodeWithTag("google-sign-in").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        waitFor("Backed up to Google Drive")
        compose.onNodeWithText("Last synced today at", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("lifter@example.com", substring = true).assertExists()
        compose.onNodeWithTag("google-sign-in").assertDoesNotExist()
        assertEquals(142, drive.doc().log.sumOf { it.entry.sets.size })

        compose.onNodeWithTag("sign-out").performScrollTo().performClick()
        compose.onNodeWithTag("google-sign-in").performScrollTo().performClick()
        waitFor("Backed up to Google Drive")
        compose.onNodeWithTag("delete-copy").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, drive.files.size)
        compose.onNodeWithTag("delete-copy").performScrollTo().performClick()
        compose.onNodeWithTag("confirm-delete-copy").performClick()
        waitFor("Sign in with Google")
        assertTrue(drive.files.isEmpty())
    }

    @Test
    fun aBackupThatStoppedWorkingShowsOnEveryPlace() {
        val c = phone(withLog = true)
        runBlocking { c.sync.signIn(Access.Granted("t")).join() }
        compose.setContent { LiftLogTheme { AppRoot(c) } }
        compose.onNodeWithContentDescription("Your backup needs attention", useUnmergedTree = true).assertDoesNotExist()
        drive.before = { throw SyncException(SyncProblem.DRIVE_FULL) }
        runBlocking { c.sync.sync() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Your backup needs attention", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("nav-settings").performClick()
        compose.onNodeWithText("Not synced").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Your Google Drive is full.", substring = true).assertExists()
        drive.before = {}
        compose.onNodeWithTag("sync-now").performClick()
        waitFor("Backed up to Google Drive")
    }

    @Test
    fun signingInAgainIsOneTapOnTheProblem() {
        val c = phone(withLog = true)
        runBlocking {
            c.sync.signIn(Access.Granted("t")).join()
            google.next = { Access.Failed(SyncProblem.SIGN_IN) }
            c.sync.sync()
        }
        google.next = { Access.Granted("t2") }
        google.asked.clear()
        openSettings(c)
        compose.onNodeWithTag("sync-now").performScrollTo().performClick()
        waitFor("Backed up to Google Drive")
        assertEquals(null, google.asked.first()) // the choice of account, not a silent retry
    }

    @Test
    fun aBuildGoogleDoesNotKnowSaysSo() {
        google.next = { Access.Failed(SyncProblem.NOT_SET_UP) }
        openSettings(phone(withLog = false))
        compose.onNodeWithTag("google-sign-in").performScrollTo().performClick()
        waitFor("isn’t ready in this version")
    }

    @Test
    fun aNewPhoneGetsThePlanBackInTheSetup() {
        val old = phone(withLog = true)
        runBlocking { old.sync.signIn(Access.Granted("t")).join() }
        old.sync.signOut()
        val new = phone(withLog = false)
        compose.setContent {
            LiftLogTheme {
                val plan by new.plans.current.collectAsStateWithLifecycle(null)
                OnboardingScreen(new.permissions, timer = null, hasPlan = plan != null, battery = false, sync = new.sync) {}
            }
        }
        repeat(3) { compose.onNodeWithTag("setup-next").performScrollTo().performClick() }
        compose.onNodeWithText("Used Restbell before?").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("google-sign-in").performScrollTo().performClick()
        waitFor("You’re all set")
    }

    @Test
    fun anAccountWithoutACopySaysSoInTheSetup() {
        val new = phone(withLog = false)
        compose.setContent {
            LiftLogTheme { OnboardingScreen(new.permissions, timer = null, hasPlan = false, battery = false, sync = new.sync) {} }
        }
        repeat(3) { compose.onNodeWithTag("setup-next").performScrollTo().performClick() }
        compose.onNodeWithTag("google-sign-in").performScrollTo().performClick()
        waitFor("There’s no plan in this Google account yet")
        compose.onNodeWithTag("setup-plan").assertExists()
    }
}
