package com.kylecorry.andromeda.pickers

import android.content.Context
import android.view.View
import androidx.annotation.MenuRes
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.coroutines.resume

object CoroutinePickers {

    suspend fun text(
        context: Context,
        title: CharSequence,
        description: CharSequence? = null,
        default: String? = null,
        hint: CharSequence? = null,
        okText: CharSequence? = context.getString(android.R.string.ok),
        cancelText: CharSequence? = context.getString(android.R.string.cancel)
    ) = suspendCancellableCoroutine<String?> { cont ->
        Pickers.text(
            context,
            title,
            description,
            default,
            hint,
            okText,
            cancelText
        ) {
            if (cont.isActive) {
                cont.resume(it)
            }
        }
    }

    suspend fun time(
        context: Context,
        use24Hours: Boolean,
        default: LocalTime = LocalTime.now()
    ) = suspendCancellableCoroutine<LocalTime?> { cont ->
        Pickers.time(
            context,
            use24Hours,
            default
        ) {
            if (cont.isActive) {
                cont.resume(it)
            }
        }
    }

    suspend fun date(
        context: Context,
        default: LocalDate = LocalDate.now()
    ) = suspendCancellableCoroutine<LocalDate?> { cont ->
        Pickers.date(
            context,
            default
        ) {
            if (cont.isActive) {
                cont.resume(it)
            }
        }
    }

    suspend fun datetime(
        context: Context,
        use24Hours: Boolean,
        default: LocalDateTime = LocalDateTime.now()
    ) = suspendCancellableCoroutine<LocalDateTime?> { cont ->
        Pickers.datetime(context, use24Hours, default) {
            if (cont.isActive) {
                cont.resume(it)
            }
        }
    }

    suspend fun menu(anchorView: View, @MenuRes menu: Int) = suspendCancellableCoroutine<Int> { cont ->
        Pickers.menu(anchorView, menu) {
            if (cont.isActive) {
                cont.resume(it)
            }
            true
        }
    }

    suspend fun menu(anchorView: View, items: List<CharSequence?>) = suspendCancellableCoroutine<Int> { cont ->
        Pickers.menu(anchorView, items) {
            if (cont.isActive) {
                cont.resume(it)
            }
            true
        }
    }

    suspend fun number(
        context: Context,
        title: CharSequence,
        description: CharSequence? = null,
        default: Number? = null,
        allowDecimals: Boolean = true,
        allowNegative: Boolean = false,
        hint: CharSequence? = null,
        okText: CharSequence? = context.getString(android.R.string.ok),
        cancelText: CharSequence? = context.getString(android.R.string.cancel)
    ) = suspendCancellableCoroutine<Number?> { cont ->
        Pickers.number(
            context,
            title,
            description,
            default,
            allowDecimals,
            allowNegative,
            hint,
            okText,
            cancelText
        ) {
            if (cont.isActive) {
                cont.resume(it)
            }
        }
    }

    suspend fun item(
        context: Context,
        title: CharSequence,
        items: List<CharSequence>,
        defaultSelectedIndex: Int = -1,
        okText: CharSequence? = context.getString(android.R.string.ok),
        cancelText: CharSequence? = context.getString(android.R.string.cancel)
    ) = suspendCancellableCoroutine<Int?> { cont ->
        Pickers.item(context, title, items, defaultSelectedIndex, okText, cancelText) {
            if (cont.isActive) {
                cont.resume(it)
            }
        }
    }

    suspend fun items(
        context: Context,
        title: CharSequence,
        items: List<CharSequence>,
        defaultSelectedIndices: List<Int> = listOf(),
        okText: CharSequence? = context.getString(android.R.string.ok),
        cancelText: CharSequence? = context.getString(android.R.string.cancel)
    ) = suspendCancellableCoroutine<List<Int>?> { cont ->
        Pickers.items(context, title, items, defaultSelectedIndices, okText, cancelText) {
            if (cont.isActive) {
                cont.resume(it)
            }
        }
    }

}