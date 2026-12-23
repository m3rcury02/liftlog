package io.github.m3rcury02.liftlog.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.ui.theme.Lift

/** An empty state: a shaped badge, a title, a line of help and maybe an action. */
@Composable
fun Notice(title: String, body: String, action: Pair<String, () -> Unit>? = null) {
    val c = Lift.colors
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        LiftCard(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(76.dp).background(c.accent, ExpressiveShapes.sunny), contentAlignment = Alignment.Center) {
                    Sym(R.drawable.ms_fitness_center_fill1, null, tint = c.onAccent, size = 36.dp)
                }
                Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                Text(body, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                action?.let { (label, onClick) ->
                    BrandButton(
                        label,
                        onClick,
                        Modifier.fillMaxWidth().padding(top = 8.dp).testTag("notice-action"),
                        icon = R.drawable.ms_auto_awesome,
                    )
                }
            }
        }
    }
}
