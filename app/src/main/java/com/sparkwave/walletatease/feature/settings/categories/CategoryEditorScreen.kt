package com.sparkwave.walletatease.feature.settings.categories

import com.sparkwave.walletatease.core.ui.components.EmptyState
import android.content.res.Configuration
import android.os.Parcelable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.TopBarTitle
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PackIcon
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.iconPack
import com.sparkwave.walletatease.core.model.resolveIconKey
import com.sparkwave.walletatease.core.ui.components.BottomAction
import com.sparkwave.walletatease.core.ui.components.BottomActionBar
import com.sparkwave.walletatease.feature.categories.LocalSettings
import com.sparkwave.walletatease.feature.categories.swatches
import kotlinx.parcelize.Parcelize
import androidx.compose.ui.res.integerResource
import com.sparkwave.walletatease.core.designsystem.limitInput

@Parcelize
data class CategoryEditState(
    val originalName: String?,
    val currentName: String,
    val selectedIcon: String?,
    val isIncome: Boolean,
    val isCustom: Boolean,
    val focusOnIcons: Boolean,
    val parent: String? = null,
    val error: String? = null
) : Parcelable

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CategoryEditorScreen(
    state: CategoryEditState,
    categoryIcons: Map<String, String>,
    categories: List<String>,
    iconOverrides: Set<String>,
    onBack: () -> Unit,
    onSave: (name: String, iconKey: String?) -> Unit,
    onDelete: (() -> Unit)?,
    onResetIcon: (() -> Unit)?
) {
    var editedName by rememberSaveable(state.originalName, state.parent) { mutableStateOf(state.currentName) }
    var selectedIconKey by rememberSaveable(state.originalName, state.parent) { mutableStateOf(state.selectedIcon) }
    var iconSearchQuery by rememberSaveable { mutableStateOf("") }

    // Determine which tab the selected icon is in
    val initialTab = if (state.focusOnIcons && state.selectedIcon != null) {
        val categoryPack = iconPack("category")
        val customPack = iconPack("custom")
        when {
            categoryPack?.icons?.any { it.key == state.selectedIcon } == true -> 0
            customPack?.icons?.any { it.key == state.selectedIcon } == true -> 1
            else -> 0
        }
    } else {
        0
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab) }
    var errorMessage by rememberSaveable(state.error) { mutableStateOf(state.error) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var isSaving by rememberSaveable { mutableStateOf(false) }

    val isBuiltIn = state.originalName != null && !state.isCustom
    val canEditName = state.isCustom || state.originalName == null
    val hasUserIcon = state.originalName != null && state.originalName in iconOverrides

    BackHandler(onBack = onBack)

    val titleRes = when {
        state.isIncome && state.originalName != null -> R.string.category_edit_income_type_title
        state.isIncome -> R.string.category_new_income_type_title
        state.originalName == null && state.parent != null -> R.string.category_new_subcategory_title
        state.originalName == null -> R.string.category_new_title
        else -> R.string.category_edit_title
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { TopBarTitle(stringResource(titleRes)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
                    onClick = {
                        val trimmedName = editedName.trim()
                        if (trimmedName.isEmpty()) {
                            errorMessage = context.getString(R.string.category_error_empty_name)
                            return@BottomAction
                        }
                        if ("›" in trimmedName) {
                            errorMessage = context.getString(R.string.category_error_separator)
                            return@BottomAction
                        }
                        isSaving = true
                        onSave(trimmedName, selectedIconKey)
                    },
                    enabled = editedName.trim().isNotEmpty() && !isSaving
                ),
                cancel = BottomAction(
                    label = stringResource(R.string.common_cancel),
                    onClick = onBack
                )
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Error message
            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // Large icon preview
            val displayIconKey = resolveIconKey(selectedIconKey)
                ?: resolveIconKey(categoryIcons[state.originalName.orEmpty()])
                ?: categoryCatalog.defaultIconKey(state.originalName.orEmpty())
                ?: "tag"

            val displaySettings = LocalSettings.current?.state?.collectAsState()?.value
            val userColorIndex = displaySettings?.colors?.get(state.originalName.orEmpty())
            val colorIndex = userColorIndex ?: (state.originalName?.hashCode()?.let { if (it < 0) -it else it } ?: 0)
            val color = swatches[colorIndex % swatches.size]

            Surface(
                modifier = Modifier
                    .size(80.dp)
                    .align(Alignment.CenterHorizontally),
                shape = CircleShape,
                color = color.copy(alpha = 0.16f)
            ) {
                Box(
                    Modifier
                        .padding(16.dp)
                        .fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    if (displayIconKey != null) {
                        PackIcon(key = displayIconKey, tint = color, modifier = Modifier.size(48.dp))
                    }
                }
            }

            // Name section
            Text(
                text = stringResource(R.string.editor_name_section),
                style = MaterialTheme.typography.titleMedium
            )

            // Name field
            val categoryLimit = integerResource(R.integer.limit_input_category)
            OutlinedTextField(
                value = editedName,
                onValueChange = {
                    if (canEditName) {
                        editedName = it.limitInput(categoryLimit)
                        errorMessage = null
                    }
                },
                label = {
                    Text(
                        if (state.parent != null) {
                            stringResource(R.string.editor_subcategory_name_label)
                        } else {
                            stringResource(R.string.editor_category_name)
                        }
                    )
                },
                supportingText = if (state.parent != null) {
                    { Text(stringResource(R.string.category_parent_label, state.parent)) }
                } else if (isBuiltIn && !state.isIncome) {
                    { Text(stringResource(R.string.category_manage_name_locked)) }
                } else null,
                modifier = Modifier.fillMaxWidth(),
                enabled = canEditName,
                readOnly = !canEditName,
                isError = errorMessage != null,
                trailingIcon = if (isBuiltIn) {
                    { AppIcon(AppGlyph.Lock, modifier = Modifier.size(20.dp)) }
                } else null,
                singleLine = true
            )

            // Icon picker section
            Text(
                text = stringResource(R.string.category_icons_title),
                style = MaterialTheme.typography.titleMedium
            )

            // Icon search
            OutlinedTextField(
                value = iconSearchQuery,
                onValueChange = { iconSearchQuery = it },
                label = { Text(stringResource(R.string.category_search_icons)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            // Icon pack tabs
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.category_icons_category_pack)) },
                    modifier = Modifier.testTag("icon-tab-category")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.category_icons_custom_pack)) },
                    modifier = Modifier.testTag("icon-tab-custom")
                )
            }

            // Icon grid (non-lazy, equal-width cells)
            val packId = if (selectedTab == 0) "category" else "custom"
            val pack = iconPack(packId)
            val icons = pack?.icons?.filter { icon ->
                if (iconSearchQuery.isBlank()) true
                else icon.label.contains(iconSearchQuery, ignoreCase = true) ||
                     icon.tags.any { it.contains(iconSearchQuery, ignoreCase = true) }
            } ?: emptyList()

            if (icons.isEmpty()) {
                EmptyState(
                    glyph = AppGlyph.Search,
                    title = stringResource(R.string.icons_no_results),
                    message = if (iconSearchQuery.isNotBlank()) stringResource(R.string.common_no_results_hint) else null
                )
            } else {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val columnCount = (maxWidth / 56.dp).toInt().coerceIn(6, 8)
                    val cellWidth = maxWidth / columnCount

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        icons.chunked(columnCount).forEach { rowIcons ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                rowIcons.forEach { iconDef ->
                                    val isSelected = selectedIconKey == iconDef.key
                                    Surface(
                                        onClick = {
                                            selectedIconKey = iconDef.key
                                            errorMessage = null
                                        },
                                        modifier = Modifier
                                            .width(cellWidth)
                                            .padding(4.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                                    ) {
                                        Box(
                                            Modifier
                                                .padding(12.dp)
                                                .size(32.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            PackIcon(
                                                key = iconDef.key,
                                                tint = if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                // Fill remaining cells with empty space
                                repeat(columnCount - rowIcons.size) {
                                    Box(Modifier.width(cellWidth))
                                }
                            }
                        }
                    }
                }
            }

            // Color section
            if (!state.isIncome && state.originalName != null) {
                Text(
                    text = stringResource(R.string.category_color),
                    style = MaterialTheme.typography.titleMedium
                )
                val vm = LocalSettings.current
                val currentColorIndex = vm?.state?.collectAsState()?.value?.colors?.get(state.originalName) ?: colorIndex
                val colorNames = listOf(
                    R.string.settings_color_green,
                    R.string.settings_color_blue,
                    R.string.settings_color_purple,
                    R.string.settings_color_amber,
                    R.string.settings_color_rose,
                    R.string.settings_color_teal
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    swatches.forEachIndexed { index, shade ->
                        val name = stringResource(colorNames[index])
                        val isSelected = currentColorIndex % swatches.size == index
                        Surface(
                            onClick = {
                                vm?.update { copy(colors = colors + (state.originalName to index)) }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .semantics { contentDescription = name },
                            shape = CircleShape,
                            color = Color.Transparent,
                            border = if (isSelected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Surface(Modifier.size(32.dp), color = shade, shape = CircleShape) {}
                                if (isSelected) {
                                    androidx.compose.foundation.Canvas(modifier = Modifier.size(20.dp)) {
                                        drawPath(
                                            androidx.compose.ui.graphics.vector.PathParser().parsePathString("M20 6L9 17l-5-5").toPath(),
                                            Color.White,
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Reset icon button
            if (onResetIcon != null && hasUserIcon) {
                TextButton(
                    onClick = {
                        onResetIcon()
                        onBack()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.category_manage_reset_icon))
                }
            }

            // Delete button
            if (onDelete != null && state.isCustom) {
                TextButton(
                    onClick = {
                        onDelete()
                        onBack()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(R.string.common_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}


@Preview(showBackground = true, widthDp = 390, name = "Category editor (light)")
@Preview(
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    name = "Category editor (dark)"
)
@Composable
private fun CategoryEditorScreenPreview() {
    WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
        CategoryEditorScreen(
            state = CategoryEditState(
                originalName = "Groceries",
                currentName = "Groceries",
                selectedIcon = "shopping-cart",
                isIncome = false,
                isCustom = false,
                focusOnIcons = false,
                parent = null,
                error = null
            ),
            categoryIcons = emptyMap(),
            categories = listOf("Groceries", "Housing"),
            iconOverrides = emptySet(),
            onBack = {},
            onSave = { _, _ -> },
            onDelete = null,
            onResetIcon = null
        )
    }
}
