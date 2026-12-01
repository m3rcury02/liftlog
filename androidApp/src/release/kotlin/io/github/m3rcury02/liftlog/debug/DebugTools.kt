package io.github.m3rcury02.liftlog.debug

import androidx.compose.runtime.Composable
import io.github.m3rcury02.liftlog.AppContainer
import kotlinx.coroutines.CoroutineScope

/** Release builds ship no debug tools (DECISIONS P33). */
object DebugTools {
    const val ENABLED = false

    @Composable
    fun TimerTestScreen(container: AppContainer) = Unit

    fun menu(
        container: AppContainer,
        scope: CoroutineScope,
        message: (String) -> Unit,
        openTimerTest: () -> Unit,
    ): List<Pair<String, () -> Unit>> = emptyList()
}
