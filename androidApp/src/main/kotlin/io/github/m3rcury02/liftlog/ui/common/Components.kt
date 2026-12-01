package io.github.m3rcury02.liftlog.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m3rcury02.liftlog.engine.Chip
import io.github.m3rcury02.liftlog.engine.Status
import io.github.m3rcury02.liftlog.ui.theme.CapsLabel
import io.github.m3rcury02.liftlog.ui.theme.Lift

@Composable
fun ChipView(chip: Chip) {
    val c = Lift.colors
    val (bg, fg) =
        when (chip.kind) {
            Chip.Kind.UP -> c.goodBg to c.good
            Chip.Kind.HOLD -> c.sunken to c.muted
            Chip.Kind.HEAVY -> c.warnBg to c.warn
            Chip.Kind.FIRST -> Color.Transparent to c.muted
            Chip.Kind.LIVE -> c.accentSoft to c.ink
            Chip.Kind.DONE -> c.accent to c.onAccent
        }
    val border =
        when (chip.kind) {
            Chip.Kind.HOLD -> c.line
            Chip.Kind.FIRST -> c.lineStrong
            else -> Color.Transparent
        }
    Text(
        chip.text.uppercase(),
        color = fg,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .background(bg, RoundedCornerShape(50))
                .border(1.dp, border, RoundedCornerShape(50))
                .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Chips, then the status text with its bold part (prototype statusHTML). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusLine(status: Status, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        status.chips.forEach { ChipView(it) }
        Text(
            buildAnnotatedString {
                append(status.before)
                status.bold?.let { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(it) } }
                append(status.after)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
fun Caps(text: String, modifier: Modifier = Modifier, color: Color = Lift.colors.muted) {
    Text(text.uppercase(), style = CapsLabel, color = color, modifier = modifier)
}

/**
 * A compact number field (reps, RIR): Material's text field is too tall for four columns of
 * sets at 320 dp. [label] is what TalkBack reads.
 */
@Composable
fun NumberBox(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    height: Dp = 48.dp,
    textStyle: TextStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    decimal: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    onIme: () -> Unit = {},
    focusRequester: FocusRequester? = null,
    borderColor: Color = Lift.colors.lineStrong,
    enabled: Boolean = true,
) {
    val c = Lift.colors
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        textStyle = textStyle.copy(color = c.ink, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(c.ink),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number, imeAction = imeAction),
        keyboardActions = KeyboardActions(onAny = { onIme() }),
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = height)
                .let { if (focusRequester != null) it.focusRequester(focusRequester) else it }
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = label },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = height)
                    .background(c.surface, RoundedCornerShape(10.dp))
                    .border(
                        if (focused) 2.dp else 1.dp,
                        if (focused) MaterialTheme.colorScheme.secondary else borderColor,
                        RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(placeholder, style = textStyle.copy(color = c.muted.copy(alpha = 0.5f), textAlign = TextAlign.Center))
                }
                inner()
            }
        },
    )
}

/** A rounded surface card like the prototype's `.card` / `.block`. */
@Composable
fun LiftCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = Lift.colors
    Column(
        modifier
            .fillMaxWidth()
            .background(c.surface, RoundedCornerShape(14.dp))
            .border(1.dp, c.line, RoundedCornerShape(14.dp)),
    ) { content() }
}

/** A tinted one-line notice (phase banner, warnings). */
@Composable
fun Banner(text: androidx.compose.ui.text.AnnotatedString, background: Color, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.bodyMedium,
        modifier =
            modifier
                .fillMaxWidth()
                .background(background, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}
