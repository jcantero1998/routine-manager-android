package com.forge.workout.ui.i18n

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

sealed interface UiText {
    data class Res(
        @param:StringRes val id: Int,
        val args: List<Any> = emptyList(),
    ) : UiText {
        constructor(@StringRes id: Int, vararg args: Any) : this(id, args.toList())
    }

    data class Plural(
        @param:PluralsRes val id: Int,
        val count: Int,
        val args: List<Any> = emptyList(),
    ) : UiText {
        constructor(@PluralsRes id: Int, count: Int, vararg args: Any) : this(id, count, args.toList())
    }

    data class Raw(val value: String) : UiText

    data class Joined(
        val parts: List<UiText>,
        val separator: String = "",
    ) : UiText
}

@Composable
fun UiText.asString(): String = when (this) {
    is UiText.Res -> {
        val resolved = resolveComposableArgs(args)
        if (resolved.isEmpty()) stringResource(id) else stringResource(id, *resolved)
    }
    is UiText.Plural -> {
        val resolved = resolveComposableArgs(args)
        if (resolved.isEmpty()) {
            pluralStringResource(id, count, count)
        } else {
            pluralStringResource(id, count, *resolved)
        }
    }
    is UiText.Raw -> value
    is UiText.Joined -> parts.map { it.asString() }.joinToString(separator)
}

fun UiText.resolve(context: Context): String = when (this) {
    is UiText.Res -> {
        val resolved = resolveContextArgs(context, args)
        if (resolved.isEmpty()) context.getString(id) else context.getString(id, *resolved)
    }
    is UiText.Plural -> {
        val resolved = resolveContextArgs(context, args)
        if (resolved.isEmpty()) {
            context.resources.getQuantityString(id, count, count)
        } else {
            context.resources.getQuantityString(id, count, *resolved)
        }
    }
    is UiText.Raw -> value
    is UiText.Joined -> parts.joinToString(separator) { it.resolve(context) }
}

@Composable
private fun resolveComposableArgs(args: List<Any>): Array<Any> =
    Array(args.size) { index ->
        when (val arg = args[index]) {
            is UiText -> arg.asString()
            else -> arg
        }
    }

private fun resolveContextArgs(context: Context, args: List<Any>): Array<Any> =
    Array(args.size) { index ->
        when (val arg = args[index]) {
            is UiText -> arg.resolve(context)
            else -> arg
        }
    }
