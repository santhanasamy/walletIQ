## UI Cleanup in Budget Screen
- Create a map of categories and it's sub categories.
- Sub categories section should be displayed as an expandable, by default hidden/shrunk.
- Setting budget through "Set Budget" button is not intuitive.
  - Remove the "Set Budget" button.
  - Instead of a button, the budget should be set by clicking on the budget amount.
  - Provide visual indicator/icon for setting budget in each row and expanding sub categories. 
- "Set Monthly Budget" Dialog UI update.
  - Remove the "Category"/ "Sub-Category" selection option from the dialog, since the dialog is launched by tapping exact "Category"/ "Sub-Category".
  - Provide appropriate indication of tapped "Category" and "Sub-Category" which is used for setting the budget.
  - "Add category or subcategory" 
    - Replace this with "Add new Category" and "Add new Sub-Category"
    - Maybe a pill with justified width occupying entire dialog width.
    - Add appropriate icon for "Category"/ "Sub-Category", prepend with the text.
- Above UI updates are my recommendation, but consider you as UI designer expert and make any UI Design change which make more intuitive and simple to see and use.
- Ex: I feel that sub-categories may be expandable list but showing sub-category as pill with budget set, and tapping on pill to edit may make the design more pleasing and easy to use. So make your own judgement.

- Documentation update
  - Budget selection/configuration is monthly based.
  - Either the budget can be set for the entire parent "Category" or for the "Individual Sub Category".

## Answers 
-Should the app enforce that? For example, setting a budget on Utilities would clear the budgets on its subcategories, and setting one on Electric would clear the Utilities budget. -  - This is confusing. Remove the option to set budget for parent category, if it has subcategory.

- Budget Design change
  - Externalize the category/subcategory mapping/building through json static file.
  - UI should be built from this file instead of hardcoding these category through code.
  - Have the default `other` case for fallback scenarios.
  - Map the appropriate category icon also from the file.
