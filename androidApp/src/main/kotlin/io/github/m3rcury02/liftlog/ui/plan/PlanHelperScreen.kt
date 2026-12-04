package io.github.m3rcury02.liftlog.ui.plan

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.plan.PlanRequest
import io.github.m3rcury02.liftlog.plan.PlanRequest.Experience
import io.github.m3rcury02.liftlog.plan.PlanRequest.Goal
import io.github.m3rcury02.liftlog.plan.PlanRequest.Mode
import io.github.m3rcury02.liftlog.plan.PlanRequest.Place
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.BrandButton
import io.github.m3rcury02.liftlog.ui.common.IconBadge
import io.github.m3rcury02.liftlog.ui.common.Links
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.common.Tone
import io.github.m3rcury02.liftlog.ui.common.copyToClipboard
import io.github.m3rcury02.liftlog.ui.common.readClipboard
import io.github.m3rcury02.liftlog.ui.theme.Lift
import kotlinx.coroutines.launch

/**
 * The plan helper (DECISIONS P67): the AI import, made easy. Choose what you need, answer a few
 * questions (or paste your trainer's plan), send the message to an AI app through the share
 * sheet, then paste its answer back, which goes to the normal check and review. Everything is
 * kept in saved state, because a low-memory phone may close Restbell while the AI app is open.
 */
@Composable
fun PlanHelperScreen(vm: PlanViewModel, onReview: () -> Unit, onBack: () -> Unit) {
    val current by vm.current.collectAsStateWithLifecycle()
    val hasPlan = current != null
    var step by rememberSaveable { mutableStateOf(0) }
    var mode by rememberSaveable { mutableStateOf(Mode.DESIGN) }
    var days by rememberSaveable { mutableStateOf<Int?>(null) }
    var minutes by rememberSaveable { mutableStateOf<Int?>(null) }
    var place by rememberSaveable { mutableStateOf<Place?>(null) }
    var experience by rememberSaveable { mutableStateOf<Experience?>(null) }
    var goal by rememberSaveable { mutableStateOf<Goal?>(null) }
    var notes by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    val request = PlanRequest(mode, days, minutes, place, experience, goal, notes, text)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun say(t: String) {
        scope.launch { snackbar.showSnackbar(t) }
    }

    val title =
        when (step) {
            0 -> "Your plan"
            1 ->
                when (mode) {
                    Mode.DESIGN -> "About you"
                    Mode.CONVERT -> "Your plan"
                    Mode.CHANGE -> "What to change"
                }
            else -> "Ask the AI"
        }
    SubScreen(title, onBack = { if (step > 0) step-- else onBack() }, snackbar, subtitle = "Step ${step + 1} of 3") {
        when (step) {
            0 -> {
                Body(
                    "An AI app like ChatGPT or Gemini writes your plan in a form Restbell understands. " +
                        "Restbell checks every part before using it. What do you need?",
                )
                ChoiceCard(
                    R.drawable.ms_auto_awesome,
                    "Make me a plan",
                    "Answer a few quick questions. The AI designs a plan for you.",
                    "helper-design",
                ) {
                    mode = Mode.DESIGN
                    step = 1
                }
                ChoiceCard(
                    R.drawable.ms_description,
                    "I already have a plan",
                    "From a trainer, a website, a message or a photo. The AI puts it into Restbell.",
                    "helper-convert",
                ) {
                    mode = Mode.CONVERT
                    step = 1
                }
                if (hasPlan) {
                    ChoiceCard(
                        R.drawable.ms_edit,
                        "Change my plan",
                        "Swap a lift that hurts, train fewer days, make it harder… Your history stays.",
                        "helper-change",
                    ) {
                        mode = Mode.CHANGE
                        step = 1
                    }
                }
            }
            1 -> {
                when (mode) {
                    Mode.DESIGN -> {
                        Question("How many days a week can you train?") {
                            (2..6).forEach { n -> Pick("$n days", days == n, "days-$n") { days = n } }
                        }
                        Question("How long can each workout be?") {
                            listOf(30, 45, 60, 75, 90).forEach { m -> Pick("$m min", minutes == m, "minutes-$m") { minutes = m } }
                        }
                        Question("Where do you train?") {
                            Place.entries.forEach { p -> Pick(p.label, place == p, "place-${p.name.lowercase()}") { place = p } }
                        }
                        Question("How long have you been lifting weights?") {
                            Experience.entries.forEach { e ->
                                Pick(e.label, experience == e, "experience-${e.name.lowercase()}") { experience = e }
                            }
                        }
                        Question("What do you want most?") {
                            Goal.entries.forEach { g -> Pick(g.label, goal == g, "goal-${g.name.lowercase()}") { goal = g } }
                        }
                        Field(
                            notes,
                            { notes = it },
                            "Anything else? (optional)",
                            "Injuries, your age, exercises you like or can’t do",
                            "helper-notes",
                        )
                    }
                    Mode.CONVERT -> {
                        Body("Paste or type your plan below, in any form: a list, a table, a WhatsApp message.")
                        Field(text, { text = it }, "Your plan", "Day 1: Squat 3 × 8, Bench press 3 × 10…", "helper-text", minLines = 6)
                        TipRow(
                            R.drawable.ms_lightbulb,
                            "On paper or in a photo? Leave this empty. In the AI app, attach the photo to the message before you send it.",
                        )
                        Field(notes, {
                            notes = it
                        }, "Anything else? (optional)", "Injuries, exercises your gym doesn’t have", "helper-notes")
                    }
                    Mode.CHANGE -> {
                        Body("Say what should change, in your own words. Everything else stays, and so does your history.")
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Muted("Ideas: tap one to add it")
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    "One exercise hurts, swap it for something similar",
                                    "Make it 1 day a week less",
                                    "Make each workout shorter",
                                    "Make it a bit harder",
                                ).forEach { idea ->
                                    Pick(idea, false, null) { text = (text.trim() + "\n" + idea + ": ").trim() }
                                }
                            }
                        }
                        Field(text, { text = it }, "What to change", "My left knee hurts on leg press…", "helper-text", minLines = 4)
                    }
                }
                BrandButton("Next", { step = 2 }, Modifier.fillMaxWidth().testTag("helper-next"), icon = R.drawable.ms_chevron_right)
                if (mode == Mode.DESIGN) Muted("Skip any question you’re not sure about: the AI picks something sensible.")
            }
            else -> {
                val prompt = vm.helperPrompt(request)
                TitledCard("1. Send the message to an AI app", icon = R.drawable.ms_share) {
                    Body(
                        "Tap Send and choose ChatGPT or Gemini. The message is ready: just press send in the AI app" +
                            (if (mode == Mode.CONVERT && text.isBlank()) ", with your plan’s photo attached" else "") +
                            ", and wait until the answer is complete.",
                    )
                    BrandButton(
                        "Send to ChatGPT or Gemini",
                        { if (!Links.shareText(context, prompt, "Send to an AI app")) say("No app on this phone can take the message.") },
                        Modifier.fillMaxWidth().testTag("helper-send"),
                        icon = R.drawable.ms_share,
                    )
                    TonalButton(
                        "Copy the message instead",
                        { if (copyToClipboard(context, "Restbell message for the AI", prompt)) say("Copied. Paste it into your AI app.") },
                        Modifier.fillMaxWidth().testTag("helper-copy"),
                        icon = R.drawable.ms_content_copy,
                    )
                    Muted("No AI app? Install ChatGPT or Gemini from the Play Store. Both have a free version.")
                }
                TitledCard("2. Copy the AI’s answer and come back", icon = R.drawable.ms_content_paste) {
                    Body(
                        "Under the AI’s answer, tap the Copy button (two small squares). Copy the whole answer, " +
                            "then come back to Restbell and tap below.",
                    )
                    BrandButton(
                        "Paste the AI’s answer",
                        {
                            val answer = readClipboard(context)
                            if (answer.isNullOrBlank()) {
                                say("Nothing copied yet. Copy the AI’s answer first.")
                            } else {
                                vm.startImport(answer)
                                onReview()
                            }
                        },
                        Modifier.fillMaxWidth().testTag("helper-paste"),
                        icon = R.drawable.ms_content_paste,
                    )
                    Muted("Restbell checks the answer first. Nothing changes until you tap Accept.")
                }
            }
        }
    }
}

