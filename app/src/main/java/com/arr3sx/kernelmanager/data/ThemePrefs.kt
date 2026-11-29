package com.arr3sx.kernelmanager.data

import android.content.Context

enum class ThemeMode(val id: Int, val label: String) {
    SYSTEM(0, "System"),
    LIGHT(1, "Light"),
    DARK(2, "Dark");

    companion object {
        fun fromId(id: Int): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

object ThemePrefs {
    private const val FILE = "arr3sx_theme"
    private const val KEY_MODE = "mode"

    fun load(context: Context): ThemeMode {
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return ThemeMode.fromId(sp.getInt(KEY_MODE, ThemeMode.SYSTEM.id))
    }

    fun save(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_MODE, mode.id)
            .apply()
    }
}
