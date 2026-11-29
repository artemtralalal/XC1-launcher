package com.xc1.launcher

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("xc1_prefs", Context.MODE_PRIVATE)

    var onboardingDone: Boolean
        get() = sp.getBoolean("onboarding_done", false)
        set(value) = sp.edit().putBoolean("onboarding_done", value).apply()

    var language: String
        get() = sp.getString("language", "system") ?: "system"
        set(value) = sp.edit().putString("language", value).apply()

    var timeMode: String
        get() = sp.getString("time_mode", "device") ?: "device"
        set(value) = sp.edit().putString("time_mode", value).apply()

    var gamepadName: String
        get() = sp.getString("gamepad_name", "") ?: ""
        set(value) = sp.edit().putString("gamepad_name", value).apply()

    var desktopApps: Set<String>
        get() = sp.getStringSet("desktop_apps", emptySet()) ?: emptySet()
        set(value) = sp.edit().putStringSet("desktop_apps", value).apply()

    var consolePins: Set<String>
        get() = sp.getStringSet("console_pins", emptySet()) ?: emptySet()
        set(value) = sp.edit().putStringSet("console_pins", value).apply()
}
