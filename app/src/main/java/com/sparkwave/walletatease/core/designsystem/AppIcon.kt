package com.sparkwave.walletatease.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * SVG path cache for icon glyphs.
 * Some glyphs use path data from Lucide (ISC); see THIRD_PARTY_NOTICES.md
 */
private val pathCache = mutableMapOf<String, Path>()

private fun parsePath(d: String): Path =
    pathCache.getOrPut(d) { PathParser().parsePathString(d).toPath() }

internal enum class AppGlyph {
    Overview, History, Reports, More, Add, Previous, Next, Options, Inflow, Outflow, Calendar, Settings, Alerts, Budget,
    Lock, Fingerprint, SignOut, Backup, Restore, Export, Currency, Category, Location,
    Utilities, Electric, Gas, Internet, Mobile, Water, Trash, Eye, Edit, Person, Grid, Drag, Check, Close, Search, Cloud, Refresh,
    Delete, Send, People, Suitcase, Repeat, Info
}

@Composable
internal fun AppIcon(glyph: AppGlyph, modifier: Modifier = Modifier, description: String? = null) {
    val color = LocalContentColor.current
    val iconModifier = if (description == null) modifier else modifier.semantics { contentDescription = description }
    Canvas(iconModifier.size(24.dp)) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(width = 1.8f)
            val pathStroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(color, Offset(x1, y1), Offset(x2, y2), 1.8f, StrokeCap.Round)
            fun dot(x: Float, y: Float, radius: Float = 1.25f) =
                drawCircle(color, radius, Offset(x, y))
            when (glyph) {
                AppGlyph.Overview -> {
                    drawRoundRect(color, Offset(3f, 5f), Size(18f, 14f), CornerRadius(2.5f), style = stroke)
                    line(14f, 10f, 21f, 10f)
                    line(14f, 14f, 21f, 14f)
                    line(14f, 10f, 14f, 14f)
                    dot(17f, 12f, 0.75f)
                }
                AppGlyph.Settings -> {
                    drawCircle(color, 7f, Offset(12f, 12f), style = stroke)
                    drawCircle(color, 2.6f, Offset(12f, 12f), style = stroke)
                    line(12f, 2f, 12f, 5f); line(12f, 19f, 12f, 22f)
                    line(2f, 12f, 5f, 12f); line(19f, 12f, 22f, 12f)
                    line(5f, 5f, 7f, 7f); line(17f, 17f, 19f, 19f)
                    line(17f, 7f, 19f, 5f); line(5f, 19f, 7f, 17f)
                }
                AppGlyph.Alerts -> {
                    drawRoundRect(color, Offset(6f, 5f), Size(12f, 12f), CornerRadius(4f), style = stroke)
                    line(4f, 17f, 20f, 17f); line(10f, 20f, 14f, 20f)
                }
                AppGlyph.Calendar -> {
                    drawRoundRect(color, Offset(3f, 5f), Size(18f, 16f), CornerRadius(2.5f), style = stroke)
                    line(3f, 10f, 21f, 10f)
                    line(8f, 3f, 8f, 7f)
                    line(16f, 3f, 16f, 7f)
                }
                AppGlyph.History -> {
                    drawRoundRect(color, Offset(4f, 3f), Size(16f, 18f), CornerRadius(3f), style = stroke)
                    for (y in listOf(8f, 12f, 16f)) line(8f, y, 16f, y)
                }
                AppGlyph.Reports -> {
                    line(3f, 20f, 21f, 20f)
                    line(6f, 10f, 6f, 16f)
                    line(12f, 6f, 12f, 16f)
                    line(18f, 3f, 18f, 16f)
                }
                AppGlyph.More -> {
                    dot(5f, 12f)
                    dot(12f, 12f)
                    dot(19f, 12f)
                }
                AppGlyph.Add -> {
                    line(5f, 12f, 19f, 12f)
                    line(12f, 5f, 12f, 19f)
                }
                AppGlyph.Previous -> {
                    line(14.5f, 6f, 8.5f, 12f)
                    line(8.5f, 12f, 14.5f, 18f)
                }
                AppGlyph.Next -> {
                    line(9.5f, 6f, 15.5f, 12f)
                    line(15.5f, 12f, 9.5f, 18f)
                }
                AppGlyph.Options -> {
                    dot(12f, 5f)
                    dot(12f, 12f)
                    dot(12f, 19f)
                }
                AppGlyph.Inflow -> {
                    line(17f, 7f, 7f, 17f)
                    line(7f, 17f, 14f, 17f)
                    line(7f, 17f, 7f, 10f)
                }
                AppGlyph.Outflow -> {
                    line(7f, 17f, 17f, 7f)
                    line(17f, 7f, 10f, 7f)
                    line(17f, 7f, 17f, 14f)
                }
                AppGlyph.Budget -> {
                    drawRoundRect(color, Offset(4f, 7f), Size(16f, 12f), CornerRadius(2.5f), style = stroke)
                    line(4f, 11f, 20f, 11f)
                    drawCircle(color, 2f, Offset(14f, 15f), style = stroke)
                    dot(14f, 15f, 0.6f)
                }
                AppGlyph.Lock -> {
                    drawPath(parsePath("M6 11h12a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2z"), color, style = pathStroke)
                    drawPath(parsePath("M8 11V7a4 4 0 0 1 8 0v4"), color, style = pathStroke)
                    drawPath(parsePath("M12 15v2"), color, style = pathStroke)
                }
                AppGlyph.Fingerprint -> {
                    drawPath(parsePath("M2 12C2 6.5 6.5 2 12 2a10 10 0 0 1 8 4"), color, style = pathStroke)
                    drawPath(parsePath("M5 19.5C5.5 18 6 15 6 12c0-.7.12-1.37.34-2"), color, style = pathStroke)
                    drawPath(parsePath("M17.29 21.02c.12-.6.43-2.3.5-3.02"), color, style = pathStroke)
                    drawPath(parsePath("M12 10a2 2 0 0 0-2 2c0 1.02-.1 2.51-.26 4"), color, style = pathStroke)
                    drawPath(parsePath("M8.65 22c.21-.66.45-1.32.57-2"), color, style = pathStroke)
                    drawPath(parsePath("M14 13.12c0 2.38 0 6.38-1 8.88"), color, style = pathStroke)
                    drawPath(parsePath("M2 16h.01"), color, style = pathStroke)
                    drawPath(parsePath("M21.8 16c.2-2 .131-5.354 0-6"), color, style = pathStroke)
                    drawPath(parsePath("M9 6.8a6 6 0 0 1 9 5.2c0 .47 0 1.17-.02 2"), color, style = pathStroke)
                }
                AppGlyph.SignOut -> {
                    drawRoundRect(color, Offset(3f, 6f), Size(11f, 12f), CornerRadius(2f), style = stroke)
                    line(10f, 12f, 21f, 12f)
                    line(17f, 8f, 21f, 12f)
                    line(17f, 16f, 21f, 12f)
                }
                AppGlyph.Backup -> {
                    drawPath(parsePath("M12 13v8"), color, style = pathStroke)
                    drawPath(parsePath("M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242"), color, style = pathStroke)
                    drawPath(parsePath("M8 17l4-4 4 4"), color, style = pathStroke)
                }
                AppGlyph.Restore -> {
                    drawPath(parsePath("M12 13v8l-4-4"), color, style = pathStroke)
                    drawPath(parsePath("M12 21l4-4"), color, style = pathStroke)
                    drawPath(parsePath("M4.393 15.269A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.207 8.415"), color, style = pathStroke)
                }
                AppGlyph.Export -> {
                    drawRoundRect(color, Offset(4f, 6f), Size(11f, 14f), CornerRadius(2f), style = stroke)
                    line(15f, 12f, 21f, 12f)
                    line(17f, 8f, 21f, 12f)
                    line(17f, 16f, 21f, 12f)
                    line(9f, 11f, 9f, 15f)
                }
                AppGlyph.Currency -> {
                    drawRoundRect(color, Offset(2f, 6f), Size(20f, 12f), CornerRadius(2f), style = pathStroke)
                    drawCircle(color, 2.5f, Offset(12f, 12f), style = pathStroke)
                    dot(6f, 12f, 1f)
                    dot(18f, 12f, 1f)
                }
                AppGlyph.Category -> {
                    drawRoundRect(color, Offset(4f, 5f), Size(10f, 14f), CornerRadius(2f), style = stroke)
                    line(14f, 9f, 20f, 7f)
                    line(14f, 19f, 20f, 17f)
                    line(20f, 7f, 20f, 17f)
                }
                AppGlyph.Location -> {
                    drawPath(parsePath("M20 10c0 4.993-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 20.193 4 14.993 4 10a8 8 0 0 1 16 0"), color, style = pathStroke)
                    drawCircle(color, 3f, Offset(12f, 10f), style = pathStroke)
                }
                AppGlyph.Utilities -> {
                    drawPath(parsePath("M12 22v-5"), color, style = pathStroke)
                    drawPath(parsePath("M9 8V2"), color, style = pathStroke)
                    drawPath(parsePath("M15 8V2"), color, style = pathStroke)
                    drawPath(parsePath("M18 8v5a4 4 0 0 1-4 4h-4a4 4 0 0 1-4-4V8Z"), color, style = pathStroke)
                }
                AppGlyph.Electric -> {
                    line(13f, 3f, 7f, 12f)
                    line(7f, 12f, 11f, 12f)
                    line(11f, 12f, 11f, 21f)
                    line(11f, 21f, 17f, 12f)
                    line(17f, 12f, 13f, 12f)
                    line(13f, 12f, 13f, 3f)
                }
                AppGlyph.Gas -> {
                    drawPath(parsePath("M8.5 14.5A2.5 2.5 0 0 0 11 12c0-1.38-.5-2-1-3-1.072-2.143-.224-4.054 2-6 .5 2.5 2 4.9 4 6.5 2 1.6 3 3.5 3 5.5a7 7 0 1 1-14 0c0-1.153.433-2.294 1-3a2.5 2.5 0 0 0 2.5 2.5z"), color, style = pathStroke)
                }
                AppGlyph.Internet -> {
                    drawCircle(color, 9f, Offset(12f, 12f), style = stroke)
                    drawArc(color, 90f, 180f, false, Offset(7.5f, 7.5f), Size(9f, 9f), style = stroke)
                    drawArc(color, -90f, 180f, false, Offset(7.5f, 7.5f), Size(9f, 9f), style = stroke)
                    line(12f, 3f, 12f, 21f)
                    line(3f, 12f, 21f, 12f)
                }
                AppGlyph.Mobile -> {
                    drawRoundRect(color, Offset(7f, 3f), Size(10f, 18f), CornerRadius(2.5f), style = stroke)
                    line(10f, 18f, 14f, 18f)
                    line(7f, 6f, 17f, 6f)
                }
                AppGlyph.Water -> {
                    drawPath(parsePath("M12 22a7 7 0 0 0 7-7c0-2-1-3.9-3-5.5s-3.5-4-4-6.5c-.5 2.5-2 4.9-4 6.5C6 11.1 5 13 5 15a7 7 0 0 0 7 7z"), color, style = pathStroke)
                }
                AppGlyph.Trash -> {
                    line(5f, 7f, 19f, 7f)
                    line(9f, 3f, 15f, 3f)
                    drawRoundRect(color, Offset(7f, 7f), Size(10f, 13f), CornerRadius(1.5f), style = stroke)
                    line(10f, 10f, 10f, 17f)
                    line(14f, 10f, 14f, 17f)
                }
                AppGlyph.Eye -> {
                    drawPath(parsePath("M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0"), color, style = pathStroke)
                    drawCircle(color, 3f, Offset(12f, 12f), style = stroke)
                }
                AppGlyph.Edit -> {
                    drawPath(parsePath("M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z"), color, style = pathStroke)
                    drawPath(parsePath("M15 5l4 4"), color, style = pathStroke)
                }
                AppGlyph.Person -> {
                    drawPath(parsePath("M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2"), color, style = pathStroke)
                    drawCircle(color, 4f, Offset(12f, 7f), style = stroke)
                }
                AppGlyph.People -> {
                    // Two people side by side: a ledger shared with others.
                    drawCircle(color, 3.2f, Offset(9f, 8f), style = stroke)
                    drawPath(parsePath("M3 20v-1.5a4 4 0 0 1 4-4h4a4 4 0 0 1 4 4V20"), color, style = pathStroke)
                    drawPath(parsePath("M15.5 4.9a3.2 3.2 0 0 1 0 6.2"), color, style = pathStroke)
                    drawPath(parsePath("M18 14.6a4 4 0 0 1 3 3.9V20"), color, style = pathStroke)
                }
                AppGlyph.Repeat -> {
                    // Two arrows chasing each other round a loop: something that repeats on a schedule.
                    drawPath(parsePath("M17 2l4 4-4 4"), color, style = pathStroke)
                    drawPath(parsePath("M3 11v-1a4 4 0 0 1 4-4h14"), color, style = pathStroke)
                    drawPath(parsePath("M7 22l-4-4 4-4"), color, style = pathStroke)
                    drawPath(parsePath("M21 13v1a4 4 0 0 1-4 4H3"), color, style = pathStroke)
                }
                AppGlyph.Info -> {
                    // Circled "i": more information about something.
                    drawCircle(color, 9f, Offset(12f, 12f), style = stroke)
                    line(12f, 11f, 12f, 16.5f)
                    dot(12f, 7.75f, 1.1f)
                }
                AppGlyph.Suitcase -> {
                    // Travel suitcase: a trip ledger.
                    drawRoundRect(color, Offset(3f, 7f), Size(18f, 13f), CornerRadius(2.5f), style = stroke)
                    drawPath(parsePath("M9 7V5.5A1.5 1.5 0 0 1 10.5 4h3A1.5 1.5 0 0 1 15 5.5V7"), color, style = pathStroke)
                    line(8f, 7f, 8f, 20f)
                    line(16f, 7f, 16f, 20f)
                }
                AppGlyph.Grid -> {
                    drawRoundRect(color, Offset(4f, 4f), Size(7f, 7f), CornerRadius(1.5f), style = stroke)
                    drawRoundRect(color, Offset(13f, 4f), Size(7f, 7f), CornerRadius(1.5f), style = stroke)
                    drawRoundRect(color, Offset(4f, 13f), Size(7f, 7f), CornerRadius(1.5f), style = stroke)
                    drawRoundRect(color, Offset(13f, 13f), Size(7f, 7f), CornerRadius(1.5f), style = stroke)
                }
                AppGlyph.Drag -> {
                    line(6f, 8f, 18f, 8f)
                    line(6f, 12f, 18f, 12f)
                    line(6f, 16f, 18f, 16f)
                }
                AppGlyph.Check -> {
                    drawPath(parsePath("M20 6L9 17l-5-5"), color, style = pathStroke)
                }
                AppGlyph.Close -> {
                    line(6f, 6f, 18f, 18f)
                    line(18f, 6f, 6f, 18f)
                }
                AppGlyph.Search -> {
                    drawCircle(color, 7f, Offset(10f, 10f), style = stroke)
                    line(15f, 15f, 20f, 20f)
                }
                AppGlyph.Cloud -> {
                    drawPath(parsePath("M18 10h-1.26A8 8 0 1 0 9 20h9a5 5 0 0 0 0-10z"), color, style = pathStroke)
                }
                AppGlyph.Refresh -> {
                    drawPath(parsePath("M21 2v6h-6"), color, style = pathStroke)
                    drawPath(parsePath("M3 12a9 9 0 0 1 15-6.7L21 8"), color, style = pathStroke)
                    drawPath(parsePath("M3 22v-6h6"), color, style = pathStroke)
                    drawPath(parsePath("M21 12a9 9 0 0 1-15 6.7L3 16"), color, style = pathStroke)
                }
                AppGlyph.Delete -> {
                    // Trash icon
                    line(5f, 7f, 19f, 7f)
                    line(9f, 3f, 15f, 3f)
                    drawRoundRect(color, Offset(7f, 7f), Size(10f, 13f), CornerRadius(1.5f), style = stroke)
                    line(10f, 10f, 10f, 17f)
                    line(14f, 10f, 14f, 17f)
                }
                AppGlyph.Send -> {
                    // Paper plane / Send icon
                    drawPath(parsePath("M10 14L21 3"), color, style = pathStroke)
                    drawPath(parsePath("M21 3L14.5 21a.55.55 0 0 1-1 0L10 14l-7-3.5a.55.55 0 0 1 0-1Z"), color, style = pathStroke)
                }
            }
        }
    }
}

@Preview
@Composable
private fun AppIconPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppGlyph.entries.chunked(7).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { glyph -> AppIcon(glyph, description = glyph.name) }
                    }
                }
            }
        }
    }
}
