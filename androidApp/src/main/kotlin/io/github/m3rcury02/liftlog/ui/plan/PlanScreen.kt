package io.github.m3rcury02.liftlog.ui.plan

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.data.SavedPlan
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.Phase
import io.github.m3rcury02.liftlog.plan.PlanSummary
import io.github.m3rcury02.liftlog.plan.SetsRule
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.BrandButton
import io.github.m3rcury02.liftlog.ui.common.ExpressiveShapes
import io.github.m3rcury02.liftlog.ui.common.IconBadge
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.OutlineButton
import io.github.m3rcury02.liftlog.ui.common.SectionHeading
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.Tag
import io.github.m3rcury02.liftlog.ui.common.Term
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.common.Tone
import io.github.m3rcury02.liftlog.ui.common.copyToClipboard
import io.github.m3rcury02.liftlog.ui.theme.BigNumber
import io.github.m3rcury02.liftlog.ui.theme.DataFamily
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/**
 * The Plan screen (SPEC 8 screen 6): the plan in use, and the lifter's other plans (DECISIONS
 * P72). [onUsed] gets a message once another plan is in use.
 */
@Composable
fun PlanScreen(
    vm: PlanViewModel,
    onImport: () -> Unit,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    onHelper: () -> Unit = {},
    onUsed: (String) -> Unit = {},
) {
    val plans by vm.plans.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    val other = plans.firstOrNull { it.id == openId && !it.active }
    if (other != null) {
        OtherPlanScreen(vm, other, onUsed, onBack = { openId = null })
    } else {
        CurrentPlanScreen(vm, plans, onImport, onEdit, onBack, onHelper, onOpen = { openId = it.id })
    }
}

@Composable
private fun CurrentPlanScreen(
    vm: PlanViewModel,
    plans: List<SavedPlan>,
    onImport: () -> Unit,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    onHelper: () -> Unit,
    onOpen: (SavedPlan) -> Unit,
) {
    val current = plans.firstOrNull { it.active }
    val versions by vm.versions.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val c = Lift.colors

    var renaming by remember { mutableStateOf(false) }

    fun say(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    SubScreen("My plan", onBack, snackbar) {
        val p = current?.plan
        LiftCard(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(56.dp).background(c.accent, ExpressiveShapes.cookie), contentAlignment = Alignment.Center) {
                    Sym(R.drawable.ms_list_alt, null, tint = c.onAccent, size = 28.dp)
                }
                if (p == null) {
                    Text("No plan yet", style = MaterialTheme.typography.headlineSmall)
                    Body(
                        "Your plan tells Restbell which lifts to do, how many sets and reps, and how long to rest. " +
                            "An AI app like ChatGPT or Gemini can make one for you, or put your trainer’s plan into Restbell.",
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = { renaming = true },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.testTag("rename-plan"),
                        ) { Sym(R.drawable.ms_edit, "Rename this plan", tint = c.muted, size = 22.dp) }
                    }
                    Muted("Version ${versions.size} · ${sourceText(current.source)} ${dateText(current.importedAt)}")
                    p.notes?.let { ExpandableText(it) }
                }
            }
        }

        BrandButton(
            if (p == null) "Make my plan with AI" else "Change it or add a plan with AI",
            onHelper,
            Modifier.fillMaxWidth().testTag("plan-helper"),
            icon = R.drawable.ms_auto_awesome,
        )
        if (p != null) PlanList(vm, plans, onOpen)
        val actions =
            buildList<Triple<Int, Pair<String, String>, Pair<String?, () -> Unit>>> {
                add(
                    Triple(
                        R.drawable.ms_content_paste,
                        "Paste the AI’s answer" to "Already have the AI’s answer? Paste it here to check it.",
                        "import-plan" to {
                            vm.startImport()
                            onImport()
                        },
                    ),
                )
                if (p != null) {
                    add(
                        Triple(
                            R.drawable.ms_edit,
                            "Edit by hand" to "Change sets, reps or rest, or add and remove lifts.",
                            "edit-plan" to onEdit,
                        ),
                    )
                }
                add(
                    Triple(
                        R.drawable.ms_content_copy,
                        "Copy the AI instructions" to
                            "For your own AI chat: the instructions, with your current plan, ready for your training plan at the end.",
                        null to {
                            if (copyToClipboard(context, "Restbell conversion prompt", vm.conversionPrompt())) {
                                say("Copied" + if (p != null) ", with your current plan in it." else ".")
                            }
                        },
                    ),
                )
                if (p != null) {
                    add(
                        Triple(
                            R.drawable.ms_file_upload,
                            "Copy my plan" to "Your plan in the AI’s format (JSON), to share or to change in your own AI chat.",
                            null to {
                                vm.exportJson()?.let {
                                    if (copyToClipboard(context, "Restbell plan", it)) say("Plan copied.")
                                }
                            },
                        ),
                    )
                }
            }
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            actions.forEachIndexed { i, (icon, text, action) ->
                SegmentedListItem(
                    onClick = action.second,
                    shapes = ListItemDefaults.segmentedShapes(i, actions.size),
                    modifier = action.first?.let { Modifier.testTag(it) } ?: Modifier,
                    leadingContent = { IconBadge(icon) },
                    trailingContent = { Sym(R.drawable.ms_chevron_right, null, tint = c.muted) },
                    supportingContent = { Text(text.second) },
                    colors = listColors(),
                ) { Text(text.first, style = MaterialTheme.typography.titleMedium) }
            }
        }

        if (p != null) PlanDetails(p)

        val removed = plans.filter { it.removed }
        if (removed.isNotEmpty()) RemovedPlans(removed, onRestore = { vm.setRemoved(it, false) })

        if (versions.isNotEmpty()) {
            SectionHeading(
                "Earlier versions",
                supporting = "Every change keeps the old plan here. You can go back to one; it’s checked first, like a new plan.",
            )
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                versions.forEachIndexed { i, v ->
                    VersionItem(vm, i, versions.size, v.id, versions.size - i, v.name, v.source, v.importedAt, v.isCurrent, onImport)
                }
            }
        }
    }
    if (renaming && current != null) RenameDialog(vm, current) { renaming = false }
}

