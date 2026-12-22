package io.github.m3rcury02.liftlog.ui.plan

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.data.PlanFile
import io.github.m3rcury02.liftlog.plan.ConversionPrompt
import io.github.m3rcury02.liftlog.plan.PastedAnswer
import io.github.m3rcury02.liftlog.plan.PlanDiff
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.BrandButton
import io.github.m3rcury02.liftlog.ui.common.ExpressiveShapes
import io.github.m3rcury02.liftlog.ui.common.IconBadge
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.OutlineButton
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.common.Tone
import io.github.m3rcury02.liftlog.ui.common.readClipboard
import io.github.m3rcury02.liftlog.ui.theme.DataFamily
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.launch

/**
 * Import plan (SPEC 8 screen 6): paste → extract and validate (every problem listed) →
 * summary → diff with duplicate choices → the converter's decisions and warnings → Accept.
 */
@Composable
fun ImportScreen(vm: PlanViewModel, onDone: (String) -> Unit, onBack: () -> Unit) {
    val review = vm.review
    val snackbar = remember { SnackbarHostState() }
    SubScreen(
        if (review == null) "Paste the AI’s answer" else "Check your new plan",
        onBack = { if (review != null) vm.backToPaste() else onBack() },
        snackbar,
    ) {
        if (review == null) PasteStep(vm, snackbar) else ReviewStep(vm, review, onDone)
    }
}

