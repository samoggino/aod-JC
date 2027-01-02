package com.zoffcc.applications.aod

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Looks for a new version every time the app is opened or its home page is
 * pulled down, and downloads and installs it when the user asks. The network part is in
 * UpdateNet, the hand-over to Android in UpdateInstall.
 */
object Updater {
    enum class Step { IDLE, CHECKING, DOWNLOADING, INSTALLING }

    /** The new version, or null when this one is the newest known. */
    var info by mutableStateOf<UpdateInfo?>(null)
        private set
    var step by mutableStateOf(Step.IDLE)
        private set
    var percent by mutableStateOf(0)
        private set
    /** Something to tell the user, or null. */
    var message by mutableStateOf<String?>(null)
        private set

    /** The user pulled the home page down and the check is still running. */
    var refreshing by mutableStateOf(false)
        private set

    private val ui = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var waitingForPermission = false

    // A file of its own: not part of the settings, so never exported.
    private fun prefs(c: Context) = c.getSharedPreferences("update", Context.MODE_PRIVATE)

    fun onOpen(a: Activity) {
        if (waitingForPermission) {
            waitingForPermission = false
            if (a.packageManager.canRequestPackageInstalls()) {
                download(a)
                return
            }
        }
        if (info == null) use(prefs(a).getString("info", null))
        check(a, false)
    }

    private fun use(json: String?) {
        info = try {
            json?.let { UpdateInfo.parse(it) }?.takeIf { it.newerThan(BuildConfig.VERSION_CODE.toLong()) }
        } catch (e: Exception) {
            null
        }
    }

    private fun found(c: Context, json: String) {
        prefs(c).edit().putString("info", json).apply()
        use(json)
    }

    /** Runs on the worker thread. */
    private fun fetch(): Result<String> = try {
        val json = UpdateNet.info()
        UpdateInfo.parse(json)
        Result.success(json)
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** A check the user asked for reports its result, an automatic one only a new version. */
    fun check(context: Context, asked: Boolean) {
        if (step != Step.IDLE) return
        val c = context.applicationContext
        // An automatic check runs unseen and never holds up the Update button.
        if (asked) {
            step = Step.CHECKING
            message = null
        }
        worker.execute {
            val result = fetch()
            ui.post {
                if (asked) step = Step.IDLE
                result.onSuccess { json ->
                    found(c, json)
                    if (asked && info == null) message = c.getString(R.string.ui_upd_none)
                }.onFailure { e ->
                    if (asked) message = c.getString(R.string.ui_upd_check_failed, reason(c, e))
                }
            }
        }
    }

    /** The home page was pulled down: a spinner, then only a new version or an error says something. */
    fun refresh(context: Context) {
        if (step != Step.IDLE || refreshing) return
        val c = context.applicationContext
        refreshing = true
        message = null
        worker.execute {
            val result = fetch()
            // An answer within the same frame would leave the spinner hanging.
            ui.postDelayed({
                refreshing = false
                result.onSuccess { found(c, it) }
                    .onFailure { e ->
                        Toast.makeText(c, c.getString(R.string.ui_upd_check_failed, reason(c, e)), Toast.LENGTH_LONG).show()
                    }
            }, 300)
        }
    }

    fun start(a: Activity) {
        if (step != Step.IDLE || info == null) return
        if (a.packageManager.canRequestPackageInstalls()) {
            download(a)
            return
        }
        // The first time only: Android wants AoD allowed as a source of apps.
        waitingForPermission = true
        message = a.getString(R.string.ui_upd_allow)
        try {
            a.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.packageName)),
            )
        } catch (e: Exception) {
            message = e.toString()
        }
    }

    private fun download(context: Context) {
        if (info == null) return
        val c = context.applicationContext
        message = null
        percent = 0
        step = Step.DOWNLOADING
        worker.execute {
            val apk = File(c.cacheDir, "update.apk")
            try {
                // What is on screen may be an hour old and its APK replaced
                // since: always take the newest one.
                val json = UpdateNet.info()
                val new = UpdateInfo.parse(json)
                ui.post { found(c, json) }
                UpdateNet.apk(new, apk) { p -> ui.post { percent = p } }
                ui.post { step = Step.INSTALLING }
                UpdateInstall.install(c, apk)
            } catch (e: Exception) {
                ui.post { failed(c, reason(c, e)) }
            } finally {
                apk.delete() // the install session holds its own copy
            }
        }
    }

    private fun failed(c: Context, why: String) {
        step = Step.IDLE
        message = c.getString(R.string.ui_upd_failed, why)
    }

    /** Android's answer, on the main thread. */
    fun onInstallStatus(c: Context, status: Int, text: String?, confirm: Intent?) {
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // The dialog is Android's from here: the button works again,
                // should the user leave the dialog without an answer.
                step = Step.IDLE
                try {
                    if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    failed(c, e.toString())
                }
            }
            PackageInstaller.STATUS_SUCCESS -> step = Step.IDLE
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                step = Step.IDLE
                message = c.getString(R.string.ui_upd_cancelled)
            }
            else -> failed(c, text ?: status.toString())
        }
    }

    private fun reason(c: Context, e: Throwable): String = when (e) {
        is java.net.UnknownHostException, is java.net.SocketTimeoutException, is java.net.ConnectException ->
            c.getString(R.string.ui_upd_offline)
        is IOException -> e.message ?: e.toString()
        else -> e.toString()
    }
}
