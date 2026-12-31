package com.sparkwave.walletatease.core.designsystem

/**
 * Text limits live in resources, not code:
 * - res/values/integers.xml: phone defaults (limit_display_*, limit_lines_*, limit_input_*).
 * - res/values-sw600dp/integers.xml: tablet overrides for the display limits.
 * Read them with integerResource(R.integer.limit_…) in composables.
 */

/**
 * Shortens to at most [max] characters (code points, so emoji are never split),
 * ending with "…" when cut. Returns the string unchanged when it already fits.
 */
internal fun String.clip(max: Int): String {
    if (max <= 0) return ""
    val count = codePointCount(0, length)
    if (count <= max) return this
    val end = offsetByCodePoints(0, max - 1)
    return substring(0, end).trimEnd() + "…"
}

/** Caps typed input at [max] code points (use in onValueChange). */
internal fun String.limitInput(max: Int): String {
    val count = codePointCount(0, length)
    return if (count <= max) this else substring(0, offsetByCodePoints(0, max))
}
