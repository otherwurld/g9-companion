package com.otherwurld.g9

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import androidx.core.content.IntentCompat
import com.otherwurld.g9.ui.Update
import com.otherwurld.g9.ui.buildOf
import com.otherwurld.g9.ui.plainNotes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Finds the newest release on GitHub and installs it when asked. Android itself refuses an APK that
 * isn't signed with this app's key or isn't newer, so nothing else has to be trusted here.
 */
class Updater(private val app: Context, private val scope: CoroutineScope) {
    val state = MutableStateFlow<Update>(Update.None)
    private var from: String? = null
    private var notes = ""
    private var looked = 0L
    private var wanted = false

    /** Quiet when offline: an update can always wait. */
    fun check() {
        if (wanted && app.packageManager.canRequestPackageInstalls()) { wanted = false; return install() }
        wanted = false
        val now = System.currentTimeMillis()
        if (state.value is Update.Busy || now - looked < TEN_MINUTES) return
        looked = now
        scope.launch(Dispatchers.IO) {
            try {
                val r = JSONObject(get(LATEST).run { try { inputStream.bufferedReader().readText() } finally { disconnect() } })
                val name = r.getString("tag_name").removePrefix("v")
                val files = r.getJSONArray("assets")
                val apk = (0 until files.length()).map { files.getJSONObject(it).getString("browser_download_url") }.firstOrNull { it.endsWith(".apk") }
                val mine = app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode
                if (apk != null && (buildOf(name) ?: 0) > mine) { from = apk; notes = plainNotes(r.optString("body")); if (state.value !is Update.Busy) state.value = Update.Ready(name, notes) }
            } catch (_: IOException) { looked = 0 } catch (_: JSONException) { }
        }
    }

    fun install() {
        val name = state.value.version ?: return
        val url = from ?: return
        if (state.value is Update.Busy) return
        if (!app.packageManager.canRequestPackageInstalls()) { // carries on by itself when the person comes back
            wanted = true
            return app.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        state.value = Update.Busy(name, 0)
        scope.launch(Dispatchers.IO) {
            val installer = app.packageManager.packageInstaller
            var id = -1
            try {
                id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(app.packageName)
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                })
                installer.openSession(id).use { session ->
                    val c = get(url)
                    try {
                        val size = c.contentLengthLong
                        c.inputStream.use { input -> session.openWrite("app", 0, size).use { out ->
                            val buf = ByteArray(65536)
                            var done = 0L
                            while (true) {
                                val n = input.read(buf); if (n < 0) break
                                out.write(buf, 0, n); done += n
                                if (size > 0) state.value = Update.Busy(name, (done * 100 / size).toInt())
                            }
                            session.fsync(out)
                        } }
                    } finally { c.disconnect() }
                    // Mutable, because Android adds the result to it.
                    session.commit(PendingIntent.getBroadcast(app, id, Intent(app, InstallResult::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).intentSender)
                }
            } catch (_: IOException) {
                if (id >= 0) try { installer.abandonSession(id) } catch (_: SecurityException) { }
                state.value = Update.Failed(name)
            }
        }
    }

    fun result(i: Intent) {
        val name = state.value.version ?: return
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(i, Intent.EXTRA_INTENT, Intent::class.java)?.let { app.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS -> Unit // Android has already closed this version
            PackageInstaller.STATUS_FAILURE_ABORTED -> state.value = Update.Ready(name, notes)
            else -> state.value = Update.Failed(name)
        }
    }

    private fun get(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000; readTimeout = 20_000
        if (responseCode != 200) { disconnect(); throw IOException("$responseCode") }
    }

    private companion object {
        const val LATEST = "https://api.github.com/repos/otherwurld/padaway/releases/latest"
        const val TEN_MINUTES = 600_000L // GitHub allows 60 looks an hour
    }
}

/** Android reports here how an install went, or that it wants the person to confirm it. */
class InstallResult : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = (c.applicationContext as App).hub.updater.result(i)
}
