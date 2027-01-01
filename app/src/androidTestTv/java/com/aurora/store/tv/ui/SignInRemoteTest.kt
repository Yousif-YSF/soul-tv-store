/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.aurora.store.tv.ui

import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.platform.app.InstrumentationRegistry
import com.aurora.store.R
import com.aurora.store.compose.navigation.Destination
import com.aurora.store.compose.ui.accounts.RemoteSignInPanel
import com.aurora.store.compose.ui.splash.SignInChoices
import com.aurora.store.compose.ui.splash.guestDestination
import com.aurora.store.tv.theme.Theme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class SignInRemoteTest {
    @get:Rule val rule = createComposeRule()

    @Test fun guestGoesToSearchWithoutRequestingAnAccount() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        var choice: Destination? = null
        rule.setContent {
            Theme {
                Column {
                    SignInChoices(true, false, { error("Google selected") },
                        { error("Dispenser called") }, false, { choice = guestDestination(null, null) })
                }
            }
        }
        rule.onNodeWithText(ctx.getString(R.string.soul_guest))
            .assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        rule.onNodeWithText(ctx.getString(R.string.account_google))
            .assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
        rule.onNodeWithText(ctx.getString(R.string.soul_guest))
            .assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.onNodeWithText(ctx.getString(R.string.account_anonymous)).assertDoesNotExist()
        rule.runOnIdle {
            assertEquals(Destination.Search, choice)
            assertEquals(Destination.AppDetails("fixture.tv"), guestDestination("fixture.tv", null))
        }
    }

    @Test fun remoteTapTracksTheDotAndNeverRepeatsOrSwallowsBack() {
        val events = mutableListOf<Triple<Int,Float,Float>>()
        val keys = mutableListOf<KeyEvent>()
        lateinit var panel: RemoteSignInPanel
        lateinit var surface: View
        rule.setContent {
            AndroidView(
                modifier = Modifier.fillMaxSize().onPreviewKeyEvent { panel.handleRemote(it.nativeKeyEvent) },
                factory = { ctx ->
                    surface = object : View(ctx) {
                        override fun dispatchTouchEvent(e: MotionEvent): Boolean {
                            events.add(Triple(e.action, e.x, e.y))
                            return true
                        }
                        override fun dispatchKeyEvent(e: KeyEvent): Boolean {
                            if (e.action == 0) keys.add(KeyEvent(e))
                            return true
                        }
                    }
                    RemoteSignInPanel(surface) {}.also { panel = it }
                }
            )
        }
        rule.waitForIdle()
        val start = rule.runOnIdle { panel.pointX to panel.pointY }
        rule.onRoot().performKeyInput {
            pressKey(Key.DirectionRight)
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionCenter)
        }
        rule.runOnIdle {
            assertTrue(panel.pointX > start.first)
            assertTrue(panel.pointY > start.second)
            assertEquals(listOf(0, 1), events.map { it.first })
            assertEquals(panel.pointX, events.first().second, 0.01f)
            assertEquals(panel.pointY, events.first().third, 0.01f)
            assertEquals(events.first().second, events.last().second, 0.01f)
            assertEquals(events.first().third, events.last().third, 0.01f)
            fun key(code: Int, repeat: Int = 0) =
                panel.handleRemote(KeyEvent(1L, 2L, KeyEvent.ACTION_DOWN, code, repeat))
            key(KeyEvent.KEYCODE_DPAD_CENTER, 4)
            assertEquals(2, events.size)
            assertFalse(key(KeyEvent.KEYCODE_BACK))
            assertFalse(key(KeyEvent.KEYCODE_A))
            key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
            assertEquals(panel.height / 2, surface.scrollY)
            key(KeyEvent.KEYCODE_MEDIA_REWIND)
            assertEquals(0, surface.scrollY)
            key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            assertFalse(panel.pointerMode)
            key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            assertTrue(panel.pointerMode)
            repeat(110) { key(KeyEvent.KEYCODE_DPAD_DOWN, 9) }
            assertTrue(panel.pointY < panel.height && surface.scrollY > 0)
            key(KeyEvent.KEYCODE_MENU)
            assertFalse(panel.pointerMode)
            key(KeyEvent.KEYCODE_DPAD_DOWN)
            key(KeyEvent.KEYCODE_DPAD_UP)
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(listOf(61,61,66), keys.map { it.keyCode })
            assertFalse(keys.first().isShiftPressed)
            assertTrue(keys[1].isShiftPressed)
            key(KeyEvent.KEYCODE_MENU)
            assertTrue(panel.pointerMode)
            panel.layout(0,0,300,100)
            assertTrue(panel.pointX < 300 && panel.pointY < 100)
        }
    }
}
