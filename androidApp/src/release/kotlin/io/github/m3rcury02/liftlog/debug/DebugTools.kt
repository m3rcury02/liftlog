package io.github.m3rcury02.liftlog.debug

import androidx.compose.runtime.Composable
import io.github.m3rcury02.liftlog.AppContainer

/** Release builds ship no debug tools (DECISIONS P33). */
object DebugTools {
    const val ENABLED = false

    @Composable
    fun TimerTestScreen(container: AppContainer) = Unit
}
