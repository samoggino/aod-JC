package com.zoffcc.applications.aod

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences

/**
 * The settings with the values being tried out on top. Handed to the preview,
 * which draws with the code of the overlay, while the overlay itself keeps
 * reading what is saved.
 */
class TrialContext(base: Context, trials: Map<String, Int>) : ContextWrapper(base) {
    private val prefs = TrialPrefs(Prefs.get(base), trials)

    // Prefs.get asks the application context
    override fun getApplicationContext(): Context = this

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        if (name == Prefs.FILE) prefs else super.getSharedPreferences(name, mode)
}

private class TrialPrefs(
    private val saved: SharedPreferences,
    private val trials: Map<String, Int>,
) : SharedPreferences by saved {
    override fun getInt(key: String, defValue: Int): Int = trials[key] ?: saved.getInt(key, defValue)

    override fun contains(key: String): Boolean = trials.containsKey(key) || saved.contains(key)

    override fun getAll(): Map<String, *> = saved.all + trials

    /** Some getters of Prefs migrate old values as they read: never from a trial. */
    override fun edit(): SharedPreferences.Editor = Discard
}

private object Discard : SharedPreferences.Editor {
    override fun putString(key: String?, value: String?) = this
    override fun putStringSet(key: String?, values: MutableSet<String>?) = this
    override fun putInt(key: String?, value: Int) = this
    override fun putLong(key: String?, value: Long) = this
    override fun putFloat(key: String?, value: Float) = this
    override fun putBoolean(key: String?, value: Boolean) = this
    override fun remove(key: String?) = this
    override fun clear() = this
    override fun commit() = true
    override fun apply() = Unit
}
