package io.github.m3rcury02.liftlog.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.ui.common.Sym
import io.github.m3rcury02.liftlog.ui.theme.Lift

/** The app's four places, always one tap away in the bottom bar (DECISIONS P84). */
enum class Place(
    val label: String,
    @DrawableRes val icon: Int,
) {
    WORKOUT("Workout", R.drawable.ms_fitness_center),
    PROGRESS("Progress", R.drawable.ms_monitoring),
    PLAN("Plan", R.drawable.ms_list_alt),
    SETTINGS("Settings", R.drawable.ms_settings),
    ;

    val tag = "nav-${name.lowercase()}"
}

/** A main screen: its [content], then [bottom] (the running rest, or the next lift), then the four places. */
@Composable
fun AppFrame(
    place: Place,
    onPlace: (Place) -> Unit,
    bottom: @Composable () -> Unit = {},
    /** A dot on Settings: the backup isn't working and needs the user. */
    backupProblem: Boolean = false,
    content: @Composable () -> Unit,
) {
    val c = Lift.colors
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars)) { content() }
        bottom()
        NavigationBar(containerColor = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
            Place.entries.forEach { p ->
                NavigationBarItem(
                    selected = p == place,
                    onClick = { if (p != place) onPlace(p) },
                    icon = {
                        if (p == Place.SETTINGS && backupProblem) {
                            BadgedBox({
                                Badge(Modifier.semantics { contentDescription = "Your backup needs attention" })
                            }) { Sym(p.icon, null) }
                        } else {
                            Sym(p.icon, null)
                        }
                    },
                    label = { Text(p.label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                    modifier = Modifier.testTag(p.tag),
                    colors =
                        NavigationBarItemDefaults.colors(
                            selectedIconColor = c.ink,
                            selectedTextColor = c.ink,
                            indicatorColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            unselectedIconColor = c.muted,
                            unselectedTextColor = c.muted,
                        ),
                )
            }
        }
    }
}