/** A big tappable card for one of the helper's choices. */
@Composable
private fun ChoiceCard(
    @DrawableRes icon: Int,
    title: String,
    detail: String,
    tag: String,
    onClick: () -> Unit,
) {
    val c = Lift.colors
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = c.surface,
        modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp).testTag(tag),
    ) {
        Row(
            Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconBadge(icon, tone = Tone.BRAND, size = 44.dp, iconSize = 24.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
            Sym(R.drawable.ms_chevron_right, null, tint = c.muted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Question(q: String, options: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(q, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { options() }
    }
}

/** One answer: a chip that's yellow when chosen. Tapping a chosen one keeps it chosen. */
@Composable
private fun Pick(label: String, selected: Boolean, tag: String?, onClick: () -> Unit) {
    val c = Lift.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
        leadingIcon = if (selected) ({ Sym(R.drawable.ms_check, null, size = 18.dp) }) else null,
        colors =
            FilterChipDefaults.filterChipColors(
                containerColor = c.surface,
                labelColor = c.ink,
                selectedContainerColor = c.accent,
                selectedLabelColor = c.onAccent,
                selectedLeadingIconColor = c.onAccent,
            ),
        border = if (selected) null else BorderStroke(1.dp, c.line),
        modifier = Modifier.heightIn(min = 40.dp).let { if (tag != null) it.testTag(tag) else it },
    )
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, hint: String, tag: String, minLines: Int = 2) {
    val c = Lift.colors
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { Text(hint) },
        minLines = minLines,
        maxLines = 12,
        shape = MaterialTheme.shapes.large,
        colors =
            OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = c.surface,
                focusedContainerColor = c.surface,
                unfocusedBorderColor = c.line,
            ),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun TipRow(
    @DrawableRes icon: Int,
    text: String,
) {
    val c = Lift.colors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(32.dp).background(c.accentSoft, CircleShape), contentAlignment = Alignment.Center) {
            Sym(icon, null, tint = c.accentText, size = 18.dp)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(top = 5.dp))
    }
}
