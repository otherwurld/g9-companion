package com.otherwurld.g9

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.input.InputManager
import android.hardware.usb.UsbManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import com.otherwurld.g9.ui.Ctl
import com.otherwurld.g9.ui.GestureLogic
import com.otherwurld.g9.ui.ShortcutLogic
import com.otherwurld.g9.ui.TabletAction
import com.otherwurld.g9.ui.stepBrightness
import kotlinx.coroutines.flow.update

fun ctlOf(keyCode: Int): Ctl? = when (keyCode) {
    KeyEvent.KEYCODE_BUTTON_A -> Ctl.A
    KeyEvent.KEYCODE_BUTTON_B -> Ctl.B
    KeyEvent.KEYCODE_BUTTON_X -> Ctl.X
    KeyEvent.KEYCODE_BUTTON_Y -> Ctl.Y
    KeyEvent.KEYCODE_BUTTON_L1 -> Ctl.LB
    KeyEvent.KEYCODE_BUTTON_R1 -> Ctl.RB
    KeyEvent.KEYCODE_BUTTON_L2 -> Ctl.LT
    KeyEvent.KEYCODE_BUTTON_R2 -> Ctl.RT
    KeyEvent.KEYCODE_BUTTON_THUMBL -> Ctl.LS
    KeyEvent.KEYCODE_BUTTON_THUMBR -> Ctl.RS
    KeyEvent.KEYCODE_BUTTON_SELECT -> Ctl.VIEW
    KeyEvent.KEYCODE_BUTTON_START -> Ctl.MENU
    KeyEvent.KEYCODE_BUTTON_MODE -> Ctl.HOME
    else -> null
}

/** Turns View + button into Android actions. Only looks at the G9; every other key passes untouched. */
class ShortcutService : AccessibilityService(), InputManager.InputDeviceListener {
    private val hub get() = (application as App).hub
    private val logic = ShortcutLogic({ front != null && front == launcher }) { hub.state.value.shortcuts[it] }
    private val timer = Handler(Looper.getMainLooper())
    private val gestures = GestureLogic({ hub.state.value.gestures[it] }, { ms, f -> Runnable(f).let { timer.postDelayed(it, ms); { timer.removeCallbacks(it) } } }, { g, a -> run(a, g.name) })
    private var tabletDown = false
    /** The app last brought to the front. The notification shade and its like don't count. */
    private var front: String? = null
    private var launcher: String? = null
    private val known = HashMap<Int, Boolean>()

    override fun onServiceConnected() {
        launcher = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        getSystemService(InputManager::class.java).registerInputDeviceListener(this, null)
        hub.say = ::say
        hub.state.update { it.copy(shortcutsOn = true) }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        hub.say = null
        getSystemService(InputManager::class.java).unregisterInputDeviceListener(this)
        hub.state.update { it.copy(shortcutsOn = false, shortcutsHear = false, lastShortcut = null) }
        return super.onUnbind(intent)
    }

    override fun onKeyEvent(e: KeyEvent): Boolean {
        val c = ctlOf(e.keyCode) ?: return false
        // Android can briefly not know a controller that was just plugged in, so that isn't remembered as a no.
        if (!(known[e.deviceId] ?: e.device?.let { d -> isG9(d).also { known[e.deviceId] = it } } ?: false)) return false
        hub.pressed()
        if (!hub.state.value.shortcutsHear) hub.state.update { it.copy(shortcutsHear = true) }
        val down = e.action == KeyEvent.ACTION_DOWN
        if (c == Ctl.HOME && (tabletDown || down && hub.tabletButtons.isNotEmpty())) {
            tabletDown = down
            hub.tabletButtons.forEach { if (down) hub.live.down[it] = true else hub.live.down.remove(it) }
            gestures.key(down)
            return true
        }
        val at = hub.place(c)
        val r = logic.key(at, down)
        r.run?.let { run(it, at.name) }
        return r.swallow
    }

    private fun isG9(d: InputDevice): Boolean {
        // In Xbox mode only the USB maker's name tells a G9 from any other Xbox 360 pad.
        val maker = if (d.vendorId != 0x045E) null else getSystemService(UsbManager::class.java).deviceList.values
            .firstOrNull { it.padMode() == PadMode.XBOX }?.manufacturerName
        return modeOf(d.vendorId, d.productId, d.name, maker) != null
    }

