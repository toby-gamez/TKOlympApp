package com.tkolymp.tkolympapp.components

import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.DividerDefaults
import androidx.compose.foundation.border
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ChipColors
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.RadioButtonColors
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tkolymp.tkolympapp.ui.theme.BrandLightPrimary
import com.tkolymp.tkolympapp.ui.theme.isAppleStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/*
 * Drop-in replacements for the Material controls the screens use. Screens import these (same names,
 * same parameters) instead of androidx.compose.material3.*. Android forwards to Material untouched;
 * iOS ([isAppleStyle]) draws the Apple counterpart while keeping the app's red/white/black palette.
 */

/** UIKit buttons dim while pressed instead of rippling. */
private const val APPLE_PRESSED_ALPHA = 0.55f

/** Apple's minimum tap target. */
private val AppleMinTouch = 44.dp

@Composable
private fun pressedAlpha(source: MutableInteractionSource): Float {
    val pressed by source.collectIsPressedAsState()
    return if (pressed) APPLE_PRESSED_ALPHA else 1f
}

// ---------------------------------------------------------------- Buttons

/**
 * Material-default filled button (for the few call sites that deliberately skip the themed pill [Button]).
 * Android: plain Material `Button`. iOS: `.borderedProminent` capsule in the given (or brand) colours.
 */
@Composable
fun DefaultButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    if (!isAppleStyle) {
        androidx.compose.material3.Button(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, colors = colors, contentPadding = contentPadding, content = content)
        return
    }
    // Default Material colours resolve to the theme primary (pale pink in dark mode); Apple uses the tint.
    val isDefault = colors == ButtonDefaults.buttonColors()
    AppleButtonFrame(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        container = if (isDefault) BrandLightPrimary else colors.containerColor,
        contentColor = if (isDefault) Color.White else colors.contentColor,
        content = content
    )
}

/** Text button. iOS: plain tinted text (UIKit `.plain` button), no background. */
@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    if (!isAppleStyle) {
        androidx.compose.material3.TextButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
        return
    }
    AppleButtonFrame(onClick, modifier, enabled, Color.Transparent, appleTint(), content, horizontalPadding = 8.dp, weight = FontWeight.Normal)
}

/** Filled tonal button. iOS: grey `.bordered` capsule with tinted text, the UIKit counterpart of a tonal button. */
@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    if (!isAppleStyle) {
        androidx.compose.material3.FilledTonalButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
        return
    }
    AppleButtonFrame(onClick, modifier, enabled, appleFill(), appleTint(), content)
}

/** Outlined button. iOS has no outlined buttons: grey `.bordered` capsule with tinted text. */
@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    if (!isAppleStyle) {
        androidx.compose.material3.OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
        return
    }
    AppleButtonFrame(onClick, modifier, enabled, appleFill(), appleTint(), content)
}

