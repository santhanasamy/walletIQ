package com.sparkwave.walletatease.feature.splash

import com.sparkwave.walletatease.core.designsystem.BrandFont
import com.sparkwave.walletatease.core.designsystem.LightStatusBarIcons
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import android.content.res.Configuration
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme

/** Gold accent shared by the wallet mark's coins and the tagline. */
private val SplashGold = Color(0xFFF6B93B)

@Composable
internal fun SplashScreen(
    version: String,
    modifier: Modifier = Modifier,
    @DrawableRes art: Int = R.drawable.ic_wallet_mark
) {
    val colors = MaterialTheme.colorScheme
    val arc = colors.onPrimary.copy(alpha = 0.05f)
    LightStatusBarIcons()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.primary)
            // Wide, soft arcs running off the edges.
            .drawBehind {
                val w = size.width
                val h = size.height
                drawCircle(arc, radius = w * 0.34f, center = Offset(w * 0.12f, h * 0.10f), style = Stroke(w * 0.16f))
                drawCircle(arc, radius = w * 0.42f, center = Offset(w * 0.98f, h * 0.50f), style = Stroke(w * 0.16f))
                drawCircle(arc, radius = w * 0.40f, center = Offset(w * 0.85f, h * 1.02f), style = Stroke(w * 0.16f))
                drawCircle(arc, radius = w * 0.75f, center = Offset(-w * 0.35f, h * 0.95f))
            }
    ) {
        // Centre artwork. Default is the same mark as the system splash for seamless hand-off.
        Image(
            painter = painterResource(art),
            contentDescription = null,
            // Matches how large the system splash draws the default mark (measured on device), so it does not jump at the hand-off.
            modifier = Modifier.align(Alignment.Center).size(286.dp)
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                fontFamily = BrandFont,
                fontWeight = FontWeight.SemiBold,
                color = colors.onPrimary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.signin_tagline),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = SplashGold
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.splash_version, version),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onPrimary.copy(alpha = 0.6f)
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Splash - Light")
@Composable
private fun SplashScreenPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        SplashScreen("1.0.0")
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Splash - Dark")
@Composable
private fun SplashScreenDarkPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        SplashScreen("1.0.0")
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Splash - Alt wallet dollar (light)")
@Composable
private fun SplashScreenAltLightPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        SplashScreen(version = "1.0.0", art = R.drawable.splash_wallet_dollar)
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Splash - Alt wallet dollar (dark)")
@Composable
private fun SplashScreenAltDarkPreview() {
    WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
        SplashScreen(version = "1.0.0", art = R.drawable.splash_wallet_dollar)
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Splash - Alt wallet dollar (Ocean palette)")
@Composable
private fun SplashScreenAltOceanPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Ocean) {
        SplashScreen(version = "1.0.0", art = R.drawable.splash_wallet_dollar)
    }
}

@Preview(showBackground = true, widthDp = 240, heightDp = 240, name = "System splash mark - Alt wallet dollar")
@Composable
private fun SystemSplashMarkPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        Surface(
            modifier = Modifier.size(240.dp),
            color = MaterialTheme.colorScheme.primary,
            shape = CircleShape
        ) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(R.drawable.ic_wallet_dollar_mark),
                    contentDescription = null,
                    modifier = Modifier.size(240.dp)
                )
            }
        }
    }
}
