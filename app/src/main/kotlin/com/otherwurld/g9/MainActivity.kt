package com.otherwurld.g9

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.otherwurld.g9.ui.*

private val barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)

class MainActivity : ComponentActivity() {
    private val hub get() = (application as App).hub

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Ask for the panel's top refresh rate; some tablets hold new apps at 60 Hz otherwise.
        display?.supportedModes?.filter { it.physicalWidth == display?.mode?.physicalWidth }?.maxByOrNull { it.refreshRate }
            ?.let { best -> window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId } }
        setContent {
            val s by hub.state.collectAsState()
            BackHandler(s.asksUpdate || s.guide || s.awakePanel || s.nightPanel || s.page != Page.SETUPS) { if (s.asksUpdate) hub.updateLater() else if (s.guide) hub.guide(false) else if (s.awakePanel) hub.awake(false) else if (s.nightPanel) hub.nightPanel(false) else if (s.page == Page.BUTTONS && s.selected != null) hub.select(null) else hub.open(Page.SETUPS) }
            CompositionLocalProvider(LocalFont provides barlow) {
                Box(Modifier.fillMaxSize().background(Ink.page)) { FixedWidth { ControllerPage(s, hub.live, hub) } }
            }
        }
    }

    override fun onStart() { super.onStart(); hub.visible = true }
    override fun onStop() { hub.visible = false; hub.live.down.clear(); super.onStop() }

    override fun onWindowFocusChanged(has: Boolean) {
        super.onWindowFocusChanged(has)
        if (has) WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        } else { hub.live.down.clear(); hub.peek(false) } // a release sent to another window never arrives here
    }

    // The controller's own input is shown on the drawing, so it must not also move focus around.
    @SuppressLint("RestrictedApi") // lint mistakes the framework method for an androidx one
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val c = ctlOf(e.keyCode) ?: return super.dispatchKeyEvent(e)
        hub.pressed()
        if (e.action == KeyEvent.ACTION_DOWN) hub.live.down[hub.place(c)] = true else hub.live.down.remove(hub.place(c))
        if (c == Ctl.VIEW) hub.peek(e.action == KeyEvent.ACTION_DOWN)
        return true
    }

    override fun dispatchGenericMotionEvent(e: MotionEvent): Boolean {
        if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK) || e.action != MotionEvent.ACTION_MOVE) return super.dispatchGenericMotionEvent(e)
        val p = hub.live
        fun axis(a: Int) = e.getAxisValue(a)
        p.lx = axis(MotionEvent.AXIS_X); p.ly = axis(MotionEvent.AXIS_Y)
        p.rx = axis(MotionEvent.AXIS_Z); p.ry = axis(MotionEvent.AXIS_RZ)
        p.lt = maxOf(axis(MotionEvent.AXIS_LTRIGGER), axis(MotionEvent.AXIS_BRAKE)).coerceIn(0f, 1f)
        p.rt = maxOf(axis(MotionEvent.AXIS_RTRIGGER), axis(MotionEvent.AXIS_GAS)).coerceIn(0f, 1f)
        p.dx = axis(MotionEvent.AXIS_HAT_X); p.dy = axis(MotionEvent.AXIS_HAT_Y)
        return true
    }
}
