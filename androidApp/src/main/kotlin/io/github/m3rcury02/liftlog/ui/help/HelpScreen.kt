package io.github.m3rcury02.liftlog.ui.help

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.SectionHeading
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.common.Term
import io.github.m3rcury02.liftlog.ui.common.TitledCard
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.theme.BigNumber
import io.github.m3rcury02.liftlog.ui.theme.Lift

/** How to use Restbell, in plain words, and every gym word explained (DECISIONS P65). */
@Composable
fun HelpScreen(onSetup: () -> Unit, onPlan: () -> Unit, onBack: () -> Unit) {
    SubScreen("Help", onBack) {
        TitledCard("A workout, step by step", icon = R.drawable.ms_fitness_center) {
            Steps(
                "Open Restbell. Today’s workout is already chosen: tap the yellow button to start your first lift.",
                "Set the weight with − and + (hold to go faster), or tap the number to type it. Restbell remembers it and tells you when to add more.",
                "Do your set. The reps are filled in with your target: change them with − and + if you did more or fewer.",
                "Tap Done. The rest timer starts, and rings when it’s time for the next set, even with your phone locked or on silent.",
                "Restbell has already moved on to your next set. Repeat until the workout is done. Made a mistake? Tap a green set to change it.",
            )
        }
        TitledCard("Getting your plan", icon = R.drawable.ms_auto_awesome) {
            Body(
                "Restbell runs a plan for you: which lifts, how many sets and reps, and how long to rest. " +
                    "An AI app like ChatGPT or Gemini writes the plan from your answers or from your trainer’s plan, " +
                    "and Restbell checks it before using it. When the AI has answered, tap Copy under its answer and come back: " +
                    "Restbell opens the plan for you.",
            )
            Body(
                "You can keep more than one plan, for example for the gym, home and travel. With two or more, the plan’s name is at " +
                    "the top of the workout screen: tap it to switch. Each plan remembers where you were, and your lifts keep one " +
                    "history across all of them.",
            )
            TonalButton("Make or change my plan", onPlan, Modifier.fillMaxWidth(), icon = R.drawable.ms_list_alt)
        }
        TitledCard("If the timer doesn’t ring", icon = R.drawable.ms_alarm, tone = io.github.m3rcury02.liftlog.ui.common.Tone.WARN) {
            Steps(
                "Turn on Alarms & reminders and Notifications for Restbell (Settings → Rest timer).",
                "Open “Battery settings for this phone” in Settings and follow the steps. Phones from Xiaomi, Redmi, POCO, " +
                    "Vivo, Oppo, Realme, OnePlus and Samsung stop apps to save battery unless you allow them.",
                "Keep Restbell in your recent apps instead of swiping it away.",
                "Check your alarm volume: Restbell rings at alarm volume so it works in silent mode.",
            )
            TonalButton(
                "Show the setup steps again",
                onSetup,
                Modifier.fillMaxWidth().testTag("setup-again"),
                icon = R.drawable.ms_restart_alt,
            )
        }
        SectionHeading("Gym words", supporting = "Tap a word to read what it means.")
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            Term.entries.forEachIndexed { i, t -> TermItem(t, i, Term.entries.size) }
        }
    }
}

@Composable
private fun Steps(vararg steps: String) {
    val c = Lift.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        steps.forEachIndexed { i, s ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(28.dp).background(c.accent, CircleShape), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", style = BigNumber.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize), color = c.onAccent)
                }
                Body(s, Modifier.weight(1f).padding(top = 3.dp))
            }
        }
    }
}

@Composable
private fun TermItem(t: Term, index: Int, count: Int) {
    var open by remember { mutableStateOf(false) }
    SegmentedListItem(
        onClick = { open = !open },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
                .semantics { stateDescription = if (open) "Shown" else "Hidden" }
                .testTag("term-${t.name.lowercase()}"),
        trailingContent = { Sym(if (open) R.drawable.ms_expand_less else R.drawable.ms_expand_more, null, tint = Lift.colors.muted) },
        supportingContent = if (open) ({ Text(t.body, style = MaterialTheme.typography.bodyLarge) }) else null,
        colors =
            ListItemDefaults.segmentedColors(
                containerColor = Lift.colors.surface,
                contentColor = Lift.colors.ink,
                supportingContentColor = Lift.colors.ink,
            ),
    ) { Text(t.title, style = MaterialTheme.typography.titleMedium) }
}
