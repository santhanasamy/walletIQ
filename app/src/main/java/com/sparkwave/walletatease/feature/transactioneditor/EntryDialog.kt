package com.sparkwave.walletatease.feature.transactioneditor

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.ContentWidthLimit
import com.sparkwave.walletatease.core.designsystem.TopBarTitle
import com.sparkwave.walletatease.core.designsystem.limitInput
import com.sparkwave.walletatease.feature.categories.components.CategoryActionChips
import com.sparkwave.walletatease.feature.settings.categories.components.ExpenseIncomeToggle
import com.sparkwave.walletatease.feature.categories.components.CategoryGrid
import com.sparkwave.walletatease.feature.categories.components.CategorySelectors
import com.sparkwave.walletatease.feature.categories.components.CategoryMark
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.ui.activeCurrency
import com.sparkwave.walletatease.core.ui.amountPrefix
import com.sparkwave.walletatease.core.ui.components.BottomAction
import com.sparkwave.walletatease.core.ui.components.BottomActionBar
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.defaultCategories
import com.sparkwave.walletatease.core.model.Member
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.MemberStatus
import com.sparkwave.walletatease.core.model.trip.SplitMode
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun EntryDialog(
 categories: List<String>,
 onAddCategory: () -> Unit,
 onAddSubcategory: () -> Unit,
 value: Draft,
 onEdit: (Draft) -> Unit,
 onDismiss: () -> Unit,
 onSave: (Boolean) -> Unit,
 isTripLedger: Boolean = false,
 tripMembers: List<com.sparkwave.walletatease.core.model.Member> = emptyList(),
 currentMemberId: String = "",
 computedSplitAmounts: Map<String, Long> = emptyMap()
) {
 val (_, amount, category, note, date, income, description) = value
 val validDate = value.validDate
 val cents = value.cents
 val splitError = if (isTripLedger) value.splitError(tripMembers) else null
 val formValid = value.valid(isTripLedger, tripMembers)
 val descriptionCap = integerResource(R.integer.limit_input_description)
 val noteCap = integerResource(R.integer.limit_input_note)

 Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
  // Separate window: cap the width here too so tablets match the main app.
  ContentWidthLimit {
  Scaffold(
   topBar = {
    TopAppBar(
     title = {
      TopBarTitle(
       stringResource(if (value.id == null) R.string.editor_new_transaction else R.string.editor_edit_transaction)
      )
     },
     navigationIcon = {
      IconButton(onClick = onDismiss) {
       AppIcon(AppGlyph.Previous, description = stringResource(R.string.desc_back))
      }
     },
     colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
    )
   },
   bottomBar = {
    BottomActionBar(
     primary = BottomAction(
      label = stringResource(R.string.common_save),
      onClick = { onSave(false) },
      enabled = formValid,
      tag = "save-button"
     ),
     secondary = if (value.id == null) BottomAction(
      label = stringResource(R.string.editor_add_another),
      onClick = { onSave(true) },
      enabled = formValid,
      tag = "add-another-button"
     ) else null,
     cancel = BottomAction(
      label = stringResource(R.string.common_cancel),
      onClick = onDismiss,
      tag = "cancel-button"
     ),
     horizontalPadding = EditorInset
    )
   }
  ) { padding ->
   Column(Modifier.fillMaxSize().padding(padding)) {
   // Expense | Income segmented toggle, inset like the form fields (same style as Manage Categories and Split mode)
   // Bottom padding keeps scrolled content from running flush under the toggle
   Box(Modifier.fillMaxWidth().padding(start = EditorInset, end = EditorInset, top = 8.dp, bottom = 8.dp)) {
    ExpenseIncomeToggle(showIncome = income) { toIncome ->
     if (toIncome) {
      onEdit(value.copy(
       income = true,
       category = value.incomeType.ifBlank { categoryCatalog.incomeTypes.firstOrNull().orEmpty() }
      ))
     } else {
      onEdit(value.copy(income = false, category = value.expenseCategory))
     }
    }
   }
   Column(
    Modifier
     .fillMaxSize()
     .verticalScroll(rememberScrollState())
     .padding(start = EditorInset, end = EditorInset, top = FieldGap - 8.dp, bottom = FieldGap),
    verticalArrangement = Arrangement.spacedBy(FieldGap)
   ) {

    OutlinedTextField(
     amount, { onEdit(value.copy(amount = it)) }, label = { Text(stringResource(R.string.editor_amount)) }, prefix = amountPrefix(amount)?.let { p -> { Text(p) } },
     modifier = Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.headlineMedium,
     keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
     isError = amount.isNotBlank() && cents == null,
     // Only reserve the supporting-text row when there is an error, so Amount sits close to the date
     supportingText = if (amount.isNotBlank() && cents == null) {
      { Text(stringResource(R.string.editor_amount_error)) }
     } else null
    )
    DateInput(date, { onEdit(value.copy(date = it)) }, stringResource(R.string.editor_transaction_date))
    if (!validDate) Text(stringResource(R.string.editor_date_format_error), color = MaterialTheme.colorScheme.error)
    OutlinedTextField(description, { onEdit(value.copy(description = it.limitInput(descriptionCap))) }, label = { Text(stringResource(R.string.editor_description_optional)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    // Separates the entry fields from the Category / Income type section
    SectionDivider(Modifier.testTag("category-section-divider"))
    if (income) {
     Text(stringResource(R.string.editor_income_type), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("income-type-section-title"))
     IncomeTypeGrid(category, categoryCatalog.incomeTypes, modifier = Modifier.testTag("income-type-grid")) { onEdit(value.copy(category = it, incomeType = it)) }
    } else {
     Text(stringResource(R.string.editor_category), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("category-section-title"))
     CategorySelectors(category, categories, onSelect = { onEdit(value.copy(category = it, expenseCategory = it)) }, singleLine = true)
     CategoryGrid(category, categories, modifier = Modifier.testTag("category-grid")) {
      onEdit(value.copy(category = it, expenseCategory = it))
     }
     // Add actions sit below the pill list; the editor has no category search
     CategoryActionChips(
      onReorder = null,
      onAddCategory = onAddCategory,
      onAddSubcategory = onAddSubcategory,
      searchQuery = "",
      onSearchQueryChange = {},
      showSearch = false
     )
    }

    // Notes section: title, note field, then quick notes for the selected category.
    // Quick notes are read from the current category on every recomposition, so picking
    // another category (pill or selector) swaps them straight away.
    SectionDivider(Modifier.testTag("notes-section-divider"))
    Text(stringResource(R.string.editor_notes_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("notes-section-title"))
    OutlinedTextField(note, { onEdit(value.copy(note = it.limitInput(noteCap))) }, label = { Text(stringResource(R.string.editor_notes_optional)) }, modifier = Modifier.fillMaxWidth().testTag("notes-field"), maxLines = 4)
    val quickNotes = if (income) emptyList() else categoryCatalog.notes(category)
    if (quickNotes.isNotEmpty()) {
     Text(stringResource(R.string.editor_quick_notes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
     FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      quickNotes.forEach { quickNote ->
       FilterChip(
        selected = note == quickNote,
        onClick = { onEdit(value.copy(note = if (note == quickNote) "" else quickNote)) },
        label = { Text(quickNote, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.testTag("note-pill-$quickNote")
       )
      }
     }
    }

    // Trip sections
    if (isTripLedger && !income && tripMembers.isNotEmpty()) {
     SectionDivider()

     PaidBySection(
      paidByMemberId = value.paidByMemberId,
      members = tripMembers,
      currentMemberId = currentMemberId,
      onSelectPayer = { onEdit(value.copy(paidByMemberId = it)) }
     )

     SplitSection(
      splitMode = value.splitMode,
      splitParticipants = value.splitParticipants,
      splitValues = value.splitValues,
      members = tripMembers,
      currentMemberId = currentMemberId,
      totalCents = cents,
      splitError = splitError,
      computedAmounts = computedSplitAmounts,
      onChangeSplitMode = { mode ->
       onEdit(value.copy(splitMode = mode, splitValues = emptyMap()))
      },
      onToggleParticipant = { memberId, selected ->
       val newParticipants = if (selected) {
        value.splitParticipants + memberId
       } else {
        value.splitParticipants - memberId
       }
       onEdit(value.copy(splitParticipants = newParticipants))
      },
      onChangeSplitValue = { memberId, splitValue ->
       val newValues = value.splitValues + (memberId to splitValue)
       onEdit(value.copy(splitValues = newValues))
      },
      // Same 20dp gap between sections as on either side of a section divider
      modifier = Modifier.padding(top = SectionGap - FieldGap)
     )
    }
   }
   }
  }
  }
 }
}

// Editor spacing: 16dp side inset (fields, toggle and bottom bar line up), 12dp between fields,
// 20dp between sections (a section divider adds 8dp on top of the field gap on each side).
private val EditorInset = 16.dp
private val FieldGap = 12.dp
private val SectionGap = 20.dp

@Composable
private fun SectionDivider(modifier: Modifier = Modifier) {
 HorizontalDivider(modifier.padding(vertical = SectionGap - FieldGap))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IncomeTypeGrid(selected: String, incomeTypes: List<String>, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        incomeTypes.forEach { incomeType ->
            FilterChip(
                selected = selected == incomeType,
                onClick = { onSelect(incomeType) },
                label = { Text(incomeType) },
                leadingIcon = {
                    CategoryMark(incomeType, Modifier.size(26.dp))
                }
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "New expense")
@Composable
private fun EntryDialogPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  EntryDialog(
   categories = defaultCategories,
   onAddCategory = {},
   onAddSubcategory = {},
   value = Draft(null, "42.50", "Groceries", "Weekly shop", LocalDate.now().toString(), income = false, description = "Farmers market"),
   onEdit = {}, onDismiss = {}, onSave = {}
  )
 }
}

// Tall enough to show the Paid by and Split sections below the category grid.
@Preview(showBackground = true, widthDp = 390, heightDp = 1800, name = "Trip expense split")
@Composable
private fun EntryDialogTripSplitPreview() {
 val members = listOf(
  Member("m-paul", "uid-paul", "paul@example.com", "Paul", MemberRole.OWNER, MemberStatus.ACTIVE),
  Member("m-alex", "uid-alex", "alex@example.com", "Alex", MemberRole.EDITOR, MemberStatus.ACTIVE),
  Member("m-sam", "uid-sam", "sam@example.com", "Sam", MemberRole.EDITOR, MemberStatus.ACTIVE)
 )
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  EntryDialog(
   categories = defaultCategories,
   onAddCategory = {},
   onAddSubcategory = {},
   value = Draft(
    null, "90.00", "Eat Out › Dinner", "", LocalDate.now().toString(), income = false, description = "Dinner at the pier",
    paidByMemberId = "m-paul",
    splitMode = SplitMode.EQUAL,
    splitParticipants = members.map { it.id }.toSet()
   ),
   onEdit = {}, onDismiss = {}, onSave = {},
   isTripLedger = true,
   tripMembers = members,
   currentMemberId = "m-paul",
   computedSplitAmounts = members.associate { it.id to 3000L }
  )
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Edit income (dark)")
@Composable
private fun EntryDialogIncomeDarkPreview() {
 WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
  EntryDialog(
   categories = defaultCategories,
   onAddCategory = {},
   onAddSubcategory = {},
   value = Draft("00000000-0000-0000-0000-000000000007", "2400.00", "Salary", "", LocalDate.now().withDayOfMonth(1).toString(), income = true, description = "Paycheck", incomeType = "Salary"),
   onEdit = {}, onDismiss = {}, onSave = {}
  )
 }
}
