package com.app.walletiq

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import com.app.walletiq.ExpensePalette
import com.app.walletiq.LocalAppearance
import com.app.walletiq.PalettePicker
import com.app.walletiq.nightColors
import com.app.walletiq.themedColors
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val Forest = Color(0xFF3945A4)
private val Mint = Color(0xFFB7F6FA)
private val Ivory = Color(0xFFEEF2FF)
private val Ink = Color(0xFF161D39)
private val MutedInk = Color(0xFF4E5677)

private val trackerColors = lightColorScheme(
    primary = Forest,
    onPrimary = Color.White,
    primaryContainer = Mint,
    onPrimaryContainer = Color(0xFF121C54),
    secondary = Color(0xFF5462A7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE4FF),
    onSecondaryContainer = Ink,
    background = Ivory,
    onBackground = Ink,
    surface = Color(0xFFF9FAFF),
    onSurface = Ink,
    surfaceVariant = Color(0xFFDFE6FA),
    onSurfaceVariant = MutedInk,
    surfaceContainer = Color(0xFFEDF0FD),
    surfaceContainerHigh = Color(0xFFE4E9FB),
    outline = Color(0xFF6B7396),
    outlineVariant = Color(0xFFCDD6F3),
    error = Color(0xFFA1372A),
    errorContainer = Color(0xFFFFE7DF),
    onErrorContainer = Color(0xFF761F17)
)

private val defaultTypography = Typography()
private val trackerTypography = defaultTypography.copy(
    headlineLarge = defaultTypography.headlineLarge.copy(fontFamily = FontFamily.SansSerif),
    headlineMedium = defaultTypography.headlineMedium.copy(fontFamily = FontFamily.SansSerif),
    headlineSmall = defaultTypography.headlineSmall.copy(fontFamily = FontFamily.SansSerif),
    titleLarge = defaultTypography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = defaultTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
)

@Composable
internal fun TrackerTheme(dark: Boolean = false, palette: ExpensePalette = ExpensePalette.Emerald, content: @Composable () -> Unit) {
    val appearance = LocalAppearance.current
    CompositionLocalProvider(LocalAppearance provides appearance.copy(dark = dark, palette = palette)) {
        MaterialTheme(colorScheme = themedColors(
            if (dark) nightColors else trackerColors,
            palette,
            dark
        ), typography = trackerTypography, content = content)
    }
}

internal enum class TrackerGlyph {
    Overview, History, Budgets, More, Add, Previous, Next, Options, Inflow, Outflow, Calendar, Bulb, Settings, Alerts
}

