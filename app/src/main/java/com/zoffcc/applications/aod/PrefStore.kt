package com.zoffcc.applications.aod

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * The settings screens read and write the very same SharedPreferences the
 * engine uses (Prefs / SettingsSchema): no second copy of any value, no
 * second set of defaults.
 *
 * Every read goes through [tick], a Compose state bumped on each change, so
 * a screen redraws by itself whenever a value changes -- whether the change
 * came from this screen, an import, or the engine.
 */
class PrefStore(private val context: Context) {
    val prefs: SharedPreferences = Prefs.get(context)

    var tick by mutableIntStateOf(0)
        private set

    // Kept in a field: SharedPreferences holds its listeners weakly.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> tick++ }

    fun start() = prefs.registerOnSharedPreferenceChangeListener(listener)

    fun stop() = prefs.unregisterOnSharedPreferenceChangeListener(listener)

    /** Forces a redraw, e.g. after coming back from another screen. */
    fun refresh() {
        tick++
    }

    fun bool(key: String): Boolean {
        tick
        return prefs.getBoolean(key, SettingsSchema.defBool(key))
    }

    fun int(key: String): Int {
        tick
        return prefs.getInt(key, SettingsSchema.defInt(key))
    }

    fun string(key: String): String {
        tick
        return prefs.getString(key, SettingsSchema.defString(key)) ?: SettingsSchema.defString(key)
    }

    fun set(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()

    fun set(key: String, value: Int) {
        val f = SettingsSchema.find(key)
        val v = if (f != null) SettingsSchema.clamp(f, value) else value
        prefs.edit().putInt(key, v).apply()
    }

    fun set(key: String, value: String) = prefs.edit().putString(key, value).apply()

    fun stringSetSize(key: String): Int {
        tick
        return prefs.getStringSet(key, emptySet())?.size ?: 0
    }

    /** Asks the notification listener to re-read the active notifications. */
    fun reeval() = sendLocal(context, notificationobserver.ACTION_REEVAL)

    companion object {
        fun sendLocal(c: Context, action: String) {
            val i = Intent(action)
            i.setPackage(c.packageName)
            c.sendBroadcast(i)
        }
    }
}
