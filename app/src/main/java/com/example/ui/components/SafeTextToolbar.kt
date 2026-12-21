package com.example.ui.components

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus

/**
 * Guards Compose's floating ActionMode TextToolbar against AOSP DecorView teardown races
 * ("Destroying unexpected ActionMode instance of TYPE_FLOATING") when dialogs, sheets, or
 * screens close while a text selection/paste menu is active.
 */
private class SafeTextToolbar(
    private val view: View,
    private val delegate: TextToolbar
) : TextToolbar {

    private var isMenuActive: Boolean = false
    private var isDisposed: Boolean = false

    override val status: TextToolbarStatus
        get() = if (isMenuActive && !isDisposed) delegate.status else TextToolbarStatus.Hidden

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        if (isDisposed || !view.isAttachedToWindow) return
        if (isMenuActive || delegate.status == TextToolbarStatus.Shown) {
            hide()
        }
        runCatching {
            delegate.showMenu(
                rect = rect,
                onCopyRequested = onCopyRequested?.let { cb ->
                    {
                        cb()
                        hide()
                    }
                },
                onPasteRequested = onPasteRequested?.let { cb ->
                    {
                        cb()
                        hide()
                    }
                },
                onCutRequested = onCutRequested?.let { cb ->
                    {
                        cb()
                        hide()
                    }
                },
                onSelectAllRequested = onSelectAllRequested
            )
            isMenuActive = true
        }.onFailure {
            isMenuActive = false
        }
    }

    override fun hide() {
        if (!isMenuActive && delegate.status != TextToolbarStatus.Shown) return
        isMenuActive = false
        if (view.isAttachedToWindow) {
            runCatching { delegate.hide() }
        }
    }

    fun dispose() {
        hide()
        isDisposed = true
    }
}

@Composable
fun WithSafeTextToolbar(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val delegate = LocalTextToolbar.current
    val safeToolbar = remember(view, delegate) {
        SafeTextToolbar(view = view, delegate = delegate)
    }

    DisposableEffect(view, safeToolbar) {
        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit

            override fun onViewDetachedFromWindow(v: View) {
                safeToolbar.hide()
            }
        }
        view.addOnAttachStateChangeListener(attachListener)
        onDispose {
            view.removeOnAttachStateChangeListener(attachListener)
            safeToolbar.dispose()
        }
    }

    CompositionLocalProvider(LocalTextToolbar provides safeToolbar) {
        content()
    }
}

fun dismissWithTextCleanup(
    focusManager: FocusManager,
    keyboardController: SoftwareKeyboardController?,
    textToolbar: TextToolbar,
    onDismiss: () -> Unit
) {
    runCatching { textToolbar.hide() }
    runCatching { focusManager.clearFocus(force = true) }
    runCatching { keyboardController?.hide() }
    onDismiss()
}
