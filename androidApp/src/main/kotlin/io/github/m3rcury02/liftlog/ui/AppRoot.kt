package io.github.m3rcury02.liftlog.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.debug.DebugTools
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.engine.Order
import io.github.m3rcury02.liftlog.permissions.BatteryGuideDialog
import io.github.m3rcury02.liftlog.permissions.OemBatteryGuide
import io.github.m3rcury02.liftlog.permissions.TimerReliabilityBanner
import io.github.m3rcury02.liftlog.ui.all.AllLiftsScreen
import io.github.m3rcury02.liftlog.ui.day.DayModel
import io.github.m3rcury02.liftlog.ui.day.DayScreen
import io.github.m3rcury02.liftlog.ui.day.WorkoutData
import io.github.m3rcury02.liftlog.ui.editor.EditLiftScreen
import io.github.m3rcury02.liftlog.ui.editor.EditorViewModel
import io.github.m3rcury02.liftlog.ui.editor.PlanEditorScreen
import io.github.m3rcury02.liftlog.ui.plan.ImportScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanViewModel
import io.github.m3rcury02.liftlog.ui.progress.ProgressScreen
import io.github.m3rcury02.liftlog.ui.rest.RestBar
import io.github.m3rcury02.liftlog.ui.settings.SettingsScreen
import io.github.m3rcury02.liftlog.ui.theme.DisplayFamily
import io.github.m3rcury02.liftlog.ui.theme.Lift

/** Top-level screens. Plain state, no navigation library: the app has only a few. */
object Screens {
    const val WORKOUT = "workout"
    const val TIMER_TEST = "timer-test"
    const val PLAN = "plan"
    const val IMPORT = "import"
    const val PROGRESS = "progress:"
    const val SETTINGS = "settings"
    const val EDITOR = "editor"
    const val EDIT_LIFT = "edit:"

    fun editLift(dayId: String, exerciseId: String) = "$EDIT_LIFT$dayId:$exerciseId"

    fun progress(exerciseId: String) = PROGRESS + exerciseId
}

@Composable
fun AppRoot(container: AppContainer) {
    val vm: WorkoutViewModel = viewModel(factory = WorkoutViewModel.factory(container))
    val planVm: PlanViewModel = viewModel(factory = PlanViewModel.factory(container))
    val editorVm: EditorViewModel = viewModel(factory = EditorViewModel.factory(container))
    var screen by rememberSaveable { mutableStateOf(Screens.WORKOUT) }
    val home = { screen = Screens.WORKOUT }
    when (screen) {
        Screens.TIMER_TEST -> {
            BackHandler(onBack = home)
            DebugTools.TimerTestScreen(container)
        }
        Screens.PLAN -> PlanScreen(planVm, onImport = { screen = Screens.IMPORT }, onEdit = { screen = Screens.EDITOR }, onBack = home)
        Screens.EDITOR ->
            PlanEditorScreen(editorVm, onEditLift = { d, e -> screen = Screens.editLift(d, e) }, onBack = {
                screen =
                    Screens.PLAN
            })
        Screens.SETTINGS ->
            SettingsScreen(
                container,
                onReviewBackupPlan = { json ->
                    planVm.startImport(json)
                    screen = Screens.IMPORT
                },
                onBack = home,
            )
        Screens.IMPORT ->
            ImportScreen(
                planVm,
                onDone = { msg ->
                    vm.message(msg)
                    home()
                },
                onBack = { screen = Screens.PLAN },
            )
        else ->
            if (screen.startsWith(Screens.PROGRESS)) {
                ProgressScreen(vm, screen.removePrefix(Screens.PROGRESS), onBack = home)
            } else if (screen.startsWith(Screens.EDIT_LIFT)) {
                val (dayId, exId) = screen.removePrefix(Screens.EDIT_LIFT).split(':', limit = 2)
                EditLiftScreen(editorVm, dayId, exId, onBack = home)
            } else {
                WorkoutShell(container, vm, onNavigate = { screen = it })
            }
    }
}

