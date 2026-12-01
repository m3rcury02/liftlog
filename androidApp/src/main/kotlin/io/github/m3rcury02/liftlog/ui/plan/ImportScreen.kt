package io.github.m3rcury02.liftlog.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.plan.PlanDiff
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.common.readClipboard
import io.github.m3rcury02.liftlog.ui.theme.DataFamily
import io.github.m3rcury02.liftlog.ui.theme.Lift

/**
 * Import plan (SPEC 8 screen 6): paste → extract and validate (every problem listed) →
 * summary → diff with duplicate choices → the converter's decisions and warnings → Accept.
 */
@Composable
fun ImportScreen(vm: PlanViewModel, onDone: (String) -> Unit, onBack: () -> Unit) {
    val review = vm.review
    SubScreen(if (review == null) "Import plan" else "Review plan", onBack = { if (review != null) vm.backToPaste() else onBack() }) {
        if (review == null) PasteStep(vm) else ReviewStep(vm, review, onDone)
    }
}

@Composable
private fun PasteStep(vm: PlanViewModel) {
    val c = Lift.colors
    val context = LocalContext.current
    Body("Paste the whole reply from the LLM. Lift Log takes the JSON out of it and checks every field before anything changes.")
    OutlinedTextField(
        value = vm.pasted,
        onValueChange = { vm.pasted = it },
        label = { Text("LLM reply or plan JSON") },
        minLines = 8,
        maxLines = 16,
        textStyle = TextStyle(fontFamily = DataFamily, fontSize = 12.sp),
        modifier = Modifier.fillMaxWidth().testTag("paste-box"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { readClipboard(context)?.let { vm.pasted = it } },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) { Text("Paste from clipboard", fontWeight = FontWeight.Bold) }
        Button(
            onClick = { vm.check() },
            enabled = vm.pasted.isNotBlank(),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("check-plan"),
        ) { Text("Check plan", fontWeight = FontWeight.Bold) }
    }
    if (vm.problems.isNotEmpty()) {
        TitledCard("${vm.problems.size} ${if (vm.problems.size == 1) "problem" else "problems"} · nothing was imported") {
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                vm.problems.forEach { p ->
                    Text(
                        buildAnnotatedString {
                            if (p.path.isNotEmpty()) {
                                withStyle(SpanStyle(fontFamily = DataFamily, fontWeight = FontWeight.Bold)) { append(p.path) }
                                append(": ")
                            }
                            append(p.message)
                        },
                        color = c.warn,
                        fontSize = 14.sp,
                    )
                }
            }
            Muted("Ask the LLM to fix these and send the plan again, or edit the JSON above.")
        }
    }
}

@Composable
private fun ReviewStep(vm: PlanViewModel, r: Review, onDone: (String) -> Unit) {
    val d = r.diff
    Text(r.plan.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    SummaryCard(r.summary)

    TitledCard("Changes") {
        if (r.current == null) {
            Body("This is your first plan: ${d.new.size} exercises.")
            if (d.kept.any {
                    it.returning
                }
            ) {
                Body("${d.kept.count { it.returning }} already have history from a backup; it stays with them.")
            }
        } else {
            val changed = d.kept.filter { it.renamed || it.moves.isNotEmpty() || it.changes.isNotEmpty() || it.returning }
            Body(
                "Kept: ${d.kept.size}" + if (changed.isEmpty()) ", unchanged." else ", of which ${changed.size} changed:",
                weight = FontWeight.SemiBold,
            )
            changed.forEach { k ->
                Column(Modifier.padding(start = 8.dp)) {
                    Body(if (k.renamed) "${k.oldName} → ${k.newName}" else k.newName, weight = FontWeight.SemiBold)
                    if (k.returning) Muted("Back in the plan, with its history")
                    k.moves.forEach { Muted("Moved: $it") }
                    k.changes.forEach { Muted(it) }
                }
            }
            if (d.new.isNotEmpty()) Body("New: ${d.new.joinToString(", ") { it.name }}", weight = FontWeight.SemiBold)
            if (d.retired.isNotEmpty()) {
                Body("Retired: ${d.retired.joinToString(", ") { it.name }}", weight = FontWeight.SemiBold)
                Muted("They move to Past lifts. Their history stays.")
            }
            if (!d.hasChanges) Muted("Nothing changes: this is the same as your current plan.")
        }
    }

    r.duplicates.forEach { n -> DuplicateChoice(vm, r, n) }
    r.conflicts.forEach { cf -> EditChoice(vm, r, cf) }

    ConverterNotes(r.plan.decisions, r.plan.warnings + r.validatorWarnings.map { it.message })

    Button(
        onClick = { vm.accept(onDone) },
        enabled = !vm.busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("accept-plan"),
    ) { Text("Accept plan", fontWeight = FontWeight.Bold) }
    Muted("Accepting makes a new plan version. Old versions and every logged set stay. A backup is saved first.")
    OutlinedButton(onClick = { vm.backToPaste() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Back") }
}

/** "Treat as the same lift" or "Keep separate" (SPEC 4, DECISIONS P5, P6). */
@Composable
private fun DuplicateChoice(vm: PlanViewModel, r: Review, n: PlanDiff.New) {
    val chosen = r.choices[n.id]
    TitledCard("Possible duplicate") {
        Body("“${n.name}” is new, but its name matches:")
        Column(Modifier.selectableGroup()) {
            n.possibleDuplicates.forEach { old ->
                val blocked = r.blockedReason(n.id, old.id)
                Option(
                    selected = chosen == old.id,
                    enabled = blocked == null,
                    text = "Treat as the same lift as “${old.name}”" + if (old.archived) " (past lift)" else "",
                    detail = blocked ?: "Its history continues under the new name.",
                    tag = "same-${n.id}-${old.id}",
                ) { vm.choose(n.id, old.id) }
            }
            Option(
                selected = chosen == null,
                enabled = true,
                text = "Keep separate",
                detail = "Starts with no history.",
                tag = "separate-${n.id}",
            ) {
                vm.choose(n.id, null)
            }
        }
    }
}

/** "Keep mine" or "Take the new plan's" for a value changed by hand (SPEC 8 screen 7). */
@Composable
private fun EditChoice(vm: PlanViewModel, r: Review, cf: io.github.m3rcury02.liftlog.plan.UserEdits.Conflict) {
    val theirs = Review.key(cf) in r.takeTheirs
    TitledCard("You changed this by hand") {
        Body(cf.label, weight = FontWeight.SemiBold)
        Column(Modifier.selectableGroup()) {
            Option(
                selected = !theirs,
                enabled = true,
                text = "Keep mine: ${cf.mine}",
                detail = "Your edit stays.",
                tag = "mine-${Review.key(cf)}",
            ) {
                vm.takeTheirs(cf, false)
            }
            Option(
                selected = theirs,
                enabled = true,
                text = "Take the new plan’s: ${cf.theirs}",
                detail = "Replaces your edit.",
                tag = "theirs-${Review.key(cf)}",
            ) { vm.takeTheirs(cf, true) }
        }
    }
}

@Composable
private fun Option(selected: Boolean, enabled: Boolean, text: String, detail: String, tag: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.padding(start = 8.dp)) {
            Body(text, weight = FontWeight.SemiBold)
            Muted(detail)
        }
    }
}
