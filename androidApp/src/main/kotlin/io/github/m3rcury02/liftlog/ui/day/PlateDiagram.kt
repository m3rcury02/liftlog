package io.github.m3rcury02.liftlog.ui.day

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.engine.Format
import io.github.m3rcury02.liftlog.engine.Plates
import io.github.m3rcury02.liftlog.ui.theme.DataFamily
import io.github.m3rcury02.liftlog.ui.theme.Lift

/** One bar end with its plates, and the text (SPEC 6.5, prototype platesHTML). */
@Composable
fun PlateDiagram(result: Plates.Result) {
    val c = Lift.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        when (result) {
            is Plates.Message -> Text(result.text, color = c.muted, fontSize = 13.sp)
            is Plates.Loaded -> {
                // The picture is decoration; the text says it all for TalkBack.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.height(40.dp).clearAndSetSemantics { },
                ) {
                    Box(Modifier.size(6.dp, 14.dp).background(c.plateSteel, RoundedCornerShape(2.dp)))
                    result.perSide.forEach { p ->
                        val (w, h, col) =
                            when (p) {
                                25.0 -> Triple(11, 40, c.plateRed)
                                20.0 -> Triple(10, 40, c.plateBlue)
                                15.0 -> Triple(9, 36, c.plateYellow)
                                10.0 -> Triple(9, 32, c.plateGreen)
                                5.0 -> Triple(7, 24, c.plateWhite)
                                2.5 -> Triple(6, 19, c.plateRed)
                                else -> Triple(5, 15, c.plateSteel)
                            }
                        Box(
                            Modifier
                                .size(w.dp, h.dp)
                                .background(col, RoundedCornerShape(2.dp))
                                .let { if (p == 5.0) it.border(1.dp, c.lineStrong, RoundedCornerShape(2.dp)) else it },
                        )
                    }
                    Box(Modifier.width(16.dp).height(6.dp).background(c.plateSteel, RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp)))
                }
                Text(
                    buildAnnotatedString {
                        append("Each side: ")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontFamily = DataFamily, color = c.ink)) {
                            append(result.perSide.joinToString(" + ") { Format.num(it) })
                        }
                        append(" on a ${Format.num(result.barKg)} kg bar")
                    },
                    color = c.muted,
                    fontSize = 13.sp,
                )
            }
        }
    }
}
