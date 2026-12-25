# Dropdown → Picker Dialog Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace every in-field `DropdownMenu` picker with one shared pop-up `SelectionDialog`, opened from a uniform `SelectField` trigger.

**Architecture:** Two new stateless composables live in `core/ui/components/`. Each call site keeps its own option list and selection logic. It swaps `Box { Button; DropdownMenu }` for a `SelectField` plus a `SelectionDialog` shown with `if (open)`.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Compose UI tests (`createComposeRule`, JUnit asserts).

**Spec:** `.claude/plan/plan_dropdown_to_dialog_design_20261224_2043.md`

## Global Constraints
- **Leave alone:**
  - the `TransactionRow.kt` ⋮ menu
  - the Plan frequency chips
  - `app/schemas/**`
- **Text:** all user-visible text goes in `app/src/main/res/values/strings.xml`.
  - Names follow `<area>_<purpose>`, and format args are positional.
  - Delete strings this change leaves unreferenced, and only those.
- **Persisted keys:** category values stay persisted keys, in the `"Parent › Child"` form with the real `›` character. Never localize them. Labels go through `categoryTitle`.
- **Encoding:** keep each `.kt` file's existing encoding: UTF-8 with a BOM and CRLF where the file already has them. New files use UTF-8 with a BOM and CRLF.
- **Tests:**
  - Instrumented tests use JUnit asserts, never Kotlin `assert()`.
  - Read the results from `app/build/outputs/androidTest-results/connected/**/*.xml`.
- **Previews:** `@Preview`s go at the bottom of each UI file.
- **Git:** no commits or pushes. At the end of each task, report back; the main session asks the user for permission.

## Review Focus
1. **Empty option list:** the `SelectField` is disabled, and tapping it does not open the dialog. Test in Task 1.
2. **Long list** (20+ categories): the list scrolls and the Cancel button stays visible. Cap the list height with `heightIn(max = 360.dp)`. Test in Task 1.
3. **Selected value not in the options**, for example `""` or a deleted category: no radio is checked and nothing crashes. Test in Task 1.
4. **Picker opened over another dialog** (Entry, Add Category, Delete category): picking closes only the picker, and the dialog underneath keeps what the user had typed. Test in Task 3 for Add Category.
5. **Rotation while the picker is open:** the open state uses `rememberSaveable`, so the picker survives a configuration change. Verify by hand on the emulator in Task 3.

---

### Task 1: `SelectionDialog` + `SelectField`

**Files:**
- Create: `app/src/main/java/com/app/walletiq/core/ui/components/SelectionDialog.kt`
- Create: `app/src/main/java/com/app/walletiq/core/ui/components/SelectField.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/androidTest/java/com/app/walletiq/SelectionDialogTest.kt`

**Interfaces:**
- Produces:
  - `internal fun <T> SelectionDialog(title: String, options: List<T>, selected: T?, label: @Composable (T) -> String, onSelect: (T) -> Unit, onDismiss: () -> Unit, leading: (@Composable (T) -> Unit)? = null)`
    - Built on an `AlertDialog`. The list is a `LazyColumn` with `heightIn(max = 360.dp)`.
    - Each row is full width: `Modifier.selectable(selected, role = Role.RadioButton)`, then `RadioButton(onClick = null)`, then `leading?.invoke(option)` when it's non-null (with 12dp spacing), then `Text(maxLines = 2, overflow = Ellipsis)`.
    - Tapping a row calls `onSelect(option)` and then `onDismiss()`.
    - `dismissButton` is Cancel (`R.string.common_cancel`). `confirmButton = {}`.
  - `internal fun SelectField(label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true)`
    - Full width and outlined, using `OutlinedCard` or a `Surface` with a `BorderStroke` in `outline`, `shapes.small`, at least 56dp tall.
    - The left side is a `Column` with the label (`labelSmall`, `onSurfaceVariant`) above the value (`bodyLarge`, `maxLines = 2`, Ellipsis). `AppIcon(AppGlyph.Next)` sits at the end.
    - `Modifier.clickable(enabled, role = Role.Button)`. When disabled, content alpha is 0.38.
    - Semantics merge the label and value into one node, so the test can find it by value text.

