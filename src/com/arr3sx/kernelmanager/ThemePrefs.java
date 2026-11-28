package com.arr3sx.kernelmanager;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/**
 * Persisted appearance preferences.
 *
 * <p>All colors are resolved dynamically from the device's system theme / wallpaper palette using
 * Material 3 SPEC_2025 (Tonal Spot). Only the light/dark/system theme mode is stored.
 */
public final class ThemePrefs {

    public static final int MODE_SYSTEM = 0;
    public static final int MODE_LIGHT = 1;
    public static final int MODE_DARK = 2;

    private static final String FILE = "arr3sx_theme";
    private static final String KEY_MODE = "mode";

    public int mode = MODE_SYSTEM;

    private ThemePrefs() {}

    public static ThemePrefs load(Context ctx) {
        ThemePrefs p = new ThemePrefs();
        SharedPreferences sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.mode = sp.getInt(KEY_MODE, MODE_SYSTEM);
        return p;
    }

    public void save(Context ctx) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_MODE, mode)
                .apply();
    }

    public boolean isDark(Context ctx) {
        if (mode == MODE_DARK) return true;
        if (mode == MODE_LIGHT) return false;
        return (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    public String modeName() {
        switch (mode) {
            case MODE_LIGHT: return "Light";
            case MODE_DARK: return "Dark";
            default: return "System";
        }
    }
}
