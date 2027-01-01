package com.sparkwave.walletatease

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.PanelCardPadding
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.bleed
import com.sparkwave.walletatease.core.ui.expenseMoney
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

@HiltAndroidTest
class BudgetVersusActualScreenshotTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @Before
    fun setup() {
        hiltRule.inject()
    }

    @Test
    fun captureBudgetVersusActual_light() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = false, palette = ExpensePalette.Emerald) {
                Column(Modifier.padding(16.dp)) {
                    PanelCard {
                        SectionTitle(stringResource(R.string.insights_budget_vs_actual))
                        Text(stringResource(R.string.insights_budget_comparison_note), style = MaterialTheme.typography.bodySmall)

                        // Under-budget example
                        val name1 = "Groceries"
                        val actual1 = 38250L
                        val limit1 = 135000.toBigDecimal()
                        Text(name1, style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.insights_spent_vs_budgeted, expenseMoney(actual1.toBigDecimal()), expenseMoney(limit1)))
                        val progress1 by animateFloatAsState((actual1 / limit1.toDouble()).toFloat().coerceIn(0f, 1f), label = "Budget progress")
                        val colors = MaterialTheme.colorScheme
                        LinearProgressIndicator(
                            progress = { progress1 },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = colors.primary,
                            trackColor = colors.surfaceVariant,
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )

                        // Divider
                        HorizontalDivider(Modifier.bleed(start = PanelCardPadding, end = PanelCardPadding))

                        // Over-budget example
                        val name2 = "Eat Out"
                        val actual2 = 14600L
                        val limit2 = 12000.toBigDecimal()
                        Text(name2, style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.insights_spent_vs_budgeted, expenseMoney(actual2.toBigDecimal()), expenseMoney(limit2)))
                        val progress2 by animateFloatAsState((actual2 / limit2.toDouble()).toFloat().coerceIn(0f, 1f), label = "Budget progress")
                        LinearProgressIndicator(
                            progress = { progress2 },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = colors.error,
                            trackColor = colors.surfaceVariant,
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                        Text(
                            stringResource(R.string.insights_over_budget, expenseMoney((actual2.toBigDecimal() - limit2).abs())),
                            color = colors.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "reports_budget_light.png")
    }

    @Test
    fun captureBudgetVersusActual_dark() {
        composeTestRule.setContent {
            WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
                Column(Modifier.padding(16.dp)) {
                    PanelCard {
                        SectionTitle(stringResource(R.string.insights_budget_vs_actual))
                        Text(stringResource(R.string.insights_budget_comparison_note), style = MaterialTheme.typography.bodySmall)

                        // Under-budget example
                        val name1 = "Groceries"
                        val actual1 = 38250L
                        val limit1 = 135000.toBigDecimal()
                        Text(name1, style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.insights_spent_vs_budgeted, expenseMoney(actual1.toBigDecimal()), expenseMoney(limit1)))
                        val progress1 by animateFloatAsState((actual1 / limit1.toDouble()).toFloat().coerceIn(0f, 1f), label = "Budget progress")
                        val colors = MaterialTheme.colorScheme
                        LinearProgressIndicator(
                            progress = { progress1 },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = colors.primary,
                            trackColor = colors.surfaceVariant,
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )

                        // Divider
                        HorizontalDivider(Modifier.bleed(start = PanelCardPadding, end = PanelCardPadding))

                        // Over-budget example
                        val name2 = "Eat Out"
                        val actual2 = 14600L
                        val limit2 = 12000.toBigDecimal()
                        Text(name2, style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.insights_spent_vs_budgeted, expenseMoney(actual2.toBigDecimal()), expenseMoney(limit2)))
                        val progress2 by animateFloatAsState((actual2 / limit2.toDouble()).toFloat().coerceIn(0f, 1f), label = "Budget progress")
                        LinearProgressIndicator(
                            progress = { progress2 },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = colors.error,
                            trackColor = colors.surfaceVariant,
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )
                        Text(
                            stringResource(R.string.insights_over_budget, expenseMoney((actual2.toBigDecimal() - limit2).abs())),
                            color = colors.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(bitmap, "reports_budget_dark.png")
    }

    private fun saveBitmap(bitmap: Bitmap, filename: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val outputDir = context.getExternalFilesDir(null)
        val file = File(outputDir, filename)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        Log.i("BudgetScreenshotTest", "Screenshot saved to: ${file.absolutePath}")
    }
}