@Composable
private fun PasteStep(vm: PlanViewModel, snackbar: SnackbarHostState) {
    val c = Lift.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun say(t: String) {
        scope.launch { snackbar.showSnackbar(t) }
    }
    val openFile =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                when (val f = PlanFile.read(context.contentResolver, uri)) {
                    is PlanFile.Failed -> say(f.message)
                    is PlanFile.Text -> {
                        vm.pasted = f.text
                        vm.check()
                    }
                }
            }
        }
    Body(
        "Copy the AI’s whole answer and paste it here. Restbell finds the plan in it and checks every part " +
            "before anything changes.",
    )
    BrandButton(
        "Paste and check",
        {
            val text = readClipboard(context)
            if (text.isNullOrBlank()) {
                say("Nothing copied yet. Copy the AI’s answer first.")
            } else {
                vm.answerPasted()
                vm.pasted = text
                vm.check()
            }
        },
        Modifier.fillMaxWidth().testTag("paste-and-check"),
        icon = R.drawable.ms_content_paste,
    )
    OutlineButton(
        "Open a plan file",
        { openFile.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
        Modifier.fillMaxWidth().testTag("open-plan-file"),
        icon = R.drawable.ms_description,
    )
    OutlinedTextField(
        value = vm.pasted,
        onValueChange = { vm.pasted = it },
        label = { Text("The AI’s answer") },
        minLines = 8,
        maxLines = 16,
        shape = MaterialTheme.shapes.large,
        textStyle = TextStyle(fontFamily = DataFamily, fontSize = 13.sp, lineHeight = 18.sp),
        colors =
            OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = c.surface,
                focusedContainerColor = c.surface,
                unfocusedBorderColor = c.line,
            ),
        modifier = Modifier.fillMaxWidth().testTag("paste-box"),
    )
    TonalButton(
        "Check again",
        { vm.check() },
        Modifier.fillMaxWidth().testTag("check-plan"),
        icon = R.drawable.ms_checklist,
        enabled = vm.pasted.isNotBlank(),
    )
    vm.trouble?.let { Trouble(vm, it, ::say) }
    if (vm.problems.isNotEmpty()) {
        val n = vm.problems.size
        TitledCard(
            "$n ${if (n == 1) "mistake" else "mistakes"} found · nothing was changed",
            icon = R.drawable.ms_warning,
            tone = Tone.WARN,
        ) {
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.problems.forEach { p ->
                    Surface(shape = MaterialTheme.shapes.small, color = c.warnBg, contentColor = c.onWarnBg) {
                        Text(
                            buildAnnotatedString {
                                if (p.path.isNotEmpty()) {
                                    withStyle(SpanStyle(fontFamily = DataFamily, fontWeight = FontWeight.Bold)) { append(p.path) }
                                    append(": ")
                                }
                                append(p.message)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            Muted("For the AI: these are the parts it needs to fix. You don’t need to understand them.")
        }
    }
}

/** Why the paste can't be used, and the one step that fixes it (DECISIONS P82). */
@Composable
private fun Trouble(vm: PlanViewModel, kind: PastedAnswer.Kind, say: (String) -> Unit) {
    val copyTip = "In the AI app, tap Copy under the answer (two small squares), then come back here."

    @Composable
    fun Card(
        title: String,
        @DrawableRes icon: Int,
        tone: Tone,
        text: String,
        more: @Composable () -> Unit = {},
    ) =
        TitledCard(title, Modifier.testTag("trouble-${kind.name.lowercase()}"), icon = icon, tone = tone) {
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { Body(text) }
            more()
        }
    when (kind) {
        PastedAnswer.Kind.EMPTY -> Card("Nothing to check yet", R.drawable.ms_content_paste, Tone.WARN, copyTip)
        PastedAnswer.Kind.OWN_MESSAGE ->
            Card(
                "This is Restbell’s message, not the answer",
                R.drawable.ms_warning,
                Tone.WARN,
                "Paste it into the AI app and send it. When the AI has finished, tap Copy under its answer (two small " +
                    "squares), then come back here.",
            )
        PastedAnswer.Kind.LINK ->
            Card("This is a link, not the answer", R.drawable.ms_warning, Tone.WARN, "Restbell can’t open links. $copyTip")
        PastedAnswer.Kind.BACKUP ->
            Card(
                "This is a backup, not a plan",
                R.drawable.ms_warning,
                Tone.WARN,
                "It’s a Restbell backup, with your history in it. Bring it in with Settings → Import backup.",
            )
        PastedAnswer.Kind.NO_PLAN ->
            Card(
                "There’s no plan in this answer",
                R.drawable.ms_auto_awesome,
                Tone.BRAND,
                "The AI asked you something, or wrote the plan as ordinary text. Nothing was changed. Send it this " +
                    "message to get the plan:",
            ) { SendToSameChat(vm, { ConversionPrompt.PLAN_NOW_MESSAGE }, say, tag = "plan-now") }
        PastedAnswer.Kind.CUT_OFF ->
            Card(
                "The answer was cut off",
                R.drawable.ms_auto_awesome,
                Tone.BRAND,
                "The end of the plan is missing, so nothing was changed. If the AI is still writing, wait and copy the " +
                    "answer again. If it stopped, send it this message:",
            ) { SendToSameChat(vm, { ConversionPrompt.CUT_OFF_MESSAGE }, say, tag = "cut-off") }
        PastedAnswer.Kind.MISTAKES -> {
            val n = vm.problems.size
            var newChat by remember { mutableStateOf(false) }
            Card(
                "Ask the AI to fix it",
                R.drawable.ms_auto_awesome,
                Tone.BRAND,
                "The answer has $n ${if (n == 1) "mistake" else "mistakes"}, so nothing was changed. This happens " +
                    "sometimes. Send the AI the list of mistakes:",
            ) {
                SendToSameChat(vm, vm::fixMessage, say, tag = "fix")
                if (newChat) {
                    Muted("For a new chat, the message also has the instructions and the plan in it.")
                    SendToAi(vm, vm::fixRequest, null, say, tag = "fix-new")
                } else {
                    TonalButton(
                        "Can’t find the chat? Start a new one",
                        { newChat = true },
                        Modifier.fillMaxWidth().testTag("fix-new-chat"),
                        icon = R.drawable.ms_add,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewStep(vm: PlanViewModel, r: Review, onDone: (String) -> Unit) {
    val d = r.diff
    val c = Lift.colors
    LiftCard(shape = MaterialTheme.shapes.extraLarge) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(52.dp).background(c.accent, ExpressiveShapes.cookie), contentAlignment = Alignment.Center) {
                Sym(R.drawable.ms_description, null, tint = c.onAccent, size = 26.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(r.plan.name, style = MaterialTheme.typography.titleLarge)
                Muted(
                    when {
                        r.inUse == null -> "Your first plan"
                        r.target == Target.UPDATE -> "Replaces “${r.inUse.name}”. Your history stays."
                        else -> "A plan of its own, next to “${r.inUse.name}”"
                    },
                )
            }
        }
    }
    if (r.canAdd && r.inUse != null) TargetChoice(vm, r, r.inUse.name)
    SummaryCard(r.summary)

    TitledCard("Changes", icon = R.drawable.ms_merge) {
        val old = r.current
        if (old == null) {
            val n = r.plan.exercises.size
            Body(if (r.inUse == null) "This is your first plan: $n exercises." else "$n exercises. Your other plans don’t change.")
            if (d.kept.isNotEmpty()) {
                ChangeGroup(
                    Tone.SECONDARY,
                    R.drawable.ms_history,
                    "Lifts Restbell already knows: ${d.kept.joinToString(", ") { it.newName }}",
                ) {
                    Muted("Their weights and history carry on.")
                    d.kept.filter { it.changes.isNotEmpty() }.forEach { k -> Body("${k.newName}: ${k.changes.joinToString(", ")}") }
                }
            }
            if (d.new.isNotEmpty() && r.inUse != null) {
                ChangeGroup(Tone.GOOD, R.drawable.ms_add, "New: ${d.new.joinToString(", ") { it.name }}") {}
            }
        } else {
            val changed = d.kept.filter { it.renamed || it.moves.isNotEmpty() || it.changes.isNotEmpty() || it.returning }
            ChangeGroup(
                Tone.SECONDARY,
                R.drawable.ms_check,
                "Kept: ${d.kept.size}" + if (changed.isEmpty()) ", unchanged." else ", of which ${changed.size} changed:",
            ) {
                changed.forEach { k ->
                    Column {
                        Body(if (k.renamed) "${k.oldName} → ${k.newName}" else k.newName, weight = FontWeight.SemiBold)
                        if (k.returning) Muted("Back in the plan, with its history")
                        k.moves.forEach { Muted("Moved: $it") }
                        k.changes.forEach { Muted(it) }
                    }
                }
            }
            if (d.new.isNotEmpty()) {
                ChangeGroup(Tone.GOOD, R.drawable.ms_add, "New: ${d.new.joinToString(", ") { it.name }}") {}
            }
            if (d.retired.isNotEmpty()) {
                ChangeGroup(Tone.WARN, R.drawable.ms_history, "Retired: ${d.retired.joinToString(", ") { it.name }}") {
                    Muted("They leave this plan. Their history stays.")
                }
            }
            if (!d.hasChanges) Muted("Nothing changes: this is the same as your current plan.")
        }
    }

    r.duplicates.forEach { n -> DuplicateChoice(vm, r, n) }
    r.conflicts.forEach { cf -> EditChoice(vm, r, cf) }

    ConverterNotes(r.plan.decisions, r.plan.warnings + r.validatorWarnings.map { it.message })

    BrandButton(
        when {
            r.inUse == null || r.target == Target.UPDATE -> "Accept plan"
            r.target == Target.ADD_AND_USE -> "Add it and use it now"
            else -> "Save it for later"
        },
        { vm.accept(onDone) },
        Modifier.fillMaxWidth().testTag("accept-plan"),
        icon = R.drawable.ms_check,
        enabled = !vm.busy,
    )
    Muted(
        if (r.inUse != null && r.target != Target.UPDATE) {
            "Every set you logged stays, and so do your other plans. A backup is saved first."
        } else {
            "Every set you logged stays, and your old plan is kept as an earlier version. A backup is saved first."
        },
    )
    OutlineButton("Back", { vm.backToPaste() }, Modifier.fillMaxWidth(), icon = R.drawable.ms_arrow_back)
}

/** Another version of the plan in use, or a plan of its own (DECISIONS P72)? */
@Composable
private fun TargetChoice(vm: PlanViewModel, r: Review, inUse: String) {
    TitledCard("What do you want to do with it?", icon = R.drawable.ms_call_split, tone = Tone.ACCENT) {
        Column(Modifier.selectableGroup()) {
            Option(
                selected = r.target == Target.UPDATE,
                enabled = true,
                text = "Update “$inUse”",
                detail = "It takes that plan’s place. You can go back to the old version.",
                tag = "target-update",
            ) { vm.setTarget(Target.UPDATE) }
            Option(
                selected = r.target == Target.ADD_AND_USE,
                enabled = true,
                text = "Add it as a new plan and use it now",
                detail = "“$inUse” stays in My plan. Switch back whenever you like.",
                tag = "target-use",
            ) { vm.setTarget(Target.ADD_AND_USE) }
            Option(
                selected = r.target == Target.ADD,
                enabled = true,
                text = "Add it as a new plan for later",
                detail = "You stay on “$inUse” for now.",
                tag = "target-later",
            ) { vm.setTarget(Target.ADD) }
        }
    }
}

@Composable
private fun ChangeGroup(
    tone: Tone,
    @DrawableRes icon: Int,
    title: String,
    body: @Composable ColumnScope.() -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconBadge(icon, tone = tone, size = 28.dp, iconSize = 18.dp)
        Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Body(title, weight = FontWeight.SemiBold)
            body()
        }
    }
}

/** "Treat as the same lift" or "Keep separate" (SPEC 4, DECISIONS P5, P6). */
@Composable
private fun DuplicateChoice(vm: PlanViewModel, r: Review, n: PlanDiff.New) {
    val chosen = r.choices[n.id]
    TitledCard("Possible duplicate", icon = R.drawable.ms_call_split, tone = Tone.ACCENT) {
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
    TitledCard("You changed this by hand", icon = R.drawable.ms_edit, tone = Tone.ACCENT) {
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
    val c = Lift.colors
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) c.accentSoft else Color.Transparent,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.accentText else c.line),
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .testTag(tag)
                .padding(end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = null, enabled = enabled, modifier = Modifier.padding(horizontal = 12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) Color.Unspecified else c.muted,
                )
                Muted(detail)
            }
        }
    }
}