/** The plans on the list. With only one, a line that says there can be more. */
@Composable
private fun PlanList(vm: PlanViewModel, plans: List<SavedPlan>, onOpen: (SavedPlan) -> Unit) {
    val lastUsed by vm.lastUsed.collectAsStateWithLifecycle()
    val kept = plans.filterNot { it.removed }
    if (kept.size < 2) {
        Muted(
            "You can keep more than one plan, for example for the gym, home and travel, and switch between them.",
            Modifier.padding(horizontal = 4.dp),
        )
        return
    }
    SectionHeading("My plans", supporting = "One is in use at a time. Your lifts and their history are shared by all of them.")
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        kept.forEachIndexed { i, p ->
            val body: @Composable () -> Unit = { Text(p.plan.name, style = MaterialTheme.typography.titleMedium) }
            val line: @Composable () -> Unit = { Text(PlanSwitch.line(p, lastUsed[p.id], vm.today())) }
            if (p.active) {
                SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(i, kept.size),
                    leadingContent = { IconBadge(R.drawable.ms_check, tone = Tone.BRAND) },
                    trailingContent = { Tag("In use", Tone.BRAND) },
                    supportingContent = line,
                    colors = listColors(),
                    content = body,
                )
            } else {
                SegmentedListItem(
                    onClick = { onOpen(p) },
                    shapes = ListItemDefaults.segmentedShapes(i, kept.size),
                    modifier = Modifier.testTag("plan-${p.id}"),
                    leadingContent = { IconBadge(R.drawable.ms_list_alt) },
                    trailingContent = { Sym(R.drawable.ms_chevron_right, null, tint = Lift.colors.muted) },
                    supportingContent = line,
                    colors = listColors(),
                    content = body,
                )
            }
        }
    }
}

