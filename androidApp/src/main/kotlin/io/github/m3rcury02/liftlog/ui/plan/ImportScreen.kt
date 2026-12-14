package io.github.m3rcury02.liftlog.ui.plan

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
 * When the paste can't be used, one card says why in plain words and offers the one step that
 * fixes it (DECISIONS P72).
 */
@Composable
fun ImportScreen(vm: PlanViewModel, onDone: (String) -> Unit, onBack: () -> Unit, onSettings: () -> Unit = {}) {
    val review = vm.review
    val snackbar = remember { SnackbarHostState() }
    SubScreen(
        if (review == null) "Paste the AI’s answer" else "Check your new plan",
        onBack = { if (review != null) vm.backToPaste() else onBack() },
        snackbar,
    ) {
        if (review == null) PasteStep(vm, snackbar, onSettings) else ReviewStep(vm, review, onDone)
    }
}

@Composable
private fun PasteStep(vm: PlanViewModel, snackbar: SnackbarHostState, onSettings: () -> Unit) {
    val c = Lift.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun say(t: String) {
        scope.launch { snackbar.showSnackbar(t) }
    }
    AnswerWatcher(vm) { answer ->
        vm.pasted = answer
        vm.check()
    }
    vm.trouble?.let { Trouble(vm, it, ::say, onSettings) }
    Body(
        "Copy the AI’s whole answer and paste it here. Restbell finds the plan in it and checks every part " +
            "before anything changes.",
    )
    val paste = {
        val text = readClipboard(context)
        if (text.isNullOrBlank()) {
            say("Nothing copied yet. Copy the AI’s answer first.")
        } else {
            vm.pasted = text
            vm.check()
        }
    }
    // One yellow button per screen (P63): with a problem shown, its fix is the main action.
    if (vm.trouble == null) {
        BrandButton("Paste and check", paste, Modifier.fillMaxWidth().testTag("paste-and-check"), icon = R.drawable.ms_content_paste)
    } else {
        TonalButton("Paste and check", paste, Modifier.fillMaxWidth().testTag("paste-and-check"), icon = R.drawable.ms_content_paste)
    }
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

/** Why the paste can't be used, and the one step that fixes it (DECISIONS P72). */
@Composable
private fun Trouble(vm: PlanViewModel, kind: PastedAnswer.Kind, say: (String) -> Unit, onSettings: () -> Unit) {
    val last = vm.lastAiApp
    val app = AiApps.named(last) ?: "the AI app"
    val tag = "trouble-${kind.name.lowercase()}"
    when (kind) {
        PastedAnswer.Kind.EMPTY ->
            TitledCard("Nothing to check yet", Modifier.testTag(tag), icon = R.drawable.ms_content_paste, tone = Tone.ACCENT) {
                Body("Copy the AI’s answer first: under the answer, tap Copy (two small squares). Then come back here.")
            }
        PastedAnswer.Kind.OWN_MESSAGE ->
            TitledCard(
                "This is Restbell’s message, not the AI’s answer",
                Modifier.testTag(tag),
                icon = R.drawable.ms_info,
                tone = Tone.ACCENT,
            ) {
                Body("It goes to the AI app first. Send it, wait until the AI has answered, then copy the answer and come back.")
                val message = vm.pasted
                SendToAi({ message }, last, say, onSent = { vm.asked(it) }, tag = "resend")
            }
        PastedAnswer.Kind.LINK ->
            TitledCard("This is a link, not the answer", Modifier.testTag(tag), icon = R.drawable.ms_info, tone = Tone.ACCENT) {
                Body(
                    "Restbell has no internet, so it can’t open links. In $app, tap Copy under the answer " +
                        "(two small squares) instead of Share, then come back.",
                )
            }
        PastedAnswer.Kind.BACKUP ->
            TitledCard("This is a Restbell backup", Modifier.testTag(tag), icon = R.drawable.ms_file_upload, tone = Tone.ACCENT) {
                Body(
                    "A backup holds your history as well as a plan. Restore it in Settings: Restbell adds the history and asks about the plan.",
                )
                TonalButton("Open Settings", onSettings, Modifier.fillMaxWidth().testTag("open-settings"), icon = R.drawable.ms_settings)
            }
        PastedAnswer.Kind.NO_PLAN ->
            TitledCard("There’s no plan in this answer", Modifier.testTag(tag), icon = R.drawable.ms_info, tone = Tone.ACCENT) {
                Body(
                    "The AI may still be writing, may have asked you a question, or wrote the plan as ordinary text. " +
                        "If it asked something, answer it in the chat. Or send it this message to get the plan now:",
                )
                SendToSameChat(ConversionPrompt.PLAN_NOW_MESSAGE, last, say, onSent = { vm.asked(null) }, tag = "plan-now")
            }
        PastedAnswer.Kind.CUT_OFF ->
            TitledCard("The answer was cut off", Modifier.testTag(tag), icon = R.drawable.ms_warning, tone = Tone.WARN) {
                Body(
                    "Restbell got only the first part of the plan. Go back to the chat: if the AI is still writing, wait " +
                        "until it has finished, then copy the whole answer again. If the AI stopped in the middle, send it this message:",
                )
                SendToSameChat(ConversionPrompt.CUT_OFF_MESSAGE, last, say, onSent = { vm.asked(null) }, tag = "cut-off")
            }
        PastedAnswer.Kind.MISTAKES -> {
            val n = vm.problems.size
            TitledCard("Ask the AI to fix it", Modifier.testTag(tag), icon = R.drawable.ms_auto_awesome, tone = Tone.BRAND) {
                Body(
                    "The answer has $n ${if (n == 1) "mistake" else "mistakes"}, so nothing was changed. This happens " +
                        "sometimes. Send the list to the AI: the message has everything it needs, even in a new chat. " +
                        "Then copy its new answer and come back.",
                )
                SendToAi(vm::fixMessage, last, say, onSent = { vm.asked(it) }, tag = "send-fix")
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
                Muted(if (r.current == null) "Your first plan" else "Replaces “${r.current.name}”. Your history stays.")
            }
        }
    }
    SummaryCard(r.summary)

    TitledCard("Changes", icon = R.drawable.ms_merge) {
        if (r.current == null) {
            Body("This is your first plan: ${d.new.size} exercises.")
            if (d.kept.any { it.returning }) {
                Body("${d.kept.count { it.returning }} already have history from a backup; it stays with them.")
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
                    Muted("They move to Past lifts. Their history stays.")
                }
            }
            if (!d.hasChanges) Muted("Nothing changes: this is the same as your current plan.")
        }
    }

    r.duplicates.forEach { n -> DuplicateChoice(vm, r, n) }
    r.conflicts.forEach { cf -> EditChoice(vm, r, cf) }

    ConverterNotes(r.plan.decisions, r.plan.warnings + r.validatorWarnings.map { it.message })

    BrandButton(
        "Accept plan",
        { vm.accept(onDone) },
        Modifier.fillMaxWidth().testTag("accept-plan"),
        icon = R.drawable.ms_check,
        enabled = !vm.busy,
    )
    Muted("Every set you logged stays, and your old plan is kept as an earlier version. A backup is saved first.")
    OutlineButton("Back", { vm.backToPaste() }, Modifier.fillMaxWidth(), icon = R.drawable.ms_arrow_back)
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