@Composable
fun WorkoutShell(container: AppContainer, vm: WorkoutViewModel, onNavigate: (String) -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val timer by container.timer.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshToday() }

    val menu =
        buildList<Pair<String, () -> Unit>> {
            add("Plan" to { onNavigate(Screens.PLAN) })
            add("Settings" to { onNavigate(Screens.SETTINGS) })
            addAll(DebugTools.menu(container, scope, vm::message) { onNavigate(Screens.TIMER_TEST) })
        }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = { Header(data, vm, menu) },
        bottomBar = {
            timer?.let { t ->
                RestBar(
                    timer = t,
                    soundOn = container.prefs.soundOn,
                    onMinus = { container.timer.adjust(-15) },
                    onPlus = { container.timer.adjust(15) },
                    onSkip = { container.timer.skip() },
                    onUpNext = {
                        val d = data ?: return@RestBar
                        val dayId = t.dayId ?: vm.currentDayId(d) ?: return@RestBar
                        if (vm.selectedTab != dayId) vm.selectTab(dayId)
                        if (t.isOver(System.currentTimeMillis())) container.timer.skip()
                        DayModel.build(d, dayId)?.next?.let { vm.goTo(it) }
                    },
                    onSound = { container.prefs.soundOn = it },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val d = data
        when {
            d == null ->
                Notice(
                    "Loading your lifts",
                    "Each lift will show the last weight and reps you logged and what to aim for today.",
                    padding,
                )
            d.plan == null ->
                Notice(
                    "No lifts yet",
                    "Bring in your training plan: on the Plan screen, copy the conversion prompt, paste it into Claude or " +
                        "ChatGPT with your plan, then import the reply." +
                        if (DebugTools.ENABLED) " In this debug build you can also load the sample backup from the menu (⋮)." else "",
                    padding,
                    action = "Go to Plan" to { onNavigate(Screens.PLAN) },
                )
            else -> {
                val dayId = vm.currentDayId(d) ?: return@Scaffold
                if (dayId == WorkoutViewModel.ALL) {
                    AllLiftsScreen(vm, d, padding, onLogIt = { day, ex ->
                        vm.selectTab(day)
                        vm.openLift = ex
                    })
                } else {
                    val model = remember(d, dayId) { DayModel.build(d, dayId) } ?: return@Scaffold
                    DayScreen(
                        vm,
                        model,
                        padding,
                        header = { TimerReliabilityBanner(container.permissions) },
                        onProgress = { onNavigate(Screens.progress(it)) },
                        onEdit = { onNavigate(Screens.editLift(dayId, it)) },
                    )
                }
            }
        }
    }

    vm.correction?.let { CorrectionDialog(vm, it) }

    // Once, on phones whose battery savers are known to stop alarms (SPEC 7.2).
    var batteryGuide by remember { mutableStateOf(OemBatteryGuide.needsGuide && !container.prefs.batteryGuideShown) }
    if (batteryGuide) {
        BatteryGuideDialog {
            container.prefs.batteryGuideShown = true
            batteryGuide = false
        }
    }
}

@Composable
private fun Header(data: WorkoutData?, vm: WorkoutViewModel, menu: List<Pair<String, () -> Unit>>) {
    val c = Lift.colors
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(c.bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("RESTBELL", fontSize = 32.sp, fontFamily = DisplayFamily, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
                data?.let {
                    summary(it)
                }?.let { Text(it, fontSize = 14.sp, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            if (menu.isNotEmpty()) {
                Box {
                    IconButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = "More options" }) {
                        Text("⋮", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        menu.forEach { (label, action) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                open = false
                                action()
                            })
                        }
                    }
                }
            }
        }
        val plan = data?.plan?.plan
        if (data != null && plan != null) {
            val selected = vm.currentDayId(data)
            val next = Order.nextDay(plan.days, data.history, data.today).id
            val tabs = plan.days.map { it.id to it.name } + (WorkoutViewModel.ALL to "All lifts")
            val index = tabs.indexOfFirst { it.first == selected }.coerceAtLeast(0)
            val tabContent: @Composable () -> Unit = {
                tabs.forEach { (id, name) ->
                    Tab(
                        selected = id == selected,
                        onClick = { vm.selectTab(id) },
                        modifier = Modifier.testTag("tab-$id"),
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                                if (id == next) {
                                    Box(
                                        Modifier.size(8.dp).background(c.accent, CircleShape).semantics { contentDescription = "next up" },
                                    )
                                }
                            }
                        },
                    )
                }
            }
            // Up to 4 days fit as fixed tabs at 320 dp; more scroll sideways (DECISIONS P29).
            if (plan.days.size <= 4) {
                PrimaryTabRow(selectedTabIndex = index, containerColor = c.bg) { tabContent() }
            } else {
                PrimaryScrollableTabRow(selectedTabIndex = index, containerColor = c.bg, edgePadding = 8.dp) { tabContent() }
            }
        }
        HorizontalDivider(color = c.line)
    }
}

/** "Training today: Day A" / "Next up: Day B · last session Mon 16 Nov" (prototype renderSummary). */
private fun summary(d: WorkoutData) =
    run {
        val plan = d.plan?.plan ?: return@run null
        val last = Order.lastSession(d.history)
        val dayName = { id: String -> plan.day(id)?.name ?: "Day $id" }
        if (last != null && last.date == d.today) {
            buildAnnotatedString {
                append("Training today: ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(dayName(last.dayId)) }
            }
        } else {
            buildAnnotatedString {
                append("Next up: ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(Order.nextDay(plan.days, d.history, d.today).name) }
                append(if (last != null) " · last session ${Dates.day(last.date, d.today)}" else " · no sessions yet")
            }
        }
    }

@Composable
fun Notice(title: String, body: String, padding: PaddingValues, action: Pair<String, () -> Unit>? = null) {
    val c = Lift.colors
    Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(c.surface, MaterialTheme.shapes.large)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title.uppercase(), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text(body, color = c.muted)
            action?.let { (label, onClick) ->
                Button(onClick = onClick, modifier = Modifier.padding(top = 8.dp).testTag("notice-action")) {
                    Text(label, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
