package io.github.m3rcury02.liftlog.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.ui.theme.Lift

/**
 * A screen with a title over a scrolling column of cards. One that opens on top of another has a
 * large top app bar with a back arrow, which collapses as you scroll. One of the four places
 * ([place]) has a plain title; Back goes to the workout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreen(
    title: String,
    onBack: () -> Unit,
    snackbar: SnackbarHostState? = null,
    scroll: Boolean = true,
    place: Boolean = false,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onBack)
    val behavior = if (place) TopAppBarDefaults.pinnedScrollBehavior() else TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scheme = MaterialTheme.colorScheme
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
        containerColor = scheme.background,
        topBar = {
            val colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = scheme.background,
                    scrolledContainerColor = if (place) scheme.background else scheme.surfaceContainer,
                    titleContentColor = scheme.onSurface,
                    subtitleContentColor = scheme.onSurfaceVariant,
                    navigationIconContentColor = scheme.onSurface,
                    actionIconContentColor = scheme.onSurfaceVariant,
                )
            val titleText = @Composable {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            }
            val subtitleText = subtitle?.let { s -> @Composable { Text(s, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
            if (place) {
                TopAppBar(
                    title = { ProvideTextStyle(MaterialTheme.typography.headlineMedium) { titleText() } },
                    subtitle = { ProvideTextStyle(MaterialTheme.typography.bodyMedium) { subtitleText?.invoke() } },
                    actions = actions,
                    colors = colors,
                    scrollBehavior = behavior,
                )
            } else {
                LargeFlexibleTopAppBar(
                    title = titleText,
                    subtitle = subtitleText,
                    navigationIcon = { BackButton(onBack) },
                    actions = actions,
                    colors = colors,
                    scrollBehavior = behavior,
                )
            }
        },
        snackbarHost = { snackbar?.let { SnackbarHost(it) } },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .softTop(scheme.background)
                .let { if (scroll) it.verticalScroll(rememberScrollState()) else it }
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
        Sym(R.drawable.ms_arrow_back, "Back")
    }
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Lift.colors.muted, style = MaterialTheme.typography.bodySmall, modifier = modifier)
}

@Composable
fun Body(text: String, modifier: Modifier = Modifier, weight: FontWeight? = null) {
    Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = weight, modifier = modifier)
}

/** Copies [text]; returns true when the app should confirm (Android 13+ shows its own). */
fun copyToClipboard(context: Context, label: String, text: String): Boolean {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
}

fun readClipboard(context: Context): String? =
    context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf {
        it.itemCount > 0
    }?.getItemAt(0)?.coerceToText(context)?.toString()
