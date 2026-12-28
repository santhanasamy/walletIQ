package com.app.walletiq.feature.main.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import kotlin.math.min

/*
 * Small Canvas illustrations for the Switch Ledger sheet. Every shape is drawn on a unit grid
 * (0..1 of the shorter side) so the art stays crisp at 40 dp (header badge) and 72 dp (cards).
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

/**
 * Hero art for the Trip page of the ledger-type info pager: a traveler in a wide sun hat reads
 * an open map while standing on a vintage suitcase, with a dashed flight path, map pins and a
 * plane looping around them. Flat vector style.
 *
 * Everything is drawn in a 360 x 300 design box that is scaled uniformly (aspect kept) and
 * centred in the canvas; the sky and corner clouds fill the whole canvas. The figure keeps its
 * own colours in both themes; only the sky, clouds and flight path dim in dark mode.
 */
@Composable
internal fun TripTravelIllustration(modifier: Modifier = Modifier) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val sky = if (isDark) TripArtSkyDark else TripArtSkyLight
    val cloud = if (isDark) Color(0xFF6F8296) else Color.White
    val route = if (isDark) Color.White.copy(alpha = 0.55f) else Color.White
    Canvas(modifier.clip(RoundedCornerShape(24.dp))) {
        drawRect(Brush.verticalGradient(sky))
        val s = min(size.width / TRIP_ART_W, size.height / TRIP_ART_H)
        val left = (size.width - TRIP_ART_W * s) / 2f
        val top = (size.height - TRIP_ART_H * s) / 2f
        // Visible design-space edges, so corner clouds sit in the real corners of a wide canvas.
        val visLeft = -left / s
        val visRight = (size.width - left) / s
        withTransform({
            translate(left, top)
            scale(s, s, pivot = Offset.Zero)
        }) {
            tripCloud(cloud, visLeft + 46f, 34f, 1.0f)
            tripCloud(cloud, visRight - 52f, 26f, 1.15f)
            tripCloud(cloud, visLeft + 40f, 262f, 0.85f)
            tripCloud(cloud, visRight - 44f, 248f, 0.9f)
            tripFlightPath(route)
            tripPin(TripArtBerry, 96f, 44f)
            tripPin(TripArtSlate, 302f, 92f)
            tripPin(TripArtMustard, 52f, 150f)
            tripPlane(if (isDark) Color(0xFFDCE3EA) else Color.White, 312f, 196f)
            tripSuitcase()
            tripTraveler()
        }
    }
}

private const val TRIP_ART_W = 360f
private const val TRIP_ART_H = 300f

private val TripArtSkyLight = listOf(Color(0xFF9CC0E2), Color(0xFFD5E6F3))
private val TripArtSkyDark = listOf(Color(0xFF1C2B3C), Color(0xFF2E445A))
private val TripArtBerry = Color(0xFFB03A58)
private val TripArtBerryDark = Color(0xFF8C2C45)
private val TripArtSlate = Color(0xFF6F96BC)
private val TripArtMustard = Color(0xFFE2B33F)
private val TripArtSkin = Color(0xFFF1C49B)

private fun polygon(vararg pts: Float): Path = Path().apply {
    moveTo(pts[0], pts[1])
    var i = 2
    while (i < pts.size) {
        lineTo(pts[i], pts[i + 1])
        i += 2
    }
    close()
}

/** A flat cloud: three overlapping puffs on a rounded base. */
private fun DrawScope.tripCloud(color: Color, cx: Float, cy: Float, k: Float) {
    drawRoundRect(color, Offset(cx - 26f * k, cy - 2f * k), Size(52f * k, 12f * k), CornerRadius(6f * k))
    drawCircle(color, 9f * k, Offset(cx - 12f * k, cy))
    drawCircle(color, 13f * k, Offset(cx + 2f * k, cy - 3f * k))
    drawCircle(color, 8f * k, Offset(cx + 16f * k, cy + 1f * k))
}