@Composable
internal fun AppleButtonFrame(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    container: Color,
    contentColor: Color,
    content: @Composable RowScope.() -> Unit,
    horizontalPadding: Dp = 18.dp,
    weight: FontWeight = FontWeight.SemiBold
) {
    // Inside an iOS alert's action row every button is a plain text action (see AlertDialog in
    // PlatformMaterialExtras.kt): no capsule, tinted label, bold only for the preferred action.
    val alertRole = LocalAlertActionRole.current
    val container = if (alertRole != null) Color.Transparent else container
    val contentColor = if (alertRole != null && contentColor == Color.White) appleTint() else contentColor
    val weight = when (alertRole) {
        AlertActionRole.Preferred -> FontWeight.SemiBold
        AlertActionRole.Cancel -> FontWeight.Normal
        null -> weight
    }
    val source = remember { MutableInteractionSource() }
    val alpha = if (enabled) pressedAlpha(source) else 0.35f
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(fontWeight = weight, color = contentColor)) {
            Row(
                modifier = modifier
                    .then(if (alertRole != null) Modifier.fillMaxWidth() else Modifier)
                    .defaultMinSize(minHeight = AppleMinTouch)
                    .alpha(alpha)
                    .clip(CircleShape)
                    .background(container)
                    .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                    .padding(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

/** Icon button. iOS: 44pt plain button, no ripple circle; dims while pressed. */
@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    content: @Composable () -> Unit
) {
    if (!isAppleStyle) {
        androidx.compose.material3.IconButton(onClick = onClick, modifier = modifier, enabled = enabled, colors = colors, content = content)
        return
    }
    AppleIconButtonFrame(modifier, enabled, onClick, Role.Button, content)
}

/** Icon toggle button. iOS: plain button whose glyph takes the tint while checked. */
@Composable
fun IconToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    if (!isAppleStyle) {
        androidx.compose.material3.IconToggleButton(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled, content = content)
        return
    }
    CompositionLocalProvider(LocalContentColor provides if (checked) appleTint() else LocalContentColor.current) {
        AppleIconButtonFrame(modifier, enabled, { onCheckedChange(!checked) }, Role.Checkbox, content)
    }
}

@Composable
private fun AppleIconButtonFrame(modifier: Modifier, enabled: Boolean, onClick: () -> Unit, role: Role, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val alpha = if (enabled) pressedAlpha(source) else 0.35f
    Box(
        modifier = modifier
            .size(AppleMinTouch)
            .alpha(alpha)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = role, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

// ---------------------------------------------------------------- Chips

/**
 * Gap between the lines of wrapping chips. Material chips already bring it as part of their 48 dp touch target;
 * the iOS capsules have no such margin and would touch.
 */
val ChipRowArrangement: Arrangement.Vertical get() = if (isAppleStyle) Arrangement.spacedBy(8.dp) else Arrangement.Top

/** Filter chip. iOS: Apple toggle capsule (grey, red when selected), no checkmark or outline. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    colors: SelectableChipColors = FilterChipDefaults.filterChipColors(),
    /** iOS only: fill of the selected capsule, for chips whose colour carries meaning. Unspecified = brand red. */
    appleSelectedColor: Color = Color.Unspecified
) {
    if (!isAppleStyle) {
        androidx.compose.material3.FilterChip(
            selected = selected, onClick = onClick, label = label, modifier = modifier, enabled = enabled,
            leadingIcon = leadingIcon, trailingIcon = trailingIcon, colors = colors
        )
        return
    }
    AppleCapsule(selected = selected, onClick = onClick, modifier = modifier, enabled = enabled, selectedColor = appleSelectedColor) {
        leadingIcon?.invoke()
        ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium, color = LocalContentColor.current)) { label() }
        trailingIcon?.invoke()
    }
}

/** Suggestion chip. iOS: unselected Apple capsule. */
@Composable
fun SuggestionChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null,
    colors: ChipColors = SuggestionChipDefaults.suggestionChipColors()
) {
    if (!isAppleStyle) {
        androidx.compose.material3.SuggestionChip(onClick = onClick, label = label, modifier = modifier, enabled = enabled, icon = icon, colors = colors)
        return
    }
    AppleCapsule(selected = false, onClick = onClick, modifier = modifier, enabled = enabled) {
        icon?.invoke()
        ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium, color = LocalContentColor.current)) { label() }
    }
}

// ---------------------------------------------------------------- Selection controls

/** Checkbox. iOS has no checkboxes: Reminders-style circle, red checkmark when on. */
@Composable
fun Checkbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    if (!isAppleStyle) {
        androidx.compose.material3.Checkbox(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled)
        return
    }
    AppleCheckCircle(checked, modifier, enabled, Role.Checkbox, onCheckedChange?.let { change -> { change(!checked) } })
}

/** Radio button. iOS: same check circle, filled only on the selected option. */
@Composable
fun RadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: RadioButtonColors = RadioButtonDefaults.colors()
) {
    if (!isAppleStyle) {
        androidx.compose.material3.RadioButton(selected = selected, onClick = onClick, modifier = modifier, enabled = enabled, colors = colors)
        return
    }
    AppleCheckCircle(selected, modifier, enabled, Role.RadioButton, onClick)
}

@Composable
private fun AppleCheckCircle(on: Boolean, modifier: Modifier, enabled: Boolean, role: Role, onClick: (() -> Unit)?) {
    val clickable = if (onClick != null) {
        Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = role, onClick = onClick)
    } else Modifier
    Box(modifier.size(AppleMinTouch).alpha(if (enabled) 1f else 0.35f).then(clickable), contentAlignment = Alignment.Center) {
        Icon(
            if (on) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (on) appleTint() else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(26.dp)
        )
    }
}

// ---------------------------------------------------------------- Progress

/** Indeterminate spinner. iOS: the eight-spoke UIActivityIndicatorView look. */
@Composable
fun CircularProgressIndicator(
    modifier: Modifier = Modifier,
    color: Color = ProgressIndicatorDefaults.circularColor,
    strokeWidth: Dp = ProgressIndicatorDefaults.CircularStrokeWidth
) {
    if (!isAppleStyle) {
        androidx.compose.material3.CircularProgressIndicator(modifier = modifier, color = color, strokeWidth = strokeWidth)
        return
    }
    AppleActivityIndicator(modifier)
}

