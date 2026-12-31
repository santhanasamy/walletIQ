package com.sparkwave.walletatease.feature.settings.categories.components

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.PackIcon
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.model.categoryCatalog
import com.sparkwave.walletatease.core.model.resolveIconKey
import com.sparkwave.walletatease.feature.categories.components.markIconKey
import com.sparkwave.walletatease.feature.categories.swatches

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReorderableCategoryList(
    topLevelCategories: List<String>,
    allCategories: List<String>,
    categoryIcons: Map<String, String>,
    onReorder: (List<String>, Int, Int) -> Unit
) {
    var draggedCategoryName by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val cardHeights = remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val spacingPx = with(density) { 12.dp.toPx() }

    // Use rememberUpdatedState to keep the latest list available to gesture callbacks
    val currentCategories by androidx.compose.runtime.rememberUpdatedState(topLevelCategories)
    val currentHeights by androidx.compose.runtime.rememberUpdatedState(cardHeights.value)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        topLevelCategories.forEachIndexed { currentIndex, category ->
            val isDragged = draggedCategoryName == category
            val subcategories = allCategories.filter { it.startsWith("$category › ") }

            androidx.compose.runtime.key(category) {
                ReorderableCategoryCard(
                    name = category,
                    subcategories = subcategories,
                    categoryIcons = categoryIcons,
                    isDragged = isDragged,
                    dragOffset = if (isDragged) dragOffset else 0f,
                    onSizeChanged = { height ->
                        cardHeights.value = cardHeights.value + (category to height)
                    },
                    onDragStart = {
                        draggedCategoryName = category
                        dragOffset = 0f
                    },
                    onDrag = { delta ->
                        val dragged = draggedCategoryName
                        if (dragged != null) {
                            dragOffset += delta.y

                            // Look up the current index of the dragged item in the live list
                            val liveIndex = currentCategories.indexOf(dragged)
                            if (liveIndex == -1) return@ReorderableCategoryCard

                            // Check if we should swap with neighbor
                            val direction = if (dragOffset > 0) 1 else if (dragOffset < 0) -1 else 0
                            if (direction != 0) {
                                val neighborIndex = liveIndex + direction
                                if (neighborIndex in currentCategories.indices) {
                                    val neighborName = currentCategories[neighborIndex]
                                    val neighborHeight = currentHeights[neighborName] ?: 0f
                                    val swapThreshold = neighborHeight / 2f + spacingPx

                                    if (kotlin.math.abs(dragOffset) >= swapThreshold) {
                                        onReorder(currentCategories, liveIndex, direction)
                                        // Adjust offset by the height we just swapped past
                                        dragOffset -= direction * (neighborHeight + spacingPx)
                                    }
                                }
                            }
                        }
                    },
                    onDragEnd = {
                        draggedCategoryName = null
                        dragOffset = 0f
                    },
                    onMoveUp = if (currentIndex > 0) {
                        { onReorder(topLevelCategories, currentIndex, -1) }
                    } else null,
                    onMoveDown = if (currentIndex < topLevelCategories.lastIndex) {
                        { onReorder(topLevelCategories, currentIndex, 1) }
                    } else null,
                    onReorderSubcategories = onReorder
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReorderableCategoryCard(
    name: String,
    subcategories: List<String>,
    categoryIcons: Map<String, String>,
    isDragged: Boolean,
    dragOffset: Float,
    onSizeChanged: (Float) -> Unit,
    onDragStart: () -> Unit,
    onDrag: (androidx.compose.ui.geometry.Offset) -> Unit,
    onDragEnd: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onReorderSubcategories: (List<String>, Int, Int) -> Unit
) {
    val accessibilityActions = buildList {
        if (onMoveUp != null) {
            add(CustomAccessibilityAction("Move up") { onMoveUp(); true })
        }
        if (onMoveDown != null) {
            add(CustomAccessibilityAction("Move down") { onMoveDown(); true })
        }
    }

    PanelCard(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isDragged) 0.7f else 1f)
            .graphicsLayer {
                translationY = dragOffset
            }
            .semantics { customActions = accessibilityActions }
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { onDragStart() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount)
                    },
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd
                )
            }
            .onSizeChanged { size ->
                onSizeChanged(size.height.toFloat())
            }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryIconTile(
                    name = name,
                    categoryIcons = categoryIcons
                )

                Column(Modifier.weight(1f)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (subcategories.isNotEmpty()) {
                        Text(
                            text = "${subcategories.size} subcategories",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(onClick = onDragStart) {
                    AppIcon(AppGlyph.Drag, description = stringResource(R.string.category_reorder_drag_handle))
                }
            }

            // Reorderable subcategory pills
            if (subcategories.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    subcategories.forEachIndexed { subIndex, subcat ->
                        ReorderableSubcategoryPill(
                            name = subcat,
                            categoryIcons = categoryIcons,
                            index = subIndex,
                            canMoveLeft = subIndex > 0,
                            canMoveRight = subIndex < subcategories.lastIndex,
                            onMoveLeft = {
                                onReorderSubcategories(subcategories, subIndex, -1)
                            },
                            onMoveRight = {
                                onReorderSubcategories(subcategories, subIndex, 1)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReorderableSubcategoryPill(
    name: String,
    categoryIcons: Map<String, String>,
    index: Int,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val displayName = name.substringAfter(" › ")
    val assigned = categoryIcons[name]
    val iconKey = markIconKey(assigned, null, name)
    val colorIndex = name.hashCode().let { if (it < 0) -it else it }
    val color = swatches[colorIndex % swatches.size]

    val accessibilityActions = buildList {
        if (canMoveLeft) {
            add(CustomAccessibilityAction("Move left") { onMoveLeft(); true })
        }
        if (canMoveRight) {
            add(CustomAccessibilityAction("Move right") { onMoveRight(); true })
        }
    }

    androidx.compose.foundation.shape.RoundedCornerShape(16.dp).let { shape ->
        androidx.compose.material3.Surface(
            shape = shape,
            color = colors.surfaceVariant,
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline.copy(alpha = 0.12f)),
            modifier = Modifier.semantics { customActions = accessibilityActions }
        ) {
            Row(
                Modifier.padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (iconKey != null) {
                    Box(
                        Modifier
                            .size(20.dp)
                            .padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        PackIcon(key = iconKey, tint = color, modifier = Modifier.size(16.dp))
                    }
                }

                Text(
                    text = displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                    if (canMoveLeft) {
                        IconButton(
                            onClick = onMoveLeft,
                            modifier = Modifier.size(28.dp)
                        ) {
                            AppIcon(
                                AppGlyph.Previous,
                                modifier = Modifier.size(16.dp),
                                description = stringResource(R.string.category_move_left)
                            )
                        }
                    }
                    if (canMoveRight) {
                        IconButton(
                            onClick = onMoveRight,
                            modifier = Modifier.size(28.dp)
                        ) {
                            AppIcon(
                                AppGlyph.Next,
                                modifier = Modifier.size(16.dp),
                                description = stringResource(R.string.category_move_right)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryIconTile(
    name: String,
    categoryIcons: Map<String, String>
) {
    val assigned = categoryIcons[name]
    val iconKey = markIconKey(assigned, null, name)

    val colorIndex = name.hashCode().let { if (it < 0) -it else it }
    val color = swatches[colorIndex % swatches.size]

    Surface(
        modifier = Modifier.size(44.dp),
        shape = CircleShape,
        color = color.copy(alpha = 0.16f)
    ) {
        Box(
            Modifier
                .padding(8.dp)
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (iconKey != null) {
                PackIcon(key = iconKey, tint = color)
            }
        }
    }
}
