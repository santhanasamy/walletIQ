# Budget Screen Cleanup + JSON Category Catalog Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Budgets are set by tapping the category row. Parents that have sub-categories become collapsible roll-ups and can't be budgeted. Every parent gets a `Parent › Other` child. The built-in category tree and its icons come from one JSON file.

**Architecture:** A JSON file is parsed once into `CategoryCatalog`, which replaces the hardcoded lists in `core/model/CategoryCatalog.kt`. Pure budget-rule functions in `core/model/BudgetRules.kt` are applied in two places: once where `Ledger` is built (ignored parent budgets) and once in `ScreenData` (direct-parent spend counted as `Parent › Other`). The Budget UI is rebuilt from expandable sections, and `PlanDialog`'s budget mode drops the picker.

**Tech Stack:** Kotlin, Jetpack Compose M3, Hilt, Room (raw SQL via `LedgerStore`), kotlinx-serialization-json 1.9.0, JUnit4, MockK, Compose UI tests.

**Spec:** `.claude/spec/spec_budget_screen_cleanup.md`. **Design (approved):** `.claude/plan/plan_budget_screen_cleanup_design_20261224_1205.md`. Executors read both.

## Global Constraints

- **File encoding:** most `.kt` files are UTF-8 **with BOM** and **CRLF**. Keep each file's existing BOM, line endings and indent style. `PlanDialog.kt`, `FormInputs.kt` and `MainRoute.kt` use 1-space indent.
- **Characters:** write real `›` (U+203A), `·` and emoji. Never write escapes or mojibake.
- **Persisted keys:** built-in category names are persisted keys and must stay byte-identical to the strings in the "Key list" below.
- **Strings:** all user-visible text goes in `app/src/main/res/values/strings.xml`.
  - Names follow `<area>_<purpose>`, with positional args `%1$d`.
  - Composables use `stringResource`.
  - ViewModels use `UiText.Res`.
- **Previews:** `@Preview` functions go at the bottom of each UI file. `ScreenContent` is called once per screen and never nested.
- **Instrumented tests:** use JUnit assertions only, never Kotlin `assert()`.
- **Off limits:** `app/schemas/**` and the gradle wrapper/daemon files. The Room version stays at 10.
- **Git:** **no commits or pushes.** The user approves each commit separately at the end.
- **Standard check:** `./gradlew :app:assembleDebug :app:testDebugUnitTest`.