private const val SPOKES = 8

@Composable
internal fun AppleActivityIndicator(modifier: Modifier) {
    val spokeColor = MaterialTheme.colorScheme.onSurfaceVariant
    val transition = rememberInfiniteTransition(label = "activity")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = SPOKES.toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 800, easing = LinearEasing)),
        label = "activityPhase"
    )
    Canvas(modifier.size(24.dp)) {
        val head = floor(phase).toInt() // UIKit steps spoke by spoke rather than rotating smoothly
        val radius = size.minDimension / 2
        val stroke = radius * 0.22f
        for (i in 0 until SPOKES) {
            val age = (head - i + SPOKES) % SPOKES
            val angle = 2 * PI * i / SPOKES - PI / 2
            val dirX = cos(angle).toFloat()
            val dirY = sin(angle).toFloat()
            drawLine(
                color = spokeColor.copy(alpha = 1f - age * 0.11f),
                start = center.copy(x = center.x + dirX * radius * 0.45f, y = center.y + dirY * radius * 0.45f),
                end = center.copy(x = center.x + dirX * (radius - stroke / 2), y = center.y + dirY * (radius - stroke / 2)),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

// ---------------------------------------------------------------- Text fields

/** Filled text field (search bars etc.). iOS: same rounded grey-fill field. */
@Composable
fun TextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    interactionSource: MutableInteractionSource? = null,
    shape: Shape = TextFieldDefaults.shape,
    colors: TextFieldColors = TextFieldDefaults.colors()
) {
    if (!isAppleStyle) {
        androidx.compose.material3.TextField(
            value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled, readOnly = readOnly,
            textStyle = textStyle, label = label, placeholder = placeholder, leadingIcon = leadingIcon,
            trailingIcon = trailingIcon, supportingText = supportingText, isError = isError,
            visualTransformation = visualTransformation, keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions, singleLine = singleLine, maxLines = maxLines, minLines = minLines,
            interactionSource = interactionSource, shape = shape, colors = colors
        )
        return
    }
    AppleTextField(
        value, onValueChange, modifier, enabled, readOnly, textStyle, label, placeholder, leadingIcon, trailingIcon,
        supportingText, isError, visualTransformation, keyboardOptions, keyboardActions, singleLine, maxLines, minLines, interactionSource
    )
}

/**
 * iOS form field. The caller's [modifier] goes on the BasicTextField itself (label and helper text are
 * drawn in its decoration box), so `onFocusChanged`, `weight` and `fillMaxWidth` behave as with Material.
 */
@Composable
internal fun AppleTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    readOnly: Boolean,
    textStyle: TextStyle,
    label: @Composable (() -> Unit)?,
    placeholder: @Composable (() -> Unit)?,
    leadingIcon: @Composable (() -> Unit)?,
    trailingIcon: @Composable (() -> Unit)?,
    supportingText: @Composable (() -> Unit)?,
    isError: Boolean,
    visualTransformation: VisualTransformation,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    singleLine: Boolean,
    maxLines: Int,
    minLines: Int,
    interactionSource: MutableInteractionSource?
) {
    val style = appleFieldTextStyle(textStyle, enabled)
    BasicTextField(
        value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled, readOnly = readOnly,
        textStyle = style, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, singleLine = singleLine,
        maxLines = maxLines, minLines = minLines, visualTransformation = visualTransformation,
        interactionSource = interactionSource, cursorBrush = SolidColor(BrandLightPrimary),
        decorationBox = { inner ->
            AppleFieldDecoration(value.isEmpty(), style, label, placeholder, leadingIcon, trailingIcon, supportingText, isError, inner)
        }
    )
}

/** [TextFieldValue] flavour of [AppleTextField] (callers that manage selection/cursor). */
@Composable
internal fun AppleTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    readOnly: Boolean,
    textStyle: TextStyle,
    label: @Composable (() -> Unit)?,
    placeholder: @Composable (() -> Unit)?,
    leadingIcon: @Composable (() -> Unit)?,
    trailingIcon: @Composable (() -> Unit)?,
    supportingText: @Composable (() -> Unit)?,
    isError: Boolean,
    visualTransformation: VisualTransformation,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    singleLine: Boolean,
    maxLines: Int,
    minLines: Int,
    interactionSource: MutableInteractionSource?
) {
    val style = appleFieldTextStyle(textStyle, enabled)
    BasicTextField(
        value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled, readOnly = readOnly,
        textStyle = style, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, singleLine = singleLine,
        maxLines = maxLines, minLines = minLines, visualTransformation = visualTransformation,
        interactionSource = interactionSource, cursorBrush = SolidColor(BrandLightPrimary),
        decorationBox = { inner ->
            AppleFieldDecoration(value.text.isEmpty(), style, label, placeholder, leadingIcon, trailingIcon, supportingText, isError, inner)
        }
    )
}

