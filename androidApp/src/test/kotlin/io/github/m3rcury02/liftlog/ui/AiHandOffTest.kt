package io.github.m3rcury02.liftlog.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.LiftLogDatabase
import io.github.m3rcury02.liftlog.data.PlanFile
import io.github.m3rcury02.liftlog.data.TestPlans
import io.github.m3rcury02.liftlog.plan.ConversionPrompt
import io.github.m3rcury02.liftlog.plan.PlanRequest
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.ui.common.Links
import io.github.m3rcury02.liftlog.ui.plan.CopiedAnswer
import io.github.m3rcury02.liftlog.ui.plan.ImportScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanHelperScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanViewModel
import io.github.m3rcury02.liftlog.ui.plan.Target
import io.github.m3rcury02.liftlog.ui.theme.LiftLogTheme
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.ByteArrayInputStream

/** Getting a message to the AI and its answer back (DECISIONS P72, P77, P78, P82). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp")
class AiHandOffTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val clipboard = context.getSystemService(ClipboardManager::class.java)
    private lateinit var db: LiftLogDatabase
    private lateinit var container: AppContainer
    private lateinit var vm: PlanViewModel
    private var time = 1_000_000L
    private val travelJson = PlanValidator.encode(TestPlans.travel)
    private val answer = "Here is your plan:\n```json\n$travelJson\n```"

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, LiftLogDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db)
        vm = PlanViewModel(container, now = { time }, today = { LocalDate(2026, 11, 18) })
    }

    @After
    fun tearDown() = db.close()

    private fun waitFor(cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 30_000
        while (!cond()) {
            check(System.currentTimeMillis() < end) { "Timed out waiting" }
            ShadowLooper.idleMainLooper()
            Thread.sleep(10)
        }
    }

    private fun loadHistory() {
        runBlocking {
            val p = container.backups.preview(TestPlans.realBackup)
            container.backups.apply(p.check.backup!!, p.merge!!, now = 1)
        }
        waitFor { vm.current.value != null && vm.plans.value.isNotEmpty() }
    }

    private fun accept(): String {
        var msg: String? = null
        vm.accept { msg = it }
        waitFor { msg != null }
        return msg!!
    }

    // ---------- What to do with the plan ----------

    @Test
    fun aPlanForAnotherPlaceIsAddedNextToTheCurrentOne() {
        loadHistory()
        val gym = vm.current.value!!
        vm.startImport(answer)
        val r = vm.review!!
        assertEquals(Target.ADD_AND_USE, r.target) // it shares almost no lifts with the current plan
        assertNull(r.current)
        assertEquals(setOf("hack-squat", "bench-press"), r.diff.kept.map { it.id }.toSet()) // their history carries on
        assertTrue(r.diff.retired.isEmpty())
        assertEquals("Now using “Travel”. “${gym.plan.name}” is still in My plan.", accept())
        val plans = runBlocking { container.plans.allNow() }
        assertEquals(listOf(gym.plan, TestPlans.travel), plans.map { it.plan })
        assertEquals(listOf(false, true), plans.map { it.active })
        assertEquals(gym.settings, plans[0].settings)
        assertEquals(142, runBlocking { db.log().setCount() })
    }

    @Test
    fun theReviewAsksWhatToDoWithThePlan() {
        loadHistory()
        val gym = vm.current.value!!
        vm.startImport(answer)
        var done: String? = null
        compose.setContent { LiftLogTheme { ImportScreen(vm, onDone = { done = it }, onBack = {}) } }
        compose.onNodeWithTag("target-use").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("target-update").performScrollTo().performClick()
        compose.onNodeWithText("They leave this plan. Their history stays.").performScrollTo().assertExists()
        compose.onNodeWithTag("target-later").performScrollTo().performClick()
        compose.onNodeWithText("Save it for later").performScrollTo().performClick()
        waitFor { done != null }
        assertEquals("Saved “Travel” in My plan. You’re still on “${gym.plan.name}”.", done)
        assertEquals(gym, runBlocking { container.plans.currentPlan() })
    }

    @Test
    fun theStartingChoiceFollowsWhatWasAskedFor() {
        loadHistory()
        val same = vm.exportJson()!!
        vm.startImport(same)
        assertEquals(Target.UPDATE, vm.review!!.target)
        vm.sentToAi(null, PlanRequest.Mode.DESIGN)
        vm.startImport(same)
        val r = vm.review!!
        assertEquals(Target.ADD_AND_USE, r.target)
        assertEquals("${vm.current.value!!.plan.name} (2)", r.plan.name) // a second plan needs a name of its own
        vm.sentToAi(null, PlanRequest.Mode.CHANGE)
        vm.startImport(answer)
        assertEquals(Target.UPDATE, vm.review!!.target)
        // An earlier version can only take the current one's place.
        vm.startImport(answer, io.github.m3rcury02.liftlog.ui.plan.Origin.OLD_VERSION)
        assertFalse(vm.review!!.canAdd)
        assertEquals(Target.UPDATE, vm.review!!.target)
    }

    @Test
    fun theMessageNamesLiftsOutsideThePlan() {
        loadHistory()
        val p = vm.helperPrompt(PlanRequest(PlanRequest.Mode.DESIGN))
        assertTrue(p.contains("- `bench-press`: Bench press (total)"))
        assertTrue(p.contains("- `hack-squat`: Hack squat (total)")) // so are the current plan’s
    }

    // ---------- The copied answer ----------

    private fun copy(text: String, at: Long) {
        clipboard.setPrimaryClip(ClipData.newPlainText("", text))
        clipboard.primaryClipDescription!!.let {
            ClipDescription::class.java.getDeclaredMethod("setTimestamp", Long::class.java).invoke(it, at)
        }
    }

    private fun take() = CopiedAnswer(context, container.prefs) { time }.take()

    @Test
    fun aCopiedAnswerIsPickedUpOnceAfterAMessageWasSent() {
        copy(answer, at = time + 5)
        time += 10
        assertNull("no message was sent, so the clipboard is left alone", take())

        vm.sentToAi("com.openai.chatgpt", PlanRequest.Mode.DESIGN)
        assertNull("copied before the message", take())
        assertEquals(0L, container.prefs.aiClipSeen) // and so not even read

        copy("milk, eggs", at = time + 5)
        assertNull(take())
        copy(vm.helperPrompt(PlanRequest(PlanRequest.Mode.DESIGN)), at = time + 6)
        assertNull("our own message", take())

        copy(answer, at = time + 60)
        time += 100
        assertEquals(answer, take())
        assertNull("handed out once", take())
    }

    @Test
    fun afterADayTheClipboardIsLeftAlone() {
        vm.sentToAi(null, PlanRequest.Mode.DESIGN)
        copy(answer, at = time + 5)
        time += 25 * 60 * 60 * 1000L
        assertNull(take())
        assertEquals(0L, container.prefs.aiClipSeen)
    }

    // ---------- AI apps ----------

    @Test
    fun installedAiAppsGetAButtonTheLastUsedFirst() {
        assertTrue(Links.aiApps(context, null).isEmpty())
        TestPlans.install("com.openai.chatgpt", takesText = true)
        TestPlans.install("com.google.android.apps.bard", takesText = false)
        assertEquals(listOf("ChatGPT", "Gemini"), Links.aiApps(context, null).map { it.name })

        compose.setContent { LiftLogTheme { PlanHelperScreen(vm, onReview = {}, onBack = {}) } }
        compose.onNodeWithTag("helper-design").performScrollTo().performClick()
        repeat(5) { compose.onNodeWithTag("helper-next").performScrollTo().performClick() }
        compose.onNodeWithTag("helper-com.openai.chatgpt").performScrollTo().performClick()
        val sent = shadowOf(context).nextStartedActivity
        assertEquals("com.openai.chatgpt", sent.`package`)
        assertEquals(Intent.ACTION_SEND, sent.action)
        assertTrue(sent.getStringExtra(Intent.EXTRA_TEXT)!!.contains("## HOW TO DESIGN IT"))
        assertEquals(time, container.prefs.aiSentAt)

        // One that takes no messages is opened with the message copied.
        compose.onNodeWithText("Copy it and open Gemini").performScrollTo().performClick()
        val opened = shadowOf(context).nextStartedActivity
        assertEquals("com.google.android.apps.bard", opened.component?.packageName ?: opened.`package`)
        assertTrue(clipboard.primaryClip!!.getItemAt(0).text.contains("## HOW TO DESIGN IT"))
        assertEquals(listOf("Gemini", "ChatGPT"), Links.aiApps(context, vm.lastAiApp).map { it.name })
    }

    // ---------- Links, backups and files ----------

    /** DECISIONS P82: each thing that goes wrong with a free AI app's answer has its own next step. */
    @Test
    fun whatWentWrongIsNamedWithTheNextStep() {
        val answers =
            mapOf(
                "link" to "https://chatgpt.com/share/6741-abc",
                "backup" to TestPlans.realBackup,
                "own_message" to vm.helperPrompt(PlanRequest(PlanRequest.Mode.DESIGN)),
                "no_plan" to "How many days a week can you train?",
                "cut_off" to answer.substring(0, answer.indexOf("\"days\"") + 200),
                "mistakes" to answer.replace("\"sets\": 3", "\"sets\": \"3\""),
            )
        compose.setContent { LiftLogTheme { ImportScreen(vm, onDone = {}, onBack = {}) } }
        answers.forEach { (kind, text) ->
            vm.startImport(text)
            compose.waitForIdle()
            assertNull(kind, vm.review)
            compose.onNodeWithTag("trouble-$kind").performScrollTo().assertExists()
            (answers.keys - kind).forEach { compose.onNodeWithTag("trouble-$it").assertDoesNotExist() }
        }
        vm.startImport(answer)
        assertNull(vm.trouble)
        assertNotNull(vm.review)
    }

    /** The follow-ups are for the open chat: copied, with the AI app brought back and no new chat started. */
    @Test
    fun aFollowUpGoesToTheSameChat() {
        TestPlans.install("com.openai.chatgpt", takesText = true)
        vm.sentToAi("com.openai.chatgpt", PlanRequest.Mode.DESIGN)
        time += 1000
        vm.startImport("How many days a week can you train?")
        compose.setContent { LiftLogTheme { ImportScreen(vm, onDone = {}, onBack = {}) } }
        compose.onNodeWithText("Copy the message and open ChatGPT").performScrollTo().performClick()
        assertEquals(ConversionPrompt.PLAN_NOW_MESSAGE, clipboard.primaryClip!!.getItemAt(0).text.toString())
        val opened = shadowOf(context).nextStartedActivity
        assertEquals(Intent.ACTION_MAIN, opened.action)
        assertEquals("com.openai.chatgpt", opened.component?.packageName ?: opened.`package`)
        assertEquals(time, container.prefs.aiSentAt) // the next answer copied is picked up again
        assertEquals(PlanRequest.Mode.DESIGN.name, container.prefs.aiMode)
    }

    @Test
    fun withoutAnAiAppTheFreeOnesAreOffered() {
        vm.startImport(answer.replace("\"sets\": 3", "\"sets\": \"3\""))
        compose.setContent { LiftLogTheme { ImportScreen(vm, onDone = {}, onBack = {}) } }
        compose.onNodeWithTag("fix-new-chat").performScrollTo().performClick()
        compose.onNodeWithTag("fix-new-get-com.google.android.apps.bard").performScrollTo().performClick()
        assertEquals("market://details?id=com.google.android.apps.bard", shadowOf(context).nextStartedActivity.dataString)
    }

    @Test
    fun aPlanFileIsReadWithinLimits() =
        runBlocking {
            val resolver = context.contentResolver
            val uri = Uri.parse("content://chat/plan.json")
            shadowOf(resolver).registerInputStream(uri, ByteArrayInputStream(travelJson.toByteArray()))
            assertEquals(PlanFile.Text(travelJson), PlanFile.read(resolver, uri))
            val big = Uri.parse("content://chat/film.json")
            shadowOf(resolver).registerInputStream(big, ByteArrayInputStream(ByteArray(PlanFile.MAX_BYTES + 5)))
            assertEquals(PlanFile.Failed("That file is too big to be a plan."), PlanFile.read(resolver, big))
            // An app that fails while it hands over the file doesn't take Restbell down with it.
            val broken = Uri.parse("content://chat/broken.json")
            val failing =
                object : java.io.InputStream() {
                    override fun read(): Int = error("the other app crashed")
                }
            shadowOf(resolver).registerInputStream(broken, failing)
            assertEquals(PlanFile.Failed("Couldn’t open that file."), PlanFile.read(resolver, broken))
            // Restbell's own files aren't reachable through a crafted address.
            val own = Uri.parse("file://${context.filesDir}/safety/x.json")
            assertTrue(PlanFile.read(resolver, own) is PlanFile.Failed)
        }

    @Test
    fun theAppIsOfferedForPlanFilesButNotForEveryTextFile() {
        fun takes(i: Intent) = context.packageManager.queryIntentActivities(i.setPackage(context.packageName), 0).isNotEmpty()

        fun view(type: String) = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://chat/x"), type)
        assertTrue(takes(view("application/json")))
        assertFalse(takes(view("text/plain")))
        assertTrue(takes(Intent(Intent.ACTION_SEND).setType("application/json")))
        assertTrue(takes(Intent(Intent.ACTION_SEND).setType("text/plain")))
        assertNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
    }
}
