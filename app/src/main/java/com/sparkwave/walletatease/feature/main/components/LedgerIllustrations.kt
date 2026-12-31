package com.sparkwave.walletatease.feature.main.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme

/*
 * Small Canvas illustrations for the Switch Ledger sheet. Every shape is drawn on a unit grid
 * (0..1 of the shorter side) so the art stays crisp at 40 dp (header badge) and 72-100 dp (cards).
 * Colours come only from MaterialTheme.colorScheme, so the art follows the palette and dark mode.
 */

/** Header badge: a closed ledger book with a bookmark ribbon on a primaryContainer disc. */
@Composable
internal fun LedgerBadgeArt(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val disc = colors.primaryContainer
    val book = colors.primary
    val page = colors.onPrimary
    val ribbon = colors.tertiary
    Canvas(modifier) {
        val u = size.minDimension
        val o = origin(u)
        drawCircle(disc, radius = u / 2f, center = center)
        // Book cover
        roundRect(book, o, 0.30f, 0.24f, 0.40f, 0.52f, 0.07f, u)
        // Spine line and page edge
        roundRect(page, o, 0.36f, 0.24f, 0.035f, 0.52f, 0.0f, u)
        roundRect(page, o, 0.45f, 0.36f, 0.19f, 0.045f, 0.02f, u)
        roundRect(page, o, 0.45f, 0.46f, 0.14f, 0.045f, 0.02f, u)
        // Bookmark ribbon hanging from the top edge
        val r = Path().apply {
            moveTo(o.x + 0.56f * u, o.y + 0.22f * u)
            lineTo(o.x + 0.65f * u, o.y + 0.22f * u)
            lineTo(o.x + 0.65f * u, o.y + 0.84f * u)
            lineTo(o.x + 0.605f * u, o.y + 0.78f * u)
            lineTo(o.x + 0.56f * u, o.y + 0.84f * u)
            close()
        }
        drawPath(r, ribbon)
    }
}

/** Shared ledger education art: two people linked to one shared book. */
@Composable
internal fun SharedLedgerArt(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val disc = colors.secondaryContainer
    val left = colors.primary
    val right = colors.tertiary
    val book = colors.secondary
    val page = colors.onSecondary
    Canvas(modifier) {
        val u = size.minDimension
        val o = origin(u)
        drawCircle(disc, radius = u / 2f, center = center)
        // Link lines from each person to the book
        val link = 0.035f * u
        drawLine(left, at(o, u, 0.30f, 0.50f), at(o, u, 0.44f, 0.62f), strokeWidth = link, cap = StrokeCap.Round)
        drawLine(right, at(o, u, 0.70f, 0.50f), at(o, u, 0.56f, 0.62f), strokeWidth = link, cap = StrokeCap.Round)
        person(left, o, u, cx = 0.28f, top = 0.20f)
        person(right, o, u, cx = 0.72f, top = 0.20f)
        // Shared open book at the bottom centre
        roundRect(book, o, 0.34f, 0.58f, 0.32f, 0.22f, 0.05f, u)
        roundRect(page, o, 0.495f, 0.60f, 0.012f, 0.18f, 0.0f, u)
        roundRect(page, o, 0.38f, 0.65f, 0.09f, 0.03f, 0.015f, u)
        roundRect(page, o, 0.53f, 0.65f, 0.09f, 0.03f, 0.015f, u)
        roundRect(page, o, 0.38f, 0.71f, 0.07f, 0.03f, 0.015f, u)
        roundRect(page, o, 0.53f, 0.71f, 0.07f, 0.03f, 0.015f, u)
    }
}

/** Trip education art: a suitcase with a map pin above and split coins beside it. */
@Composable
internal fun TripLedgerArt(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val disc = colors.tertiaryContainer
    val case = colors.primary
    val strap = colors.onPrimary
    val pin = colors.tertiary
    val coin = colors.secondary
    Canvas(modifier) {
        val u = size.minDimension
        val o = origin(u)
        drawCircle(disc, radius = u / 2f, center = center)
        // Suitcase handle, body and straps
        drawRoundRect(
            color = case,
            topLeft = at(o, u, 0.32f, 0.36f),
            size = Size(0.14f * u, 0.10f * u),
            cornerRadius = CornerRadius(0.04f * u),
            style = Stroke(width = 0.035f * u)
        )
        roundRect(case, o, 0.20f, 0.44f, 0.38f, 0.32f, 0.07f, u)
        roundRect(strap, o, 0.28f, 0.44f, 0.03f, 0.32f, 0.0f, u)
        roundRect(strap, o, 0.47f, 0.44f, 0.03f, 0.32f, 0.0f, u)
        // Map pin, top right
        val pinCenter = at(o, u, 0.68f, 0.30f)
        val pinRadius = 0.10f * u
        val tip = Path().apply {
            moveTo(pinCenter.x - pinRadius * 0.82f, pinCenter.y + pinRadius * 0.55f)
            lineTo(pinCenter.x, pinCenter.y + pinRadius * 2.0f)
            lineTo(pinCenter.x + pinRadius * 0.82f, pinCenter.y + pinRadius * 0.55f)
            close()
        }
        drawPath(tip, pin)
        drawCircle(pin, radius = pinRadius, center = pinCenter)
        drawCircle(disc, radius = pinRadius * 0.42f, center = pinCenter)
        // Two split coins, bottom right
        drawCircle(coin, radius = 0.075f * u, center = at(o, u, 0.68f, 0.70f))
        drawCircle(disc, radius = 0.085f * u, center = at(o, u, 0.76f, 0.62f))
        drawCircle(coin, radius = 0.075f * u, center = at(o, u, 0.76f, 0.62f))
        drawCircle(disc, radius = 0.03f * u, center = at(o, u, 0.76f, 0.62f))
    }
}

/** Top-left of the centred unit square inside the canvas. */
private fun DrawScope.origin(u: Float): Offset =
    Offset((size.width - u) / 2f, (size.height - u) / 2f)

private fun at(o: Offset, u: Float, x: Float, y: Float): Offset = Offset(o.x + x * u, o.y + y * u)

private fun DrawScope.roundRect(
    color: Color, o: Offset, x: Float, y: Float, w: Float, h: Float, radius: Float, u: Float
) {
    drawRoundRect(
        color = color,
        topLeft = at(o, u, x, y),
        size = Size(w * u, h * u),
        cornerRadius = CornerRadius(radius * u)
    )
}

/** A simple avatar: round head over rounded shoulders. */
private fun DrawScope.person(color: Color, o: Offset, u: Float, cx: Float, top: Float) {
    drawCircle(color, radius = 0.08f * u, center = at(o, u, cx, top + 0.08f))
    roundRect(color, o, cx - 0.12f, top + 0.19f, 0.24f, 0.13f, 0.065f, u)
}

@Composable
private fun LedgerIllustrationsRow() {
    Surface {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            LedgerBadgeArt(Modifier.size(40.dp))
            SharedLedgerArt(Modifier.size(72.dp))
            TripLedgerArt(Modifier.size(72.dp))
        }
    }
}

@Preview(showBackground = true, name = "Ledger illustrations light")
@Composable
private fun LedgerIllustrationsLightPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = false) { LedgerIllustrationsRow() }
}

@Preview(showBackground = true, name = "Ledger illustrations dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LedgerIllustrationsDarkPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald, dark = true) { LedgerIllustrationsRow() }
}
