package com.zoffcc.applications.aod

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Settings screen, Jetpack Compose. The engine (listener, overlay service,
 * renderer) is untouched Java; this activity only reads and writes the shared
 * settings and sends the same local broadcasts the old screen did.
 *
 * Test notifications without a second device:
 *   adb shell cmd notification post -S bigtext -t 'Title' 'Tag' 'Multiline text'
 */
class MainActivity : ComponentActivity(), UiActions {

    private lateinit var store: PrefStore
    private lateinit var exporter: DocumentExporter
    private lateinit var importer: DocumentImporter
    private val handler = Handler(Looper.getMainLooper())

    private var perms by mutableStateOf(Perms(listener = true, access = true, battery = true, canAuto = false))
    private val items = mutableStateListOf<String>()
    private var live by mutableStateOf(LiveNotifs(emptyList(), emptyMap()))

    private val itemsReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            @Suppress("DEPRECATION")
            val list: ArrayList<NotificationItem>? =
                intent.getParcelableArrayListExtra(notificationobserver.EXTRA_ITEMS)
            // a song change carries no list
            refreshItems(list ?: notificationobserver.latest)
            // the overlay hears this too and may decide after us
            handler.postDelayed({ store.refresh() }, 300L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // let this window see the real cutout so "detect" can measure it
        try {
            val a = window.attributes
            a.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = a
        } catch (ignored: Exception) {
        }

        store = PrefStore(this)
        // The notification-text preview is gone for good: this app never
        // reads titles or message bodies. Drop the flag old installs kept.
        store.prefs.edit().remove("preview").apply()
        Prefs.clockYDp(this)
        // Run the one-time migrations of old values now, before the screen
        // reads them, so no value is rewritten while it is being drawn.
        Prefs.persistentMode(this)
        Prefs.visibility(this)
        settleStepped()
        savedInstanceState?.getBundle(TRIALS)?.let { b -> for (k in b.keySet()) store.tryOut(k, b.getInt(k)) }

        exporter = DocumentExporter(this, "aod_settings_dir", REQ_EXPORT_DIR)
        importer = DocumentImporter(this, REQ_IMPORT_FILE)

        val start = try {
            Page.valueOf((intent.getStringExtra(EXTRA_PAGE) ?: "home").uppercase(Locale.ROOT))
        } catch (e: Exception) {
            Page.HOME
        }

        setContent {
            AodTheme {
                AodApp(store, perms, items, live, UiLog.text, this, start)
            }
        }

        ContextCompat.registerReceiver(
            this, itemsReceiver,
            IntentFilter(notificationobserver.ACTION_ITEMS).apply { addAction(notificationobserver.ACTION_SONG) },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        UiLog.add("start " + BuildConfig.GitHash)
        refreshItems(notificationobserver.latest)

        // Fresh install or update: notifications may already be waiting. Ask
        // the observer to re-read the active ones and publish them.
        store.reeval()
    }

    /** Old versions allowed values between the steps: settle on the nearest one. */
    private fun settleStepped() {
        val t = Prefs.timeoutSec(this)
        val ti = LightDuration.seconds(LightDuration.nearestIndex(t))
        if (ti != t) store.set(Prefs.TIMEOUT_SEC, ti)
        val s = Prefs.iconSizeDp(this)
        val si = IconSize.dp(IconSize.nearestIndex(s))
        if (si != s) store.set(Prefs.ICON_SIZE_DP, si)
        val m = Prefs.iconShiftMin(this)
        val mi = ShiftMinutes.min(ShiftMinutes.nearestIndex(m))
        if (mi != m) store.set(Prefs.ICON_SHIFT_MIN, mi)
    }

    override fun onResume() {
        super.onResume()
        store.start()
        store.refresh()
        updatePerms()
        Updater.onOpen(this)
    }

    override fun onPause() {
        store.stop()
        super.onPause()
    }

    /** Turning the phone must not lose a slider that waits for its confirmation. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBundle(TRIALS, Bundle().apply { store.trials.forEach { (k, v) -> putInt(k, v) } })
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(itemsReceiver)
        } catch (ignored: Exception) {
        }
        super.onDestroy()
    }

    private fun refreshItems(list: List<NotificationItem>?) {
        items.clear()
        if (list != null) {
            for (item in list) {
                if (!item.batteryEvent) items.add(item.pkg)
            }
            UiLog.add("items: " + list.size)
        }
        live = LiveNotifs(list.orEmpty().toList(), notificationobserver.latestNumbers)
    }

    // ---- permissions -----------------------------------------------------------

    private fun isNotificationServiceEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        // with the "/" after it, a longer app id that starts the same is no match
        return flat != null && flat.contains("$packageName/")
    }

    private fun isAccessibilityEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_accessibility_services")
        return flat != null && flat.contains(ComponentName(this, overlayservice::class.java).flattenToString())
    }

    private fun isBatteryExempt(): Boolean = try {
        (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)
    } catch (e: Exception) {
        true // cannot tell -> do not nag
    }

    private fun updatePerms() {
        // After an update the service is often off: put it back silently when
        // we are allowed to, then show the real state.
        if (isAccessibilityEnabled()) Prefs.markAccessSeen(this) else AccessRestore.restore(this, "appStart")
        perms = Perms(
            listener = isNotificationServiceEnabled(),
            access = isAccessibilityEnabled(),
            battery = isBatteryExempt(),
            canAuto = AccessRestore.canWrite(this),
        )
    }

    override fun openNotificationAccess() = startSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    override fun openAccessibility() = startSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    @SuppressLint("BatteryLife")
    override fun requestBattery() {
        if (isBatteryExempt()) {
            updatePerms()
            return
        }
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")),
            )
        } catch (e: Exception) {
            startSafely(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    /** Only possible when WRITE_SECURE_SETTINGS was granted via ADB. */
    override fun autoEnable() {
        AccessRestore.restore(this, "button")
        updatePerms()
    }

    override fun checkUpdate() = Updater.check(this, true)

    override fun refreshUpdate() = Updater.refresh(this)

    override fun installUpdate() = Updater.start(this)

    override fun openGithub() = startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(PROJECT_URL)))

    private fun startSafely(i: Intent) {
        try {
            startActivity(i)
        } catch (e: Exception) {
            toast(e.toString())
        }
    }

    // ---- light ---------------------------------------------------------------

    override fun testLight() {
        val i = Intent(notificationobserver.ACTION_TEST)
        i.setPackage(packageName)
        i.putExtra("color", Prefs.color(this))
        sendBroadcast(i)
    }

    /** Android asks the user, then puts the "icons only" tile in the panel. */
    override fun addIconsTile() {
        if (Build.VERSION.SDK_INT < 33) return
        try {
            getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(this, IconsOnlyTileService::class.java),
                getString(R.string.ui_icons_only),
                Icon.createWithResource(this, R.drawable.ic_tile_icons),
                mainExecutor,
            ) { result ->
                Dbg.log("ui", "add tile: $result")
                if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                    result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                ) {
                    store.set(Prefs.ICONS_TILE, true)
                }
            }
        } catch (e: Exception) {
            toast(e.toString())
        }
    }

    override fun hideLight() = PrefStore.sendLocal(this, notificationobserver.ACTION_HIDE)

    override fun pickApps(persistent: Boolean) {
        val i = Intent(this, AppPickerActivity::class.java)
        if (persistent) i.putExtra(AppPickerActivity.EXTRA_MODE, AppPickerActivity.MODE_PERSISTENT)
        startActivity(i)
    }

    override fun setAppColor(pkg: String, color: Int) {
        Prefs.setAppColor(this, pkg, color)
        store.refresh()
        store.reeval()
    }

    override fun resetPosition() {
        store.trials.clear()
        Prefs.resetIconLayout(this)
        Dbg.log("ui", "icon position reset to defaults")
        Toast.makeText(this, R.string.icon_pos_reset, Toast.LENGTH_SHORT).show()
    }

    override fun detectCutout() {
        try {
            CutoutLocator.reportInsets(this, window.decorView.rootWindowInsets)
            val has = store.prefs.getInt(Prefs.CUTOUT_LEFT, SettingsSchema.defInt(Prefs.CUTOUT_LEFT)) >= 0
            Toast.makeText(this, if (has) R.string.cutout_detected else R.string.cutout_none, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.cutout_none, Toast.LENGTH_SHORT).show()
        }
    }

    // ---- backup ----------------------------------------------------------------

    override fun exportSettings(otherFolder: Boolean) {
        val fail = DocumentExporter.ErrorCallback { err -> toast(getString(R.string.export_failed, err)) }
        if (otherFolder) exporter.changeDirectory({ exportNow() }, fail)
        else exporter.ensureDirectory({ exportNow() }, fail)
    }

    /** Runs on a worker thread: SAF file creation and writing are slow. */
    private fun exportNow() {
        Thread {
            val text = try {
                SettingsIo.export(this)
            } catch (e: Exception) {
                postToast(getString(R.string.export_failed, e.toString()))
                return@Thread
            }
            val uri = exporter.createFileUri(SettingsIo.FILE_NAME, SettingsIo.MIME)
            if (uri == null) {
                postToast(getString(R.string.export_failed, "no file created"))
                return@Thread
            }
            try {
                contentResolver.openOutputStream(uri, "w")?.use { out ->
                    out.write(text.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                Dbg.log("settings", "exported " + text.length + " chars")
                postToast(getString(R.string.export_ok))
            } catch (e: Exception) {
                postToast(getString(R.string.export_failed, e.toString()))
            }
        }.start()
    }

    override fun importSettings() {
        importer.importFile(cacheDir.absolutePath, IMPORT_TMP, null, object : DocumentImporter.ImportCallback {
            override fun onSuccess() = applyImportedFile()

            override fun onError(message: String?) {
                toast(getString(R.string.import_failed, message))
            }
        })
    }

    /** The picked file is in the cache now: read it and apply it. */
    private fun applyImportedFile() {
        val file = File(cacheDir, IMPORT_TMP)
        val text = try {
            SettingsIo.readUtf8(file)
        } catch (e: Exception) {
            val why = if (e.message == "file too large") getString(R.string.import_too_large) else e.message.toString()
            toast(getString(R.string.import_failed, why))
            return
        } finally {
            try {
                file.delete()
            } catch (ignored: Exception) {
            }
        }
        val r = SettingsIo.apply(this, text)
        if (!r.ok()) {
            toast(getString(R.string.import_failed, r.error))
            return
        }
        toast(getString(R.string.import_done, r.applied, r.skipped, r.unknown))
        store.refresh()
        store.reeval()
    }

    @Deprecated("SAF helpers use startActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (exporter.handleActivityResult(requestCode, resultCode, data)) return
        importer.handleActivityResult(requestCode, resultCode, data)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun postToast(message: String) {
        handler.post { toast(message) }
    }

    companion object {
        /** Opens a settings page directly, e.g. for screenshots: --es page position */
        const val EXTRA_PAGE = "page"
        private const val TRIALS = "trials"
        private const val REQ_EXPORT_DIR = 4711
        private const val REQ_IMPORT_FILE = 4712
        private const val IMPORT_TMP = "aod-import.json"
    }
}

/** A short in-memory debug log for the Advanced page. */
object UiLog {
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    var text by mutableStateOf("")
        private set

    fun add(line: String) {
        val t = fmt.format(Date()) + " " + line + "\n"
        text = (text + t).takeLast(20000)
    }
}
