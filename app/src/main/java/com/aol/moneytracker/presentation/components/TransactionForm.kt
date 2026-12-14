package com.aol.moneytracker.presentation.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.abs
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.R
import com.aol.moneytracker.presentation.screens.wallet.WalletItem
import com.aol.moneytracker.presentation.screens.wallet.bankWithCustomBracket
import com.aol.moneytracker.util.CurrencyFormatter
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.ceil
import kotlin.math.floor

// The pieces shared by every screen that records money moving.

/** "1250000" shown as "Rp 1.250.000" while it is being typed. */
internal val RupiahTyping = VisualTransformation { text ->
    val digits = text.text
    val shown = "Rp " + digits.reversed().chunked(3).joinToString(".").reversed()
    fun separatorsBefore(offset: Int) =
        if (offset == 0) 0 else (digits.length - 1) / 3 - (digits.length - offset) / 3
    TransformedText(
        AnnotatedString(shown),
        object : OffsetMapping {
            override fun originalToTransformed(offset: Int) =
                if (digits.isEmpty()) 3 else 3 + offset + separatorsBefore(offset)

            override fun transformedToOriginal(offset: Int) =
                shown.take(offset).drop(3).count { it.isDigit() }
        }
    )
}

/** The amount, which is the point of the screen: large, in the middle, typed straight onto it. */
@Composable
fun AmountHero(
    raw: String,
    onRawChange: (String) -> Unit,
    label: String,
    color: Color,
    error: String?,
    autoFocus: Boolean = false,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (autoFocus) {
            // Let the screen finish sliding in before the keyboard rises.
            delay(350)
            focusRequester.requestFocus()
        }
    }
    var focused by remember { mutableStateOf(false) }
    val size = when {
        raw.length <= 9 -> 44.sp
        raw.length <= 11 -> 36.sp
        else -> 30.sp
    }
    val shownColor = when {
        error != null -> MaterialTheme.colorScheme.error
        raw.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        else -> color
    }
    val style = MaterialTheme.typography.displayMedium.copy(
        fontSize = size,
        lineHeight = 52.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        color = shownColor,
        textAlign = TextAlign.Center
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            // The same air above and below, so the amount sits between the switch and the chips.
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        FieldLabel(label)
        // The field's own handles would point at text that is not drawn.
        val handles = TextSelectionColors(Color.Transparent, Color.Transparent)
        CompositionLocalProvider(LocalTextSelectionColors provides handles) {
            BasicTextField(
                value = TextFieldValue(raw, TextRange(raw.length)),
                onValueChange = { onRawChange(it.text.filter(Char::isDigit).trimStart('0').take(12)) },
                textStyle = style,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                singleLine = true,
                cursorBrush = SolidColor(Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.Center) {
                        // Takes the typing; what is seen is the animated copy over it.
                        Box(modifier = Modifier.alpha(0f)) { inner() }
                        RollingAmount(raw = raw, style = style, showCursor = focused)
                    }
                }
            )
        }
        if (error != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = error,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/** One digit of the amount, with the thousands mark that may follow it. */
private class AmountSlot(digit: Int, alreadyThere: Boolean) {
    var digit by mutableIntStateOf(digit)
    val shown = MutableTransitionState(alreadyThere).apply { targetState = true }
    val mark = MutableTransitionState(false)
}

/**
 * The amount drawn digit by digit. Digits roll like a counter, and come and go by sliding.
 * Typing works on the right end; a jump from a shortcut grows or shrinks on the left, so that
 * units stay over units.
 */
@Composable
private fun RollingAmount(raw: String, style: TextStyle, showCursor: Boolean) {
    val slots = remember { mutableListOf<AmountSlot>() }
    var previous by remember { mutableStateOf(raw) }
    val rising = remember(raw) {
        val typed = abs(raw.length - previous.length) == 1 &&
            (raw.startsWith(previous) || previous.startsWith(raw))
        val up = (raw.toLongOrNull() ?: 0L) >= (previous.toLongOrNull() ?: 0L)
        val first = slots.isEmpty()
        val digits = raw.ifEmpty { "0" }

        slots.removeAll { !it.shown.targetState && !it.shown.currentState }
        val live = slots.filter { it.shown.targetState }.toMutableList()
        while (live.size < digits.length) {
            val slot = AmountSlot(digits[if (typed || first) live.size else 0].digitToInt(), first)
            if (typed || first) {
                slots.add(slot)
                live.add(slot)
            } else {
                slots.add(0, slot)
                live.add(0, slot)
            }
        }
        while (live.size > digits.length) {
            val gone = if (typed) live.removeAt(live.lastIndex) else live.removeAt(0)
            gone.shown.targetState = false
            gone.mark.targetState = false
        }
        live.forEachIndexed { index, slot ->
            slot.digit = digits[index].digitToInt()
            val after = digits.length - 1 - index
            slot.mark.targetState = after > 0 && after % 3 == 0
        }
        previous = raw
        up
    }

    Row(
        modifier = Modifier.clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = "Rp ", style = style)
        val enter = fadeIn(tween(SLIDE_MILLIS)) +
            slideInVertically(tween(SLIDE_MILLIS)) { it / 2 } +
            expandHorizontally(tween(SLIDE_MILLIS), expandFrom = Alignment.Start, clip = false)
        val exit = fadeOut(tween(SLIDE_MILLIS)) +
            slideOutVertically(tween(SLIDE_MILLIS)) { it / 2 } +
            shrinkHorizontally(tween(SLIDE_MILLIS), shrinkTowards = Alignment.Start, clip = false)
        slots.forEachIndexed { index, slot ->
            key(slot) {
                AnimatedVisibility(visibleState = slot.shown, enter = enter, exit = exit) {
                    // A wave from left to right rather than every wheel at once.
                    RollingDigit(slot.digit, rising, style, delayMillis = index * 25)
                }
                AnimatedVisibility(visibleState = slot.mark, enter = enter, exit = exit) {
                    Text(text = ".", style = style)
                }
            }
        }
        val blink by rememberInfiniteTransition(label = "cursor").animateFloat(
            initialValue = 1f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(tween(500, delayMillis = 200), RepeatMode.Reverse),
            label = "cursorAlpha"
        )
        val cursor = MaterialTheme.colorScheme.primary
        Box(
            modifier = Modifier
                .padding(start = 2.dp)
                .size(width = 2.dp, height = 40.dp)
                .drawBehind { if (showCursor) drawRect(cursor, alpha = blink) }
        )
    }
}

