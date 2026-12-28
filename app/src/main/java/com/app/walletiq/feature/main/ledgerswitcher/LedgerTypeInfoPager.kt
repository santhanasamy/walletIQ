package com.app.walletiq.feature.main.ledgerswitcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.app.walletiq.R
import com.app.walletiq.core.designsystem.AppGlyph
import com.app.walletiq.core.designsystem.AppIcon
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.feature.main.components.LedgerBadgeArt
import com.app.walletiq.feature.main.components.SharedLedgerArt
import com.app.walletiq.feature.main.components.TripLedgerArt
import com.app.walletiq.feature.main.components.TripTravelIllustration
import kotlinx.coroutines.launch

/**
 * Info sheet with a horizontal pager showing Personal, Shared and Trip ledger type details.
 * Each page has art, a title, a summary and 3 bullet points with icons.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun LedgerTypeInfoSheet(
    onDismiss: () -> Unit,
    initialPage: Int = 0
) {
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // weight(fill = false): the pager shrinks (and its page scrolls) on short screens so the
            // indicator and Next/Done button always stay visible.
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalAlignment = Alignment.Top
            ) { page ->
                when (page) {
                    0 -> InfoPage(
                        art = { LedgerBadgeArt(it) },
                        title = stringResource(R.string.ledger_info_personal_title),
                        summary = stringResource(R.string.ledger_info_personal_summary),
                        bullets = listOf(
                            stringResource(R.string.ledger_info_personal_bullet_1) to AppGlyph.Lock,
                            stringResource(R.string.ledger_info_personal_bullet_2) to AppGlyph.Cloud,
                            stringResource(R.string.ledger_info_personal_bullet_3) to AppGlyph.Delete
                        )
                    )

                    1 -> InfoPage(
                        art = { SharedLedgerArt(it) },
                        title = stringResource(R.string.ledger_info_shared_title),
                        summary = stringResource(R.string.ledger_info_shared_summary),
                        bullets = listOf(
                            stringResource(R.string.ledger_info_shared_bullet_1) to AppGlyph.Send,
                            stringResource(R.string.ledger_info_shared_bullet_2) to AppGlyph.Person,
                            stringResource(R.string.ledger_info_shared_bullet_3) to AppGlyph.Cloud
                        )
                    )

                    2 -> InfoPage(
                        art = { TripTravelIllustration(it) },
                        title = stringResource(R.string.ledger_info_trip_title),
                        summary = stringResource(R.string.ledger_info_trip_summary),
                        bullets = listOf(
                            stringResource(R.string.ledger_info_trip_bullet_1) to AppGlyph.Calendar,
                            stringResource(R.string.ledger_info_trip_bullet_2) to AppGlyph.Budget,
                            stringResource(R.string.ledger_info_trip_bullet_3) to AppGlyph.Check
                        ),
                        largeArt = true
                    )
                }
            }

            PageIndicator(currentPage = pagerState.currentPage, pageCount = 3)

            Button(
                onClick = {
                    if (pagerState.currentPage < 2) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (pagerState.currentPage < 2)
                        stringResource(R.string.ledger_info_next)
                    else
                        stringResource(R.string.ledger_info_done)
                )
            }
        }
    }
}

@Composable
private fun InfoPage(
    art: @Composable (Modifier) -> Unit,
    title: String,
    summary: String,
    bullets: List<Pair<String, AppGlyph>>,
    largeArt: Boolean = false
) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = if (largeArt) 4.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (largeArt) 18.dp else 24.dp)
    ) {
        art(
            if (largeArt) Modifier.fillMaxWidth().height(240.dp)
            else Modifier.size(200.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = summary,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            bullets.forEach { (text, glyph) ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AppIcon(
                        glyph,
                        modifier = Modifier.size(22.dp),
                        description = null
                    )
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PageIndicator(currentPage: Int, pageCount: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(pageCount) { index ->
            val isActive = index == currentPage
            Box(
                Modifier
                    .size(if (isActive) 32.dp else 10.dp, 10.dp)
                    .clip(CircleShape)
                    .background(
                        if (isActive) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
            )
        }
    }
}

@Preview(showBackground = true, name = "Info page 1 light")
@Composable
private fun InfoPage1LightPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald, dark = false) {
        InfoPage(
            art = { LedgerBadgeArt(it) },
            title = "Personal Ledger",
            summary = "Your private expense tracker",
            bullets = listOf(
                "Private to you" to AppGlyph.Lock,
                "Works offline" to AppGlyph.Cloud,
                "Cannot be shared or deleted" to AppGlyph.Delete
            )
        )
    }
}

@Preview(showBackground = true, name = "Info page 2 dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun InfoPage2DarkPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald, dark = true) {
        InfoPage(
            art = { SharedLedgerArt(it) },
            title = "Shared Ledger",
            summary = "Collaborate with others",
            bullets = listOf(
                "Invite by email" to AppGlyph.Send,
                "Everyone adds expenses" to AppGlyph.Person,
                "Needs cloud sync" to AppGlyph.Cloud
            )
        )
    }
}

@Preview(showBackground = true, name = "Info page 3 light")
@Composable
private fun InfoPage3LightPreview() {
    WalletIQTheme(palette = ExpensePalette.Emerald, dark = false) {
        InfoPage(
            art = { TripTravelIllustration(it) },
            title = "Trip",
            summary = "Track group travel expenses",
            bullets = listOf(
                "Set dates and budget" to AppGlyph.Calendar,
                "Split expenses" to AppGlyph.Budget,
                "Settle up at the end" to AppGlyph.Check
            ),
            largeArt = true
        )
    }
}
