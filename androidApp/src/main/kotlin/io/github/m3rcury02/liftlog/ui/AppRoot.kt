package io.github.m3rcury02.liftlog.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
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
import androidx.compose.ui.semantics.heading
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
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.debug.DebugTools
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.engine.Order
import io.github.m3rcury02.liftlog.permissions.BatteryGuideDialog
import io.github.m3rcury02.liftlog.permissions.OemBatteryGuide
import io.github.m3rcury02.liftlog.permissions.TimerReliabilityBanner
import io.github.m3rcury02.liftlog.ui.all.AllLiftsScreen
import io.github.m3rcury02.liftlog.ui.common.BrandButton
import io.github.m3rcury02.liftlog.ui.common.ExpressiveShapes
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.day.DayModel
import io.github.m3rcury02.liftlog.ui.day.DayScreen
import io.github.m3rcury02.liftlog.ui.day.WorkoutData
import io.github.m3rcury02.liftlog.ui.editor.EditLiftScreen
import io.github.m3rcury02.liftlog.ui.editor.EditorViewModel
import io.github.m3rcury02.liftlog.ui.editor.PlanEditorScreen
import io.github.m3rcury02.liftlog.ui.help.HelpScreen
import io.github.m3rcury02.liftlog.ui.plan.ImportScreen
import io.github.m3rcury02.liftlog.ui.plan.Origin
import io.github.m3rcury02.liftlog.ui.plan.PlanHelperScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanScreen
import io.github.m3rcury02.liftlog.ui.plan.PlanSwitch
import io.github.m3rcury02.liftlog.ui.plan.PlanViewModel
import io.github.m3rcury02.liftlog.ui.plan.rememberPlanSwitcher
import io.github.m3rcury02.liftlog.ui.progress.ProgressScreen
import io.github.m3rcury02.liftlog.ui.rest.RestBar
import io.github.m3rcury02.liftlog.ui.settings.SettingsScreen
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
    const val HELP = "help"
    const val HELPER = "helper"

    fun editLift(dayId: String, exerciseId: String) = "$EDIT_LIFT$dayId:$exerciseId"

    fun progress(exerciseId: String) = PROGRESS + exerciseId
}