@Composable
private fun appleFieldTextStyle(textStyle: TextStyle, enabled: Boolean): TextStyle =
    MaterialTheme.typography.bodyLarge.merge(textStyle).copy(
        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    )

/** Label above, rounded grey-fill box (icons + text), helper/error text below. */
@Composable
private fun AppleFieldDecoration(
    isEmpty: Boolean,
    fieldText: TextStyle,
    label: @Composable (() -> Unit)?,
    placeholder: @Composable (() -> Unit)?,
    leadingIcon: @Composable (() -> Unit)?,
    trailingIcon: @Composable (() -> Unit)?,
    supportingText: @Composable (() -> Unit)?,
    isError: Boolean,
    innerField: @Composable () -> Unit
) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val errorColor = MaterialTheme.colorScheme.error
    val caption = MaterialTheme.typography.bodySmall
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) {
            // Footnote-style caption above the field, as in iOS forms and sheets.
            ProvideTextStyle(caption.copy(color = if (isError) errorColor else secondary, fontWeight = FontWeight.Medium)) {
                Box(Modifier.padding(start = 4.dp)) { label() }
            }
        }
        CompositionLocalProvider(LocalContentColor provides secondary) {
            Row(
                modifier = Modifier
                    .heightIn(min = AppleMinTouch)
                    .clip(RoundedCornerShape(10.dp))
                    .background(appleFill())
                    .then(if (isError) Modifier.border(1.dp, errorColor, RoundedCornerShape(10.dp)) else Modifier)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                leadingIcon?.invoke()
                // Padding on the text only: a 44pt icon button must not make the field taller than one without.
                Box(Modifier.weight(1f).padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                    if (isEmpty && placeholder != null) {
                        ProvideTextStyle(fieldText.copy(color = secondary.copy(alpha = 0.7f))) { placeholder() }
                    }
                    innerField()
                }
                trailingIcon?.invoke()
            }
        }
        if (supportingText != null) {
            ProvideTextStyle(caption.copy(color = if (isError) errorColor else secondary)) {
                Box(Modifier.padding(start = 4.dp)) { supportingText() }
            }
        }
    }
}

/**
 * Trailing indicator of a select field. Android: Material's rotating arrow. iOS: the pop-up button
 * up/down chevron (UIKit `UIButton` with a menu), which does not rotate.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DropdownTrailingIcon(expanded: Boolean) {
    if (!isAppleStyle) {
        androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
        return
    }
    Icon(Icons.Filled.UnfoldMore, contentDescription = null, modifier = Modifier.size(20.dp))
}

// ---------------------------------------------------------------- Dividers, progress, slider, snackbar, FAB

/** Divider. iOS: hairline in UIKit's `separator` colour (caller-supplied colours are kept). */
@Composable
fun HorizontalDivider(
    modifier: Modifier = Modifier,
    thickness: Dp = DividerDefaults.Thickness,
    color: Color = DividerDefaults.color
) {
    if (!isAppleStyle) {
        androidx.compose.material3.HorizontalDivider(modifier = modifier, thickness = thickness, color = color)
        return
    }
    val separator = if (color == DividerDefaults.color) appleSeparator() else color
    androidx.compose.material3.HorizontalDivider(modifier = modifier, thickness = 0.5.dp, color = separator)
}

/** Vertical divider. iOS: hairline in UIKit's `separator` colour. */
@Composable
fun VerticalDivider(modifier: Modifier = Modifier) {
    if (!isAppleStyle) androidx.compose.material3.VerticalDivider(modifier = modifier)
    else androidx.compose.material3.VerticalDivider(modifier = modifier, thickness = 0.5.dp, color = appleSeparator())
}

/** UIKit `separator`: 29% grey-blue on light, 60% on dark. */
@Composable
internal fun appleSeparator(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0x99545458) else Color(0x4A3C3C43)

