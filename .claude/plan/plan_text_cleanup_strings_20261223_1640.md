# Fix garbled characters and move UI strings to resources

**Status:** Implemented 2026-12-23 (not committed). On-device screenshots deferred until after the budget-tab plan.
**Date:** 2026-12-23

## 1. Problem

1. **Garbled characters.** About 17 Kotlin files contain mojibake: UTF-8 text that was read as Windows-1252 and saved again. For example, `â€º` should be `›`, `Â·` should be `·`, `ðŸ›’` should be 🛒, `â€™` should be `’`, and `â€¦` should be `…`. The app writes these literals to storage, so existing installs and backups carry them too.
   - The `›` separator splits a category from its subcategory ("Utilities › Electric").
   - The icons are saved per category.
2. **Hard-coded strings.** About 400 string literals are written directly in code. `res/values/strings.xml` holds only `app_name`.

## 2. Decisions (developer, 2026-12-23)

- **Garbled characters:** restore the intended characters in code, and convert existing saved data. The database moves from version 10 to 11, and prefs and backup import are fixed too.
- **String scope:** move all user-visible text:
  - text in composables
  - messages produced by ViewModels, stores and repositories
  - notification text

  These stay in code:
  - category names saved in the database (data keys)
  - pref keys and SQL
  - log, crash and `require` messages
  - test strings
- **Order:** the stay-signed-in plan finishes first.

## 2a. Scope change (developer, 2026-12-23 17:11)

No DB upgrade. The project is in development and has no real user data, so the Room migration, the prefs repair, the backup-import repair and the `TextRepair` object are dropped. Task 1 only fixes the literals in code; the database stays at version 10. Any data already on dev or test devices keeps the garbled text: clear app data or reinstall.

## 3. Approaches

### 3.1 Repairing saved data

| Approach | How | Trade-off |
|---|---|---|
| **A. Known-sequence table (chosen)** | Build one `Map<String, String>` from every mojibake sequence that exists in the code today (about 15 entries), and use it in the code fix, the DB migration, the prefs repair and backup import. | Deterministic and easy to test. It can't change real user text, because typed text never contains these sequences. |
| B. Generic re-decode | Encode each stored string back to Windows-1252 bytes and decode those bytes as UTF-8. | Covers unknown cases, but can corrupt valid text that happens to decode, and has edge cases with undefined bytes (0x81, 0x8D, 0x8F, 0x90, 0x9D). |
| C. Fix code only | Change the literals and leave stored data alone. | Rejected by the developer. Existing subcategories, icons and reminders would stop matching. |

### 3.2 Messages from ViewModels

| Approach | How | Trade-off |
|---|---|---|
| **A. `UiText` (chosen)** | Add a small sealed type, `UiText.Res(@StringRes id, args)` or `UiText.Raw(text)`. ViewModels emit it, and composables resolve it with `asString()`. | ViewModels stay free of `Context`, unit tests compare values, and messages with arguments are supported. |
| B. `@StringRes Int` only | ViewModels emit only resource ids. | Simpler, but can't carry format arguments or dynamic text such as system errors. |
| C. Inject `Context` into ViewModels | ViewModels call `getString` themselves. | Couples ViewModels to Android, makes tests harder, and keeps stale text after a locale change. |

## 4. Design

### 4.1 Text repair (`core/data/TextRepair.kt`)

- **Function:** `internal object TextRepair { val sequences: Map<String, String>; fun repair(s: String): String }`. `repair` runs every replacement, longest key first.
- **Building the table:** take the keys from the exact strings in today's code, copying the bytes from the files. Some sequences contain invisible C1 control characters. For example, 🏷 is the bytes F0 9F 8F B7, so `ðŸ·` includes U+008F. A `grep` copy loses those characters, so use a byte-level copy.
- **Code fix:** replace every mojibake literal in `app/src` (main, test and androidTest) with the real character. That includes the legacy `oldIcons` list, `builtInIcons`, `utilityCategories`, `categoryGlyphs` and the SQL default icon. The `oldIcons` list must then hold real emoji, because the migration turns stored mojibake icons into real emoji.
- **Room migration 10 → 11:** add `Migration(10, 11)` next to the existing `(1..9)` migrations, bump `version = 11`, and export `app/schemas/com.app.walletiq.core.data.database.ExpenseDatabase/11.json`.
  - **What it updates:** `entries.category`, `rules.category`, `budgets.category`, `custom_categories.name` and `.icon`, `hidden.name`, and `deleted.name_key`. Use the real table names from `ExpenseDatabase.kt`.
  - **Recompute `name_key`:** compute it from the repaired `name` with the app's existing key function. Don't use SQL `REPLACE` on it, because lowercasing changes the mojibake (`Â` becomes `â`).
  - **Key clashes:** use `UPDATE OR REPLACE` / `INSERT OR REPLACE` on primary-key columns.
  - **Implementation:** a Kotlin migration that reads rows, calls `TextRepair.repair` and writes them back is fine, and is preferred over hand-written SQL.
  - **Don't touch:** the existing uncommitted deletion under `app/schemas/com.example.expensetracker…` stays as it is.
