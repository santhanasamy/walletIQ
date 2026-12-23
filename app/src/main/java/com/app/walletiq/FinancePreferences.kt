package com.app.walletiq

import com.app.walletiq.core.data.PreferencesState
import com.app.walletiq.feature.settings.SettingsViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import com.app.walletiq.feature.authentication.PinInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import com.app.walletiq.feature.settings.PinChange
import com.app.walletiq.LocalAppearance
import com.app.walletiq.LocalCategoryIcons
import com.app.walletiq.PalettePicker

internal val currencyCodes = listOf("USD", "EUR", "GBP", "CAD", "AUD", "INR")
internal val LocalSettings = staticCompositionLocalOf<SettingsViewModel?> { null }
internal var displaySettings by mutableStateOf<PreferencesState?>(null)
private val categoryColors get() = displaySettings?.colors.orEmpty()
private val positionOverrides get() = displaySettings?.order.orEmpty()
private val swatches = listOf(Color(0xFF10B981), Color(0xFF3B82F6), Color(0xFF8B5CF6), Color(0xFFD97706), Color(0xFFDB5675), Color(0xFF1697A6))
internal fun activeCurrency(): Currency = Currency.getInstance(displaySettings?.currency ?: "USD")

internal fun expenseMoney(cents: BigDecimal): String =
    NumberFormat.getCurrencyInstance(Locale.US).apply { currency = activeCurrency() }.format(cents.movePointLeft(2))

internal fun categoryPosition(name: String): Int = positionOverrides.indexOf(name).takeIf { it >= 0 } ?: Int.MAX_VALUE


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FinancePreferences(categories: List<String>, threshold: Int, onThreshold: (Int) -> Unit) {
    val vm = LocalSettings.current ?: return
    val state by vm.state.collectAsStateWithLifecycle()
    var currencyMenu by remember { mutableStateOf(false) }
    var categoryMenu by remember { mutableStateOf(false) }
    val defaultCategory = state.preferred
    OutlinedTextField(state.name, { value ->
        vm.update { copy(name = value.take(40)) }
    }, label = { Text("Your name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    Box {
        OutlinedButton(onClick = { currencyMenu = true }) { Text("Display currency Â· " + activeCurrency().currencyCode) }
        DropdownMenu(currencyMenu, { currencyMenu = false }) {
            currencyCodes.forEach { code ->
                DropdownMenuItem(text = { Text(code) }, onClick = {
                    vm.update { copy(currency = code) }
                    currencyMenu = false
                })
            }
        }
    }
    Text("Currency changes the display unit. Existing amounts keep their values.", style = MaterialTheme.typography.bodySmall)
    Box {
        OutlinedButton(enabled = categories.isNotEmpty(), onClick = { categoryMenu = true }) {
            Text("Default expense category Â· " + defaultCategory.takeIf { it in categories }.orEmpty().ifEmpty { "First available" })
        }
        DropdownMenu(categoryMenu, { categoryMenu = false }) {
            (listOf("") + categories).forEach { category ->
                DropdownMenuItem(text = { Text(category.ifEmpty { "First available" }) }, onClick = {
                    vm.update { copy(preferred = category) }
                    categoryMenu = false
                })
            }
        }
    }
    Text("Budget alert threshold")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(70, 80, 90, 100).forEach { percent ->
            FilterChip(threshold == percent, { onThreshold(percent) }, { Text("$percent%") })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceSettings() {
    val appearance = LocalAppearance.current
    LedgerPanel {
        SectionTitle("Appearance")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!appearance.followSystem && !appearance.dark, { appearance.change(false) }, { Text("Light") })
            FilterChip(!appearance.followSystem && appearance.dark, { appearance.change(true) }, { Text("Dark") })
            FilterChip(appearance.followSystem, appearance.useSystem, { Text("System") })
        }
        PalettePicker(appearance)
    }
}

@Composable
internal fun SecuritySettings() {
    val vm = LocalSettings.current ?: return
    val state by vm.state.collectAsStateWithLifecycle()
    val pin by vm.pin.collectAsStateWithLifecycle()
    val (changing, current, next, confirm, message, busy) = pin
    LedgerPanel {
        SectionTitle("Security")
        OutlinedButton(onClick = {
            vm.editPin(PinChange(changing = true))
        }) { Text("Change PIN") }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Biometric authentication", Modifier.weight(1f))
            Switch(state.biometrics, { value -> vm.update { copy(biometrics = value) } })
        }
        if (message == "PIN changed") Text(message)
    }
    if (changing) AlertDialog(
        onDismissRequest = { if (!busy) vm.editPin(PinChange()) },
        title = { Text("Change PIN") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PinInput(current, { vm.editPin(pin.copy(current = it)) }, "Current PIN")
            PinInput(next, { vm.editPin(pin.copy(next = it)) }, "New PIN")
            PinInput(confirm, { vm.editPin(pin.copy(confirm = it)) }, "Confirm new PIN")
            if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
        } },
        confirmButton = { Button(enabled = pin.canSave, onClick = vm::changePin) { Text("Save PIN") } },
        dismissButton = { TextButton(enabled = !busy, onClick = { vm.editPin(PinChange()) }) { Text("Cancel") } }
    )
}



