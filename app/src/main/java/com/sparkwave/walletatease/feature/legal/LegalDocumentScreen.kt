package com.sparkwave.walletatease.feature.legal

import android.content.Intent
import android.graphics.Bitmap
import android.view.ContextThemeWrapper
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.viewinterop.AndroidView
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.TopBarTitle
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.legal.LegalDocuments
import com.sparkwave.walletatease.core.legal.externalSchemeAllowed
import com.sparkwave.walletatease.core.legal.opensExternally
import com.sparkwave.walletatease.core.ui.components.EmptyState
import com.sparkwave.walletatease.core.ui.components.EmptyStateSize
import com.sparkwave.walletatease.core.ui.components.EmptyStateTone

/**
 * Full-screen legal document: a top bar (title, back) over a locked-down WebView showing [url].
 * Never place this inside ScreenContent; the WebView scrolls itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LegalDocumentScreen(title: String, url: String, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var loading by remember(url) { mutableStateOf(true) }
    var failed by remember(url) { mutableStateOf(false) }
    var canGoBack by remember(url) { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    // A link followed inside the document (Privacy → Terms) goes back within the WebView first.
    BackHandler(enabled = canGoBack) { webView?.goBack() }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = { TopBarTitle(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        AppIcon(AppGlyph.Previous, description = stringResource(R.string.desc_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            if (LocalInspectionMode.current) {
                Text(url, Modifier.align(Alignment.Center))
            } else {
                // prefers-color-scheme follows the WebView's theme (Android 13+), so match the app's mode.
                val dark = colors.background.luminance() < 0.5f
                key(url, dark) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            val themed = ContextThemeWrapper(
                                context,
                                if (dark) android.R.style.Theme_Material_NoActionBar
                                else android.R.style.Theme_Material_Light_NoActionBar
                            )
                            legalWebView(
                                themed,
                                onLoading = { loading = it },
                                onFailed = { failed = true },
                                onHistory = { canGoBack = it }
                            ).apply {
                                setBackgroundColor(colors.background.toArgb())
                                loadUrl(url)
                                webView = this
                            }
                        },
                        onRelease = { view ->
                            if (webView === view) webView = null
                            view.destroy()
                        }
                    )
                }
            }
            if (loading && !failed) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
            if (failed) {
                Surface(Modifier.fillMaxSize(), color = colors.background) {
                    EmptyState(
                        glyph = AppGlyph.Alerts,
                        title = stringResource(R.string.legal_load_error),
                        size = EmptyStateSize.Page,
                        tone = EmptyStateTone.Error,
                        actionLabel = stringResource(R.string.legal_retry),
                        onAction = {
                            failed = false
                            loading = true
                            webView?.loadUrl(url)
                        }
                    )
                }
            }
        }
    }
}

/** No JavaScript and no file or content access; bundled assets stay readable with file access off. */
private fun legalWebView(
    context: android.content.Context,
    onLoading: (Boolean) -> Unit,
    onFailed: () -> Unit,
    onHistory: (Boolean) -> Unit
): WebView = WebView(context).apply {
    settings.javaScriptEnabled = false
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val target = request.url.toString()
            // Unknown current document: block rather than navigate somewhere unchecked.
            val document = view.url ?: return true
            if (!opensExternally(document, target)) return false
            if (!externalSchemeAllowed(target)) return true
            try {
                view.context.startActivity(
                    Intent(Intent.ACTION_VIEW, request.url).addCategory(Intent.CATEGORY_BROWSABLE)
                )
            } catch (_: RuntimeException) {
                // No app can open this link (ActivityNotFoundException) or the launch was refused; stay on the document.
            }
            return true
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            onLoading(true)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            onLoading(false)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            onHistory(view.canGoBack())
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) onFailed()
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun LegalDocumentScreenPreview() {
    WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
        LegalDocumentScreen(
            title = stringResource(R.string.legal_privacy_title),
            url = LegalDocuments.PRIVACY_URL,
            onBack = {}
        )
    }
}