/** Dashed route looping from the plane, over the traveler, down the left and back in. */
private fun DrawScope.tripFlightPath(color: Color) {
    val route = Path().apply {
        moveTo(300f, 170f)
        cubicTo(318f, 118f, 316f, 60f, 270f, 34f)
        cubicTo(220f, 6f, 140f, 6f, 92f, 34f)
        cubicTo(44f, 62f, 36f, 140f, 60f, 190f)
        cubicTo(72f, 214f, 92f, 222f, 112f, 220f)
    }
    drawPath(
        route,
        color,
        style = Stroke(
            width = 2.6f,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 6f), 0f)
        )
    )
    // Arrowhead at the end of the route, pointing along its last tangent (to the right).
    drawPath(polygon(122f, 219f, 110f, 213f, 111f, 226f), color)
}

/** Teardrop map pin whose tip touches (tx, ty). */
private fun DrawScope.tripPin(color: Color, tx: Float, ty: Float, r: Float = 10f) {
    val cy = ty - 2.3f * r
    val pin = Path().apply {
        moveTo(tx, ty)
        cubicTo(tx - 0.35f * r, ty - 0.7f * r, tx - r, cy + 0.85f * r, tx - r, cy)
        cubicTo(tx - r, cy - 0.56f * r, tx - 0.56f * r, cy - r, tx, cy - r)
        cubicTo(tx + 0.56f * r, cy - r, tx + r, cy - 0.56f * r, tx + r, cy)
        cubicTo(tx + r, cy + 0.85f * r, tx + 0.35f * r, ty - 0.7f * r, tx, ty)
        close()
    }
    drawPath(pin, color)
    drawCircle(Color.White, 0.42f * r, Offset(tx, cy))
}

/** Top-down airliner, nose up, centred on (cx, cy). */
private fun DrawScope.tripPlane(color: Color, cx: Float, cy: Float) {
    val shade = Color(0xFFDDE5EC)
    // Main wings (swept back) and tail wings.
    drawPath(polygon(cx - 3f, cy - 6f, cx - 30f, cy + 8f, cx - 30f, cy + 13f, cx - 3f, cy + 6f), color)
    drawPath(polygon(cx + 3f, cy - 6f, cx + 30f, cy + 8f, cx + 30f, cy + 13f, cx + 3f, cy + 6f), shade)
    drawPath(polygon(cx - 2f, cy + 18f, cx - 12f, cy + 25f, cx - 12f, cy + 28f, cx - 2f, cy + 25f), color)
    drawPath(polygon(cx + 2f, cy + 18f, cx + 12f, cy + 25f, cx + 12f, cy + 28f, cx + 2f, cy + 25f), shade)
    // Fuselage with a rounded nose.
    drawRoundRect(color, Offset(cx - 4.5f, cy - 26f), Size(9f, 56f), CornerRadius(4.5f, 8f))
    drawRoundRect(shade, Offset(cx - 2f, cy - 20f), Size(4f, 5f), CornerRadius(2f))
}

/** Vintage suitcase the traveler stands on: body, inner panel, two straps, corner caps, handle. */
private fun DrawScope.tripSuitcase() {
    val x = 100f
    val y = 242f
    val w = 160f
    val h = 48f
    val edge = Color(0xFF5A3823)
    val panel = Color(0xFF85603F)
    val cap = Color(0xFF3A2416)
    // Handle on the lid, left of the traveler's feet.
    drawRoundRect(cap, Offset(114f, y - 9f), Size(24f, 12f), CornerRadius(5f), style = Stroke(4f))
    val body = Path().apply { addRoundRect(RoundRect(x, y, x + w, y + h, CornerRadius(7f))) }
    drawPath(body, edge)
    drawRoundRect(panel, Offset(x + 5f, y + 5f), Size(w - 10f, h - 10f), CornerRadius(4f))
    clipPath(body) {
        listOf(Offset(x, y), Offset(x + w, y), Offset(x, y + h), Offset(x + w, y + h)).forEach {
            drawCircle(cap, 13f, it)
        }
    }
    // Mustard straps with small buckles.
    listOf(x + 30f, x + w - 39f).forEach { sxp ->
        drawRect(TripArtMustard, Offset(sxp, y), Size(9f, h))
        drawRoundRect(Color(0xFFB8892A), Offset(sxp - 1.5f, y + 14f), Size(12f, 9f), CornerRadius(2f), style = Stroke(2f))
    }
}

