package com.joyal.swyplauncher.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.ui.state.CurrencyResultState
import com.joyal.swyplauncher.util.CurrencyData
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

@Composable
fun InteractiveCurrencyConverter(
    state: CurrencyResultState,
    onConvert: (amount: Double, fromCode: String, toCode: String, isSourceChanged: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    AmountConverter(
        source = AmountSide(state.sourceAmount, state.fromCode),
        target = AmountSide(state.targetAmount, state.toCode, isLoading = state.isLoading),
        error = state.error,
        format = ::formatAmount,
        parse = { text, _ -> text.toDoubleOrNull() },
        onConvert = onConvert,
        modifier = modifier
    ) { selectedCode, onPick ->
        CurrencyDropdown(selectedCode = selectedCode, onCodeSelected = onPick)
    }
}

@Composable
private fun CurrencyDropdown(
    selectedCode: String,
    onCodeSelected: (String) -> Unit
) {
    val sortedCurrencies = remember { CurrencyData.all.sortedBy { it.code } }
    val selectedIndex = remember(selectedCode, sortedCurrencies) {
        sortedCurrencies.indexOfFirst { it.code == selectedCode }
    }

    ScrollToSelectedDropdown(
        selectedIndex = selectedIndex,
        menuModifier = Modifier.height(300.dp),
        trigger = { onClick ->
            ConverterPickerButton(selectedCode, stringResource(R.string.select_currency), onClick)
        }
    ) { dismiss ->
        sortedCurrencies.forEach { spec ->
            DropdownMenuItem(
                text = {
                    val displayText = if (spec.code.equals(spec.symbol, ignoreCase = true)) {
                        spec.code
                    } else {
                        "${spec.code} - ${spec.symbol}"
                    }
                    Text(displayText, style = MaterialTheme.typography.bodyLarge)
                },
                onClick = {
                    onCodeSelected(spec.code)
                    dismiss()
                }
            )
        }
    }
}

private fun formatAmount(value: Double, currencyCode: String): String {
    val pattern = if (currencyCode.uppercase() in setOf("BTC", "ETH", "BNB")) "0.######" else "0.##"
    return DecimalFormat(pattern, DecimalFormatSymbols(Locale.ROOT)).format(value)
}
