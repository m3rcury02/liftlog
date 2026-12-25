package io.github.m3rcury02.liftlog.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.debug.DebugTools
import io.github.m3rcury02.liftlog.permissions.BatteryGuideDialog
import io.github.m3rcury02.liftlog.permissions.OemBatteryGuide
import io.github.m3rcury02.liftlog.ui.all.AllLiftsScreen
import io.github.m3rcury02.liftlog.ui.common.Arrive
import io.github.m3rcury02.liftlog.ui.day.DayModel
import io.github.m3rcury02.liftlog.ui.day.LiftScreen
import io.github.m3rcury02.liftlog.ui.day.NextSetButton
import io.github.m3rcury02.liftlog.ui.day.RestControls
import io.github.m3rcury02.liftlog.ui.day.WorkoutPlace
import io.github.m3rcury02.liftlog.ui.editor.EditLiftScreen
import io.github.m3rcury02.liftlog.ui.editor.EditorViewModel
import io.github.m3rcury02.liftlog.ui.editor.PlanEditorScreen
import io.github.m3rcury02.liftlog.ui.help.HelpScreen
import io.github.m3rcury02.liftlog.ui.plan.ImportScreen
import io.github.m3rcury02.liftlog.ui.plan.Origin
import io.github.m3rcury02.liftlog.ui.plan.PlanHelperScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanViewModel
import io.github.m3rcury02.liftlog.ui.progress.ProgressScreen
import io.github.m3rcury02.liftlog.ui.rest.RestBar
import io.github.m3rcury02.liftlog.ui.settings.SettingsScreen

/** The screens. A short list of names is the back stack; no navigation library: the app has only a few. */
object Screens {
    const val WORKOUT = "workout"
    const val LIFTS = "lifts"
    const val TIMER_TEST = "timer-test"
    const val PLAN = "plan"
    const val IMPORT = "import"
    const val PROGRESS = "progress:"
    const val SETTINGS = "settings"
    const val EDITOR = "editor"
    const val EDIT_LIFT = "edit:"
    const val HELP = "help"
    const val HELPER = "helper"

    fun editLift(dayId: String, exerciseId: String) = "$EDIT_LIFT$dayId:$exerciseId"

    fun progress(exerciseId: String) = PROGRESS + exerciseId

    /** The four places in the bottom bar; every other screen opens on top of one. */
    val places = mapOf(WORKOUT to Place.WORKOUT, LIFTS to Place.PROGRESS, PLAN to Place.PLAN, SETTINGS to Place.SETTINGS)
}

/**
 * The app after the setup: the four places with the running rest under them, and the screens that
 * open on top (the logger, an import, a lift's settings…), which have the whole window.
 */