@Composable
internal fun LedgerIcon(glyph: TrackerGlyph, modifier: Modifier = Modifier, description: String? = null) {
    val color = LocalContentColor.current
    val iconModifier = if (description == null) modifier else modifier.semantics { contentDescription = description }
    Canvas(iconModifier.size(24.dp)) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(width = 1.8f)
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(color, Offset(x1, y1), Offset(x2, y2), 1.8f, StrokeCap.Round)
            fun dot(x: Float, y: Float, radius: Float = 1.25f) =
                drawCircle(color, radius, Offset(x, y))
            when (glyph) {
                TrackerGlyph.Overview -> {
                    drawRoundRect(color, Offset(3f, 5f), Size(18f, 14f), CornerRadius(2.5f), style = stroke)
                    line(14f, 10f, 21f, 10f)
                    line(14f, 14f, 21f, 14f)
                    line(14f, 10f, 14f, 14f)
                    dot(17f, 12f, 0.75f)
                }
                TrackerGlyph.Settings -> {
                    drawCircle(color, 7f, Offset(12f, 12f), style = stroke)
                    drawCircle(color, 2.6f, Offset(12f, 12f), style = stroke)
                    line(12f, 2f, 12f, 5f); line(12f, 19f, 12f, 22f)
                    line(2f, 12f, 5f, 12f); line(19f, 12f, 22f, 12f)
                    line(5f, 5f, 7f, 7f); line(17f, 17f, 19f, 19f)
                    line(17f, 7f, 19f, 5f); line(5f, 19f, 7f, 17f)
                }
                TrackerGlyph.Alerts -> {
                    drawRoundRect(color, Offset(6f, 5f), Size(12f, 12f), CornerRadius(4f), style = stroke)
                    line(4f, 17f, 20f, 17f); line(10f, 20f, 14f, 20f)
                }
                TrackerGlyph.Bulb -> {
                    drawCircle(color, 5.5f, Offset(12f, 9f), style = stroke)
                    line(9f, 14f, 10f, 18f)
                    line(15f, 14f, 14f, 18f)
                    line(10f, 18f, 14f, 18f)
                    line(11f, 21f, 13f, 21f)
                }
                TrackerGlyph.Calendar -> {
                    drawRoundRect(color, Offset(3f, 5f), Size(18f, 16f), CornerRadius(2.5f), style = stroke)
                    line(3f, 10f, 21f, 10f)
                    line(8f, 3f, 8f, 7f)
                    line(16f, 3f, 16f, 7f)
                }
                TrackerGlyph.History -> {
                    drawRoundRect(color, Offset(4f, 3f), Size(16f, 18f), CornerRadius(3f), style = stroke)
                    for (y in listOf(8f, 12f, 16f)) line(8f, y, 16f, y)
                }
                TrackerGlyph.Budgets -> {
                    line(3f, 20f, 21f, 20f)
                    line(6f, 10f, 6f, 16f)
                    line(12f, 6f, 12f, 16f)
                    line(18f, 3f, 18f, 16f)
                }
                TrackerGlyph.More -> {
                    dot(5f, 12f)
                    dot(12f, 12f)
                    dot(19f, 12f)
                }
                TrackerGlyph.Add -> {
                    line(5f, 12f, 19f, 12f)
                    line(12f, 5f, 12f, 19f)
                }
                TrackerGlyph.Previous -> {
                    line(14.5f, 6f, 8.5f, 12f)
                    line(8.5f, 12f, 14.5f, 18f)
                }
                TrackerGlyph.Next -> {
                    line(9.5f, 6f, 15.5f, 12f)
                    line(15.5f, 12f, 9.5f, 18f)
                }
                TrackerGlyph.Options -> {
                    dot(12f, 5f)
                    dot(12f, 12f)
                    dot(12f, 19f)
                }
                TrackerGlyph.Inflow -> {
                    line(17f, 7f, 7f, 17f)
                    line(7f, 17f, 14f, 17f)
                    line(7f, 17f, 7f, 10f)
                }
                TrackerGlyph.Outflow -> {
                    line(7f, 17f, 17f, 7f)
                    line(17f, 7f, 10f, 7f)
                    line(17f, 7f, 17f, 14f)
                }
            }
        }
    }
}