/** Determinate progress bar. iOS: UIProgressView, a 4pt capsule track with a tinted fill. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinearProgressIndicator(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = ProgressIndicatorDefaults.linearColor,
    trackColor: Color = ProgressIndicatorDefaults.linearTrackColor,
    strokeCap: StrokeCap = ProgressIndicatorDefaults.LinearStrokeCap,
    gapSize: Dp = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize,
    drawStopIndicator: (DrawScope.() -> Unit)? = null
) {
    if (!isAppleStyle) {
        if (drawStopIndicator != null) {
            androidx.compose.material3.LinearProgressIndicator(progress, modifier, color, trackColor, strokeCap, gapSize, drawStopIndicator)
        } else {
            androidx.compose.material3.LinearProgressIndicator(progress = progress, modifier = modifier, color = color, trackColor = trackColor, strokeCap = strokeCap, gapSize = gapSize)
        }
        return
    }
    val fill = if (color == ProgressIndicatorDefaults.linearColor) BrandLightPrimary else color
    val track = appleFill()
    Canvas(modifier.heightIn(min = 4.dp).size(width = 240.dp, height = 4.dp)) {
        val h = size.height
        drawLine(track, center.copy(x = h / 2), center.copy(x = size.width - h / 2), strokeWidth = h, cap = StrokeCap.Round)
        val fraction = progress().coerceIn(0f, 1f)
        if (fraction > 0f) {
            val end = h / 2 + (size.width - h) * fraction
            drawLine(fill, center.copy(x = h / 2), center.copy(x = end), strokeWidth = h, cap = StrokeCap.Round)
        }
    }
}

/** Slider. iOS: UISlider look, thin grey track, red fill and a white shadowed round thumb. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0
) {
    if (!isAppleStyle) {
        androidx.compose.material3.Slider(value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled, valueRange = valueRange, steps = steps)
        return
    }
    val track = appleFill()
    // material3 1.13 only takes a custom thumb/track through the SliderState overload.
    val sliderState = remember(steps, valueRange) { androidx.compose.material3.SliderState(value, steps, valueRange) }
    sliderState.value = value
    androidx.compose.material3.Slider(
        state = sliderState,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        thumb = {
            Box(
                Modifier
                    .size(28.dp)
                    .shadow(3.dp, CircleShape)
                    .background(Color.White, CircleShape)
            )
        },
        track = { state ->
            val span = valueRange.endInclusive - valueRange.start
            val fraction = if (span == 0f) 0f else ((state.value - valueRange.start) / span).coerceIn(0f, 1f)
            Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                val h = size.height
                drawLine(track, center.copy(x = h / 2), center.copy(x = size.width - h / 2), strokeWidth = h, cap = StrokeCap.Round)
                drawLine(BrandLightPrimary, center.copy(x = h / 2), center.copy(x = h / 2 + (size.width - h) * fraction), strokeWidth = h, cap = StrokeCap.Round)
            }
        }
    )
}

/** Snackbar host. iOS: messages appear as a floating capsule toast instead of a Material snackbar. */
@Composable
fun SnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    if (!isAppleStyle) {
        androidx.compose.material3.SnackbarHost(hostState = hostState, modifier = modifier)
        return
    }
    androidx.compose.material3.SnackbarHost(hostState = hostState, modifier = modifier) { data -> AppleToast(data) }
}

@Composable
private fun AppleToast(data: SnackbarData) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    // Inverted capsule (dark on light, light on dark), like iOS system banners.
    val container = if (isDark) Color(0xF2E5E5EA) else Color(0xF21C1C1E)
    val text = if (isDark) Color.Black else Color.White
    // A capsule for one line; longer messages keep the same corner radius instead of cutting into the text.
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .shadow(12.dp, shape)
                .clip(shape)
                .background(container)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            androidx.compose.material3.Text(data.visuals.message, color = text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            data.visuals.actionLabel?.let { action ->
                androidx.compose.material3.Text(
                    action,
                    color = BrandLightPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { data.performAction() }
                )
            }
        }
    }
}

/** Floating action button. iOS: round red compose button (as in Notes / Reminders on iOS 26). */
@Composable
fun FloatingActionButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (!isAppleStyle) {
        androidx.compose.material3.FloatingActionButton(onClick = onClick, modifier = modifier, content = content)
        return
    }
    val source = remember { MutableInteractionSource() }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(
            modifier = modifier
                .size(56.dp)
                .alpha(pressedAlpha(source))
                .shadow(10.dp, CircleShape)
                .background(BrandLightPrimary, CircleShape)
                .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center
        ) { content() }
    }
}

// ---------------------------------------------------------------- Shared Apple tokens

/** iOS tint for plain/bordered buttons and checkmarks: the brand red in both themes. */
@Composable
internal fun appleTint(): Color = BrandLightPrimary
