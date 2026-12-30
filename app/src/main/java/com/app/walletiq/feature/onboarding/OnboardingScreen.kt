package com.app.walletiq.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.AppIcon
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/** Which colours the onboarding uses; the layout is the Figma layout in both. */
internal enum class OnboardingStyle {
    /** The Figma prototype's own fixed light colours, per page. */
    Figma,

    /** The app's palette and dark mode. */
    AppTheme
}

/**
 * One-time onboarding shown after sign-in: Welcome, then the Personal, Shared and Trip ledger
 * types. Skip and Start both call [onFinish]. The sync note is text only (no Settings link or
 * Enable sync here). The status bar keeps the system's own icon style.
 */
@Composable
internal fun OnboardingScreen(onFinish: () -> Unit, style: OnboardingStyle = OnboardingStyle.Figma) {
    IllustratedPager(
        pages = OnboardingPage.entries,
        style = style,
        finishLabel = stringResource(R.string.onboarding_start),
        onFinish = onFinish,
        topAction = { colors ->
            TextButton(onClick = onFinish) {
                Text(
                    stringResource(R.string.onboarding_skip),
                    color = colors.skip,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    )
}

/**
 * Sync state for pages that need sync: an Enable sync button while off (disabled while
 * [inProgress], so a double tap cannot start sync twice), "Sync is on" after.
 */
internal class SyncAction(val enabled: Boolean, val onEnable: () -> Unit, val inProgress: Boolean = false)

/**
 * Full-screen illustrated pager in the Figma onboarding layout, shared by onboarding and the
 * ledger-type info screen: per-page background, rings and dots, illustration, title, summary,
 * bullets, and round Back / Next / finish buttons.
 *
 * [onBackAtStart] handles system back on the first page; null leaves it to the caller (the app
 * closes, as onboarding wants). [sync] adds the Enable sync button to pages that need sync, and
 * [onOpenSyncSettings] adds an "Open Settings › Online sync" link to their note.
 */
@Composable
internal fun IllustratedPager(
    pages: List<OnboardingPage>,
    style: OnboardingStyle,
    finishLabel: String,
    onFinish: () -> Unit,
    topAction: @Composable (OnboardingColors) -> Unit,
    initialPage: Int = 0,
    onBackAtStart: (() -> Unit)? = null,
    sync: SyncAction? = null,
    onOpenSyncSettings: (() -> Unit)? = null
) {
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val index = pagerState.currentPage
    val last = index == pages.lastIndex
    val colors = onboardingColors(pages[index], style)

    // System back walks the pages back; on the first page it is [onBackAtStart], if any.
    BackHandler(enabled = index > 0 || onBackAtStart != null) {
        if (index > 0) scope.launch { pagerState.animateScrollToPage(index - 1) } else onBackAtStart?.invoke()
    }

    val background by animateColorAsState(colors.background, label = "pagerBackground")

    CompositionLocalProvider(LocalContentColor provides colors.body) {
        Box(Modifier.fillMaxSize().background(background)) {
            // Rings and dots sit on the whole screen, at the Figma frame's positions.
            Crossfade(targetState = index, label = "pagerDecor") { page ->
                PageDecor(Modifier.fillMaxSize(), pages[page].decor, onboardingColors(pages[page], style))
            }
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Spacer(Modifier.weight(1f))
                    topAction(colors)
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().weight(1f),
                    verticalAlignment = Alignment.Top
                ) { page -> PageContent(pages[page], onboardingColors(pages[page], style), sync, onOpenSyncSettings) }

                Controls(
                    index = index,
                    count = pages.size,
                    last = last,
                    colors = colors,
                    finishLabel = finishLabel,
                    onBack = { scope.launch { pagerState.animateScrollToPage(index - 1) } },
                    onNext = { scope.launch { pagerState.animateScrollToPage(index + 1) } },
                    onFinish = onFinish
                )
            }
        }
    }
}

/** A dot from the Figma frame: top-left corner and diameter in frame units (428 wide). */
internal class Dot(val x: Float, val y: Float, val size: Float)

/**
 * The Figma "big_circular_lines" group: 24 concentric rings (stroke 1.5) around [center] in frame
 * units, each with a linear gradient from white to the ring colour, rotated by [angle] degrees.
 */
internal class Decor(val center: Offset, val radius: Float, val angle: Float, val dots: List<Dot>)

/** Figma prototype colours for one page (fills read from the Figma file). */
internal class FigmaColors(
    val background: Long,
    val title: Long,
    val skip: Long,
    val ring: Long,
    val ringOpacity: Float,
    val dots: List<Long>
)

internal enum class OnboardingPage(
    @DrawableRes val art: Int,
    @StringRes val title: Int,
    @StringRes val summary: Int,
    val bullets: List<Pair<Int, AppGlyph>>,
    val needsSync: Boolean,
    val decor: Decor,
    val figma: FigmaColors
) {
    // Figma frame "iPhone 13 Pro Max - 4".
    Welcome(
        art = R.drawable.onboarding_welcome,
        title = R.string.onboarding_welcome_title,
        summary = R.string.onboarding_welcome_summary,
        bullets = listOf(
            R.string.onboarding_welcome_bullet_1 to AppGlyph.Add,
            R.string.onboarding_welcome_bullet_2 to AppGlyph.Budget,
            R.string.onboarding_welcome_bullet_3 to AppGlyph.Reports
        ),
        needsSync = false,
        decor = Decor(Offset(399f, 21f), 275f, 0f, listOf(Dot(78f, 120f, 32f), Dot(292f, 271f, 18f), Dot(78f, 458f, 29f))),
        figma = FigmaColors(0xFFF0EEFF, 0xFF120068, 0xFFBE2757, 0xFFFF23C1, 0.10f, listOf(0xFF6BB8FF, 0xFFFF5CA1, 0xFF1E9E9A))
    ),

    // Figma frame "iPhone 13 Pro Max - 6".
    Personal(
        art = R.drawable.onboarding_personal,
        title = R.string.ledger_info_personal_title,
        summary = R.string.ledger_info_personal_summary,
        bullets = listOf(
            R.string.ledger_info_personal_bullet_1 to AppGlyph.Lock,
            R.string.ledger_info_personal_bullet_2 to AppGlyph.Cloud,
            R.string.ledger_info_personal_bullet_3 to AppGlyph.Delete
        ),
        needsSync = false,
        decor = Decor(Offset(211f, 0f), 275f, -90f, listOf(Dot(258f, 395f, 32f), Dot(39f, 360f, 35f), Dot(82f, 165f, 41f))),
        figma = FigmaColors(0xFFE6F4FF, 0xFF120068, 0xFF004C6D, 0xFF6B8CFF, 0.75f, listOf(0xFFFC825A, 0xFFFFC966, 0xFF3FD7D1))
    ),

    // Figma frame "iPhone 13 Pro Max - 7". Background changed from Figma's near-white FFF7FF to a
    // soft orchid, so every page has a clearly different background.
    Shared(
        art = R.drawable.onboarding_shared,
        title = R.string.ledger_info_shared_title,
        summary = R.string.ledger_info_shared_summary,
        bullets = listOf(
            R.string.ledger_info_shared_bullet_1 to AppGlyph.Send,
            R.string.ledger_info_shared_bullet_2 to AppGlyph.Person,
            R.string.ledger_info_shared_bullet_3 to AppGlyph.Cloud
        ),
        needsSync = true,
        decor = Decor(Offset(214f, 314f), 210f, 180f, listOf(Dot(47f, 355f, 32f), Dot(355f, 541f, 35f), Dot(306f, 109f, 41f))),
        figma = FigmaColors(0xFFFBE8F6, 0xFF660027, 0xFFEE316D, 0xFFFF6BF9, 0.46f, listOf(0xFFFC825A, 0xFFFFC966, 0xFF3FD7D1))
    ),

    // Figma frame "iPhone 13 Pro Max - 5". Background changed from Figma's FFF4F6 (too close to Shared)
    // to a warm apricot that matches the page's orange rings.
    Trip(
        art = R.drawable.onboarding_trip,
        title = R.string.ledger_info_trip_title,
        summary = R.string.ledger_info_trip_summary,
        bullets = listOf(
            R.string.ledger_info_trip_bullet_1 to AppGlyph.Calendar,
            R.string.ledger_info_trip_bullet_2 to AppGlyph.Budget,
            R.string.ledger_info_trip_bullet_3 to AppGlyph.Check
        ),
        needsSync = true,
        decor = Decor(Offset(20f, 14f), 275f, -136.2f, listOf(Dot(258f, 145f, 32f), Dot(44f, 548f, 18f), Dot(356f, 217f, 29f))),
        figma = FigmaColors(0xFFFFF1E3, 0xFF660027, 0xFFFF9182, 0xFFFF986B, 0.75f, listOf(0xFFECE9A4, 0xFFFF5CA1, 0xFF1E9E9A))
    )
}

/** Figma frame width the decor coordinates are measured in. */
private const val FRAME_WIDTH = 428f

/**
 * Buttons, page indicator and the sync note, shared by every page. A deep teal from the Figma dot
 * palette instead of Figma's EE316D, which read as a red warning; white on it passes 4.5:1.
 */
private val FigmaAccent = Color(0xFF167F7C)
private val FigmaBody = Color(0xFF3C3C3C)

internal class OnboardingColors(
    val background: Color,
    val title: Color,
    val body: Color,
    val skip: Color,
    val accent: Color,
    val onAccent: Color,
    val ringFrom: Color,
    val ringTo: Color,
    val dots: List<Color>
)

@Composable
private fun onboardingColors(page: OnboardingPage, style: OnboardingStyle): OnboardingColors = when (style) {
    OnboardingStyle.Figma -> with(page.figma) {
        OnboardingColors(
            background = Color(background),
            title = Color(title),
            body = FigmaBody,
            skip = Color(skip),
            accent = FigmaAccent,
            onAccent = Color.White,
            ringFrom = Color.White,
            ringTo = Color(ring).copy(alpha = ringOpacity),
            dots = dots.map { Color(it) }
        )
    }

    OnboardingStyle.AppTheme -> {
        val scheme = MaterialTheme.colorScheme
        val container = when (page) {
            OnboardingPage.Welcome, OnboardingPage.Trip -> scheme.primaryContainer
            OnboardingPage.Personal -> scheme.secondaryContainer
            OnboardingPage.Shared -> scheme.tertiaryContainer
        }
        OnboardingColors(
            background = lerp(scheme.background, container, 0.35f),
            title = scheme.primary,
            body = scheme.onSurfaceVariant,
            skip = scheme.primary,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            ringFrom = scheme.primary.copy(alpha = 0f),
            ringTo = scheme.primary.copy(alpha = 0.45f),
            dots = listOf(scheme.primary, scheme.secondary, scheme.tertiary).map { it.copy(alpha = 0.6f) }
        )
    }
}

@Composable
private fun PageDecor(modifier: Modifier, decor: Decor, colors: OnboardingColors) {
    Canvas(modifier) {
        val unit = size.width / FRAME_WIDTH
        val center = Offset(decor.center.x * unit, decor.center.y * unit)
        val outer = decor.radius * unit
        // The innermost Figma ring is 1/9 of the outer one; 24 rings in between.
        val innerFraction = 61.1f / 550f
        val radians = Math.toRadians(decor.angle.toDouble())
        val direction = Offset(-sin(radians).toFloat(), cos(radians).toFloat())
        val stroke = Stroke(width = 1.5f * unit)
        repeat(24) { i ->
            val r = outer * (1f - i * (1f - innerFraction) / 23f)
            val brush = Brush.linearGradient(
                colors = listOf(colors.ringFrom, colors.ringTo),
                start = center - direction * r,
                end = center + direction * r
            )
            drawCircle(brush, r, center, style = stroke)
        }
        decor.dots.forEachIndexed { i, dot ->
            val radius = dot.size / 2f * unit
            drawCircle(colors.dots[i], radius, Offset((dot.x * unit) + radius, (dot.y * unit) + radius))
        }
    }
}

@Composable
private fun PageContent(
    page: OnboardingPage,
    colors: OnboardingColors,
    sync: SyncAction?,
    onOpenSyncSettings: (() -> Unit)?
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Illustrations from the Figma onboarding prototype (credited in THIRD_PARTY_NOTICES.md).
        Image(
            painter = painterResource(page.art),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().weight(1f).heightIn(min = 120.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(page.title),
            color = colors.title,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(page.summary),
            color = colors.body,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            page.bullets.forEach { (text, glyph) ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CompositionLocalProvider(LocalContentColor provides colors.accent) {
                        AppIcon(glyph, modifier = Modifier.size(20.dp), description = null)
                    }
                    Text(
                        text = stringResource(text),
                        color = colors.body,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        if (page.needsSync) {
            Spacer(Modifier.height(14.dp))
            SyncNote(colors, sync, onOpenSyncSettings)
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * Shared ledgers and trips only work with online sync, which needs an account sign-in (sync-arrows
 * icon). Without [sync] it explains that; with it, it offers an Enable sync button while off and
 * confirms once it is on. While sync is off, [onOpenSyncSettings] adds a link to the Settings switch.
 */
@Composable
private fun SyncNote(colors: OnboardingColors, sync: SyncAction?, onOpenSyncSettings: (() -> Unit)?) {
    val on = sync?.enabled == true
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.accent.copy(alpha = 0.10f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CompositionLocalProvider(LocalContentColor provides colors.accent) {
                AppIcon(if (on) AppGlyph.Check else AppGlyph.Refresh, modifier = Modifier.size(20.dp), description = null)
            }
            Text(
                text = stringResource(
                    when {
                        on -> R.string.onboarding_sync_on
                        sync != null -> R.string.onboarding_sync_needed
                        else -> R.string.onboarding_sync_required
                    }
                ),
                color = colors.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
        }
        // The Settings link sits right under the note text (aligned with it), above Enable sync.
        if (!on && onOpenSyncSettings != null) {
            Text(
                text = stringResource(R.string.onboarding_sync_link),
                color = colors.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .padding(start = 32.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onOpenSyncSettings)
                    .padding(vertical = 6.dp)
            )
        }
        if (sync != null && !on) {
            Button(
                onClick = sync.onEnable,
                enabled = !sync.inProgress,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    stringResource(if (sync.inProgress) R.string.onboarding_sync_enabling else R.string.ledger_sync_enable),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun Controls(
    index: Int,
    count: Int,
    last: Boolean,
    colors: OnboardingColors,
    finishLabel: String,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onFinish: () -> Unit
) {
    val buttonColors = IconButtonDefaults.filledIconButtonColors(
        containerColor = colors.accent,
        contentColor = colors.onAccent
    )
    Row(
        Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 27.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (index > 0) {
                FilledIconButton(onClick = onBack, modifier = Modifier.size(64.dp), colors = buttonColors) {
                    AppIcon(AppGlyph.Previous, modifier = Modifier.size(30.dp), description = stringResource(R.string.onboarding_back))
                }
            }
        }
        PageIndicator(index, count, colors.accent)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (last) {
                FilledIconButton(onClick = onFinish, modifier = Modifier.size(64.dp), colors = buttonColors) {
                    Text(finishLabel, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                }
            } else {
                FilledIconButton(onClick = onNext, modifier = Modifier.size(64.dp), colors = buttonColors) {
                    AppIcon(AppGlyph.Next, modifier = Modifier.size(30.dp), description = stringResource(R.string.onboarding_next))
                }
            }
        }
    }
}

@Composable
private fun PageIndicator(currentPage: Int, pageCount: Int, accent: Color) {
    val description = stringResource(R.string.onboarding_page_indicator, currentPage + 1, pageCount)
    Row(
        Modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        repeat(pageCount) { i ->
            val active = i == currentPage
            Box(
                Modifier
                    .size(if (active) 24.dp else 8.dp, 8.dp)
                    .clip(CircleShape)
                    .background(if (active) accent else accent.copy(alpha = 0.25f))
            )
        }
    }
}

@Preview(showBackground = true, name = "Onboarding Figma style", widthDp = 428, heightDp = 926)
@Composable
private fun OnboardingFigmaPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald, dark = false) {
        OnboardingScreen(onFinish = {}, style = OnboardingStyle.Figma)
    }
}

@Preview(
    showBackground = true, name = "Onboarding app theme dark", widthDp = 428, heightDp = 926,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun OnboardingAppThemeDarkPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald, dark = true) {
        OnboardingScreen(onFinish = {}, style = OnboardingStyle.AppTheme)
    }
}