private val aliases = mapOf("Dining" to "Food", "Transport" to "Transportation", "Health" to "Healthcare",
    "Gas" to "Fuel", "Electric" to "Utilities", "Internet" to "Subscriptions", "Mobile" to "Subscriptions",
    "Water" to "Utilities", "Trash" to "Utilities")

private val oldIcons = listOf("ðŸ½ï¸", "ðŸ›’", "ðŸ ", "ðŸ ", "ðŸ”Œ", "ðŸ›ï¸", "ðŸš—", "â›½", "ðŸ’Š", "ðŸ“š", "ðŸŽ¬", "âœˆï¸", "ðŸ’³", "ðŸ·ï¸", "ðŸŽ", "ðŸ¾", "ðŸŒ")

@Composable
internal fun CategoryMark(category: String, modifier: Modifier = Modifier, override: String? = null) {
    val assigned = override ?: LocalCategoryIcons.current[category]
    val leaf = category.substringAfterLast(" â€º ")
    val icon = assigned?.takeIf { it in financeIcons }
        ?: oldIcons.indexOf(assigned).takeIf { it >= 0 }?.let { financeIcons[it] }
        ?: aliases[leaf] ?: leaf
    val index = financeIcons.indexOf(icon).coerceAtLeast(0)
    val color = swatches[categoryColors[category]?.mod(swatches.size) ?: (index % swatches.size)]
    Surface(modifier.size(36.dp), shape = CircleShape, color = color.copy(alpha = 0.16f)) {
        Canvas(Modifier.padding(7.dp).fillMaxSize()) {
            val unit = size.width / 24f
            fun p(x: Int, y: Int) = Offset(x * unit, y * unit)
            fun line(x: Int, y: Int, u: Int, v: Int) = drawLine(color, p(x,y), p(u,v), 2 * unit)
            fun rect(x: Int, y: Int, w: Int, h: Int) = drawRoundRect(color, p(x,y), Size(w*unit,h*unit), CornerRadius(2*unit), style = Stroke(2*unit))
            fun ring(x: Int, y: Int, r: Int) = drawCircle(color, r*unit, p(x,y), style = Stroke(2*unit))
            when (icon) {
                "Food" -> { line(5,3,5,21); line(2,3,2,9); line(8,3,8,9); line(2,9,8,9); line(17,3,17,21); line(14,10,17,3); line(14,10,17,12) }
                "Groceries" -> { line(2,4,5,4); line(5,4,7,15); line(7,15,19,15); line(19,15,22,7); line(6,7,22,7); ring(9,20,1); ring(17,20,1) }
                "Housing", "Mortgage" -> { line(2,11,12,3); line(12,3,22,11); rect(5,11,14,10); if (icon == "Mortgage") line(12,13,12,19) else rect(10,15,4,6) }
                "Utilities" -> { line(13,2,5,13); line(5,13,12,13); line(12,13,10,22); line(10,22,19,10); line(19,10,12,10); line(12,10,13,2) }
                "Shopping" -> { rect(4,8,16,13); drawArc(color,180f,180f,false,p(8,3),Size(8*unit,10*unit),style=Stroke(2*unit)) }
                "Transportation" -> { rect(3,10,18,8); line(5,10,8,5); line(8,5,16,5); line(16,5,19,10); ring(6,20,1); ring(18,20,1) }
                "Fuel" -> { rect(3,3,10,17); rect(5,5,6,5); line(13,11,17,11); line(17,11,17,17); line(17,17,21,17); line(21,17,21,8); line(21,8,18,5) }
                "Healthcare" -> { rect(3,3,18,18); line(12,7,12,17); line(7,12,17,12) }
                "Education" -> { rect(3,5,18,14); line(12,5,12,19); line(6,9,9,9); line(15,9,18,9) }
                "Entertainment" -> { rect(3,6,18,14); line(10,9,16,13); line(16,13,10,17); line(10,17,10,9) }
                "Travel" -> { line(12,2,12,21); line(12,7,3,14); line(12,7,21,14); line(12,17,7,21); line(12,17,17,21) }
                "Insurance" -> { line(12,3,4,6); line(12,3,20,6); line(4,6,5,16); line(20,6,19,16); line(5,16,12,22); line(19,16,12,22); line(8,12,11,15); line(11,15,16,9) }
                "Savings" -> { ring(12,12,9); line(9,8,15,8); line(9,8,9,12); line(9,12,15,12); line(15,12,15,16); line(9,16,15,16); line(12,6,12,18) }
                "Gifts" -> { rect(3,8,18,13); line(3,12,21,12); line(12,8,12,21); ring(9,5,3); ring(15,5,3) }
                "Pets" -> { ring(5,9,2); ring(10,5,2); ring(15,5,2); ring(19,9,2); drawOval(color,p(6,12),Size(12*unit,8*unit),style=Stroke(2*unit)) }
                "Subscriptions" -> { rect(3,5,18,15); line(3,9,21,9); line(7,14,15,14) }
                else -> { rect(3,6,18,13); line(3,10,21,10); line(7,15,13,15) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryGrid(selected: String, categories: List<String>, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        categories.filter { " â€º " !in it }.forEach { category ->
            FilterChip(selected.substringBefore(" â€º ") == category, { onSelect(category) }, { Text(category) },
                leadingIcon = { CategoryMark(category, Modifier.size(26.dp)) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryPresentationSettings(selected: String, categories: List<String>) {
    if (selected !in categories) return
    val vm = LocalSettings.current ?: return
    Text("Category color")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        swatches.forEachIndexed { index, shade ->
            val name = listOf("Green", "Blue", "Purple", "Amber", "Rose", "Teal")[index]
            FilledTonalIconButton(onClick = {
                vm.update { copy(colors = colors + (selected to index)) }
            }, modifier = Modifier.semantics { contentDescription = name }) {
                Surface(Modifier.size(18.dp), color = shade, shape = CircleShape) {}
            }
        }
    }
    val group = selected.substringBefore(" â€º ")
    val siblings = if (" â€º " in selected) categories.filter { it.startsWith("$group â€º ") }
        else categories.filter { " â€º " !in it }
    val index = siblings.indexOf(selected)
    fun move(offset: Int) = vm.move(siblings, index, offset)
    Row {
        TextButton(enabled = index > 0, onClick = { move(-1) }) { Text("Move up") }
        TextButton(enabled = index in 0 until siblings.lastIndex, onClick = { move(1) }) { Text("Move down") }
    }
}
