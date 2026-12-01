package io.github.m3rcury02.liftlog.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.engine.Weights
import io.github.m3rcury02.liftlog.ui.common.NumberBox
import io.github.m3rcury02.liftlog.ui.theme.Lift

/** Correct a saved set (DECISIONS D1). Re-saves without restarting the timer (SPEC 8.2). */
@Composable
fun CorrectionDialog(vm: WorkoutViewModel, c0: Correction) {
    var c by remember(c0) { mutableStateOf(c0) }
    var error by remember(c0) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { vm.correction = null },
        title = { Text("${c0.name} · set ${c0.setIndex + 1}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Weight (${Weights.unitLabel(c0.load)})", fontSize = 13.sp, color = Lift.colors.muted)
                NumberBox(c.weight, { c = c.copy(weight = weightChars(it)) }, "Weight", decimal = true)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Reps", fontSize = 13.sp, color = Lift.colors.muted)
                        NumberBox(c.reps, { c = c.copy(reps = it.filter(Char::isDigit).take(3)) }, "Reps")
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("RIR (optional)", fontSize = 13.sp, color = Lift.colors.muted)
                        NumberBox(c.rir, { c = c.copy(rir = it.filter(Char::isDigit).take(1)) }, "Reps in reserve, optional")
                    }
                }
                error?.let { Text(it, color = Lift.colors.warn, fontWeight = FontWeight.SemiBold) }
            }
        },
        confirmButton = { TextButton(onClick = { error = vm.saveCorrection(c) }) { Text("Save", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { vm.correction = null }) { Text("Cancel") } },
    )
}

private fun weightChars(s: String) = s.filter { it.isDigit() || it == '.' || it == ',' }
