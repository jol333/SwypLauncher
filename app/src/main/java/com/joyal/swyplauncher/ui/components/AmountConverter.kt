package com.joyal.swyplauncher.ui.components

import android.icu.text.DecimalFormatSymbols
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joyal.swyplauncher.ui.welcome.sheetDemoConverter
import com.joyal.swyplauncher.util.UnitUtil
import java.util.Locale

/** The rounded card of every converter: its [content], and what went wrong under it. */
@Composable
internal fun ConverterCard(
    error: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .sheetDemoConverter()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                .padding(8.dp)
        ) {
            content()
            if (error != null) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

/** The button that opens a converter's picker and shows what is picked. */
@Composable
internal fun ConverterPickerButton(
    text: String,
    contentDescription: String,
    onClick: () -> Unit,
    textStyle: TextStyle = MaterialTheme.typography.titleMedium,
    contentPadding: PaddingValues = PaddingValues(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp)
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(contentPadding)
        ) {
            Text(
                text = text,
                style = textStyle,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/** One side of an [AmountConverter]: an [amount] of the currency or unit [id], with a [note] below. */
internal class AmountSide(
    val amount: Double?,
    val id: String,
    val note: String? = null,
    val isLoading: Boolean = false
)

/**
 * Two amounts of the same thing, both editable: the currency and unit converters.
 *
 * [format] and [parse] use a dot for decimals; the fields show and take the region's own separator.
 * [parse] returns null for text that isn't an amount (yet), which then changes nothing.
 * [isNumeral] is for number systems, whose digits include letters. [onConvert] asks for the other
 * side after an edit; `isSourceChanged` tells which side the amount belongs to.
 */
@Composable
internal fun AmountConverter(
    source: AmountSide,
    target: AmountSide,
    error: String?,
    format: (amount: Double, id: String) -> String,
    parse: (text: String, id: String) -> Double?,
    onConvert: (amount: Double, fromId: String, toId: String, isSourceChanged: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isNumeral: Boolean = false,
    picker: @Composable (selectedId: String, onPick: (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val locale = remember { UnitUtil.detectRegion(context).locale }

    ConverterCard(error = error, modifier = modifier) {
        AmountRow(
            side = source,
            locale = locale,
            isNumeral = isNumeral,
            format = format,
            parse = parse,
            onAmountChange = { onConvert(it, source.id, target.id, true) }
        ) {
            // The other side's amount stays, and this one follows
            picker(source.id) { onConvert(target.amount ?: 0.0, it, target.id, false) }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .padding(horizontal = 8.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f))
        )

        AmountRow(
            side = target,
            locale = locale,
            isNumeral = isNumeral,
            format = format,
            parse = parse,
            onAmountChange = { onConvert(it, source.id, target.id, false) }
        ) {
            picker(target.id) { onConvert(source.amount ?: 0.0, source.id, it, true) }
        }
    }
}

private val numeralRegex = Regex("^[0-9a-fA-F]*$")

@Composable
private fun AmountRow(
    side: AmountSide,
    locale: Locale,
    isNumeral: Boolean,
    format: (amount: Double, id: String) -> String,
    parse: (text: String, id: String) -> Double?,
    onAmountChange: (Double) -> Unit,
    picker: @Composable () -> Unit
) {
    val decimalSep = remember(locale) { DecimalFormatSymbols.getInstance(locale).decimalSeparator }
    val inputRegex = remember(decimalSep, isNumeral) {
        if (isNumeral) numeralRegex else Regex("^-?\\d*${Regex.escape(decimalSep.toString())}?\\d*$")
    }

    // As it would be typed here, so that it can be edited, whatever language the app is in
    fun shown() = side.amount?.let { format(it, side.id).replace('.', decimalSep) } ?: ""

    var text by remember { mutableStateOf(shown()) }
    var isFocused by remember { mutableStateOf(false) }
    LaunchedEffect(side.amount, side.id) {
        if (!isFocused) text = shown()
    }
    var fieldValue by remember(text) {
        mutableStateOf(TextFieldValue(text = text, selection = TextRange(text.length)))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (side.isLoading) {
                ShimmerValuePlaceholder(modifier = Modifier.weight(1f))
            } else {
                BasicTextField(
                    value = fieldValue,
                    onValueChange = { newValue ->
                        if (newValue.text.matches(inputRegex)) {
                            fieldValue = newValue
                            text = newValue.text
                            parse(newValue.text.replace(decimalSep, '.'), side.id)?.let(onAmountChange)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { isFocused = it.isFocused },
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (isNumeral) KeyboardType.Text else KeyboardType.Decimal
                    ),
                    visualTransformation = remember(locale, isNumeral) {
                        if (isNumeral) VisualTransformation.None else NumberCommaTransformation(locale)
                    },
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { innerTextField ->
                        if (text.isEmpty()) {
                            Text(
                                text = "0",
                                style = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                        innerTextField()
                    }
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            picker()
        }
        if (side.note != null) {
            Text(
                text = side.note,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun ShimmerValuePlaceholder(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translate by transition.animateFloat(
        initialValue = -2f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslate"
    )

    val base = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val highlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val barWidthPx = with(LocalDensity.current) { 160.dp.toPx() }

    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(translate * barWidthPx, 0f),
        end = Offset((translate + 1f) * barWidthPx, 0f)
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(brush)
        )
    }
}
