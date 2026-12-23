package io.github.m3rcury02.liftlog.ui.day

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.debug.DebugTools
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.engine.Order
import io.github.m3rcury02.liftlog.permissions.TimerReliabilityBanner
import io.github.m3rcury02.liftlog.ui.Screens
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.ExpressiveShapes
import io.github.m3rcury02.liftlog.ui.common.Notice
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.plan.PlanSwitch
import io.github.m3rcury02.liftlog.ui.plan.rememberPlanSwitcher
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus

/** The Workout place: which plan and day, then that day's lifts (SPEC 8 screen 1, DECISIONS P84). */
@Composable
fun WorkoutPlace(
    container: AppContainer,
    vm: WorkoutViewModel,
    d: WorkoutData?,
    day: DayModel?,
    snackbar: SnackbarHostState,
    onOpen: (String) -> Unit,
    onPlans: () -> Unit,
    onLift: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val debugMenu = DebugTools.menu(container, scope, vm::message) { onOpen(Screens.TIMER_TEST) }
    Column(Modifier.fillMaxSize()) {
        Header(d, vm, onPlans = onPlans, onHelp = { onOpen(Screens.HELP) }, debugMenu = debugMenu)
        Box(Modifier.weight(1f)) {
            when {
                // The database answers within a frame or two: nothing beats a flash of "Loading".
                d == null -> {}
                d.plan == null ->
                    Notice(
                        "Let’s get your plan",
                        "Restbell needs a workout plan: which lifts, how many sets and reps, and how long to rest. " +
                            "An AI app like ChatGPT or Gemini can make one for you in a few minutes, " +
                            "or put your trainer’s plan into Restbell." +
                            if (DebugTools.ENABLED) " In this debug build you can also load the sample backup from the menu (⋮)." else "",
                        action = "Make my plan" to { onOpen(Screens.HELPER) },
                    )
                day != null -> {
                    val after = remember(d) { Order.nextDay(day.program.plan.days, d.planHistory, d.today.plus(1, DateTimeUnit.DAY)).name }
                    key(day.day.id) {
                        DayScreen(day, nextDay = after, onLift = onLift) { TimerReliabilityBanner(container.permissions) }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** The bell, the app's name (or the plan's, when there are several), what's next, and the day buttons. */
@Composable
private fun Header(
    data: WorkoutData?,
    vm: WorkoutViewModel,
    onPlans: () -> Unit,
    onHelp: () -> Unit,
    debugMenu: List<Pair<String, () -> Unit>>,
) {
    val c = Lift.colors
    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).background(c.accent, ExpressiveShapes.cookie), contentAlignment = Alignment.Center) {
                Sym(R.drawable.ms_notifications_active_fill1, null, tint = c.onAccent, size = 22.dp)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                val line = data?.let { summary(it) }
                if (data != null && data.plans.size > 1) {
                    PlanSwitcher(data, vm, line, onManage = onPlans)
                } else {
                    Text(
                        "Restbell",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        modifier = Modifier.semantics { heading() },
                    )
                    line?.let { SummaryText(it) }
                }
            }
            IconButton(onClick = onHelp, shapes = IconButtonDefaults.shapes(), modifier = Modifier.testTag("help")) {
                Sym(R.drawable.ms_help, "Help", tint = c.muted)
            }
            if (debugMenu.isNotEmpty()) DebugMenu(debugMenu)
        }
        val plan = data?.plan?.plan
        if (data != null && plan != null) {
            val next = Order.nextDay(plan.days, data.planHistory, data.today).id
            // Up to 4 days fit side by side at 320 dp; more scroll sideways (DECISIONS P29).
            DayButtons(
                plan.days.map { it.id to it.name },
                vm.currentDayId(data),
                next,
                scrollable = plan.days.size > 4,
                onSelect = vm::selectTab,
            )
        }
    }
}

@Composable
private fun DebugMenu(items: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, shapes = IconButtonDefaults.shapes()) {
            Sym(R.drawable.ms_more_vert, "More options", tint = Lift.colors.muted)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { (label, action) ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    open = false
                    action()
                })
            }
        }
    }
}

@Composable
private fun SummaryText(text: AnnotatedString) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = Lift.colors.muted,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The plan in use as the title, with the others one tap away (DECISIONS P72). Only when there are several. */
@Composable
private fun PlanSwitcher(d: WorkoutData, vm: WorkoutViewModel, line: AnnotatedString?, onManage: () -> Unit) {
    val c = Lift.colors
    var open by remember { mutableStateOf(false) }
    val use = rememberPlanSwitcher(d.today, d::lastUsed, vm::usePlan)
    Box {
        Column(
            Modifier
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClickLabel = "Switch plan") { open = true }
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Plan in use: ${d.plan?.plan?.name}. ${line?.text.orEmpty()}" }
                .testTag("plan-switcher"),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    d.plan?.plan?.name.orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Sym(R.drawable.ms_expand_more, null, tint = c.muted)
            }
            line?.let { SummaryText(it) }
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
                        checkedContainerColor = s.inverseSurface,
                        checkedContentColor = s.inverseOnSurface,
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
                            .background(if (checked) c.accent else c.accentText, CircleShape)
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
