package io.github.m3rcury02.liftlog.ui.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.Phase
import io.github.m3rcury02.liftlog.plan.PlanSummary
import io.github.m3rcury02.liftlog.plan.SetsRule
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.common.copyToClipboard
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** The Plan screen (SPEC 8 screen 6). */
@Composable
fun PlanScreen(vm: PlanViewModel, onImport: () -> Unit, onEdit: () -> Unit, onBack: () -> Unit) {
    val current by vm.current.collectAsStateWithLifecycle()
    val versions by vm.versions.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun say(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    SubScreen("Plan", onBack, snackbar) {
        val p = current?.plan
        if (p == null) {
            Body(
                "No plan yet. Copy the conversion prompt, paste it into Claude or ChatGPT with your training plan, then import the reply here.",
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(p.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                val cur = current
                if (cur != null) Muted("Version ${versions.size} · ${sourceText(cur.source)} ${dateText(cur.importedAt)}")
                p.notes?.let { Body(it) }
            }
        }

        Button(
            onClick = {
                vm.startImport()
                onImport()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("import-plan"),
        ) { Text("Import plan", fontWeight = FontWeight.Bold) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (p != null) {
                OutlinedButton(
                    onClick = {
                        vm.exportJson()?.let {
                            if (copyToClipboard(context, "Restbell plan", it)) say("Plan copied. Paste it into the LLM with your new plan.")
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Export plan", fontWeight = FontWeight.Bold) }
            }
            OutlinedButton(
                onClick = {
                    if (copyToClipboard(context, "Restbell conversion prompt", vm.conversionPrompt())) {
                        say("Prompt copied" + if (p != null) ", with your current plan in it." else ".")
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text("Copy conversion prompt", fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
        Muted(
            "To change your program: copy the prompt (it includes your current plan, so the ids stay the same), " +
                "paste it into Claude or ChatGPT with the new research report or coach's plan, then import the reply.",
        )

        if (p != null) {
            OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("edit-plan")) {
                Text("Edit plan", fontWeight = FontWeight.Bold)
            }
            PlanDetails(p)
        }

        if (versions.isNotEmpty()) {
            TitledCard("Plan versions") {
                versions.forEachIndexed { i, v ->
                    if (i > 0) HorizontalDivider(color = Lift.colors.line)
                    VersionRow(vm, v.id, versions.size - i, v.name, v.source, v.importedAt, v.isCurrent, onImport)
                }
                Muted("Old versions stay. Making one current again goes through the same review as an import.")
            }
        }
    }
}

@Composable
private fun VersionRow(
    vm: PlanViewModel,
    id: Long,
    number: Int,
    name: String,
    source: String,
    at: Long,
    isCurrent: Boolean,
    onImport: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("Version $number · $name", fontWeight = FontWeight.SemiBold)
        Muted("${sourceText(source)} ${dateText(at)}" + if (isCurrent) " · current" else "")
        if (!isCurrent) {
            TextButton(
                onClick = {
                    scope.launch {
                        vm.versionJson(id)?.let {
                            vm.startImport(it)
                            onImport()
                        }
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Review and make current") }
        }
    }
}

/** The current plan's summary: days, weekly sets, block schedule, the converter's notes. */
@Composable
fun PlanDetails(p: LiftPlan) {
    val s = PlanSummary.of(p)
    SummaryCard(s)
    p.blockSchedule?.let { bs ->
        TitledCard("Block schedule") {
            if (bs.firstBlock.isNotEmpty()) {
                Muted("Block 1")
                bs.firstBlock.forEach { Body(phaseLine(it)) }
            }
            Muted(if (bs.firstBlock.isNotEmpty()) "Then, repeating" else "Repeating")
            bs.laterBlocks.forEach { Body(phaseLine(it)) }
        }
    }
    ConverterNotes(p.decisions, p.warnings.map { it })
}

@Composable
fun SummaryCard(s: PlanSummary) {
    var showAll by remember { mutableStateOf(false) }
    TitledCard("Summary") {
        s.days.forEach { d -> Body("${d.name}: ${d.sets} sets · about ${d.estimatedMinutes} min (estimate)") }
        Body("${s.setsPerWeek} sets a week, doing each day once", weight = FontWeight.Bold)
        Text(
            if (showAll) "Hide sets per exercise" else "Sets per exercise per week",
            color = Lift.colors.ink,
            fontWeight = FontWeight.SemiBold,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { showAll = !showAll }
                    .semantics { stateDescription = if (showAll) "Shown" else "Hidden" }
                    .padding(top = 14.dp),
        )
        if (showAll) s.weeklySetsPerExercise.forEach { (e, n) -> Body("${e.name}: $n") }
    }
}

@Composable
fun ConverterNotes(decisions: List<String>, warnings: List<String>) {
    val c = Lift.colors
    if (warnings.isNotEmpty()) {
        TitledCard("Warnings") { warnings.forEach { Text("• $it", color = c.warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) } }
    }
    if (decisions.isNotEmpty()) {
        TitledCard("The converter’s choices") { decisions.forEach { Body("• $it") } }
    }
}

fun phaseLine(p: Phase): String {
    val sets =
        when (p.sets) {
            SetsRule.BASE -> "all sets"
            SetsRule.CAP2 -> "3+ set lifts get 2"
            SetsRule.HALF -> "half the sets"
        }
    val rir = p.rirRange?.let { "RIR ${it.display}" } ?: "each lift’s RIR"
    val tech = if (p.techniques) "techniques on" else "no techniques"
    return "${p.name} · ${p.weeks} ${if (p.weeks == 1) "week" else "weeks"} · $sets · $rir · $tech" +
        if (p.holdLoad) " · same weights" else ""
}

private fun sourceText(source: String) =
    when (source) {
        "backup" -> "From a backup,"
        "edit" -> "Edited"
        "restore" -> "Restored"
        else -> "Imported"
    }

private fun dateText(ms: Long): String {
    val d = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = WorkoutViewModel.systemToday()
    return Dates.day(kotlinx.datetime.LocalDate(d.year, d.monthValue, d.dayOfMonth), today).replaceFirstChar { it.lowercase() }
        .let { if (it == "today" || it == "yesterday") it else "on $it" }
}