@Composable
fun AppRoot(
    container: AppContainer,
    startScreen: String = Screens.WORKOUT,
    onSetup: () -> Unit = {},
    sharedText: String? = null,
    onSharedTextUsed: () -> Unit = {},
) {
    val vm: WorkoutViewModel = viewModel(factory = WorkoutViewModel.factory(container))
    val planVm: PlanViewModel = viewModel(factory = PlanViewModel.factory(container))
    val editorVm: EditorViewModel = viewModel(factory = EditorViewModel.factory(container))
    var screen by rememberSaveable { mutableStateOf(startScreen) }
    val home = { screen = Screens.WORKOUT }
    // Text shared to Restbell from another app (an AI's answer): straight to the check (DECISIONS P67).
    LaunchedEffect(sharedText) {
        if (sharedText != null) {
            planVm.startImport(sharedText)
            screen = Screens.IMPORT
            onSharedTextUsed()
        }
    }
    when (screen) {
        Screens.TIMER_TEST -> {
            BackHandler(onBack = home)
            DebugTools.TimerTestScreen(container)
        }
        Screens.PLAN ->
            PlanScreen(
                planVm,
                onImport = { screen = Screens.IMPORT },
                onEdit = { screen = Screens.EDITOR },
                onBack = home,
                onHelper = { screen = Screens.HELPER },
                onUsed = { msg ->
                    vm.message(msg)
                    home()
                },
            )
        Screens.HELPER -> PlanHelperScreen(planVm, onReview = { screen = Screens.IMPORT }, onBack = { screen = Screens.PLAN })
        Screens.EDITOR ->
            PlanEditorScreen(editorVm, onEditLift = { d, e -> screen = Screens.editLift(d, e) }, onBack = {
                screen =
                    Screens.PLAN
            })
        Screens.SETTINGS ->
            SettingsScreen(
                container,
                onReviewBackupPlan = { json ->
                    planVm.startImport(json, Origin.BACKUP)
                    screen = Screens.IMPORT
                },
                onBack = home,
                trackEffort = vm.trackEffort(),
                onHelp = { screen = Screens.HELP },
            )
        Screens.HELP -> HelpScreen(onSetup = onSetup, onPlan = { screen = Screens.PLAN }, onBack = home)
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

    val debugMenu = DebugTools.menu(container, scope, vm::message) { onNavigate(Screens.TIMER_TEST) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            Header(
                data,
                vm,
                onPlan = { onNavigate(Screens.PLAN) },
                onSettings = { onNavigate(Screens.SETTINGS) },
                onHelp = { onNavigate(Screens.HELP) },
                debugMenu = debugMenu,
            )
        },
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
                    "Let’s get your plan",
                    "Restbell needs a workout plan: which lifts, how many sets and reps, and how long to rest. " +
                        "An AI app like ChatGPT or Gemini can make one for you in a few minutes, " +
                        "or put your trainer’s plan into Restbell." +
                        if (DebugTools.ENABLED) " In this debug build you can also load the sample backup from the menu (⋮)." else "",
                    padding,
                    action = "Make my plan" to { onNavigate(Screens.HELPER) },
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

/** The brand row (bell badge, name, Plan and Settings), the summary line and the day buttons. */
@Composable
private fun Header(
    data: WorkoutData?,
    vm: WorkoutViewModel,
    onPlan: () -> Unit,
    onSettings: () -> Unit,
    onHelp: () -> Unit,
    debugMenu: List<Pair<String, () -> Unit>>,
) {
    val c = Lift.colors
    var open by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).background(c.accent, ExpressiveShapes.cookie), contentAlignment = Alignment.Center) {
                Sym(R.drawable.ms_notifications_active_fill1, null, tint = c.onAccent, size = 20.dp)
            }
            Text(
                "Restbell",
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(start = 10.dp).semantics { heading() },
            )
            IconButton(onClick = onHelp, shapes = IconButtonDefaults.shapes(), modifier = Modifier.testTag("help")) {
                Sym(R.drawable.ms_help, "Help")
            }
            IconButton(onClick = onPlan, shapes = IconButtonDefaults.shapes(), modifier = Modifier.testTag("plan")) {
                Sym(R.drawable.ms_list_alt, "My plan")
            }
            IconButton(onClick = onSettings, shapes = IconButtonDefaults.shapes()) { Sym(R.drawable.ms_settings, "Settings") }
            if (debugMenu.isNotEmpty()) {
                Box {
                    IconButton(onClick = { open = true }, shapes = IconButtonDefaults.shapes()) {
                        Sym(R.drawable.ms_more_vert, "More options")
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        debugMenu.forEach { (label, action) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                open = false
                                action()
                            })
                        }
                    }
                }
            }
        }
        if (data != null && data.plans.size > 1) PlanChip(data, vm, onManage = onPlan)
        data?.let { summary(it) }?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        val plan = data?.plan?.plan
        if (data != null && plan != null) {
            val selected = vm.currentDayId(data)
            val next = Order.nextDay(plan.days, data.planHistory, data.today).id
            val tabs = plan.days.map { it.id to it.name } + (WorkoutViewModel.ALL to "All lifts")
            // Up to 4 days fit side by side at 320 dp; more scroll sideways (DECISIONS P29).
            DayButtons(tabs, selected, next, scrollable = plan.days.size > 4, onSelect = vm::selectTab)
        }
    }
}

