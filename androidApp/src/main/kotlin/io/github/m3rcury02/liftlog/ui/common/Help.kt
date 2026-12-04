package io.github.m3rcury02.liftlog.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.ui.theme.Lift

/**
 * Gym words in plain English (DECISIONS P65). Each has a "?" next to where it's used, and the
 * Help screen lists them all.
 */
enum class Term(val title: String, val body: String) {
    SETS(
        "Sets and reps",
        "A rep is one full movement, for example lifting the weight up and lowering it once. " +
            "A set is a group of reps done without stopping, like 10 reps. " +
            "After each set you rest, then do the next set. “3 sets × 8–12 reps” means 3 sets of 8 to 12 reps each.",
    ),
    REPS_SPARE(
        "Reps spare",
        "How many more reps you could still do, with good form, when you stop a set. " +
            "“Stop 2 reps short” means stop while you could still do 2 more. " +
            "It keeps you safe and still makes you stronger. Trainers call it RIR (reps in reserve). " +
            "Logging it is optional: switch on “Track effort” in Settings if you want to.",
    ),
    PROGRESS(
        "How Restbell adds weight",
        "Each lift has a rep range, like 6–10 reps. Keep the same weight until you reach the top of the range " +
            "on every set. Then Restbell tells you to add a little weight, and you start again near the bottom of the range. " +
            "If a weight is too heavy, it tells you to go lighter.",
    ),
    SUPERSET(
        "Supersets, tri-sets and circuits",
        "Lifts in one group are done in turns: one set of the first lift, rest, one set of the second, rest, " +
            "then back to the first. A superset has 2 lifts, a tri-set 3, a circuit 4. " +
            "The labels show the group and the order: 1a and 1b are group 1, first and second lift. " +
            "You don't need to remember any of it: the yellow “Up next” button always shows what comes next.",
    ),
    WARMUP(
        "Warm-up sets",
        "Lighter sets before your first real set, so your muscles and joints are ready. " +
            "Restbell works out the weights for you. Warm-up sets aren't logged.",
    ),
    EASY_WEEK(
        "Easy week (deload)",
        "Every few weeks your plan has an easy week: the same weights, fewer sets, and you stop further from your limit. " +
            "It lets your body recover, so you come back stronger. Restbell doesn't add weight that week. " +
            "Trainers call it a deload.",
    ),
    TECHNIQUES(
        "Drop sets, myo-reps and partials",
        "Ways to push the last set of a lift a little further. " +
            "Drop set: when you can't do another rep, lower the weight and keep going. " +
            "Myo-reps: rest 15–20 seconds, do a few more reps, and repeat. " +
            "Partials: half-way reps after you can't do full ones. " +
            "Log only the main set. Your plan says when to use them.",
    ),
    CYCLE(
        "Training cycle",
        "Some plans run in cycles of a few weeks: an easier start, harder weeks, then an easy week to recover. " +
            "Tell Restbell the week your cycle started (on All lifts), and it shows what each week asks for.",
    ),
    STUCK(
        "Stuck lifts",
        "When a lift gets no extra rep or weight for 3 sessions in a row, Restbell marks it as stuck. " +
            "First make sure you really push close to your limit. If you do, go about 10% lighter and build back up, " +
            "or swap to another exercise.",
    ),
}

/** A "?" button that explains [term] in a dialog. 48 dp, TalkBack: "What is …?". */
@Composable
fun HelpButton(term: Term, modifier: Modifier = Modifier, tint: Color = Lift.colors.muted) {
    var open by remember { mutableStateOf(false) }
    IconButton(
        onClick = { open = true },
        shapes = IconButtonDefaults.shapes(),
        modifier = modifier.size(48.dp).testTag("help-${term.name.lowercase()}"),
    ) { Sym(R.drawable.ms_help, "What is “${term.title.lowercase()}”?", tint = tint, size = 22.dp) }
    if (open) HelpDialog(term) { open = false }
}

@Composable
fun HelpDialog(term: Term, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Sym(R.drawable.ms_help, null) },
        title = { Text(term.title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(term.body, style = MaterialTheme.typography.bodyLarge)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("help-ok")) { Text("Got it") } },
    )
}