- [ ] **Step 1: Write the failing tests** in `SelectionDialogTest`, wrapped in `WalletIQTheme(palette = ExpensePalette.Emerald)`:
  - `listsOptionsAndMarksSelected`: the options are `["Groceries","Housing","Dining"]`, selected `"Housing"`. Each label is displayed. `onNode(hasText("Housing") and isSelectable())` passes `assertIsSelected()`, and `Groceries` passes `assertIsNotSelected()`.
  - `tappingRowSelectsAndDismisses`: tap `"Dining"`. Then `assertEquals("Dining", picked)` and `assertTrue(dismissed)`.
  - `cancelDismissesWithoutSelecting`: tap `Cancel`. Then `assertTrue(dismissed)` and `assertNull(picked)`.
  - `selectedNotInOptionsChecksNothing`: selected `"Gone"`. Every selectable node passes `assertIsNotSelected()`.
  - `longListScrollsAndCancelStaysVisible`: 30 options, `"Item 0".."Item 29"`. `Cancel` passes `assertIsDisplayed()`. After `performScrollToNode(hasText("Item 29"))` on the list, `"Item 29"` is displayed.
  - `leadingSlotRendersPerRow`: pass `leading = { Box(Modifier.size(32.dp).testTag("lead-$it")) }`. Each `lead-<option>` passes `assertIsDisplayed()`.
  - `disabledSelectFieldDoesNotClick`: `SelectField("Category", "Select category", enabled = false) { clicked = true }`. Click it, then `assertFalse(clicked)`. Do the same with `enabled = true` and `assertTrue`.
- [ ] **Step 2: Compile** with `./gradlew :app:compileDebugAndroidTestKotlin`. Expected: FAIL, unresolved `SelectionDialog` / `SelectField`.
- [ ] **Step 3: Implement both composables** to the signatures above. Add `@Preview`s for the dialog (light) and for the field (enabled and disabled).
- [ ] **Step 4: Verify.**
  - Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`. Expected: BUILD SUCCESSFUL.
  - Run `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.app.walletiq.SelectionDialogTest`. The results XML must show 7 tests and 0 failures.
- [ ] **Step 5: Report back.** Make no commit.

### Task 2: Migrate `CategorySelectors`

Covers all four call sites: Entry, Plan, Settings › Categories and Delete-category.

**Files:**
- Modify: `app/src/main/java/com/app/walletiq/feature/categories/components/CategoryDisplayControls.kt:50-96`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/androidTest/java/com/app/walletiq/CategorySelectorsTest.kt`

**Interfaces:**
- Consumes: `SelectionDialog` and `SelectField` from Task 1.
- Produces: the signature of `CategorySelectors(selected: String, categories: List<String>, onSelect: (String) -> Unit)` does not change, so the call sites need no edits.

**The behaviour to keep:**
- **Parent field:**
  - Label: `R.string.picker_label_category` ("Category").
  - Value: `categoryTitle(parent)`, or `R.string.category_select` when the parent is empty.
  - Enabled when `categories.isNotEmpty()`.
- **Parent dialog:**
  - Title: `R.string.picker_title_category` ("Choose category").
  - Options: `selectorParents(categories)`. Selected: `parent.takeIf { it.isNotEmpty() }`. Labels: `categoryTitle(it)`.
  - On select: `onSelect(selectionForParent(it, categories))`.
- **Subcategory field:**
  - Label: `R.string.picker_label_subcategory` ("Subcategory").
  - Value: the part of the selection after `" › "`, or `R.string.picker_value_none` ("None").
  - Enabled when `children.isNotEmpty()`.
- **Subcategory dialog:**
  - Title: `R.string.picker_title_subcategory` ("Choose subcategory").
  - Options: `(if (parent in categories) listOf(parent) else emptyList()) + children`. Selected: `selected`.
  - Labels: for `parent`, `R.string.category_no_subcategory`. For the rest, the existing `categoryTitle(name).replace(name, name.substringAfter(" › "))`.
  - On select: `onSelect(it)`.
- **Icons:** both dialogs pass `leading = { CategoryBadge(it, Modifier.size(32.dp)) }`. For the "No subcategory" row, `it` is the parent, so it shows the parent's badge.
- **Open state:** `parentsOpen` and `childrenOpen` become `rememberSaveable`.
- **Strings:** delete `category_selector_title`, `category_subcategory_title` and `category_subcategory_none` if they're no longer referenced. Check with `grep -rn` across `app/src`.

- [ ] **Step 1: Write the failing tests** in `CategorySelectorsTest`. The categories are `["Groceries","Utilities","Utilities › Electric","Utilities › Gas"]`, and the state is hoisted with `var selected by mutableStateOf(...)`:
  - `parentFieldOpensDialogAndSelects`: start from `""`. Tap "Select category", which opens "Choose category". Tap the `Groceries` row. Then `assertEquals("Groceries", selected)` and `onNodeWithText("Choose category").assertDoesNotExist()`.
  - `subcategoryDisabledWithoutChildren`: selected `"Groceries"`. The subcategory field, found by text "None", passes `assertIsNotEnabled()`.
  - `subcategoryPickAndClear`: selected `"Utilities › Electric"`. Tap the "Electric" field and choose "Gas", then `assertEquals("Utilities › Gas", selected)`. Reopen it and choose "No subcategory". If "Utilities" is in the categories, then `assertEquals("Utilities", selected)`.
  - `subcategoryRowsShowCategoryIcons`: selected `"Utilities › Electric"`. Open the subcategory dialog. The `utility-badge-Utilities › Electric` and `utility-badge-Utilities › Gas` tags exist (the test tags `CategoryBadge` already uses).
  - `noDropdownPopupRemains`: after the dialog closes, no node with the text "Choose subcategory" exists.
