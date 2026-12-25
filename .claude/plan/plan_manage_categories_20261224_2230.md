# Plan: Manage Categories screen, icon packs, catalog refresh

User asked for code first with a quick plan, then review and test after the code is done.
Execution: one fresh implementer subagent per task, in order, then a whole-branch review, then tests and an emulator check.

## Decisions (my calls, open to correction)
- **Icon packs** live in `app/src/main/assets/icon_packs.json`. There are two packs: `category` (the defaults the catalog uses) and `custom` (more icons the user can pick from). Each icon is stored as 24×24 stroke SVG path data taken from Lucide (ISC). The script that builds the JSON is not shipped; only the JSON is. Icons render through `PathParser` into a cached `ImageVector`. No icon library is added.
- **categories.json** references pack icon keys and gains:
  - `notes`: quick-note pills shown for each category
  - an `income` list of income types
- **Persistence:** DB v11 adds a `category_icons(name_key PK, name, icon)` table, which holds the user's icon for any category (built-in, custom or income type). The migration also moves the renamed built-in keys:
  - `Dining` → `Eat Out`
  - `Utilities › Gas` → `Utilities › Home Gas`
  - These are applied to `entries`, `recurring`, `budgets`, `hidden_categories`, `deleted_categories` and `custom_categories`. Backups move to format 9 and include the icon map.
- **Names:** built-in names stay locked and only their icon can change. Custom categories and sub-categories can be renamed, re-iconed and deleted (the existing rename and delete flows are reused).
- **Income types:** an income entry stores its type name in `category` (income=1). Old entries saved as "Income" still show as generic income.
- **Settings:** "Manage Categories" becomes the 2nd row of the Preferences section and opens the new screen (page 2, which replaces the old category settings page). The old "Category management" row is removed.

## Catalog content
- **Groceries**, with notes: Costco, Publix, Walmart, Ross, TJ Maxx, Indian Groceries, Cherians, Suvidha, Patel Brothers, Others
- **Housing**
- **Utilities**: Electric, Home Gas, Car Gas, Internet, Mobile, Water, Trash, Other
- **Eat Out** (formerly Dining): Breakfast, Lunch, Dinner, Snack, Tea/Coffee, Dessert, Fast Food, Takeout, Other. Notes: Chipotle, Panda Express, Indian Restaurant, Others
- **Kids Education**: Tuition, Kumon, Math Tuition, ELA Tuition, Swimming Training, Music Tuition, Competition Fee, School Supplies, Other
- **Transport**, **Car Wash**, **Shopping**, **Health**, **Entertainment**
- **Parent Care** (money transfer)
- **Insurance**, **Subscriptions**, **Personal Care**, **Pets**, **Travel**, **Gifts & Donations**, **Fitness**, **Home Maintenance**
- **Other**
- **Income**: Salary, Salary-1, Salary-2, Bonus, Debt Repayment, Gift, Interest, Refund, Other Income

## Tasks
1. **Config and icon packs:** `icon_packs.json`, the new `categories.json`, an `IconPack` model and loader, a `PackIcon` composable, `CategoryMark` drawn from the pack, catalog accessors (notes, income types), THIRD_PARTY_NOTICES, and unit tests.
2. **DB v11:** the `category_icons` table, the migration and key renames, repository `setCategoryIcon`/`resetCategoryIcon`, the merged icon map in `Ledger`, backup format 9, icon validation, and tests.
3. **Manage Categories screen:**
   - an Expense/Income switch and search
   - one card per category, with sub-category pills (icon, name, edit) and an add pill
   - an edit bottom sheet (icon preview, name for custom only, an icon grid with Category/Custom pack tabs, reset to default, delete for custom)
   - the Settings row as the 2nd item in Preferences
   - strings and previews
4. **Entry dialog:** income type picker, note pills from config, and TransactionRow showing the income type and its icon.
5. **Close-out:** whole-branch review, then unit tests, UI tests and an emulator check.