@Composable
private fun RemovedPlans(removed: List<SavedPlan>, onRestore: (SavedPlan) -> Unit) {
    SectionHeading("Removed plans", supporting = "Not on your list, but nothing is lost.")
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        removed.forEachIndexed { i, p ->
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(i, removed.size),
                leadingContent = { IconBadge(R.drawable.ms_history, tone = Tone.NEUTRAL) },
                trailingContent = {
                    TextButton(
                        onClick = { onRestore(p) },
                        modifier =
                            Modifier
                                .heightIn(min = 48.dp)
                                .testTag("restore-plan-${p.id}")
                                .semantics { contentDescription = "Put back ${p.plan.name}" },
                    ) { Text("Put back") }
                },
                colors = listColors(),
            ) { Text(p.plan.name, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** A plan that isn't in use: what's in it, and what can be done with it. */
@Composable
private fun OtherPlanScreen(vm: PlanViewModel, p: SavedPlan, onUsed: (String) -> Unit, onBack: () -> Unit) {
    val lastUsed by vm.lastUsed.collectAsStateWithLifecycle()
    val today = vm.today()
    var renaming by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(confirm) {
        if (confirm) {
            delay(4000)
            confirm = false
        }
    }
    val use = rememberPlanSwitcher(today, { lastUsed[it] }) { plan, start -> vm.usePlan(plan, start, onUsed) }
    SubScreen(p.plan.name, onBack, subtitle = PlanSwitch.line(p, lastUsed[p.id], today)) {
        BrandButton("Use this plan", { use(p) }, Modifier.fillMaxWidth().testTag("use-plan"), icon = R.drawable.ms_swap_horiz)
        p.plan.notes?.let { notes -> LiftCard { Column(Modifier.padding(18.dp)) { ExpandableText(notes) } } }
        PlanDetails(p.plan)
        OutlineButton(
            "Rename",
            { renaming = true },
            Modifier.fillMaxWidth().testTag("rename-plan"),
            icon = R.drawable.ms_edit,
        )
        OutlineButton(
            if (confirm) "Tap again to remove it" else "Remove from my plans",
            {
                if (confirm) {
                    vm.setRemoved(p, true)
                    onBack()
                } else {
                    confirm = true
                }
            },
            Modifier.fillMaxWidth().testTag("remove-plan"),
            icon = R.drawable.ms_delete,
            contentColor = if (confirm) Lift.colors.warn else Lift.colors.ink,
        )
        Muted(
            "Use the plan first to change its lifts. Removing it only takes it off the list: every set you logged stays, and you can put it back.",
        )
    }
    if (renaming) RenameDialog(vm, p) { renaming = false }
}

@Composable
private fun RenameDialog(vm: PlanViewModel, p: SavedPlan, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(p.plan.name) }
    var error by remember { mutableStateOf<String?>(null) }
    val save = {
        error = vm.rename(p, name)
        if (error == null) onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Rename plan") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    error = null
                },
                label = { Text("Name") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.fillMaxWidth().testTag("plan-name"),
            )
        },
        confirmButton = {
            TextButton(onClick = save, modifier = Modifier.testTag("save-name")) { Text("Save", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
private fun listColors() =
    ListItemDefaults.segmentedColors(
        containerColor = Lift.colors.surface,
        contentColor = Lift.colors.ink,
        supportingContentColor = Lift.colors.muted,
    )

/** Plan notes can run long: four lines, then "Show more". */
@Composable
private fun ExpandableText(text: String) {
    var expanded by remember { mutableStateOf(false) }
    var overflows by remember { mutableStateOf(false) }
    Column {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
            modifier = Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
        )
        if (overflows || expanded) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (expanded) "Show less" else "Show more")
            }
        }
    }
}

@Composable
private fun VersionItem(
    vm: PlanViewModel,
    index: Int,
    count: Int,
    id: Long,
    number: Int,
    name: String,
    source: String,
    at: Long,
    isCurrent: Boolean,
    onImport: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val c = Lift.colors
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index, count),
        leadingContent = {
            Box(
                Modifier
                    .size(40.dp)
                    .background(if (isCurrent) c.accent else MaterialTheme.colorScheme.secondaryContainer, ExpressiveShapes.cookie),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$number",
                    style = BigNumber.copy(fontSize = 20.sp, lineHeight = 20.sp),
                    color = if (isCurrent) c.onAccent else MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        },
        supportingContent = {
            Column {
                Text("Version $number · ${sourceText(source)} ${dateText(at)}")
                if (!isCurrent) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                vm.versionJson(id)?.let {
                                    vm.startImport(it, Origin.OLD_VERSION)
                                    onImport()
                                }
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 0.dp),
                    ) { Text("Go back to this version") }
                }
            }
        },
        trailingContent = if (isCurrent) ({ Tag("Current", Tone.BRAND) }) else null,
        colors = listColors(),
    ) { Text(name, style = MaterialTheme.typography.titleMedium) }
}