/** The traveler: legs, shoes, striped shirt, vest, arms, hat, open map and hands. */
private fun DrawScope.tripTraveler() {
    val shirt = Color(0xFFF5F7FA)
    val stripe = Color(0xFF7FA7D1)
    val vest = Color(0xFF6A3E21)
    val shoe = Color(0xFF94B8DC)
    val straw = Color(0xFFEBC27A)
    val strawShade = Color(0xFFD6A55A)
    val mapDark = Color(0xFF3E8E8C)
    val mapLight = Color(0xFF93D5CD)

    // Trousers: hip block and two slightly tapered legs, with rolled cuffs and bare ankles.
    drawRoundRect(TripArtBerry, Offset(157f, 168f), Size(46f, 22f), CornerRadius(5f))
    drawPath(polygon(157f, 180f, 180f, 180f, 178.5f, 226f, 160f, 226f), TripArtBerry)
    drawPath(polygon(180f, 180f, 203f, 180f, 200f, 226f, 181.5f, 226f), TripArtBerry)
    drawLine(TripArtBerryDark, Offset(180f, 186f), Offset(180f, 226f), strokeWidth = 1.5f)
    drawRect(TripArtSkin, Offset(163f, 226f), Size(12f, 6f))
    drawRect(TripArtSkin, Offset(185f, 226f), Size(12f, 6f))
    drawRoundRect(TripArtBerryDark, Offset(158.5f, 220f), Size(21.5f, 8f), CornerRadius(2f))
    drawRoundRect(TripArtBerryDark, Offset(180.5f, 220f), Size(21.5f, 8f), CornerRadius(2f))

    // Sneakers on the suitcase lid, toes pointing outward.
    val leftShoe = Path().apply {
        moveTo(178f, 230f); lineTo(178f, 242f); lineTo(144f, 242f)
        cubicTo(142f, 234f, 150f, 232f, 161f, 230f); close()
    }
    val rightShoe = Path().apply {
        moveTo(182f, 230f); lineTo(182f, 242f); lineTo(216f, 242f)
        cubicTo(218f, 234f, 210f, 232f, 199f, 230f); close()
    }
    drawPath(leftShoe, shoe)
    drawPath(rightShoe, shoe)
    drawRect(Color.White, Offset(144f, 238.5f), Size(34f, 3.5f))
    drawRect(Color.White, Offset(182f, 238.5f), Size(34f, 3.5f))
    drawLine(Color.White, Offset(163f, 233.5f), Offset(171f, 233.5f), strokeWidth = 1.4f)
    drawLine(Color.White, Offset(189f, 233.5f), Offset(197f, 233.5f), strokeWidth = 1.4f)

    // Arms: skin from shoulder to elbow and up to the map edge, with short white sleeves.
    val armStroke = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val leftArm = Path().apply { moveTo(160f, 126f); lineTo(134f, 150f); lineTo(124f, 104f) }
    val rightArm = Path().apply { moveTo(200f, 126f); lineTo(226f, 150f); lineTo(236f, 104f) }
    drawPath(leftArm, TripArtSkin, style = armStroke)
    drawPath(rightArm, TripArtSkin, style = armStroke)
    drawLine(shirt, Offset(160f, 124f), Offset(147f, 137f), strokeWidth = 15f, cap = StrokeCap.Round)
    drawLine(shirt, Offset(200f, 124f), Offset(213f, 137f), strokeWidth = 15f, cap = StrokeCap.Round)

    // Striped shirt (clipped so the stripes follow the torso), then the open brown vest.
    val torso = Path().apply { addRoundRect(RoundRect(156f, 112f, 204f, 174f, CornerRadius(8f))) }
    drawPath(torso, shirt)
    clipPath(torso) {
        for (i in 0 until 5) drawRect(stripe, Offset(150f, 130f + i * 9f), Size(60f, 4.5f))
    }
    drawPath(polygon(149f, 116f, 166f, 116f, 170f, 176f, 151f, 178f), vest)
    drawPath(polygon(194f, 116f, 211f, 116f, 209f, 178f, 190f, 176f), vest)
    drawLine(Color(0xFF52301A), Offset(157f, 140f), Offset(165f, 140f), strokeWidth = 2f, cap = StrokeCap.Round)

    // Wide straw sun hat behind the map: brim ellipse, domed crown and a berry band.
    drawOval(strawShade, Offset(120f, 48f), Size(120f, 28f))
    drawOval(straw, Offset(122f, 47f), Size(116f, 25f))
    val crown = Path().apply {
        moveTo(153f, 62f)
        cubicTo(152f, 36f, 164f, 26f, 180f, 26f)
        cubicTo(196f, 26f, 208f, 36f, 207f, 62f)
        close()
    }
    drawPath(crown, strawShade)
    drawRect(TripArtBerry, Offset(153f, 51f), Size(54f, 7f))

    // Open folded map in front of the face: white border, three angled panels, fold lines.
    val outline = polygon(116f, 70f, 156f, 61f, 204f, 61f, 244f, 70f, 242f, 128f, 204f, 120f, 156f, 120f, 118f, 128f)
    drawPath(outline, Color.White)
    drawPath(outline, Color.White, style = Stroke(width = 6f, join = StrokeJoin.Round))
    drawPath(polygon(119f, 72f, 156f, 64f, 156f, 117f, 121f, 125f), mapDark)
    drawPath(polygon(158f, 64f, 202f, 64f, 202f, 117f, 158f, 117f), mapLight)
    drawPath(polygon(204f, 64f, 241f, 72f, 239f, 125f, 204f, 117f), mapDark)
    // A little route drawn on the map.
    drawPath(
        Path().apply { moveTo(132f, 108f); cubicTo(150f, 84f, 172f, 108f, 186f, 86f); cubicTo(196f, 72f, 214f, 92f, 226f, 80f) },
        Color.White.copy(alpha = 0.8f),
        style = Stroke(width = 1.8f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f))
    )
    drawCircle(TripArtBerry, 3.2f, Offset(226f, 80f))

    // Hands gripping the outer edges, thumbs over the front of the map.
    listOf(1f, -1f).forEach { side ->
        val hx = if (side > 0) 121f else 239f
        drawOval(TripArtSkin, Offset(hx - 7f, 93f), Size(14f, 19f))
        drawRoundRect(TripArtSkin, Offset(if (side > 0) hx else hx - 10f, 95f), Size(10f, 6f), CornerRadius(3f))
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

/** Compute relative luminance of a color (0 = black, 1 = white). */
private fun Color.luminance(): Float {
    return 0.299f * red + 0.587f * green + 0.114f * blue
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
    WalletIQTheme(palette = ExpensePalette.Emerald, dark = false) { LedgerIllustrationsRow() }
}

@Preview(showBackground = true, name = "Ledger illustrations dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LedgerIllustrationsDarkPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald, dark = true) { LedgerIllustrationsRow() }
}

@Preview(showBackground = true, name = "Trip travel illustration light", widthDp = 360, heightDp = 240)
@Composable
private fun TripTravelIllustrationLightPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald, dark = false) {
        Surface {
            TripTravelIllustration(Modifier.size(360.dp, 240.dp))
        }
    }
}

@Preview(showBackground = true, name = "Trip travel illustration dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES, widthDp = 360, heightDp = 240)
@Composable
private fun TripTravelIllustrationDarkPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald, dark = true) {
        Surface {
            TripTravelIllustration(Modifier.size(360.dp, 240.dp))
        }
    }
}
