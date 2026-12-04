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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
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
import io.github.m3rcury02.liftlog.plan.LifterProfile
import io.github.m3rcury02.liftlog.plan.LifterProfile.Activity
import io.github.m3rcury02.liftlog.plan.LifterProfile.Age
import io.github.m3rcury02.liftlog.plan.LifterProfile.Equipment
import io.github.m3rcury02.liftlog.plan.LifterProfile.Experience
import io.github.m3rcury02.liftlog.plan.LifterProfile.Focus
import io.github.m3rcury02.liftlog.plan.LifterProfile.Goal
import io.github.m3rcury02.liftlog.plan.LifterProfile.Health
import io.github.m3rcury02.liftlog.plan.LifterProfile.Pain
import io.github.m3rcury02.liftlog.plan.LifterProfile.Place
import io.github.m3rcury02.liftlog.plan.LifterProfile.Split
import io.github.m3rcury02.liftlog.plan.PlanDesign
import io.github.m3rcury02.liftlog.plan.PlanRequest
import io.github.m3rcury02.liftlog.plan.PlanRequest.Mode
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

/** The helper's pages. Which ones show depends on the [Mode]. */
private enum class Page(val title: String) {
    CHOOSE("Your plan"),
    GOAL("Your goal"),
    WEEK("Your week"),
    GYM("Where you train"),
    YOU("About you"),
    MORE("A few more things"),
    TEXT("Your plan"),
    SEND("Ask the AI"),
}

private fun pages(mode: Mode): List<Page> =
    when (mode) {
        Mode.DESIGN -> listOf(Page.CHOOSE, Page.GOAL, Page.WEEK, Page.GYM, Page.YOU, Page.MORE, Page.SEND)
        Mode.CONVERT, Mode.CHANGE -> listOf(Page.CHOOSE, Page.TEXT, Page.SEND)
    }

/** The answers survive Android closing Restbell while the AI app is open. */
private val ProfileSaver = Saver<LifterProfile, String>(save = { LifterProfile.encode(it) }, restore = { LifterProfile.decode(it) })

/**
 * The plan helper (DECISIONS P67, P70): the AI import, made easy. Choose what you need; for a
 * new plan, answer a few pages of tap-to-answer questions (every one optional, kept for next
 * time); send the message to an AI app through the share sheet, then paste its answer back,
 * which goes to the normal check and review. Everything is kept in saved state, because a
 * low-memory phone may close Restbell while the AI app is open.
 */
