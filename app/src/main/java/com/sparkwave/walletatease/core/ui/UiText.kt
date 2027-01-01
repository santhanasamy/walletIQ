package com.sparkwave.walletatease.core.ui

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

/**
 * Represents a text resource that can be resolved to a String.
 * Used by ViewModels to expose user-visible messages without depending on Context.
 */
sealed interface UiText {
    /**
     * A string resource with optional format arguments.
     */
    data class Res(
        @StringRes val id: Int,
        val args: List<Any> = emptyList()
    ) : UiText

    /**
     * A raw string value (for dynamic content like system errors).
     */
    data class Raw(val text: String) : UiText

    /**
     * A plurals resource: [count] picks the quantity, [args] are the format arguments.
     */
    data class Plural(
        @PluralsRes val id: Int,
        val count: Int,
        val args: List<Any> = emptyList()
    ) : UiText
}

/**
 * Resolves a UiText to a String in a Composable context.
 */
@Composable
fun UiText.asString(): String = when (this) {
    is UiText.Res -> if (args.isEmpty()) {
        stringResource(id)
    } else {
        stringResource(id, *args.toTypedArray())
    }
    is UiText.Raw -> text
    is UiText.Plural -> pluralStringResource(id, count, *args.toTypedArray())
}

/**
 * Resolves a UiText to a String with a Context.
 */
fun UiText.asString(context: Context): String = when (this) {
    is UiText.Res -> if (args.isEmpty()) {
        context.getString(id)
    } else {
        context.getString(id, *args.toTypedArray())
    }
    is UiText.Raw -> text
    is UiText.Plural -> context.resources.getQuantityString(id, count, *args.toTypedArray())
}
