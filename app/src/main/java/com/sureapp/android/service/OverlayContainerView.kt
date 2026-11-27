package com.sureapp.android.service

import android.content.Context
import android.os.Build
import android.view.KeyEvent
import android.widget.FrameLayout
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

/**
 * Root container for the accessibility overlay that intercepts both hardware/legacy Back key
 * events and Android 13+/15 predictive back gestures so the gate cannot be dismissed by Back.
 */
class OverlayContainerView(
    context: Context,
    var onBackIntercepted: () -> Unit = {},
) : FrameLayout(context) {

    private var backInvokedCallback: OnBackInvokedCallback? = null

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                onBackIntercepted()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestFocus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backInvokedCallback == null) {
            val callback = OnBackInvokedCallback {
                onBackIntercepted()
            }
            backInvokedCallback = callback
            runCatching {
                findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_OVERLAY,
                    callback,
                )
            }
        }
    }

    override fun onDetachedFromWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backInvokedCallback?.let { callback ->
                runCatching {
                    findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(callback)
                }
            }
            backInvokedCallback = null
        }
        super.onDetachedFromWindow()
    }
}
