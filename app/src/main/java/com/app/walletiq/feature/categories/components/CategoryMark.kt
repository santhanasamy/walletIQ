package com.app.walletiq.feature.categories.components

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.app.walletiq.core.model.financeIcons
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.feature.categories.LocalCategoryIcons
import com.app.walletiq.feature.categories.swatches
import com.app.walletiq.core.ui.displaySettings

private val categoryColors get() = displaySettings?.colors.orEmpty()

private val aliases = mapOf(
    "Dining" to "Food",
    "Transport" to "Transportation",
    "Health" to "Healthcare",
    "Gas" to "Fuel",
    "Electric" to "Utilities",
    "Internet" to "Subscriptions",
    "Mobile" to "Subscriptions",
    "Water" to "Utilities",
    "Trash" to "Utilities"
)

private val oldIcons = listOf(
    "🍽️",
    "🛒",
    "🏠",
    "🏠",
    "🔌",
    "🛍️",
    "🚗",
    "⛽",
    "💊",
    "📚",
    "🎬",
    "✈️",
    "💳",
    "🏷️",
    "🎁",
    "🐾",
    "🌐"
)

internal fun markIconKey(assigned: String?, override: String?, category: String): String {
    val leaf = category.substringAfterLast(" › ")
    return assigned?.takeIf { it in financeIcons }
        ?: oldIcons.indexOf(assigned).takeIf { it >= 0 }?.let { financeIcons[it] }
        ?: override
        ?: aliases[leaf]
        ?: leaf
}

@Composable
internal fun CategoryMark(
    category: String,
    modifier: Modifier = Modifier,
    override: String? = null
) {
    val assigned = LocalCategoryIcons.current[category]
    val icon = markIconKey(assigned, override, category)
    val index = financeIcons.indexOf(icon).coerceAtLeast(0)
    val color = swatches[categoryColors[category]?.mod(swatches.size) ?: (index % swatches.size)]
    Surface(modifier.size(36.dp), shape = CircleShape, color = color.copy(alpha = 0.16f)) {
        Canvas(Modifier
            .padding(7.dp)
            .fillMaxSize()) {
            val unit = size.width / 24f
            fun p(x: Int, y: Int) = Offset(x * unit, y * unit)
            fun line(x: Int, y: Int, u: Int, v: Int) = drawLine(color, p(x, y), p(u, v), 2 * unit)
            fun rect(x: Int, y: Int, w: Int, h: Int) = drawRoundRect(
                color,
                p(x, y),
                Size(w * unit, h * unit),
                CornerRadius(2 * unit),
                style = Stroke(2 * unit)
            )

            fun ring(x: Int, y: Int, r: Int) =
                drawCircle(color, r * unit, p(x, y), style = Stroke(2 * unit))
            when (icon) {
                "Food" -> {
                    line(5, 3, 5, 21); line(2, 3, 2, 9); line(8, 3, 8, 9); line(
                        2,
                        9,
                        8,
                        9
                    ); line(17, 3, 17, 21); line(14, 10, 17, 3); line(14, 10, 17, 12)
                }

                "Groceries" -> {
                    line(2, 4, 5, 4); line(5, 4, 7, 15); line(7, 15, 19, 15); line(
                        19,
                        15,
                        22,
                        7
                    ); line(6, 7, 22, 7); ring(9, 20, 1); ring(17, 20, 1)
                }

                "Housing", "Mortgage" -> {
                    line(2, 11, 12, 3); line(12, 3, 22, 11); rect(
                        5,
                        11,
                        14,
                        10
                    ); if (icon == "Mortgage") line(12, 13, 12, 19) else rect(10, 15, 4, 6)
                }

                "Utilities" -> {
                    line(13, 2, 5, 13); line(5, 13, 12, 13); line(12, 13, 10, 22); line(
                        10,
                        22,
                        19,
                        10
                    ); line(19, 10, 12, 10); line(12, 10, 13, 2)
                }

                "Shopping" -> {
                    rect(4, 8, 16, 13); drawArc(
                        color,
                        180f,
                        180f,
                        false,
                        p(8, 3),
                        Size(8 * unit, 10 * unit),
                        style = Stroke(2 * unit)
                    )
                }

                "Transportation" -> {
                    rect(3, 10, 18, 8); line(5, 10, 8, 5); line(8, 5, 16, 5); line(
                        16,
                        5,
                        19,
                        10
                    ); ring(6, 20, 1); ring(18, 20, 1)
                }

                "Fuel" -> {
                    rect(3, 3, 10, 17); rect(5, 5, 6, 5); line(13, 11, 17, 11); line(
                        17,
                        11,
                        17,
                        17
                    ); line(17, 17, 21, 17); line(21, 17, 21, 8); line(21, 8, 18, 5)
                }

                "Healthcare" -> {
                    rect(3, 3, 18, 18); line(12, 7, 12, 17); line(7, 12, 17, 12)
                }

                "Education" -> {
                    rect(3, 5, 18, 14); line(12, 5, 12, 19); line(6, 9, 9, 9); line(15, 9, 18, 9)
                }

                "Entertainment" -> {
                    rect(3, 6, 18, 14); line(10, 9, 16, 13); line(16, 13, 10, 17); line(
                        10,
                        17,
                        10,
                        9
                    )
                }

                "Travel" -> {
                    line(12, 2, 12, 21); line(12, 7, 3, 14); line(12, 7, 21, 14); line(
                        12,
                        17,
                        7,
                        21
                    ); line(12, 17, 17, 21)
                }

                "Insurance" -> {
                    line(12, 3, 4, 6); line(12, 3, 20, 6); line(4, 6, 5, 16); line(
                        20,
                        6,
                        19,
                        16
                    ); line(5, 16, 12, 22); line(19, 16, 12, 22); line(8, 12, 11, 15); line(
                        11,
                        15,
                        16,
                        9
                    )
                }

                "Savings" -> {
                    ring(12, 12, 9); line(9, 8, 15, 8); line(9, 8, 9, 12); line(
                        9,
                        12,
                        15,
                        12
                    ); line(15, 12, 15, 16); line(9, 16, 15, 16); line(12, 6, 12, 18)
                }

                "Gifts" -> {
                    rect(3, 8, 18, 13); line(3, 12, 21, 12); line(12, 8, 12, 21); ring(
                        9,
                        5,
                        3
                    ); ring(15, 5, 3)
                }

                "Pets" -> {
                    ring(5, 9, 2); ring(10, 5, 2); ring(15, 5, 2); ring(19, 9, 2); drawOval(
                        color,
                        p(6, 12),
                        Size(12 * unit, 8 * unit),
                        style = Stroke(2 * unit)
                    )
                }

                "Subscriptions" -> {
                    rect(3, 5, 18, 15); line(3, 9, 21, 9); line(7, 14, 15, 14)
                }

                else -> {
                    rect(3, 6, 18, 13); line(3, 10, 21, 10); line(7, 15, 13, 15)
                }
            }
        }
    }
}

@Preview(
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    name = "Category marks (dark)"
)
@Composable
private fun CategoryMarkPreview() {
    WalletIQTheme(dark = true, palette = ExpensePalette.Emerald) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "Groceries",
                "Housing",
                "Dining",
                "Transport",
                "Health",
                "Other"
            ).forEach { CategoryMark(it) }
        }
    }
}