- [ ] **Step 2: Run the tests.** Command: `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.app.walletiq.CategorySelectorsTest`. Expected: FAIL, because the label and title strings are missing.
- [ ] **Step 3: Implement** the behaviour above. Update the `@Preview` at the bottom of `CategoryDisplayControls.kt` if it no longer compiles.
- [ ] **Step 4: Verify.**
  - Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`. Expected: green.
  - Run the `CategorySelectorsTest` and `SelectionDialogTest` classes. Expected: 0 failures in the XML.
- [ ] **Step 5: Report back.** Make no commit.

### Task 3: Migrate the Add Category parent picker and the Save Place category picker, then verify end to end

**Files:**
- Modify: `app/src/main/java/com/app/walletiq/feature/transactioneditor/AddCategoryDialog.kt:36,53-60`
- Modify: `app/src/main/java/com/app/walletiq/feature/reminders/PlaceReminderPanel.kt:83-93` (and the declaration of `menu`)
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/androidTest/java/com/app/walletiq/AddCategoryDialogPickerTest.kt`

**Interfaces:**
- Consumes: `SelectionDialog` and `SelectField` from Task 1.
- Produces: no signature changes.

**AddCategoryDialog:**
- **Field:**
  - Label: `R.string.picker_label_parent` ("Parent category").
  - Value: `topLevelLabel` when `parent` is empty and `!requireParent`, `R.string.editor_choose_parent` when it's empty and `requireParent`, otherwise `parent`.
- **Dialog:**
  - Title: `R.string.picker_title_parent` ("Choose parent category").
  - Options: the same expression as today, `(if (requireParent) emptyList() else listOf("")) + categories.filter { " › " !in it && it != original }`.
  - Labels: `option.ifEmpty { topLevelLabel }`. Selected: `parent`.
  - On select: `onEdit(value.copy(parent = it))`.
  - Icons: `leading = { if (it.isEmpty()) Box(Modifier.size(32.dp), contentAlignment = Center) { AppIcon(AppGlyph.Category) } else CategoryBadge(it, Modifier.size(32.dp)) }`.
- **Strings:** delete `editor_under_parent` if it's no longer referenced.

**PlaceReminderPanel:**
- **Field:**
  - Label: `R.string.picker_label_category`.
  - Value: `categoryTitle(category)`, or `R.string.places_select_category` when empty.
  - Enabled when `categories.isNotEmpty()`.
- **Dialog:**
  - Title: `R.string.picker_title_category`.
  - Options: `categories`. Labels: `categoryTitle(it)`. Selected: `category.takeIf { it.isNotEmpty() }`.
  - On select: `category = it`.
  - Icons: `leading = { CategoryBadge(it, Modifier.size(32.dp)) }`.
- **Open state:** `rememberSaveable`.

- [ ] **Step 1: Write the failing test** `AddCategoryDialogPickerTest.pickParentKeepsTypedName`.
  - Render `AddCategoryDialog` with a hoisted draft. Type "Produce" into the name field.
  - Tap the "Top-level category" field, which opens "Choose parent category", and pick "Groceries".
  - Then `assertEquals("Groceries", draft.parent)` and `assertEquals("Produce", draft.input)`, and the "Choose parent category" title no longer exists.
  - Copy the draft constructor's arguments from the existing `@Preview` in `AddCategoryDialog.kt`.
- [ ] **Step 2: Run the test.** Expected: FAIL.
- [ ] **Step 3: Implement both migrations.** After that, `grep -rn "DropdownMenu" app/src/main/java` must show only `TransactionRow.kt`.
- [ ] **Step 4: Full verification.**
  - Run `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`. Expected: green, and lint adds no new `UnusedResources` for `picker_*`.
  - Run `./gradlew :app:connectedDebugAndroidTest` for the full suite. In the XML, every suite has 0 failures, including the existing ones.
  - Emulator, by hand, in light and dark mode:
    - Add Transaction › Category, then Subcategory
    - Add Plan › Category
    - Settings › Categories selector
    - Delete an in-use category › replacement picker
    - Add Subcategory › Parent
    - Location reminders › Save place › Category
    - Rotate the screen while a picker is open. The picker stays open, and the dialog underneath keeps its typed text.
  - Take screenshots of three of these.
- [ ] **Step 5: Report back.** Make no commit.

## Final
A whole-branch review runs against the design doc and this plan. After that, ask the user separately for permission to commit, and then separately for permission to push.