private enum class Destination(val label: String, val glyph: TrackerGlyph) {
    Home("Home", TrackerGlyph.Overview),
    Transactions("Transactions", TrackerGlyph.History),
    Calendar("Calendar", TrackerGlyph.Calendar),
    Reports("Reports", TrackerGlyph.Budgets),
    Settings("Settings", TrackerGlyph.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerScaffold(
    tab: Int,
    onTabChange: (Int) -> Unit,
    onAdd: () -> Unit,
    alerts: Int = 0,
    onAlerts: () -> Unit = {},
    onSettings: (() -> Unit)? = null,
    feedback: SnackbarHostState? = null,
    content: @Composable (Int, PaddingValues) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Scaffold(
        containerColor = colors.background,
        snackbarHost = { if (feedback != null) SnackbarHost(feedback) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                actions = {
                    val appearance = LocalAppearance.current
                    IconButton(onClick = onAlerts) {
                        BadgedBox(badge = { if (alerts > 0) Badge { Text(alerts.toString()) } }) {
                            LedgerIcon(TrackerGlyph.Alerts, description = "Budget alerts")
                        }
                    }
                    if (onSettings != null && tab == 0) IconButton(onClick = onSettings) {
                        LedgerIcon(TrackerGlyph.Settings, description = "Settings")
                    }
                    PalettePicker(appearance)
                    FilledTonalIconButton(onClick = { appearance.change(!appearance.dark) }) {
                        LedgerIcon(TrackerGlyph.Bulb, description = if (appearance.dark) "Switch to light theme" else "Switch to dark theme")
                    }
                    Spacer(Modifier.width(12.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = colors.outlineVariant)
                NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
                    Destination.entries.forEachIndexed { index, destination ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { onTabChange(index) },
                            icon = { LedgerIcon(destination.glyph) },
                            label = { Text(destination.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = colors.primaryContainer,
                                selectedIconColor = colors.onPrimaryContainer,
                                selectedTextColor = colors.primary
                            )
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAdd,
                containerColor = colors.primary,
                contentColor = colors.onPrimary
            ) { LedgerIcon(TrackerGlyph.Add, description = "Add transaction") }
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(Modifier.widthIn(max = 960.dp).fillMaxWidth()) {
                Crossfade(targetState = tab, animationSpec = tween(170), label = "Destination") { destination ->
                    content(destination, padding)
                }
            }
        }
    }
}

@Composable
internal fun LedgerPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
internal fun SectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge)
}

@Composable
internal fun MonthSwitcher(month: YearMonth, onMonthChange: (YearMonth) -> Unit) {
    val formatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(month.format(formatter), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        IconButton(onClick = { onMonthChange(month.minusMonths(1)) }) {
            LedgerIcon(TrackerGlyph.Previous, description = "Previous month")
        }
        IconButton(onClick = { onMonthChange(month.plusMonths(1)) }, enabled = month < YearMonth.now()) {
            LedgerIcon(TrackerGlyph.Next, description = "Next month")
        }
    }
}

@Composable
internal fun MonthlyBalance(spent: Long, earned: Long, budget: Long, previousSpending: Long = 0) {
    val palette = LocalAppearance.current.palette
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(palette.deep, palette.primary)))
    ) {
        Canvas(Modifier.matchParentSize()) {
            val grid = 20.dp.toPx()
            val lineColor = palette.glow.copy(alpha = 0.09f)
            for (column in 0..(size.width / grid).toInt()) {
                val x = column * grid
                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            }
            for (row in 0..(size.height / grid).toInt()) {
                val y = row * grid
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            val center = Offset(size.width - 4.dp.toPx(), 24.dp.toPx())
            for (radius in listOf(44.dp, 64.dp, 84.dp, 104.dp)) {
                drawCircle(palette.glow.copy(alpha = 0.13f), radius.toPx(), center, style = Stroke(1.dp.toPx()))
            }
        }
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Available balance", color = palette.glow, style = MaterialTheme.typography.labelLarge)
                Text(dollars(earned - spent), color = Color.White, style = MaterialTheme.typography.headlineLarge.copy(fontFamily = FontFamily.Monospace))
            }
            if (previousSpending > 0) {
                val change = (spent.toDouble() / previousSpending - 1) * 100
                Text(String.format(Locale.US, "%+.0f%% spending vs previous month", change),
                    color = palette.glow, style = MaterialTheme.typography.labelMedium)
            }
            HorizontalDivider(color = palette.glow.copy(alpha = 0.28f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Income", color = palette.glow, style = MaterialTheme.typography.labelMedium)
                    Text(dollars(earned), color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
                Column(Modifier.weight(1f)) {
                    Text("Expenses", color = palette.glow, style = MaterialTheme.typography.labelMedium)
                    Text(dollars(spent), color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
            }
            if (budget > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Budget remaining: " + dollars(budget - spent), color = Color.White)
                    LinearProgressIndicator(
                        progress = { (spent.toFloat() / budget).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = palette.glow,
                        trackColor = palette.glow.copy(alpha = 0.26f)
                    )
                }
            }
        }
    }
}