**Key list (must match today's data):**
- Top level, in order: `Groceries, Housing, Utilities, Dining, Transport, Shopping, Health, Entertainment, Other`
- Utilities children, in order: `Electric, Gas, Internet, Mobile, Water, Trash`
- New built-in child: `Utilities › Other`, last in the Utilities list

**Default emoji (today's `builtInIcons`):**
- Groceries 🛒, Housing 🏠, Utilities 🔌, Dining 🍽️, Transport 🚗, Shopping 🛍️, Health 💊, Entertainment 🎬, Other 🏷️
- Electric ⚡, Gas 🔥, Internet 🌐, Mobile 📱, Water 💧, Trash 🗑️
- Utilities › Other 🏷️

**Location (revised 2026-12-24, matches the design):** the file is `app/src/main/assets/categories.json`.
- The first build put it in `app/src/main/resources/` and read it with `getResourceAsStream`. Compose Preview (Layoutlib) can't see Java resources, so every Preview that touched the catalog crashed with `NoClassDefFoundError: CategoryCatalogKt`.
- `CategoryCatalogSource` in `core/model/CategoryCatalog.kt` now reads it once through `AssetManager` and keeps it:
  - **App:** `WalletIQApplication.onCreate` calls `CategoryCatalogSource.install(assets)`.
  - **Preview:** `WalletIQTheme` installs it from `LocalContext.current.assets` when `LocalInspectionMode` is on, because Layoutlib serves assets but never runs the Application.
  - **Fallback:** anything that reaches the catalog first (`HiltTestApplication` in instrumented tests) reads `assets/categories.json` from the APK through the class loader.
  - **JVM unit tests:** `app/build.gradle.kts` adds `src/main/assets` to the `test` resources, so the same file is on the classpath.
- No catalog work runs at class init: `defaultCategories` is a getter and `categoryGlyphs` is `by lazy`, so a load error can't poison the class.
- Everything else in approach A stays the same, without DI changes.

## Review Focus

1. **User deletes or hides `Parent › Other`.** Direct-parent spend must stay counted in the parent header, and nothing may crash. The remap only applies when `Parent › Other` is in the visible list. *Test in Task 2:* `directParentSpendStaysOnParentWhenOtherMissing`.
2. **User adds a sub-category named "Other" as the first child.** No duplicate `Parent › Other` may be created. *Test in Task 3:* `firstChildNamedOtherCreatesOnlyOne`.
3. **A category is renamed under a parent** (top-level `Pets` renamed to `Groceries › Pets`). It must follow the same first-child rule as create. *Test in Task 3:* `renameIntoParentWithNoChildrenCreatesOther`.
4. **Malformed or missing `categories.json`, or an unknown icon key.** The icon falls back to `Other`. *Test in Task 1:* `unknownIconKeyFallsBackToOther`. The real file must parse: `realFileParses`.
5. **Amount entered as `0`.** Today this saves a $0.00 budget. Keep it allowed; it is distinct from "Remove budget". *Test in Task 5:* `zeroBudgetSavesAndRemoveIsSeparate`.

---

### Task 1: JSON catalog replaces hardcoded built-ins

**Files:**
- Create: `app/src/main/assets/categories.json`
- Modify: `app/src/main/java/com/app/walletiq/core/model/CategoryCatalog.kt`
- Modify (call sites): `core/data/database/LedgerStore.kt` (lines ~82, 111, 115, 251), `core/data/repository/RoomLedgerRepository.kt:47`, `feature/categories/CategoryViewModel.kt:52`
- Test: `app/src/test/java/com/app/walletiq/CategoryCatalogTest.kt`

**Interfaces (produces):**
```kotlin
@Serializable internal data class CatalogNode(val name: String, val icon: String, val emoji: String, val children: List<CatalogNode> = emptyList())
@Serializable internal data class CategoryCatalog(val fallback: String, val categories: List<CatalogNode>) {
    val topLevel: List<String>              // ordered top-level names
    val subcategories: List<String>         // ordered "Parent › Child" keys
    val builtIn: List<String>               // topLevel + subcategories (replaces defaultCategories + utilityCategories)
    fun defaultEmoji(name: String): String  // replaces defaultCategoryIcon; unknown -> fallback's emoji
    fun iconKey(name: String): String?      // JSON "icon" for a built-in key, else null
    companion object { fun parse(json: String): CategoryCatalog }
}
internal object CategoryCatalogSource {          // holds the catalog read from assets/categories.json
    val isInstalled: Boolean
    fun install(assets: AssetManager)            // app start and Preview; idempotent
    fun get(): CategoryCatalog                   // installed copy, else class-loader fallback
}
internal val categoryCatalog: CategoryCatalog get() = CategoryCatalogSource.get()
```
- Keep `defaultCategories` (getter: `categoryCatalog.topLevel`) and `defaultCategoryIcon(name)` (`= categoryCatalog.defaultEmoji(name)`) as thin aliases, so previews and tests keep compiling.
- Delete `utilityCategories` and `builtInIcons`. Callers use `categoryCatalog.builtIn` / `categoryCatalog.subcategories`.
- `categoryGlyphs` is built `by lazy` from `categoryCatalog` emoji values plus the existing extras.
- The JSON shape is the one in the design doc. `icon` keys: an `AppGlyph` name for Utilities and its children (with `Other` for `Utilities › Other`). For the rest, the `CategoryMark` key the alias map uses today: Groceries→`Groceries`, Housing→`Housing`, Dining→`Food`, Transport→`Transportation`, Shopping→`Shopping`, Health→`Healthcare`, Entertainment→`Entertainment`, Other→`Other`.

- [ ] **Step 1: Write the failing tests** in `CategoryCatalogTest`:
  - `realFileParses`: load via `categoryCatalog`. `topLevel` equals the Key-list top level. `subcategories` equals the 6 Utilities children plus `"Utilities › Other"`, each prefixed `"Utilities › "`.
  - `emojiMatchesLegacy`: `defaultEmoji("Utilities › Gas") == "🔥"`, `defaultEmoji("Dining") == "🍽️"`, `defaultEmoji("Nope") == "🏷️"`.
  - `unknownIconKeyFallsBackToOther`: `parse` a JSON with `{"name":"X","icon":"Bogus","emoji":"🏷️"}`. The parse succeeds and `iconKey("X") == "Bogus"`. The rendering fallback is covered in Task 4.
  - `builtInHasNoDuplicatesAndUsesRealSeparator`: every child key contains `" › "` (U+203A), and `builtIn.distinct().size == builtIn.size`.
- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest --tests "com.app.walletiq.CategoryCatalogTest"`. Expected: FAIL (unresolved references).
- [ ] **Step 3:** Create the JSON and implement the catalog. `parse` uses `Json { ignoreUnknownKeys = true }`. Update the call sites listed above.
- [ ] **Step 4:** Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`. Expected: all pass. Existing `BudgetSectionsTest` utility-glyph tests still pass; Task 4 rewrites them.
- [ ] **Step 5:** No commit.

### Task 2: Budget rules + ScreenData / Ledger wiring

**Files:**
- Create: `app/src/main/java/com/app/walletiq/core/model/BudgetRules.kt`
- Modify: `core/data/repository/RoomLedgerRepository.kt` (`ledger` flow, lines ~51-58; `budget()` lines 87-90)
- Modify: `feature/main/LedgerViewModel.kt` (`ScreenData.used`, line ~63)
- Test: `app/src/test/java/com/app/walletiq/BudgetRulesTest.kt`

**Interfaces (produces):**
```kotlin
internal const val OTHER_CHILD = "Other"
internal fun otherChildOf(parent: String): String                                  // "$parent › Other"
internal fun parentsWithChildren(categories: List<String>): Set<String>             // top-level names that have ≥1 visible child
internal fun isBudgetable(name: String, categories: List<String>): Boolean          // false only for a parent with children
internal fun effectiveBudgets(budgets: Map<String, Long>, categories: List<String>): Map<String, Long>  // drops parents with children
internal fun budgetSpending(spending: Map<String, Long>, categories: List<String>): Map<String, Long>   // direct parent spend -> otherChildOf(parent) when that key is in categories
internal fun pickableCategories(categories: List<String>): List<String>             // removes parents with children, keeps order
```
- `Ledger.budgets` is built with `effectiveBudgets(...)` against `categories()`, so Home, warnings, Reports and the Budget tab all ignore parent budgets.
- `RoomLedgerRepository.budget()` adds `require(isBudgetable(category, categories()))`.
- `ScreenData.used` computes `categoryBudgetSpending(it, budgetSpending(spending, ledger.categories))`. The parent total is unchanged, because the remap stays inside the parent prefix.

- [ ] **Step 1: Write the failing tests** in `BudgetRulesTest`. `cats = listOf("Groceries","Utilities","Utilities › Electric","Utilities › Other")`.
  - `parentsWithChildrenFindsUtilitiesOnly`: `== setOf("Utilities")`.
  - `effectiveBudgetsDropsParentWithChildren`: `{Utilities:100, Groceries:50, Utilities › Electric:20}` → `{Groceries:50, Utilities › Electric:20}`.
  - `directParentSpendCountsAsOther`: `budgetSpending({Utilities:30, Utilities › Other:5, Groceries:7}, cats)` → `{Utilities › Other:35, Groceries:7}`.
  - `directParentSpendStaysOnParentWhenOtherMissing`: with `cats` minus `"Utilities › Other"`, the spending map is unchanged.
  - `pickableExcludesParentsWithChildren`: `== listOf("Groceries","Utilities › Electric","Utilities › Other")`.
  - `leafParentIsBudgetableAgainWhenChildrenGone`: `isBudgetable("Utilities", listOf("Utilities")) == true`.
- [ ] **Step 2:** Run `--tests "com.app.walletiq.BudgetRulesTest"`. Expected: FAIL.
- [ ] **Step 3:** Implement `BudgetRules.kt` and the two wiring points.
- [ ] **Step 4:** Add `@Test fun budgetOnParentWithChildrenFails` to `app/src/androidTest/.../LedgerDatabaseTest.kt`. Using the default categories, `repo.budget("Utilities", 100).isFailure` and `repo.budget("Utilities › Gas", 100).isSuccess`. Compile it with `./gradlew :app:compileDebugAndroidTestKotlin`.
- [ ] **Step 5:** Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`. Expected: PASS.

### Task 3: `Parent › Other` on first child, budget move, removeBudget

**Files:**
- Modify: `core/domain/repository/LedgerRepository.kt` (add `removeBudget`)
- Modify: `core/data/repository/RoomLedgerRepository.kt` (`saveCategory` lines ~117-128, new `removeBudget`)
- Modify: `core/data/database/LedgerStore.kt` (add `ensureOtherChild`, `removeBudget`)
- Test: `app/src/androidTest/java/com/app/walletiq/LedgerDatabaseTest.kt`

**Interfaces (produces):**
```kotlin
// LedgerRepository
suspend fun removeBudget(category: String): Result<Unit>
// LedgerStore
fun ensureOtherChild(parent: String)   // creates otherChildOf(parent) with emoji "🏷️" if absent; moves budgets[parent] onto it (replacing nothing if Other already has one: keep Other's), deletes parent budget
fun removeBudget(category: String)     // DELETE FROM budgets WHERE category=?
```
- In `saveCategory` (both the create and the rename branch, in the same `atomic` block): compute `parent = name.substringBefore(" › ")` when `" › " in name`. If `parent` had **no** children in `names` before the save, call `store.ensureOtherChild(parent)` after the create or rename. Skip it when `name == otherChildOf(parent)`.
- Built-in Utilities already has `Utilities › Other` from Task 1, so no special case is needed.

- [ ] **Step 1: Write the failing instrumented tests:**
  - `firstChildCreatesOtherAndMovesBudget`: create `Pets`, set budget `Pets`=5000, create `Pets › Food`. Assert `categories` contains `"Pets › Other"`, `budgets["Pets › Other"] == 5000L`, and `"Pets" !in budgets`.
  - `secondChildDoesNotTouchOther`: continuing from the above, set `Pets › Other` to 7000 and create `Pets › Toys`. `Pets › Other` stays 7000, and there is only one `Pets › Other`.
  - `firstChildNamedOtherCreatesOnlyOne`: create `Kids`, then `Kids › Other`. Exactly one `Kids › Other` exists.
  - `renameIntoParentWithNoChildrenCreatesOther`: create `Gifts` and `Cards`, rename `Cards` to `Gifts › Cards`. `Gifts › Other` exists.
  - `removeBudgetDeletesRow`: budget `Groceries`=100, `removeBudget("Groceries")`, `"Groceries" !in budgets`.
- [ ] **Step 2:** Run `./gradlew :app:compileDebugAndroidTestKotlin`. Expected: FAIL (`removeBudget` unresolved).
- [ ] **Step 3:** Implement the code. Fix the MockK test doubles if `ViewModelRegressionTest` breaks; they're relaxed mocks, so they should not.
- [ ] **Step 4:** If a device is attached, run `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.app.walletiq.LedgerDatabaseTest`. Read `app/build/outputs/androidTest-results/connected/**/*.xml` and confirm 0 failures. Otherwise run compile only and report "not run on device".
- [ ] **Step 5:** Run `./gradlew :app:assembleDebug :app:testDebugUnitTest`. Expected: PASS.

### Task 4: Catalog-driven category icon

**Files:**
- Create: `app/src/main/java/com/app/walletiq/feature/categories/components/CategoryBadge.kt`
- Modify: `feature/budget/components/BudgetCategoryList.kt` (delete `utilityGlyph`)
- Modify: `app/src/test/java/com/app/walletiq/BudgetSectionsTest.kt` (replace the two `utilityGlyph*` tests)

**Interfaces (produces):**
```kotlin
internal fun categoryGlyph(category: String): AppGlyph?          // categoryCatalog.iconKey(category) -> AppGlyph.entries by name, else null
@Composable internal fun CategoryBadge(category: String, modifier: Modifier = Modifier)
// 40.dp circle: AppGlyph on primaryContainer if categoryGlyph != null (testTag "utility-badge-$category", kept for existing UI tests),
// else CategoryMark(category, override = icon key from catalog when built-in). Names neither built-in nor custom
// (not in LocalCategoryIcons) render CategoryMark with the fallback ("Other") icon.
```
- [ ] **Step 1: Replace the tests:**
  - `categoryGlyphMapsAllUtilities`: the 6 utilities plus `Utilities` map to the same glyphs as the old `utilityGlyph`.
  - `categoryGlyphNullForNonGlyphCategories`: `categoryGlyph("Groceries") == null` and `categoryGlyph("Unknown") == null`.
- [ ] **Step 2:** Run `--tests "com.app.walletiq.BudgetSectionsTest"`. Expected: FAIL.
- [ ] **Step 3:** Implement the code. Make sure `CategoryMark` draws the `Other` (tag) icon for an unknown key instead of index 0 (`Food`).
- [ ] **Step 4:** Run the standard check. Expected: PASS.

### Task 5: Budget dialog without picker + Remove budget

**Files:**
- Modify: `feature/transactioneditor/PlanViewModel.kt`, `feature/transactioneditor/PlanDialog.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/app/walletiq/ViewModelRegressionTest.kt`

**Interfaces:**
- Consumes: `LedgerRepository.removeBudget` (Task 3) and `CategoryBadge` (Task 4).
- Produces:
```kotlin
// PlanDraft gains: val existing: Long? = null   (current budget; budget mode only)
fun openBudget(category: String, current: Long?)   // PlanViewModel; amount prefilled from current (BigDecimal.valueOf(cents,2).toPlainString()) 
fun removeBudget()                                 // PlanViewModel; repository.removeBudget(category); close on success, else UiText.Res(R.string.plan_error_save_failed)
```
- **Budget mode in `PlanDialog`** (`income == null`):
  - Title: `plan_set_monthly_budget`.
  - Body, in order: a row with `CategoryBadge(category)` and `Text(category)` (full `Parent › Child`, `titleMedium`, `testTag("budget-dialog-category")`); then `AmountInput`; then the helper `plan_budget_applies_monthly` = "Applies to every month." (`bodySmall`, onSurfaceVariant).
  - Buttons: confirm Save, dismiss Cancel. When `existing != null`, show an extra error-coloured `TextButton` `plan_remove_budget` = "Remove budget" (`testTag("budget-remove")`) to the left of Cancel.
  - **No `CategoryPicker` in budget mode.**
- `open(first, …)` stays for the recurring modes.

- [ ] **Step 1: Write the failing unit tests:**
  - `openBudgetPrefillsAmount`: `openBudget("Groceries", 45000)`, then `state.value!!.amount == "450.00"` and `existing == 45000L`.
  - `removeBudgetCallsRepositoryAndCloses`: `coEvery { repo.removeBudget("Groceries") } returns success`. After `removeBudget()`, `state.value == null` and coVerify exactly 1.
  - `removeBudgetFailureShowsError`: on failure, `state.value!!.error == UiText.Res(R.string.plan_error_save_failed)`.
  - `zeroBudgetSavesAndRemoveIsSeparate`: `openBudget("Groceries", null)`, edit amount `"0"`, save. `repo.budget("Groceries", 0L)` is called once and `removeBudget` is never called.
- [ ] **Step 2:** Run `--tests "com.app.walletiq.ViewModelRegressionTest"`. Expected: FAIL.
- [ ] **Step 3:** Implement the code. Add the two strings to `strings.xml`.
- [ ] **Step 4:** Run the standard check. Expected: PASS.

### Task 6: Budget tab UI, add-new pills, pickers, README

**Files:**
- Modify: `feature/budget/BudgetScreen.kt`, `feature/budget/components/BudgetCategoryList.kt`
- Modify: `feature/transactioneditor/FormInputs.kt` (`CategoryPicker`), `feature/transactioneditor/EntryDialog.kt`
- Modify: `feature/main/MainRoute.kt` (Budget tab wiring line ~211; `EntryDialog`/`PlanDialog` lines ~293-297)
- Modify: `app/src/main/res/values/strings.xml`, `README.md`
- Test: `app/src/androidTest/java/com/app/walletiq/BudgetCategoryListTest.kt`

**Interfaces:**
- Consumes: `isBudgetable`, `pickableCategories` and `parentsWithChildren` (Task 2); `CategoryBadge` (Task 4); `openBudget` (Task 5).
- **`BudgetScreen`** signature changes:
  - Remove `onSetBudget: (String) -> Unit`.
  - Add `onEditBudget: (category: String, current: Long?) -> Unit`, `onAddCategory: () -> Unit`, `onAddSubcategory: () -> Unit`.
  - **Wiring in `MainRoute`:**
    - `onEditBudget` → `plans.openBudget`.
    - `onAddCategory` → `categoryEditor.open(CategoryTarget.Settings)`.
    - `onAddSubcategory` → `categoryEditor.open(CategoryTarget.Settings, child = true)`.
  - Delete the "Set budget" `Button` and the `ledger_set_budget` string, if it's no longer used.
- **Screen header:** under `SectionTitle(ledger_category_budgets)`, add `budget_monthly_subtitle` = "Monthly limits that repeat every month. Set them on a category, or on its subcategories." (`bodySmall`, onSurfaceVariant).
- **`BudgetCategoryList(sections, budgets, used, threshold, onEditBudget)`:**
  - **Section with no children:** `CategoryBadge`, name, and an amount pill: a `Surface` with a small shape and the `secondaryContainer` colour.
    - The pill reads "$450.00 ✎" (edit glyph) when set, or `budget_set_pill` = "+ Set" when not set.
    - `testTag("budget-pill-$name")`, content description `budget_edit_desc` = "Edit budget for %1$s". Clicking it calls `onEditBudget(name, budgets[name])`.
    - The progress bar follows the pill, as `BudgetLine` draws it today.
  - **Section with children:** a clickable header row (`testTag("budget-section-$parent")`) with `CategoryBadge`, name, `budget_children_set` = "%1$d of %2$d set", the roll-up amount, and a chevron (`budget_expand_desc` / `budget_collapse_desc`).
    - Roll-up amount: the sum of child budgets, or `ledger_budget_not_set` when no child has a budget.
    - The roll-up progress bar uses `used[parent]` against the summed limit.
    - Collapsed by default: `rememberSaveable` per parent. Children render inside `AnimatedVisibility`.
    - Each child row is indented `start = 16.dp`, with its own pill and progress bar.
    - **There is no pill on the parent.**
  - **Dividers:** keep today's dividers (full bleed between sections, inset between children).
- **Pills to add categories:**
  - **Shared composable:** `AddCategoryPills(onAddCategory: () -> Unit, onAddSubcategory: () -> Unit)`, in `feature/categories/components/AddCategoryPills.kt`.
  - It shows two full-width `OutlinedButton`s with `CircleShape`: `editor_add_new_category` = "Add new Category" with leading `AppIcon(AppGlyph.Category)`, and `editor_add_new_subcategory` = "Add new Sub-Category" with leading `AppIcon(AppGlyph.Add)`.
  - It's used at the bottom of the Budget `PanelCard` and inside `CategoryPicker`, replacing the `editor_add_category_subcategory` text button, which should then be deleted if unused.
  - `CategoryPicker(selected, categories, onAddCategory, onAddSubcategory, onChange)`.
  - The `EntryDialog` and `PlanDialog` (recurring) callers in `MainRoute` pass `categoryEditor.open(target)` and `categoryEditor.open(target, child = true)`.
- **Pickers:** the `EntryDialog` grid/picker and the recurring `CategoryPicker` receive `pickableCategories(categories)`. Sub-category selectors still group by parent, so a parent whose children are all pickable still appears as a group header via `CategorySelectors`. Check that selecting the parent alone is no longer possible.
- **README:** add a **Budget** bullet next to the others: "Budget sets monthly limits that repeat every month. A limit is set either on a category or, for categories with subcategories, on each subcategory individually; spending booked directly to such a parent counts under its *Other* subcategory."

- [ ] **Step 1: Rewrite or add the instrumented tests** in `BudgetCategoryListTest`. Keep `eachUtilityRowShowsItsIconBadge` after expanding.
  - `utilitiesCollapsedByDefault`: `budget-pill-Utilities › Electric` does not exist. Clicking `budget-section-Utilities` makes it exist.
  - `parentWithChildrenHasNoPill`: `budget-pill-Utilities` does not exist.
  - `pillOpensEditorForThatCategory`: clicking `budget-pill-Groceries` calls `onEditBudget` with `("Groceries", 45000L)`. Capture it in a var and `assertEquals`.
  - `unsetPillShowsSet`: the Housing pill has the text "+ Set".
- [ ] **Step 2:** Run `./gradlew :app:compileDebugAndroidTestKotlin`. Expected: FAIL.
- [ ] **Step 3:** Implement the code, update the previews, and update `README.md`.
- [ ] **Step 4:** Run `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`. Expected: PASS, with no new lint errors.
- [ ] **Step 5:** If an emulator or device is attached, run `connectedDebugAndroidTest` and read the result XMLs. Install the debug APK and screenshot the Budget tab in light and dark (collapsed, expanded, the dialog with and without "Remove budget"). Otherwise report "not verified on device".

---

## Final

A whole-branch review against the design doc. Then show the user the diff summary and ask for commit permission (and, separately, for push).