/** The plan in use, with the others one tap away (DECISIONS P72). Only shown when there are several. */
@Composable
private fun PlanChip(d: WorkoutData, vm: WorkoutViewModel, onManage: () -> Unit) {
    val c = Lift.colors
    var open by remember { mutableStateOf(false) }
    val use = rememberPlanSwitcher(d.today, d::lastUsed, vm::usePlan)
    Box(Modifier.padding(horizontal = 16.dp)) {
        Surface(
            onClick = { open = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier.semantics {
                    contentDescription = "Plan in use: ${d.plan?.plan?.name}. Switch plan"
                }.testTag("plan-switcher"),
        ) {
            Row(
                Modifier.heightIn(min = 48.dp).padding(start = 14.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Sym(R.drawable.ms_swap_horiz, null, tint = c.accentText, size = 20.dp)
                Text(
                    d.plan?.plan?.name.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Sym(R.drawable.ms_expand_more, null, tint = c.muted, size = 20.dp)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            d.plans.forEach { p ->
                DropdownMenuItem(
                    text = {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text(p.plan.name, fontWeight = if (p.active) FontWeight.Bold else null)
                            Text(
                                PlanSwitch.line(p, d.lastUsed(p.id), d.today),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }
                    },
                    leadingIcon = { if (p.active) Sym(R.drawable.ms_check, "In use") else Box(Modifier.size(24.dp)) },
                    onClick = {
                        open = false
                        if (!p.active) use(p)
                    },
                    modifier = Modifier.testTag("use-plan-${p.id}"),
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Manage my plans") },
                leadingIcon = { Sym(R.drawable.ms_list_alt, null) },
                onClick = {
                    open = false
                    onManage()
                },
                modifier = Modifier.testTag("manage-plans"),
            )
        }
    }
}

/** The days as a connected button group (Material 3 Expressive); the next day has a dot. */
@Composable
private fun DayButtons(
    tabs: List<Pair<String, String>>,
    selected: String?,
    next: String,
    scrollable: Boolean,
    onSelect: (String) -> Unit,
) {
    val c = Lift.colors
    val s = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .let { if (scrollable) it.horizontalScroll(rememberScrollState()) else it }
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        tabs.forEachIndexed { i, (id, name) ->
            val checked = id == selected
            ToggleButton(
                checked = checked,
                onCheckedChange = { onSelect(id) },
                modifier =
                    (if (scrollable) Modifier else Modifier.weight(1f))
                        .heightIn(min = 48.dp)
                        .testTag("tab-$id"),
                shapes =
                    when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        tabs.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                colors =
                    ToggleButtonDefaults.colors(
                        containerColor = s.surfaceContainerHigh,
                        contentColor = s.onSurface,
                        checkedContainerColor = c.accent,
                        checkedContentColor = c.onAccent,
                    ),
                contentPadding = PaddingValues(horizontal = if (scrollable) 16.dp else 4.dp),
            ) {
                Text(
                    name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                )
                if (id == next) {
                    Box(
                        Modifier
                            .padding(start = 5.dp)
                            .size(7.dp)
                            .background(if (checked) c.onAccent else c.accentText, CircleShape)
                            .semantics { contentDescription = "next up" },
                    )
                }
            }
        }
    }
}

/** "Training today: Day A" / "Next up: Day B · last session Mon 16 Nov" (prototype renderSummary). */
private fun summary(d: WorkoutData) =
    run {
        val plan = d.plan?.plan ?: return@run null
        val last = Order.lastSession(d.planHistory)
        val dayName = { id: String -> plan.day(id)?.name ?: "Day $id" }
        if (last != null && last.date == d.today) {
            buildAnnotatedString {
                append("Training today: ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(dayName(last.dayId)) }
            }
        } else {
            buildAnnotatedString {
                append("Next up: ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(Order.nextDay(plan.days, d.planHistory, d.today).name) }
                append(
                    when {
                        last != null -> " · last session ${Dates.day(last.date, d.today)}"
                        d.history.isNotEmpty() -> " · no sessions on this plan yet"
                        else -> " · no sessions yet"
                    },
                )
            }
        }
    }

/** An empty state: a shaped badge, a title, a line of help and maybe an action. */
@Composable
fun Notice(title: String, body: String, padding: PaddingValues, action: Pair<String, () -> Unit>? = null) {
    val c = Lift.colors
    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
        LiftCard(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(76.dp).background(c.accent, ExpressiveShapes.sunny), contentAlignment = Alignment.Center) {
                    Sym(R.drawable.ms_fitness_center_fill1, null, tint = c.onAccent, size = 36.dp)
                }
                Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                Text(body, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                action?.let { (label, onClick) ->
                    BrandButton(
                        label,
                        onClick,
                        Modifier.fillMaxWidth().padding(top = 8.dp).testTag("notice-action"),
                        icon = R.drawable.ms_auto_awesome,
                    )
                }
            }
        }
    }
}