@Composable
fun AppRoot(
    container: AppContainer,
    startScreen: String = Screens.WORKOUT,
    onSetup: () -> Unit = {},
    sharedText: String? = null,
    onSharedTextUsed: () -> Unit = {},
    openNext: Boolean = false,
    onOpenNextUsed: () -> Unit = {},
    vm: WorkoutViewModel = viewModel(factory = WorkoutViewModel.factory(container)),
) {
    val planVm: PlanViewModel = viewModel(factory = PlanViewModel.factory(container))
    val editorVm: EditorViewModel = viewModel(factory = EditorViewModel.factory(container))
    var stack by
        rememberSaveable(stateSaver = listSaver<List<String>, String>({ it }, { it })) {
            mutableStateOf(if (startScreen in Screens.places) listOf(startScreen) else listOf(Screens.WORKOUT, startScreen))
        }
    // Keeps each screen's scroll position while another is in front of it.
    val kept = rememberSaveableStateHolder()
    var direction by remember { mutableIntStateOf(1) }
    val open = { s: String ->
        direction = 1
        if (stack.last() != s) stack = stack + s
    }
    val back = {
        direction = -1
        kept.removeState(stack.last())
        stack = if (stack.size > 1) stack.dropLast(1) else listOf(Screens.WORKOUT)
    }
    val goTo = { place: String ->
        stack.filterNot { it in Screens.places }.forEach(kept::removeState)
        stack = listOf(place)
    }
    val home = { goTo(Screens.WORKOUT) }

    val data by vm.data.collectAsStateWithLifecycle()
    val timer by container.timer.state.collectAsStateWithLifecycle()
    val sync by container.sync.state.collectAsStateWithLifecycle()
    // One queue for the whole app: a message waits until a screen that shows messages is in front.
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshToday() }

    // Text shared to Restbell from another app (an AI's answer): straight to the check (DECISIONS P67).
    LaunchedEffect(sharedText) {
        if (sharedText != null) {
            planVm.startImport(sharedText)
            open(Screens.IMPORT)
            onSharedTextUsed()
        }
    }
    val openNextSet = {
        val t = timer
        if (vm.openNextSet(t?.dayId)) {
            home()
            if (t?.isOver(System.currentTimeMillis()) == true) container.timer.skip()
        }
    }
    // The "Rest over" notification was tapped (SPEC 7.1). Wait for the data, then go to the set.
    LaunchedEffect(openNext, data?.plan?.id) {
        if (openNext && data?.plan != null) {
            openNextSet()
            onOpenNextUsed()
        }
    }

    val screen = stack.last()
    val place = Screens.places[screen]
    val dayId = data?.let(vm::currentDayId)
    val day = remember(data, dayId) { data?.let { d -> dayId?.let { DayModel.build(d, it) } } }
    val lift = if (place == Place.WORKOUT) vm.openLift?.let { day?.lift(it) } else null

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Arrive(
            on =
                if (lift != null) {
                    "logger"
                } else if (place != null) {
                    "places"
                } else {
                    screen
                },
            modifier = Modifier.fillMaxSize(),
            fromX = if (place != null && lift == null) 0.dp else 24.dp * direction,
        ) {
            if (lift != null && day != null) {
                LiftScreen(
                    vm = vm,
                    day = day,
                    l = lift,
                    rest =
                        RestControls(
                            timer = timer,
                            onAdjust = { container.timer.adjust(it) },
                            onSkip = { container.timer.skip() },
                            soundOn = container.prefs.soundOn,
                            onSound = { container.prefs.soundOn = it },
                        ),
                    snackbar = snackbar,
                    onBack = { vm.openLift = null },
                    onProgress = { open(Screens.progress(lift.id)) },
                    onEdit = { open(Screens.editLift(day.day.id, lift.id)) },
                )
            } else if (place != null) {
                AppFrame(
                    place,
                    onPlace = { p -> goTo(Screens.places.entries.first { it.value == p }.key) },
                    backupProblem = sync.needsAttention(System.currentTimeMillis()),
                    bottom = {
                        val t = timer
                        if (t != null) {
                            RestBar(t, onSkip = { container.timer.skip() }, onOpen = openNextSet)
                        } else if (place == Place.WORKOUT && day != null) {
                            NextSetButton(day, onGo = {
                                direction = 1
                                vm.goTo(it)
                            })
                        }
                    },
                ) {
                    Arrive(place, Modifier.fillMaxSize(), fromY = 8.dp) {
                        kept.SaveableStateProvider(screen) {
                            when (place) {
                                Place.WORKOUT ->
                                    WorkoutPlace(
                                        container,
                                        vm,
                                        data,
                                        day,
                                        snackbar,
                                        onOpen = open,
                                        onPlans = { goTo(Screens.PLAN) },
                                        onLift = {
                                            direction = 1
                                            vm.openLift = it
                                        },
                                    )
                                Place.PROGRESS ->
                                    AllLiftsScreen(
                                        vm,
                                        data,
                                        snackbar,
                                        onBack = home,
                                        onMakePlan = { open(Screens.HELPER) },
                                        onLogIt = { d, ex ->
                                            vm.selectTab(d)
                                            vm.openLift = ex
                                            home()
                                        },
                                    )
                                Place.PLAN ->
                                    PlanScreen(
                                        planVm,
                                        onImport = { open(Screens.IMPORT) },
                                        onEdit = { open(Screens.EDITOR) },
                                        onBack = home,
                                        onHelper = { open(Screens.HELPER) },
                                        onUsed = { msg ->
                                            vm.message(msg)
                                            home()
                                        },
                                    )
                                Place.SETTINGS ->
                                    SettingsScreen(
                                        container,
                                        onReviewBackupPlan = { json ->
                                            planVm.startImport(json, Origin.BACKUP)
                                            open(Screens.IMPORT)
                                        },
                                        onBack = home,
                                        trackEffort = vm.trackEffort(),
                                        onHelp = { open(Screens.HELP) },
                                    )
                            }
                        }
                    }
                }
            } else {
                kept.SaveableStateProvider(screen) {
                    when {
                        screen == Screens.TIMER_TEST -> {
                            BackHandler(onBack = back)
                            DebugTools.TimerTestScreen(container)
                        }
                        screen == Screens.HELPER -> PlanHelperScreen(planVm, onReview = { open(Screens.IMPORT) }, onBack = back)
                        screen == Screens.EDITOR ->
                            PlanEditorScreen(editorVm, onEditLift = { d, e -> open(Screens.editLift(d, e)) }, onBack = back)
                        screen == Screens.HELP -> HelpScreen(onSetup = onSetup, onPlan = { goTo(Screens.PLAN) }, onBack = back)
                        screen == Screens.IMPORT ->
                            ImportScreen(
                                planVm,
                                onDone = { msg ->
                                    vm.message(msg)
                                    home()
                                },
                                onBack = back,
                            )
                        screen.startsWith(Screens.PROGRESS) ->
                            ProgressScreen(vm, screen.removePrefix(Screens.PROGRESS), onBack = back, snackbar = snackbar)
                        screen.startsWith(Screens.EDIT_LIFT) -> {
                            val (d, ex) = screen.removePrefix(Screens.EDIT_LIFT).split(':', limit = 2)
                            EditLiftScreen(editorVm, d, ex, onBack = back)
                        }
                    }
                }
            }
        }
    }

    vm.correction?.let { CorrectionDialog(vm, it) }

    // Once, on phones whose battery savers are known to stop alarms (SPEC 7.2).
    var batteryGuide by remember { mutableStateOf(OemBatteryGuide.needsGuide && !container.prefs.batteryGuideShown) }
    if (batteryGuide && place == Place.WORKOUT) {
        BatteryGuideDialog {
            container.prefs.batteryGuideShown = true
            batteryGuide = false
        }
    }
}