@Composable
fun PlanHelperScreen(vm: PlanViewModel, onReview: () -> Unit, onBack: () -> Unit) {
    val current by vm.current.collectAsStateWithLifecycle()
    val hasPlan = current != null
    var at by rememberSaveable { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableStateOf(Mode.DESIGN) }
    var profile by rememberSaveable(stateSaver = ProfileSaver) { mutableStateOf(vm.savedProfile()) }
    var text by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(profile) { vm.saveProfile(profile) }
    val pages = pages(mode)
    val page = pages[at.coerceIn(0, pages.lastIndex)]
    val request = PlanRequest(mode, profile, text)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun say(t: String) {
        scope.launch { snackbar.showSnackbar(t) }
    }

    fun start(m: Mode) {
        mode = m
        at = 1
    }

    val next = { at = (at + 1).coerceAtMost(pages.lastIndex) }
    val title = if (page == Page.TEXT && mode == Mode.CHANGE) "What to change" else page.title
    SubScreen(
        title,
        onBack = { if (at > 0) at-- else onBack() },
        snackbar,
        subtitle = if (at == 0) null else "Step $at of ${pages.size - 1}",
    ) {
        when (page) {
            Page.CHOOSE -> {
                Body(
                    "An AI app like ChatGPT or Gemini writes your plan in a form Restbell understands. " +
                        "Restbell checks every part before using it. What do you need?",
                )
                ChoiceCard(
                    R.drawable.ms_auto_awesome,
                    "Make me a plan",
                    "Answer a few quick questions. The AI designs a plan made for you.",
                    "helper-design",
                ) { start(Mode.DESIGN) }
                ChoiceCard(
                    R.drawable.ms_description,
                    "I already have a plan",
                    "From a trainer, a website, a message or a photo. The AI puts it into Restbell.",
                    "helper-convert",
                ) { start(Mode.CONVERT) }
                if (hasPlan) {
                    ChoiceCard(
                        R.drawable.ms_edit,
                        "Change my plan",
                        "Swap a lift that hurts, train fewer days, make it harder… Your history stays.",
                        "helper-change",
                    ) { start(Mode.CHANGE) }
                }
            }
            Page.GOAL -> {
                Question("What do you want most?") {
                    Goal.entries.forEach { g -> Pick(g.label, profile.goal == g, "goal-${g.tag}") { profile = profile.copy(goal = g) } }
                }
                Question("Which body parts do you most want to improve?", "Optional. Tap any.") {
                    Focus.entries.forEach { f ->
                        Pick(f.label, f in profile.focus, "focus-${f.tag}") { profile = profile.copy(focus = profile.focus.toggle(f)) }
                    }
                }
                NextButton(next)
            }
            Page.WEEK -> {
                Question("Which days can you train?", "Tap each day.") {
                    (1..7).forEach { d ->
                        Pick(LifterProfile.dayName(d), d in profile.weekdays, "day-$d") {
                            profile = profile.copy(weekdays = profile.weekdays.toggle(d), daysPerWeek = null)
                        }
                    }
                }
                Question("Days change every week?", "Then just pick how many.") {
                    (2..6).forEach { n ->
                        Pick("$n days", profile.weekdays.isEmpty() && profile.daysPerWeek == n, "days-$n") {
                            profile = profile.copy(daysPerWeek = n, weekdays = emptySet())
                        }
                    }
                }
                Question("How long can each workout be?") {
                    listOf(30, 45, 60, 75, 90).forEach { m ->
                        Pick("$m min", profile.minutes == m, "minutes-$m") { profile = profile.copy(minutes = m) }
                    }
                }
                NextButton(next)
            }
            Page.GYM -> {
                Question(
                    "Where do you train?",
                    "Big gym: lots of machines and cables. Local gym: dumbbells, a barbell and a few machines.",
                ) {
                    Place.entries.forEach { pl ->
                        Pick(pl.label, profile.place == pl, "place-${pl.tag}") { profile = profile.copy(place = pl) }
                    }
                }
                if (profile.needsEquipment) {
                    val home = profile.place == Place.HOME
                    val kit = Equipment.entries.filter { !home || it !in GYM_ONLY }
                    Question(
                        if (home) "What do you have at home?" else "What does your gym have?",
                        if (home) {
                            "Tap everything you have. Nothing? Leave it: the plan uses your body weight."
                        } else {
                            "Tap everything it has."
                        },
                    ) {
                        kit.forEach { e ->
                            Pick(e.label, e in profile.equipment, "equipment-${e.tag}") {
                                profile = profile.copy(equipment = profile.equipment.toggle(e))
                            }
                        }
                    }
                }
                NextButton(next)
            }
            Page.YOU -> {
                Question(
                    "How long have you been lifting weights?",
                    "Tap one. Also tap “Coming back after a break” if you stopped for a month or more.",
                ) {
                    Experience.entries.forEach { e ->
                        Pick(e.label, profile.experience == e, "experience-${e.tag}") { profile = profile.copy(experience = e) }
                    }
                    Pick("Coming back after a break", profile.returning, "returning") {
                        profile = profile.copy(returning = !profile.returning)
                    }
                }
                Question("Your age") {
                    Age.entries.forEach { a -> Pick(a.label, profile.age == a, "age-${a.tag}") { profile = profile.copy(age = a) } }
                }
                Question("Any pain or injury?", "Optional. The plan will avoid loading it.") {
                    Pain.entries.forEach { pn ->
                        Pick(pn.label, pn in profile.pain, "pain-${pn.tag}") { profile = profile.copy(pain = profile.pain.toggle(pn)) }
                    }
                }
                Question("Any health condition?", "Optional. The plan will be more careful.") {
                    Health.entries.forEach { h ->
                        Pick(h.label, h in profile.health, "health-${h.tag}") { profile = profile.copy(health = profile.health.toggle(h)) }
                    }
                }
                if (profile.pain.isNotEmpty() || profile.health.isNotEmpty() || profile.bodyNotes.isNotEmpty()) {
                    Field(
                        profile.bodyNotes,
                        { profile = profile.copy(bodyNotes = it) },
                        "Tell us more (optional)",
                        "Which side, what hurts, what your doctor said",
                        "body-notes",
                    )
                }
                TipRow(
                    R.drawable.ms_info,
                    "Restbell and the AI aren’t doctors. With a health condition or an injury, ask your doctor before you start.",
                )
                NextButton(next)
            }
            Page.MORE -> {
                Question("What else is in your week?", "Optional. Tap any.") {
                    Activity.entries.forEach { ac ->
                        Pick(ac.label, ac in profile.activities, "activity-${ac.tag}") {
                            profile = profile.copy(activities = profile.activities.toggle(ac))
                        }
                    }
                }
                if (profile.asksSplit) {
                    Question("How do you like your workouts split?") {
                        Pick("Let the AI choose", profile.split == null, "split-any") { profile = profile.copy(split = null) }
                        Split.entries.forEach { sp ->
                            Pick(sp.label, profile.split == sp, "split-${sp.tag}") { profile = profile.copy(split = sp) }
                        }
                    }
                }
                Field(profile.want, {
                    profile = profile.copy(want = it)
                }, "Exercises you want (optional)", "Bench press, pull-ups…", "helper-want")
                Field(
                    profile.avoid,
                    { profile = profile.copy(avoid = it) },
                    "Exercises you don’t want or can’t do (optional)",
                    "No deadlifts, my gym has no leg press…",
                    "helper-avoid",
                )
                Field(profile.notes, {
                    profile = profile.copy(notes = it)
                }, "Anything else? (optional)", "Anything the AI should know", "helper-notes")
                NextButton(next)
            }
            Page.TEXT ->
                if (mode == Mode.CONVERT) {
                    Body("Paste or type your plan below, in any form: a list, a table, a WhatsApp message.")
                    Field(text, { text = it }, "Your plan", "Day 1: Squat 3 × 8, Bench press 3 × 10…", "helper-text", minLines = 6)
                    TipRow(
                        R.drawable.ms_lightbulb,
                        "On paper or in a photo? Leave this empty. In the AI app, attach the photo to the message before you send it.",
                    )
                    Field(
                        profile.notes,
                        { profile = profile.copy(notes = it) },
                        "Anything else? (optional)",
                        "Injuries, exercises your gym doesn’t have",
                        "helper-notes",
                    )
                    NextButton(next)
                } else {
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
                    NextButton(next)
                }
            Page.SEND -> {
                val prompt = vm.helperPrompt(request)
                val about = PlanDesign.about(profile)
                if (about.isNotEmpty()) {
                    TitledCard("What the AI will know about you", icon = R.drawable.ms_checklist) {
                        about.forEach { line -> Body("•  $line") }
                        if (mode == Mode.DESIGN) {
                            TextButton(onClick = { at = 1 }, modifier = Modifier.heightIn(min = 48.dp).testTag("helper-edit")) {
                                Text("Change my answers", style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            Muted("From your answers in “Make me a plan”.")
                        }
                    }
                }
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

/** Gym kit that a home doesn't have. */
private val GYM_ONLY = setOf(Equipment.CABLE, Equipment.LEG_PRESS, Equipment.MACHINES)

private val Enum<*>.tag get() = name.lowercase()

private fun <T> Set<T>.toggle(x: T): Set<T> = if (x in this) this - x else this + x

@Composable
private fun NextButton(onNext: () -> Unit) {
    BrandButton("Next", onNext, Modifier.fillMaxWidth().testTag("helper-next"))
    Muted("Not sure? Skip it: the AI picks something sensible.")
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
private fun Question(q: String, supporting: String? = null, options: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(q, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        supporting?.let { Muted(it) }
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
