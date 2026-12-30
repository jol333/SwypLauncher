package com.joyal.swyplauncher.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.ui.state.UnitResultState
import com.joyal.swyplauncher.util.UnitData
import com.joyal.swyplauncher.util.UnitUtil

@Composable
fun InteractiveUnitConverter(
    state: UnitResultState,
    onConvert: (amount: Double, fromId: String, toId: String, isSourceChanged: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    AmountConverter(
        source = AmountSide(state.sourceAmount, state.fromId, note = state.sourceApprox),
        target = AmountSide(state.targetAmount, state.toId, note = state.targetApprox),
        error = state.error,
        format = UnitUtil::formatValue,
        parse = ::parseAmount,
        onConvert = onConvert,
        modifier = modifier,
        isNumeral = UnitData.byId(state.fromId)?.radix != null
    ) { selectedId, onPick ->
        UnitDropdown(category = state.category, selectedId = selectedId, onSelected = onPick)
    }
}

@Composable
private fun UnitDropdown(
    category: UnitData.Category,
    selectedId: String,
    onSelected: (String) -> Unit
) {
    val units = remember(category) { UnitData.unitsIn(category) }
    val selectedIndex = remember(selectedId, units) { units.indexOfFirst { it.id == selectedId } }
    val selected = remember(selectedId) { UnitData.byId(selectedId) }

    ScrollToSelectedDropdown(
        selectedIndex = selectedIndex,
        menuModifier = Modifier.heightIn(max = 320.dp),  // wrap small lists, cap+scroll large ones
        trigger = { onClick ->
            ConverterPickerButton(selected?.symbol ?: selectedId, stringResource(R.string.select_unit), onClick)
        }
    ) { dismiss ->
        units.forEach { spec ->
            DropdownMenuItem(
                text = { Text("${spec.symbol} — ${UnitData.label(spec.id)}", style = MaterialTheme.typography.bodyLarge) },
                onClick = {
                    onSelected(spec.id)
                    dismiss()
                }
            )
        }
    }
}

private fun parseAmount(text: String, unitId: String): Double? {
    val radix = UnitData.byId(unitId)?.radix
    return when {
        radix != null -> text.toLongOrNull(radix)?.toDouble()
        // Emptied, or only just begun
        text.isEmpty() || text == "-" || text == "." -> 0.0
        else -> text.toDoubleOrNull()
    }
}