    /** [key] is the button or gesture, which is how the app it opens is found. */
    private fun run(a: TabletAction, key: String) {
        fun volume(way: Int): Boolean {
            getSystemService(AudioManager::class.java).adjustSuggestedStreamVolume(way, AudioManager.STREAM_MUSIC, AudioManager.FLAG_SHOW_UI)
            return true
        }
        val done = when (a) {
            TabletAction.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            TabletAction.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            TabletAction.QUICK_SETTINGS -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            TabletAction.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            TabletAction.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            TabletAction.SCREENSHOT -> performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
            TabletAction.LOCK -> performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            TabletAction.POWER -> performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
            TabletAction.CLOSE_APP -> closeApp()
            // Asking for recent apps while they are showing opens the app before this one.
            TabletAction.LAST_APP -> performGlobalAction(GLOBAL_ACTION_RECENTS).also { if (it) timer.postDelayed({ performGlobalAction(GLOBAL_ACTION_RECENTS) }, 350) }
            TabletAction.OPEN_APP -> hub.state.value.apps[key]?.let { packageManager.getLaunchIntentForPackage(it.id) }
                ?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } ?: false
            TabletAction.BRIGHTER -> brightness(true)
            TabletAction.DIMMER -> brightness(false)
            TabletAction.LIGHTS -> hub.flipLights()
            TabletAction.PLAY_PAUSE -> {
                val audio = getSystemService(AudioManager::class.java)
                for (way in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) audio.dispatchMediaKeyEvent(KeyEvent(way, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
                true
            }
            TabletAction.MUTE -> volume(AudioManager.ADJUST_TOGGLE_MUTE)
            TabletAction.VOLUME_UP -> volume(AudioManager.ADJUST_RAISE)
            TabletAction.VOLUME_DOWN -> volume(AudioManager.ADJUST_LOWER)
        }
        hub.state.update { it.copy(lastShortcut = a to done) }
    }

    /**
     * Android doesn't let an app stop another one, so this does what a finger does: opens recent
     * apps, where the app just left is in the middle, and swipes it away. Never from the home
     * screen, where that would close whatever was used last.
     */
    private fun closeApp(): Boolean {
        if (closing || front == null || front == launcher || !performGlobalAction(GLOBAL_ACTION_RECENTS)) return false
        closing = true
        timer.postDelayed({
            val screen = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            val up = Path().apply { moveTo(screen.exactCenterX(), screen.height() * 0.55f); lineTo(screen.exactCenterX(), screen.height() * 0.05f) }
            val swipe = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(up, 0, 150)).build()
            val sent = dispatchGesture(swipe, object : GestureResultCallback() {
                override fun onCompleted(g: GestureDescription?) { timer.postDelayed({ closing = false; performGlobalAction(GLOBAL_ACTION_HOME) }, 450) }
                override fun onCancelled(g: GestureDescription?) = failed()
            }, null)
            if (!sent) failed()
        }, 700)
        return true
    }
    private fun brightness(up: Boolean): Boolean {
        if (!Settings.System.canWrite(this)) { hub.allowBrightness(); return false }
        val now = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        return Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, stepBrightness(now, up))
    }

    /** Can't be touched or focused, so it never takes input from a game. */
    private fun say(message: String) {
        val windows = getSystemService(WindowManager::class.java)
        val dp = resources.displayMetrics.density
        val note = TextView(this).apply {
            text = message; textSize = 16f; setTextColor(0xFFE9EDF1.toInt())
            setPadding((24 * dp).toInt(), (14 * dp).toInt(), (24 * dp).toInt(), (14 * dp).toInt())
            background = GradientDrawable().apply { setColor(0xF014181D.toInt()); cornerRadius = 28 * dp }
        }
        val place = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = (48 * dp).toInt() }
        try { windows.addView(note, place) } catch (_: WindowManager.BadTokenException) { return } // the service is just stopping
        timer.postDelayed({ if (note.isAttachedToWindow) windows.removeView(note) }, 4_000)
    }

    private var closing = false
    private fun failed() { closing = false; hub.state.update { it.copy(lastShortcut = TabletAction.CLOSE_APP to false) } }

    override fun onInputDeviceAdded(id: Int) { known.remove(id) }
    // Android also reports a change for small things, so a held View must survive it.
    override fun onInputDeviceChanged(id: Int) { known.remove(id) }
    override fun onInputDeviceRemoved(id: Int) { known.remove(id); logic.reset(); gestures.reset(); tabletDown = false }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        val app = e?.packageName?.toString() ?: return
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && app != "com.android.systemui") front = app
    }
    override fun onInterrupt() = Unit
}