- **Prefs repair:** run it once, at app start, guarded by a boolean flag such as `text_repaired_v1`.
  - `expense_places`: the `category` field in every `place:*` JSON.
  - `finance_preferences`: rename `category_color:*` keys, and fix the `category_order` JSON array.
- **Backup import:** `LedgerStore` applies `TextRepair.repair` to every imported category name and icon before validating it, so old backups still restore.

### 4.2 Strings

- **Naming:** `<area>_<purpose>`, for example `signin_passcode_login`, `settings_sign_out` and `ledger_error_load`.
  - Format arguments use `%1$s` and `%1$d`.
  - Counts use `<plurals>` (for example `"$count months"`).
  - The `·` separator lives in the format strings.
  - Escape apostrophes.
- **Composables:** use `stringResource(...)` and `pluralStringResource(...)`.
- **Non-composable code with a Context** (notifications in `PlaceReminders`, `BiometricPrompt` titles): use `context.getString`.
- **ViewModels:**
  - Change the message fields to `UiText` or `UiText?`. This covers the `message: String` fields in `SignInState` and `PinChange` and the `Channel<String>` notices in `LedgerViewModel`.
  - Put `UiText` in `core/ui/UiText.kt` with `@Composable fun UiText.asString()`.
  - Logic that compares message text, such as `message == "PIN changed"` in `SecuritySettings`, changes to compare `UiText` values or flags.
- **Previews:** `stringResource` works in previews, so no change is needed.

### 4.3 Unchanged

- Built-in category names and their stored keys.
- Frequency values saved in rules (e.g. "Weekly").
  - If they're shown on screen, map them to resources only where they're displayed.
- Exception messages.
- Log tags.

## 5. Tasks (subagent-driven, run after the stay-signed-in plan finishes)

### Task 1: Repair garbled characters

**Files:**
- Create `TextRepair.kt`.
- Fix every literal in the 17 files.
- Change `ExpenseDatabase.kt` (migration and version).
- Add the schema `11.json`.
- Add the prefs repair (`SettingsRepository` / `PlaceReminders`, called once from app start).
- Apply the repair in `LedgerStore` import.

**Tests:**
- `TextRepairTest`:
  - each table entry maps to its real character
  - running `repair` a second time changes nothing
  - normal text, including "Café" and emoji, stays the same
- A backup import test with a mojibake category or icon restores the repaired value.
- `androidTest`: a `MigrationTestHelper` test from 10 to 11 that seeds mojibake rows and checks the repaired rows and `name_key`. Run it on a connected device if one is available; otherwise check that it compiles.

**Verify:** `grep -rP 'â€|Â·|ðŸ|ï¸|â›|âœ|âš' app/src` returns nothing, and `./gradlew :app:assembleDebug :app:testDebugUnitTest` passes.

### Task 2: `UiText` and ViewModel messages

**Files:**
- `UiText.kt`.
- The ViewModels: SignIn, Settings, Ledger, Category, Editor and Plan.
- Stores and repositories that produce user messages.
- The composables that show those messages.
- `strings.xml` entries for every message.

**Tests:** update the existing ViewModel tests to assert `UiText.Res(R.string.…)`.

### Task 3: Composable text, batch A

**Files:**
- `SignInScreen.kt` (keep CRLF line endings and the BOM)
- `FinancePreferences.kt`
- `PlaceReminders.kt` (including notifications)
- `CategoryAppearance.kt`
- `CategoryDisplayControls.kt`

### Task 4: Composable text, batch B

**Files:**
- `LedgerPages.kt`
- `LedgerRoute.kt`
- `TransactionForms.kt`
- `FinanceInsights.kt`
- `MonthlyForecastPanel.kt`
- `TrackerDesign.kt`
- other remaining UI files

**Verify:**
- This grep finds no user-visible literals left: `grep -rnE 'Text\("[A-Za-z]' app/src/main`.
- Also check `contentDescription`, `label` and `title`.

After Task 4, a whole-branch review runs, followed by on-device screenshots of the sign-in, home and settings screens.

## 6. Out of scope

- Translating into other languages. This plan only makes it possible.
- Translating built-in category names.
- Changing what any text says. Strings move as they are, with the characters fixed.
