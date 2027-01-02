package com.otherwurld.g9

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.PowerManager
import android.os.SystemClock
import android.text.format.DateFormat
import android.provider.Settings
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.graphics.drawable.toBitmap
import com.otherwurld.g9.protocol.*
import com.otherwurld.g9.ui.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Date
import java.util.concurrent.Executors

class App : Application() {
    lateinit var hub: Hub
    override fun onCreate() { super.onCreate(); hub = Hub(this) }
}

/** Runs when the lights are due to go off or on, even if the app isn't open. */
class NightAlarm : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val busy = goAsync()
        (c.applicationContext as App).hub.lights { busy.finish() }
    }
}

/** Holds the connection to the controller and everything the screens show. */
class Hub(private val app: Context) : PadActions {
    val state = MutableStateFlow(UiState())
    val live = LivePad()

    private val usb = app.getSystemService(UsbManager::class.java)
    private val prefs = app.getSharedPreferences("g9", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val updater = Updater(app, scope)
    /** The controller is only ever talked to from this one thread. */
    private val wire = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

    // Touched only on [wire].
    private var transport: UsbTransport? = null
    private var client: G9Client? = null
    /** What the controller holds. At night its lights are off here, while the state keeps the daytime ones. */
    private var stored = G9Config()

    /** Whether the lights were last set for the night, so they aren't read again each time. Null if that isn't known. */
    @Volatile private var lit: Boolean? = null

    private var openDevice: String? = null
    /** Permission is asked for once per connection; after a "no", only when tapped. */
    private var asked: String? = null

    init {
        scope.launch { updater.state.collect { u -> state.update { it.copy(update = u) } } }
        prefs.getString(SHORTCUTS, null)?.let { s -> state.update { it.copy(shortcuts = ShortcutText.read(s)) } }
        prefs.getString(GESTURES, null)?.let { s -> state.update { it.copy(gestures = GestureText.read(s)) } }
        prefs.getString(APPS, null)?.let { s ->
            val all = JSONObject(s)
            state.update { st -> st.copy(apps = all.keys().asSequence().associateWith { k -> all.getJSONObject(k).let { AppEntry(it.getString("id"), it.getString("label")) } }) }
        }
        Finish.entries.firstOrNull { it.name == prefs.getString(FINISH, null) }?.let { f -> state.update { it.copy(finish = f) } }
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED); addAction(UsbManager.ACTION_USB_DEVICE_DETACHED); addAction(ALLOWED)
            addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    Intent.ACTION_SCREEN_ON -> { nudge(); return lights() }
                    Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> return lights()
                }
                if (i.action == UsbManager.ACTION_USB_DEVICE_DETACHED && IntentCompat.getParcelableExtra(i, UsbManager.EXTRA_DEVICE, UsbDevice::class.java)?.padMode() != null) left()
                if (i.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) pressed()
                refresh()
            }
        }, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        state.update { it.copy(keepAwake = prefs.getBoolean(AWAKE, true), lastDrop = prefs.getString(DROP, null)) }
        prefs.getString(NIGHT, null)?.let { s -> state.update { it.copy(night = Night.read(s)) } }
        lights()
        scope.launch { while (true) { delay(NUDGE_MS); nudge(); lights() } }
    }

    private var lastPress = SystemClock.elapsedRealtime()
    /** A button was pressed or the controller arrived, so it was awake just now. */
    fun pressed() { lastPress = SystemClock.elapsedRealtime() }

    private fun pad() = usb.deviceList.values.firstOrNull { it.padMode() != null }

    /** Asks the controller a harmless question, because a silent one goes to sleep. Works without the app open. */
    private fun nudge() {
        if (!state.value.keepAwake || !app.getSystemService(PowerManager::class.java).isInteractive) return
        val dev = pad()?.takeIf { it.padMode() == PadMode.ANDROID && usb.hasPermission(it) } ?: return
        scope.launch(wire) {
            val open = client
            if (open != null) open.ping() else UsbTransport.open(usb, dev)?.use { G9Client(it).ping() }
        }
    }

    /** Turns the lights off or on if it is time to, and sets the alarm for the next time. Safe to call at any moment. */
    fun lights(done: () -> Unit = {}) {
        val now = ZonedDateTime.now()
        val night = state.value.night
        val dark = night.dark(now)
        val next = night.next(now)
        val clock24 = DateFormat.is24HourFormat(app)
        state.update { it.copy(dark = dark, clock24 = clock24, nextNight = next?.let { t -> clockAt(t, ZoneId.systemDefault(), clock24) }) }
        val alarms = app.getSystemService(AlarmManager::class.java)
        val alarm = PendingIntent.getBroadcast(app, 1, Intent(app, NightAlarm::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (next == null) alarms.cancel(alarm)
        else if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm)
        val dev = reachable()
        // Never used and nothing to bring back: leave the controller alone.
        if (dev == null || lit == !dark || !dark && !prefs.contains(DAYLIGHT)) return done()
        scope.launch(wire) {
            try {
                val open = client
                if (open != null) setLights(open, dark, night.home) else UsbTransport.open(usb, dev)?.use { setLights(G9Client(it), dark, night.home) }
            } catch (e: G9Exception) {
                lit = null // tried again at the next check
                if (client != null) state.update { it.copy(message = e.message) }
            } finally { done() }
        }
    }

    /** The controller, if its settings can be changed right now. */
    private fun reachable() = pad()?.takeIf { it.padMode() == PadMode.ANDROID && usb.hasPermission(it) }

    /** The lights to go back to. Kept outside the controller, because it remembers being dark. */
    private fun daylight(): Lights? = try {
        prefs.getString(DAYLIGHT, null)?.let { ProfileText.read(it, G9Config()).lights }
    } catch (_: IllegalArgumentException) { null }
    private fun keepDaylight(l: Lights) = prefs.edit().putString(DAYLIGHT, ProfileText.write(G9Config().withLights(l))).commit()

    private fun setLights(c: G9Client, dark: Boolean, homeToo: Boolean) {
        val now = c.readLights()
        val day = now.daytime(daylight())
        if (dark) keepDaylight(day) // before anything goes dark, so the colours can't be lost
        val held = c.setLights(now, if (dark) day.off(homeToo) else day)
        if (!dark) prefs.edit().remove(DAYLIGHT).commit()
        lit = !dark
        if (c === client) { stored = stored.withLights(held); state.update { it.copy(message = null) } }
    }

    override fun setDark(dark: Boolean) = night(state.value.night.byHand(dark, ZonedDateTime.now()))
    override fun setNight(edit: (Night) -> Night) = night(state.value.night.edit(ZonedDateTime.now(), edit))
    override fun nightPanel(show: Boolean) = state.update { it.copy(nightPanel = show) }
    private fun night(n: Night) {
        prefs.edit().putString(NIGHT, n.write()).apply()
        state.update { it.copy(night = n) }
        lit = null
        lights()
    }

    /** For the shortcut: the other way round from now. Does nothing if the controller can't be reached. */
    fun flipLights(): Boolean {
        if (reachable() == null) { say?.invoke("Open PadAway once so it can change the lights."); return false }
        setDark(!state.value.dark)
        return true
    }

    /**
     * Shows a short message over whatever is open. Set by the shortcut service, because Android hides
     * toasts from an app in the background that has no notification permission.
     */
    var say: ((String) -> Unit)? = null

    /** The controller has left USB. Changing its mode does that for a moment too, so wait before saying anything. */
    private fun left() {
        val quiet = (SystemClock.elapsedRealtime() - lastPress) / 60_000
        val time = DateFormat.getTimeFormat(app).format(Date())
        scope.launch {
            delay(6_000)
            if (pad() != null) return@launch
            val note = dropNote(time, quiet, state.value.keepAwake)
            prefs.edit().putString(DROP, note).apply()
            state.update { it.copy(dropped = true, lastDrop = note) }
            if (!visible && app.getSystemService(PowerManager::class.java).isInteractive)
                say?.invoke("Controller asleep? Press Home on it once.")
        }
    }

    override fun awake(show: Boolean) = state.update { it.copy(awakePanel = show) }
    override fun setKeepAwake(on: Boolean) { prefs.edit().putBoolean(AWAKE, on).apply(); state.update { it.copy(keepAwake = on) }; nudge() }

    var visible = false
        set(v) { field = v; if (v) {
            asked = null
            val a = allowed()
            // Opens by itself until it has been finished or put off once. A switch that is already on needs a moment to connect.
            state.update { it.copy(updateLater = false, shortcutsAllowed = a, guide = it.guide || !a && !it.shortcutsOn && !prefs.getBoolean(GUIDED, false)) }
            refresh()
            updater.check()
        } }

    override fun update() = updater.install()
    override fun updateLater() = state.update { it.copy(updateLater = true) }
    override fun connect() { asked = null; openDevice = null; refresh() }

    fun refresh() {
        val (dev, mode) = usb.deviceList.values.firstNotNullOfOrNull { d -> d.padMode()?.let { d to it } } ?: (null to null)
        if (dev == null || dev.deviceName != openDevice) {
            openDevice = null
            lit = null
            scope.launch(wire) { transport?.close(); transport = null; client = null }
        }
        if (dev != null) state.update { it.copy(dropped = false) }
        when {
            dev == null -> { asked = null; live.down.clear(); link(Link.NONE) }
            mode == PadMode.XBOX -> link(Link.XBOX)
            mode == PadMode.DS5 -> link(Link.DS5)
            openDevice != null -> Unit
            !usb.hasPermission(dev) -> {
                link(Link.NEEDS_PERMISSION)
                if (visible && asked != dev.deviceName) {
                    asked = dev.deviceName
                    usb.requestPermission(dev, PendingIntent.getBroadcast(app, 0, Intent(ALLOWED).setPackage(app.packageName), PendingIntent.FLAG_MUTABLE))
                }
            }
            visible -> {
                openDevice = dev.deviceName
                state.update { it.copy(link = Link.READING, name = g9Products[dev.productId] ?: "Legion G9", message = null) }
                scope.launch(wire) {
                    try {
                        val t = UsbTransport.open(usb, dev) ?: throw G9Exception("Android couldn't open the controller")
                        transport = t
                        client = G9Client(t)
                        read()
                    } catch (e: G9Exception) { failed(e, Link.ERROR) }
                }
            }
        }
    }

    private fun link(l: Link) = state.update { it.copy(link = l, message = null) }

    private fun read() {
        stored = (client ?: return).readAll().config
        val day = stored.withLights(stored.lights.daytime(daylight()))
        keepFirstBackup(day)
        val original = try { ProfileText.read(firstBackup.readText(), stored) } catch (_: IllegalArgumentException) { null } catch (_: IOException) { null }
        remember(stored)
        state.update { s ->
            s.copy(link = Link.READY, config = day, original = original, before = null, message = null, setup = Setup.entries.firstOrNull { it.isOn(day) } ?: s.setup)
        }
        // The first time, Default is simply on. Not if something on a back button couldn't be put back.
        if (!prefs.contains(USED) && original != null && BackButton.entries.none { stored.backAction(it) is BackAction.Unknown }) {
            prefs.edit().putBoolean(USED, true).apply()
            replace { Setup.DEFAULT.on(it).withLowestEmpty() }
        } else if (!prefs.contains(MOVED)) withoutOldSetup(stored)?.let { n -> replace { n } } // once, so Undo sticks
        prefs.edit().putBoolean(MOVED, true).apply()
        lit = null
        scope.launch { lights() }
    }

    /** The shortcut service needs these even when the controller's settings haven't been read. */
    private fun remember(c: G9Config) = prefs.edit().putBoolean(SWAPPED, c.swapFaceButtons)
        .putString(TABLET, c.tabletButtons().joinToString(",") { it.name }).apply()

    /** The back buttons that send Home for the tablet, as last seen on the controller. */
    val tabletButtons get() = prefs.getString(TABLET, "")!!.split(',').mapNotNull { n -> Ctl.entries.firstOrNull { it.name == n } }

    private val firstBackup = File(app.filesDir, "before-g9-companion.g9profile")

    /** What was on the controller before this app ever changed it. */
    private fun keepFirstBackup(c: G9Config) {
        if (!firstBackup.exists()) firstBackup.writeText(ProfileText.write(c))
    }

    private fun failed(e: Exception, l: Link) = state.update { it.copy(link = l, message = e.message) }

    /** Shows the change at once, writes it, and puts the real value back if the controller refused it. */
    private fun change(edit: (G9Config) -> G9Config) {
        if (state.value.link != Link.READY) return
        state.update { it.copy(config = edit(it.config), message = null) }
        scope.launch(wire) {
            val c = client ?: return@launch
            try {
                // While the lights are off, new ones are only remembered for the morning.
                val day = daylight()
                val want = edit(if (day == null) stored else stored.withLights(day))
                if (day != null) keepDaylight(want.lights)
                stored = c.apply(stored, if (day != null) want.withLights(stored.lights) else want)
                remember(stored)
            } catch (e: G9Exception) {
                try {
                    read(); failed(e, Link.READY)
                } catch (again: G9Exception) { if (client === c) failed(again, Link.ERROR) }
            }
        }
    }

    override fun open(p: Page) = state.update { it.copy(page = p, layer = Layer.FRONT, selected = if (p == Page.TUNE) Ctl.LS else null) }
    override fun tune(edit: (G9Config) -> G9Config) { state.update { it.copy(before = null) }; change(edit) }
    override fun pick(p: Setup) = state.update { it.copy(setup = p) }
    override fun use(p: Setup) { prefs.edit().putBoolean(USED, true).apply(); replace(p::on) }
    override fun undo() { val b = state.value.before ?: return; state.update { it.copy(before = null) }; change { b } }
    override fun restore() { val o = state.value.original ?: return; replace { o } }
    private fun replace(edit: (G9Config) -> G9Config) {
        if (state.value.link != Link.READY) return
        state.update { it.copy(before = it.config) }
        change(edit)
    }
    override fun select(c: Ctl?) = state.update { if (it.page == Page.SETUPS || it.page == Page.TUNE && c !in tunable) it else it.copy(selected = c) }
    override fun show(l: Layer) = state.update { it.copy(layer = l, selected = it.selected?.takeIf { c -> l.shows(c) && (l != Layer.VIEW || c.canBeShortcut) }) }
    override fun setFinish(f: Finish) {
        state.update { it.copy(finish = f) }
        prefs.edit().putString(FINISH, f.name).apply()
    }
    /** Holding the real View button shows its shortcuts for as long as it is held. */
    private var peekedFrom: Layer? = null
    fun peek(down: Boolean) {
        val s = state.value
        if (down && peekedFrom == null && s.page == Page.BUTTONS && s.layer != Layer.VIEW && s.selected == null) { peekedFrom = s.layer; show(Layer.VIEW) }
        else if (!down) { peekedFrom?.let { if (s.selected == null) show(it) }; peekedFrom = null }
    }
    override fun setBack(c: Ctl, a: BackAction) { c.back?.let { b -> tune { it.copy(back = it.back + (b to a)) } } }

    override fun setShortcut(c: Ctl, a: TabletAction?, app: AppEntry?) {
        state.update { it.copy(shortcuts = if (a == null) it.shortcuts - c else it.shortcuts + (c to a)) }
        prefs.edit().putString(SHORTCUTS, ShortcutText.write(state.value.shortcuts)).apply()
        picked(c.name, a, app)
    }

    override fun setGesture(g: Gesture, a: TabletAction?, app: AppEntry?) {
        state.update { it.copy(gestures = if (a == null) it.gestures - g else it.gestures + (g to a)) }
        prefs.edit().putString(GESTURES, GestureText.write(state.value.gestures)).apply()
        picked(g.name, a, app)
    }

    private fun picked(key: String, a: TabletAction?, entry: AppEntry?) {
        state.update { it.copy(apps = if (entry == null) it.apps - key else it.apps + (key to entry.copy(icon = null))) }
        val all = JSONObject()
        state.value.apps.forEach { (k, v) -> all.put(k, JSONObject().put("id", v.id).put("label", v.label)) }
        prefs.edit().putString(APPS, all.toString()).apply()
        if ((a == TabletAction.BRIGHTER || a == TabletAction.DIMMER) && !Settings.System.canWrite(app)) allowBrightness()
    }

    /** Android's own page for letting this app change the brightness. */
    fun allowBrightness() = app.startActivity(
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.fromParts("package", app.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    override fun listApps() {
        scope.launch(Dispatchers.IO) {
            val pm = app.packageManager
            val list = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .distinctBy { it.activityInfo.packageName }.filter { it.activityInfo.packageName != app.packageName }
                .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm).toBitmap(96, 96).asImageBitmap()) }
                .sortedBy { it.label.lowercase() }
            state.update { it.copy(installed = list) }
        }
    }

    private fun allowed(): Boolean {
        val me = android.content.ComponentName(app, ShortcutService::class.java)
        return android.provider.Settings.Secure.getString(app.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').any { android.content.ComponentName.unflattenFromString(it) == me }
    }

    override fun guide(show: Boolean) {
        if (!show) prefs.edit().putBoolean(GUIDED, true).apply()
        // Starts fresh, so the last step is a real test and not an old result.
        state.update { it.copy(guide = show, triedSwitch = false, lastShortcut = if (show) null else it.lastShortcut) }
    }

    override fun openAccessibility() {
        state.update { it.copy(triedSwitch = true) }
        app.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun openAppInfo() = app.startActivity(
        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", app.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    /** The controller sends swapped letters when its layout is swapped; this gives the button's real place. */
    fun place(c: Ctl) = if (!prefs.getBoolean(SWAPPED, false)) c else when (c) {
        Ctl.A -> Ctl.B; Ctl.B -> Ctl.A; Ctl.X -> Ctl.Y; Ctl.Y -> Ctl.X; else -> c
    }

    private companion object {
        const val ALLOWED = "com.otherwurld.g9.USB_ALLOWED"
        const val SHORTCUTS = "shortcuts"
        const val SWAPPED = "swapped"
        const val FINISH = "finish"
        const val GESTURES = "gestures"
        const val TABLET = "tabletButtons"
        const val AWAKE = "keepAwake"
        const val DROP = "lastDrop"
        const val NIGHT = "night"
        const val DAYLIGHT = "daylight"
        const val USED = "setupUsed"
        const val APPS = "apps"
        const val MOVED = "movedOffL5"
        const val GUIDED = "guided"
    }
}
