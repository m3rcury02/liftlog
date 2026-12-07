package io.github.m3rcury02.liftlog.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.plan.StarterPlan
import io.github.m3rcury02.liftlog.plan.StarterPlans
import io.github.m3rcury02.liftlog.ui.common.Body
import io.github.m3rcury02.liftlog.ui.common.LiftCard
import io.github.m3rcury02.liftlog.ui.common.Muted
import io.github.m3rcury02.liftlog.ui.common.SubScreen
import io.github.m3rcury02.liftlog.ui.common.Tag
import io.github.m3rcury02.liftlog.ui.common.TonalButton
import io.github.m3rcury02.liftlog.ui.common.Tone

/**
 * Ready-made plans (DECISIONS P72): a way in without an AI app. Picking one opens the same
 * check and review as an AI's answer, so nothing changes until the user accepts it there.
 */
@Composable
fun StarterPlansScreen(hasPlan: Boolean, onPick: (StarterPlan) -> Unit, onBack: () -> Unit) {
    SubScreen("Ready-made plans", onBack) {
        Body(
            "Plans that work straight away, no AI app needed. Look at one before anything changes. " +
                "Afterwards you can change any lift by hand, or ask an AI to fit it to you.",
        )
        if (hasPlan) {
            Muted(
                "Picking one replaces your current plan. Every set you logged stays, and lifts in both plans keep their history.",
            )
        }
        StarterPlans.all.forEach { StarterCard(it, onPick) }
        Muted("Not sure? Start with “Full body, 3 days”. It suits most people in their first months.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StarterCard(s: StarterPlan, onPick: (StarterPlan) -> Unit) {
    LiftCard(shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(s.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Body(s.forWho)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Tag("${s.daysPerWeek} days a week", Tone.BRAND, icon = R.drawable.ms_calendar_month)
                Tag("up to ${s.minutes} min", Tone.SECONDARY, icon = R.drawable.ms_timer)
                Tag(s.needs, Tone.SECONDARY, icon = R.drawable.ms_fitness_center)
            }
            s.plan.days.forEach { d ->
                Muted("${d.name}: ${d.lifts.joinToString(", ") { l -> s.plan.exercise(l.exercise)?.name ?: l.exercise }}")
            }
            TonalButton(
                "Look at this plan",
                { onPick(s) },
                Modifier.fillMaxWidth().padding(top = 4.dp).testTag("starter-${s.id}"),
                icon = R.drawable.ms_chevron_right,
            )
        }
    }
}