/** The current plan's summary: days, weekly sets, block schedule, the converter's notes. */
@Composable
fun PlanDetails(p: LiftPlan) {
    val s = PlanSummary.of(p)
    SummaryCard(s)
    p.blockSchedule?.let { bs ->
        TitledCard("Training cycle", icon = R.drawable.ms_calendar_month, help = Term.CYCLE) {
            if (bs.firstBlock.isNotEmpty()) {
                PhaseGroup("Cycle 1", bs.firstBlock)
            }
            PhaseGroup(if (bs.firstBlock.isNotEmpty()) "Then, repeating" else "Repeating", bs.laterBlocks)
        }
    }
    ConverterNotes(p.decisions, p.warnings.map { it })
}

@Composable
private fun PhaseGroup(label: String, phases: List<Phase>) {
    val c = Lift.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = c.accentText)
        phases.forEach { ph ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .padding(top = 6.dp)
                        .size(8.dp)
                        .background(if (ph.sets == SetsRule.HALF) c.muted else c.accentText, CircleShape),
                )
                Body(phaseLine(ph))
            }
        }
    }
}

@Composable
fun SummaryCard(s: PlanSummary) {
    var showAll by remember { mutableStateOf(false) }
    val c = Lift.colors
    TitledCard("Summary", icon = R.drawable.ms_checklist) {
        s.days.forEach { d -> Body("${d.name}: ${d.sets} sets · about ${d.estimatedMinutes} min (estimate)") }
        Surface(shape = MaterialTheme.shapes.medium, color = c.accentSoft, contentColor = c.ink) {
            Text(
                "${s.setsPerWeek} sets a week, doing each day once",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button) { showAll = !showAll }
                .semantics { stateDescription = if (showAll) "Shown" else "Hidden" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (showAll) "Hide sets per exercise" else "Sets per exercise per week",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            Sym(if (showAll) R.drawable.ms_expand_less else R.drawable.ms_expand_more, null, tint = c.muted)
        }
        if (showAll) {
            s.weeklySetsPerExercise.forEach { (e, n) ->
                Row {
                    Body(e.name, Modifier.weight(1f))
                    Text("$n", style = MaterialTheme.typography.bodyMedium, fontFamily = DataFamily, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ConverterNotes(decisions: List<String>, warnings: List<String>) {
    val c = Lift.colors
    if (warnings.isNotEmpty()) {
        TitledCard("Things to check", icon = R.drawable.ms_warning, tone = Tone.WARN) {
            warnings.forEach {
                Text("• $it", color = c.warn, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (decisions.isNotEmpty()) {
        TitledCard("Notes from the AI", icon = R.drawable.ms_lightbulb) { decisions.forEach { Body("• $it") } }
    }
}

fun phaseLine(p: Phase): String {
    val sets =
        when (p.sets) {
            SetsRule.BASE -> "all sets"
            SetsRule.CAP2 -> "2 sets for lifts with 3 or more"
            SetsRule.HALF -> "half the sets"
        }
    val rir = p.rirRange?.let { "stop ${it.display} reps short" } ?: "usual effort"
    val tech = if (p.techniques) "last-set extras on" else "no last-set extras"
    return "${p.name} · ${p.weeks} ${if (p.weeks == 1) "week" else "weeks"} · $sets · $rir · $tech" +
        if (p.holdLoad) " · same weights (easy week)" else ""
}

private fun sourceText(source: String) =
    when (source) {
        "backup" -> "From a backup,"
        "edit" -> "Edited"
        "restore" -> "Restored"
        "rename" -> "Renamed"
        else -> "Imported"
    }

private fun dateText(ms: Long): String {
    val d = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = WorkoutViewModel.systemToday()
    val day = Dates.day(kotlinx.datetime.LocalDate(d.year, d.monthValue, d.dayOfMonth), today)
    return if (day == "Today" || day == "Yesterday") day.lowercase() else "on $day"
}