private const val SLIDE_MILLIS = 200
private const val ROLL_MILLIS = 450

/** A wheel of ten digits seen through a window one digit high. */
@Composable
private fun RollingDigit(digit: Int, rising: Boolean, style: TextStyle, delayMillis: Int) {
    val wheel = remember { Animatable(digit.toFloat()) }
    LaunchedEffect(digit) {
        // Picks up from wherever the wheel is, and keeps turning the way the amount went.
        val from = if (rising) floor(wheel.value).toInt() else ceil(wheel.value).toInt()
        val turn = if (rising) (digit - from).mod(10) else -((from - digit).mod(10))
        wheel.animateTo(
            (from + turn).toFloat(),
            tween(ROLL_MILLIS, delayMillis, FastOutSlowInEasing)
        )
    }
    val above by remember { derivedStateOf { floor(wheel.value).toInt() } }
    Box(modifier = Modifier.clipToBounds()) {
        Text(
            text = above.mod(10).toString(),
            style = style,
            modifier = Modifier.graphicsLayer {
                val turned = wheel.value - above
                translationY = -turned * size.height
                alpha = 1f - turned
            }
        )
        Text(
            text = (above + 1).mod(10).toString(),
            style = style,
            modifier = Modifier.graphicsLayer {
                val turned = wheel.value - above
                translationY = (1f - turned) * size.height
                alpha = turned
            }
        )
    }
}

/** A row of equal pills under the amount. */
@Composable
fun QuickAmounts(choices: List<Pair<String, () -> Unit>>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        choices.forEach { (label, onClick) ->
            FormChip(label = label, onClick = onClick, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun FormChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = ChipShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = softBorder(),
        modifier = modifier
            .height(36.dp)
            .liquidTouch(ChipShape)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1
            )
        }
    }
}

// The fields are separate outlined blocks on the page: no dividers, space between them.

private val SoftShape = SmoothShape(18.dp)
private val ChipShape = SmoothShape(11.dp)

@Composable
internal fun softBorder() =
    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

/** The corners of a row in a list block: round outside, nearly square where two rows meet. */
internal fun listShape(first: Boolean, last: Boolean): Shape {
    val top = if (first) 22.dp else 6.dp
    val bottom = if (last) 22.dp else 6.dp
    return if (top == bottom) SmoothShape(top) else RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
fun SoftSurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = SoftShape,
    content: @Composable () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val color = MaterialTheme.colorScheme.surfaceContainerLow
    val border = softBorder()
    if (onClick == null) {
        Surface(shape = shape, color = color, border = border, modifier = modifier, content = content)
    } else {
        Surface(
            onClick = {
                // Or the keyboard comes back up as soon as the sheet closes.
                focusManager.clearFocus()
                onClick()
            },
            shape = shape,
            color = color,
            border = border,
            modifier = modifier.liquidTouch(shape),
            content = content
        )
    }
}

/** A list block as the transaction history draws one: its rows nearly touching. */
@Composable
fun FormList(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content
    )
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1
    )
}

@Composable
fun FormIcon(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .background(tint.copy(alpha = 0.16f), RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** The inside of a row, laid out like a transaction: mark, two lines, something on the right. */
@Composable
private fun RowBody(
    leading: (@Composable () -> Unit)?,
    trailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        leading?.invoke()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            content = content
        )
        trailing()
    }
}

