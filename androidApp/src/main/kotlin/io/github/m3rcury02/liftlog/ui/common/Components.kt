package io.github.m3rcury02.liftlog.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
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
import io.github.m3rcury02.liftlog.R
import io.github.m3rcury02.liftlog.engine.Chip
import io.github.m3rcury02.liftlog.engine.Status
import io.github.m3rcury02.liftlog.ui.theme.CapsLabel
import io.github.m3rcury02.liftlog.ui.theme.Lift

/** Colour pairs (container to content) for tags, banners and icon badges. */
enum class Tone { NEUTRAL, SECONDARY, ACCENT, BRAND, GOOD, WARN }

@Composable
fun toneColors(t: Tone): Pair<Color, Color> {
    val c = Lift.colors
    val s = MaterialTheme.colorScheme
    return when (t) {
        Tone.NEUTRAL -> s.surfaceContainerHigh to s.onSurfaceVariant
        Tone.SECONDARY -> s.secondaryContainer to s.onSecondaryContainer
        Tone.ACCENT -> c.accentSoft to c.ink
        Tone.BRAND -> c.accent to c.onAccent
        Tone.GOOD -> c.goodBg to c.onGoodBg
        Tone.WARN -> c.warnBg to c.onWarnBg
    }
}

/** A Material Symbols (Rounded) icon from res/drawable/ms_*. */
@Composable
fun Sym(
    @DrawableRes icon: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
) {
    Icon(painterResource(icon), contentDescription, modifier.size(size), tint = tint)
}

/** The expressive shape library, in one place (it's still marked experimental). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object ExpressiveShapes {
    val cookie: Shape @Composable get() = MaterialShapes.Cookie9Sided.toShape()
    val sunny: Shape @Composable get() = MaterialShapes.Sunny.toShape()
    val softBurst: Shape @Composable get() = MaterialShapes.SoftBurst.toShape()
    val clover: Shape @Composable get() = MaterialShapes.Clover4Leaf.toShape()
    val pill: Shape @Composable get() = MaterialShapes.Pill.toShape()
    val gem: Shape @Composable get() = MaterialShapes.Gem.toShape()
    val square: Shape @Composable get() = MaterialShapes.Square.toShape()
}

/**
 * The shape of item [index] of [count] in a segmented group (Material 3 Expressive lists):
 * the outer corners large, the inner ones small, with a small gap between items.
 */
