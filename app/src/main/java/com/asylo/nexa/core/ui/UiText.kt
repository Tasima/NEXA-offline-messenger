// UiText - Context-free text for ViewModels and UI state, resolved in the UI layer.
package com.asylo.nexa.core.ui

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

/**
 * Text that a ViewModel can produce without a [Context]. Arguments may themselves be [UiText];
 * they are resolved recursively.
 */
@Immutable
sealed interface UiText {
    data class Raw(val value: String) : UiText

    class Res(@param:StringRes val id: Int, vararg val args: Any) : UiText {
        override fun equals(other: Any?): Boolean =
            other is Res && other.id == id && other.args.contentEquals(args)

        override fun hashCode(): Int = 31 * id + args.contentHashCode()
    }

    class Plural(@param:PluralsRes val id: Int, val count: Int, vararg val args: Any) : UiText {
        override fun equals(other: Any?): Boolean =
            other is Plural && other.id == id && other.count == count && other.args.contentEquals(args)

        override fun hashCode(): Int = (31 * id + count) * 31 + args.contentHashCode()
    }

    fun asString(context: Context): String = when (this) {
        is Raw -> value
        is Res -> context.getString(id, *resolveArgs(context, args))
        is Plural -> context.resources.getQuantityString(id, count, *resolveArgs(context, args))
    }

    @Composable
    fun asString(): String = when (this) {
        is Raw -> value
        is Res -> stringResource(id, *resolveArgs(LocalContext.current, args))
        is Plural -> pluralStringResource(id, count, *resolveArgs(LocalContext.current, args))
    }

    private companion object {
        fun resolveArgs(context: Context, args: Array<out Any>): Array<Any> =
            Array(args.size) { i ->
                when (val arg = args[i]) {
                    is UiText -> arg.asString(context)
                    else -> arg
                }
            }
    }
}
