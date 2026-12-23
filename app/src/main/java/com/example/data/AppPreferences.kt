package com.example.data

import android.content.Context

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasDarkModeOverride(): Boolean = prefs.contains(KEY_DARK_MODE)

    fun getDarkModeOverride(fallback: Boolean): Boolean =
        if (prefs.contains(KEY_DARK_MODE)) prefs.getBoolean(KEY_DARK_MODE, fallback) else fallback

    fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
    }

    fun getDefaultNotifyMinutes(): Int =
        prefs.getInt(KEY_DEFAULT_NOTIFY_MINUTES, DEFAULT_NOTIFY_MINUTES).coerceIn(0, 1440)

    fun setDefaultNotifyMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_DEFAULT_NOTIFY_MINUTES, minutes.coerceIn(0, 1440)).apply()
    }

    companion object {
        private const val PREFS_NAME = "my_days_prefs"
        private const val KEY_DARK_MODE = "dark_mode_enabled"
        private const val KEY_DEFAULT_NOTIFY_MINUTES = "default_notify_minutes"
        const val DEFAULT_NOTIFY_MINUTES = 10
    }
}