fun segmentShape(index: Int, count: Int, outer: Dp = 24.dp, inner: Dp = 6.dp): Shape {
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/**
 * An icon next to a title or a row; the text there says what it is. Plain, except where the
 * colour means something (a warning, the plan in use): then it sits on a coloured disc.
 */
@Composable
fun IconBadge(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.SECONDARY,
    shape: Shape = CircleShape,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
) {
    if (tone == Tone.SECONDARY || tone == Tone.NEUTRAL) {
        Sym(icon, null, modifier, tint = Lift.colors.muted, size = 24.dp)
        return
    }
    val (bg, fg) = toneColors(tone)
    Box(modifier.size(size).background(bg, shape), contentAlignment = Alignment.Center) {
        Sym(icon, null, tint = fg, size = iconSize)
    }
}

@Composable
fun Tag(
    text: String,
    tone: Tone,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
) {
    val (bg, fg) = toneColors(tone)
    Row(
        modifier
            .background(bg, CircleShape)
            .padding(start = if (icon != null) 6.dp else 10.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        icon?.let { Sym(it, null, tint = fg, size = 16.dp) }
        Text(text, color = fg, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ChipView(chip: Chip) {
    val (tone, icon) =
        when (chip.kind) {
            Chip.Kind.UP -> Tone.GOOD to R.drawable.ms_trending_up
            Chip.Kind.HOLD -> Tone.NEUTRAL to R.drawable.ms_trending_flat
            Chip.Kind.HEAVY -> Tone.WARN to R.drawable.ms_trending_down
            Chip.Kind.FIRST -> Tone.SECONDARY to R.drawable.ms_fitness_center
            Chip.Kind.LIVE -> Tone.ACCENT to null
            Chip.Kind.DONE -> Tone.BRAND to R.drawable.ms_check
        }
    Tag(chip.text, tone, icon = icon)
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

/** A small overline (WEIGHT, UP NEXT). */
@Composable
fun Caps(text: String, modifier: Modifier = Modifier, color: Color = Lift.colors.muted) {
    Text(text.uppercase(), style = CapsLabel, color = color, modifier = modifier)
}

/** A section heading between cards ("Past lifts"). */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, supporting: String? = null) {
    Column(modifier.padding(top = 8.dp, start = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        supporting?.let { Muted(it) }
    }
}

/**
 * A compact number field (reps, RIR, weight): Material's text field is too tall for four columns
 * of sets at 320 dp. A filled, recessed box; a thick primary outline while focused.
 * [label] is what TalkBack reads.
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
    borderColor: Color = Color.Transparent,
    enabled: Boolean = true,
    container: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape: Shape = MaterialTheme.shapes.medium,
    caption: String? = null,
) {
    val c = Lift.colors
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        textStyle = textStyle.copy(color = c.ink, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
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
                    .background(container, shape)
                    .border(
                        if (focused) 2.dp else 1.dp,
                        if (focused) MaterialTheme.colorScheme.primary else borderColor,
                        shape,
                    )
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            Text(placeholder, style = textStyle.copy(color = c.muted.copy(alpha = 0.55f), textAlign = TextAlign.Center))
                        }
                        inner()
                    }
                    caption?.let {
                        // Part of the label TalkBack reads for the field.
                        Text(
                            it,
                            style = MaterialTheme.typography.labelMedium,
                            color = c.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clearAndSetSemantics { },
                        )
                    }
                }
            }
        },
    )
}

/** A card: the surface colour, 24 dp corners. */
@Composable
fun LiftCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    color: Color = Lift.colors.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier.fillMaxWidth(), shape = shape, color = color) {
        Column { content() }
    }
}

/** A card with a title (and an icon badge), then its content. */
@Composable
fun TitledCard(
    title: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    tone: Tone = Tone.SECONDARY,
    help: Term? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    LiftCard(modifier) {
        Column(
            Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                icon?.let { IconBadge(it, tone = tone, size = 36.dp, iconSize = 20.dp) }
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
                help?.let { HelpButton(it) }
            }
            content()
        }
    }
}

/** A tinted notice (phase banner, warnings), with an icon. */
@Composable
fun Banner(
    text: AnnotatedString,
    tone: Tone,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val (bg, fg) = toneColors(tone)
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = bg, contentColor = fg) {
        Row(
            Modifier.padding(start = 14.dp, end = if (action != null) 4.dp else 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            icon?.let { Sym(it, null, size = 22.dp) }
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            action?.invoke()
        }
    }
}

@Composable
fun Banner(
    text: String,
    tone: Tone,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    action: (@Composable () -> Unit)? = null,
) =
    Banner(AnnotatedString(text), tone, modifier, icon, action)

@Composable
private fun ButtonContent(
    text: String,
    @DrawableRes icon: Int?,
) {
    icon?.let {
        Sym(it, null, size = 20.dp)
        Spacer(Modifier.width(8.dp))
    }
    Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
}

/** The main action on a screen: the brand yellow, a pill that squares up a little when pressed. */
@Composable
fun BrandButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    minHeight: Dp = 56.dp,
) {
    val c = Lift.colors
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier.heightIn(min = minHeight),
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    ) { ButtonContent(text, icon) }
}

@Composable
fun TonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    minHeight: Dp = 48.dp,
) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier.heightIn(min = minHeight),
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
    ) { ButtonContent(text, icon) }
}

@Composable
fun OutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    minHeight: Dp = 48.dp,
    contentColor: Color = Color.Unspecified,
) {
    OutlinedButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier.heightIn(min = minHeight),
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor.takeOrElse { MaterialTheme.colorScheme.onSurface }),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
    ) { ButtonContent(text, icon) }
}
