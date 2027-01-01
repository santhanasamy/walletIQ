package com.sparkwave.walletatease.core.designsystem

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Light status bar icons while this composable is shown, for screens drawn on a dark brand colour
 * (splash, sign-in hero). Restores the app's own setting when it leaves.
 */
@Composable
internal fun LightStatusBarIcons() {
    val view = LocalView.current
    if (view.isInEditMode) return
    val controller = remember(view) {
        view.context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, view) }
    } ?: return
    val previous = remember(controller) { controller.isAppearanceLightStatusBars }
    // A LaunchedEffect, not a plain DisposableEffect: MainActivity applies the theme's bar style in its own
    // LaunchedEffect on the first frame, and this one launches after it, so the light icons win.
    LaunchedEffect(controller) { controller.isAppearanceLightStatusBars = false }
    DisposableEffect(controller) { onDispose { controller.isAppearanceLightStatusBars = previous } }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