private val RowTitle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyMedium.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp
    )

/** A row that opens or starts something when tapped. */
@Composable
fun ListRow(
    title: String,
    onClick: () -> Unit,
    first: Boolean = true,
    last: Boolean = true,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit = {
        Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
) {
    SoftSurface(onClick = onClick, shape = listShape(first, last), modifier = Modifier.fillMaxWidth()) {
        RowBody(leading, trailing) {
            Text(
                text = title,
                style = RowTitle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) FieldLabel(subtitle)
        }
    }
}

/** A row that is typed into. The placeholder holds the middle of the row until there is text. */
@Composable
fun ListTextRow(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    icon: ImageVector,
    first: Boolean = true,
    last: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    amount: Boolean = false
) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    BasicTextField(
        // An amount is also changed by chips, so its cursor stays at the end.
        value = if (amount) TextFieldValue(value, TextRange(value.length)) else field,
        onValueChange = {
            field = it
            onValueChange(if (amount) it.text.filter(Char::isDigit).take(12) else it.text)
        },
        textStyle = RowTitle.copy(color = MaterialTheme.colorScheme.onSurface),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (amount) KeyboardType.Number else KeyboardType.Text,
            imeAction = imeAction
        ),
        visualTransformation = if (amount && value.isNotEmpty()) RupiahTyping else VisualTransformation.None,
        singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth(),
        // The whole row belongs to the field, so a tap anywhere on it types.
        decorationBox = { inner ->
            SoftSurface(shape = listShape(first, last), modifier = Modifier.fillMaxWidth()) {
                RowBody(leading = { FormIcon(icon) }) {
                    Box {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = RowTitle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                }
            }
        }
    )
}

/** One of two choices standing side by side: a mark, its name and a line under it. */
@Composable
fun PickTile(
    title: String,
    subtitle: String,
    leading: @Composable () -> Unit,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    role: String? = null
) {
    SoftSurface(onClick = onClick, modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                leading()
                if (role != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    FieldLabel(role)
                }
                Spacer(modifier = Modifier.weight(1f))
                if (onClick != null) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** An account: its balance, or once there is an amount, what the balance becomes. */
@Composable
fun WalletTile(
    wallet: WalletItem,
    balance: Long,
    projected: Long?,
    projectedColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: String? = null
) {
    val money = CurrencyFormatter.formatRupiah(projected ?: balance)
    PickTile(
        title = wallet.bankWithCustomBracket(LocalContext.current),
        subtitle = if (projected != null) stringResource(R.string.form_becomes, money) else money,
        subtitleColor = if (projected != null) projectedColor else MaterialTheme.colorScheme.onSurfaceVariant,
        role = role,
        leading = { FinLogoCircleBadge(idOrName = wallet.providerKey, size = 36.dp) },
        onClick = onClick,
        modifier = modifier
    )
}

/** Both ends of a transfer, with the button that swaps them sitting on the gap. */
@Composable
fun WalletTiles(
    onSwap: () -> Unit,
    from: @Composable (Modifier) -> Unit,
    to: @Composable (Modifier) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            from(Modifier.weight(1f))
            to(Modifier.weight(1f))
        }
        Surface(
            onClick = onSwap,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(4.dp, MaterialTheme.colorScheme.background),
            modifier = Modifier
                .size(44.dp)
                .liquidTouch(CircleShape)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = stringResource(R.string.cd_swap_accounts),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun FormDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 70.dp, end = 16.dp),
        thickness = 0.8.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    )
}

@Composable
fun WalletPickerSheet(
    title: String,
    wallets: List<WalletItem>,
    selectedWalletId: String,
    onSelect: (WalletItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    StandardModalBottomSheet(onDismissRequest = onDismiss, title = title, scrollable = true) {
        SheetGroup {
            wallets.forEachIndexed { index, item ->
                val category = item.customType ?: context.getString(item.typeRes)
                SheetRow(
                    title = item.bankWithCustomBracket(context),
                    subtitle = "$category • ${CurrencyFormatter.formatRupiah(item.balance)}",
                    first = index == 0,
                    last = index == wallets.lastIndex,
                    selected = item.id == selectedWalletId,
                    onClick = {
                        onSelect(item)
                        dismiss()
                    },
                    leading = { FinLogoCircleBadge(idOrName = item.providerKey, size = 40.dp) }
                )
            }
        }
    }
}

/** The one action of a form, pinned to the bottom. */
@Composable
fun BoxScope.FormSubmitButton(
    text: String,
    enabled: Boolean,
    bottomInset: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .padding(bottom = bottomInset)
            .height(52.dp)
            .liquidTouch(
                CircleShape,
                glass = if (enabled) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f)
                }
            )
    ) {
        if (enabled) {
            Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(text = text, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
    }
}
