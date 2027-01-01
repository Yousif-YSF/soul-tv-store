/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.aurora.store.compose.ui.accounts

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import kotlin.math.roundToInt

/**
 * Native TV remote controls for an embedded view. No DOM access. Keep the reticle
 * outside the scrolling child so the coordinates of the dot and tap always match.
 */
internal class RemoteSignInPanel(
    private val page: View,
    private val onModeChanged: (Boolean) -> Unit
) : FrameLayout(page.context) {
    private val density = resources.displayMetrics.density
    private val diameter = (26 * density).roundToInt()
    private val dot = object : View(page.context) {
        private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            val c = width / 2f
            pen.style = Paint.Style.STROKE
            pen.strokeWidth = 5f * density
            pen.color = Color.BLACK
            canvas.drawCircle(c, c, 10f * density, pen)
            pen.color = Color.rgb(90, 255, 220)
            pen.strokeWidth = 2.5f * density
            canvas.drawCircle(c, c, 10f * density, pen)
            pen.style = Paint.Style.FILL
            pen.color = Color.BLACK
            canvas.drawCircle(c, c, 3.5f * density, pen)
            pen.color = Color.WHITE
            canvas.drawCircle(c, c, 2f * density, pen)
        }
    }
    internal var pointerMode = true
        private set
    internal var pointX = 0f
        private set
    internal var pointY = 0f
        private set

    init {
        page.isFocusable = true
        page.isFocusableInTouchMode = true
        addView(page, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        dot.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(dot, LayoutParams(diameter, diameter, android.view.Gravity.LEFT or android.view.Gravity.TOP))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post { if (isAttachedToWindow && isShown) page.requestFocus() }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        if (oldw <= 0 || oldh <= 0) {
            pointX = w / 2f
            pointY = h / 2f
        }
        place(pointX, pointY)
        if (!page.hasFocus() && oldh <= 0) page.requestFocus()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus && isShown && width > 0 && !page.hasFocus()) page.requestFocus()
    }

    private fun place(x: Float, y: Float) {
        pointX = x.coerceIn(0f, (width - 1).coerceAtLeast(0).toFloat())
        pointY = y.coerceIn(0f, (height - 1).coerceAtLeast(0).toFloat())
        dot.translationX = pointX - diameter / 2f
        dot.translationY = pointY - diameter / 2f
    }

    private fun move(dx: Int, dy: Int, repeats: Int) {
        val step = density * when {
            repeats >= 7 -> 36
            repeats >= 2 -> 17
            else -> 6
        }
        val x = pointX + dx * step
        val y = pointY + dy * step
        place(x, y)
        if (y != pointY || x != pointX) {
            page.scrollBy((x - pointX).roundToInt(), (y - pointY).roundToInt())
        }
    }

    private fun tap() {
        page.requestFocus()
        val time = SystemClock.uptimeMillis()
        for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(time, SystemClock.uptimeMillis(), action, pointX, pointY, 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try {
                page.dispatchTouchEvent(event)
            } finally {
                event.recycle()
            }
        }
    }

    private fun sendKey(code: Int, shift: Boolean = false) {
        page.requestFocus()
        val time = SystemClock.uptimeMillis()
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            page.dispatchKeyEvent(KeyEvent(time, time, action, code, 0,
                if (shift) KeyEvent.META_SHIFT_ON else 0))
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        handleRemote(event) || super.dispatchKeyEvent(event)

    /** Consume both halves of a handled key. Back, text, Tab and IME actions stay native. */
    fun handleRemote(event: KeyEvent): Boolean {
        if (width <= 0 || height <= 0 || !isEnabled) return false
        val down = event.action == KeyEvent.ACTION_DOWN
        val first = down && event.repeatCount == 0
        val code = event.keyCode
        // IME completion and hardware keyboard Enter must stay with the text editor.
        if ((event.flags and (KeyEvent.FLAG_EDITOR_ACTION or KeyEvent.FLAG_SOFT_KEYBOARD)) != 0 ||
            event.action == KeyEvent.ACTION_MULTIPLE) return false
        if ((code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) &&
            (event.device?.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC ||
                page.onCheckIsTextEditor())) return false
        when (code) {
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_REWIND,
            KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_PAGE_UP -> if (down && event.repeatCount % 4 == 0) {
                val backwards = code == KeyEvent.KEYCODE_MEDIA_REWIND || code == KeyEvent.KEYCODE_PAGE_UP
                page.scrollBy(0, (if (backwards) -1 else 1) * height / 2)
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MENU -> if (first) {
                pointerMode = !pointerMode
                dot.visibility = if (pointerMode) VISIBLE else INVISIBLE
                onModeChanged(pointerMode)
            }
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BUTTON_A -> if (first) {
                if (pointerMode) tap() else sendKey(KeyEvent.KEYCODE_ENTER)
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> if (down) {
                if (pointerMode) {
                    when (code) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> move(-1, 0, event.repeatCount)
                        KeyEvent.KEYCODE_DPAD_RIGHT -> move(1, 0, event.repeatCount)
                        KeyEvent.KEYCODE_DPAD_UP -> move(0, -1, event.repeatCount)
                        else -> move(0, 1, event.repeatCount)
                    }
                } else if (first) {
                    sendKey(KeyEvent.KEYCODE_TAB,
                        code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_UP)
                }
            }
            else -> return false
        }
        return true
    }
}
