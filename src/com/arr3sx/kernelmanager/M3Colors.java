package com.arr3sx.kernelmanager;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.util.TypedValue;

import com.arr3sx.kernelmanager.m3.dynamiccolor.ColorSpec;
import com.arr3sx.kernelmanager.m3.dynamiccolor.ColorSpec2025;
import com.arr3sx.kernelmanager.m3.dynamiccolor.ColorSpec.SpecVersion;
import com.arr3sx.kernelmanager.m3.dynamiccolor.DynamicColor;
import com.arr3sx.kernelmanager.m3.dynamiccolor.DynamicScheme;
import com.arr3sx.kernelmanager.m3.hct.Hct;
import com.arr3sx.kernelmanager.m3.scheme.SchemeTonalSpot;

/**
 * Material 3 dynamic color roles (SPEC_2025, Variant.TONAL_SPOT).
 *
 * <p>Zero hardcoded colors: every role — including semantic status roles — is generated at runtime
 * from the device's dynamic system / wallpaper color using Google's Material Color Utilities.
 */
public final class M3Colors {

    private static final ColorSpec SPEC = new ColorSpec2025();

    public boolean dark;
    public int seed;

    // Surfaces
    public int surface;
    public int surfaceDim;
    public int surfaceBright;
    public int surfaceContainerLowest;
    public int surfaceContainerLow;
    public int surfaceContainer;
    public int surfaceContainerHigh;
    public int surfaceContainerHighest;
    public int onSurface;
    public int surfaceVariant;
    public int onSurfaceVariant;
    public int outline;
    public int outlineVariant;
    public int inverseSurface;
    public int inverseOnSurface;

    // Primary
    public int primary;
    public int onPrimary;
    public int primaryContainer;
    public int onPrimaryContainer;
    public int inversePrimary;

    // Secondary
    public int secondary;
    public int onSecondary;
    public int secondaryContainer;
    public int onSecondaryContainer;

    // Tertiary
    public int tertiary;
    public int onTertiary;
    public int tertiaryContainer;
    public int onTertiaryContainer;

    // Error
    public int error;
    public int onError;
    public int errorContainer;
    public int onErrorContainer;

    // Semantic status roles mapped directly to dynamic M3 scheme roles (zero hardcoded hues).
    public int success;
    public int onSuccess;
    public int successContainer;
    public int onSuccessContainer;
    public int warning;
    public int onWarning;
    public int warningContainer;
    public int onWarningContainer;

    public int shadow;
    public int scrim;

    private M3Colors() {}

    /** Resolves the active dynamic SPEC_2025 Tonal Spot scheme from the device. */
    public static M3Colors resolve(Context ctx, ThemePrefs prefs) {
        boolean dark = prefs.isDark(ctx);
        int seed = resolveDynamicSeed(ctx, dark);
        return fromSeed(seed, dark);
    }

    /** Generates a full M3 SPEC_2025 Tonal Spot scheme from a dynamic ARGB seed. */
    public static M3Colors fromSeed(int seedArgb, boolean dark) {
        M3Colors c = new M3Colors();
        c.dark = dark;
        c.seed = seedArgb;

        DynamicScheme s = new SchemeTonalSpot(
                Hct.fromInt(seedArgb), dark, 0.0, SpecVersion.SPEC_2025,
                DynamicScheme.Platform.PHONE);

        c.surface = argb(SPEC.surface(), s);
        c.surfaceDim = argb(SPEC.surfaceDim(), s);
        c.surfaceBright = argb(SPEC.surfaceBright(), s);
        c.surfaceContainerLowest = argb(SPEC.surfaceContainerLowest(), s);
        c.surfaceContainerLow = argb(SPEC.surfaceContainerLow(), s);
        c.surfaceContainer = argb(SPEC.surfaceContainer(), s);
        c.surfaceContainerHigh = argb(SPEC.surfaceContainerHigh(), s);
        c.surfaceContainerHighest = argb(SPEC.surfaceContainerHighest(), s);
        c.onSurface = argb(SPEC.onSurface(), s);
        c.surfaceVariant = argb(SPEC.surfaceVariant(), s);
        c.onSurfaceVariant = argb(SPEC.onSurfaceVariant(), s);
        c.outline = argb(SPEC.outline(), s);
        c.outlineVariant = argb(SPEC.outlineVariant(), s);
        c.inverseSurface = argb(SPEC.inverseSurface(), s);
        c.inverseOnSurface = argb(SPEC.inverseOnSurface(), s);

        c.primary = argb(SPEC.primary(), s);
        c.onPrimary = argb(SPEC.onPrimary(), s);
        c.primaryContainer = argb(SPEC.primaryContainer(), s);
        c.onPrimaryContainer = argb(SPEC.onPrimaryContainer(), s);
        c.inversePrimary = argb(SPEC.inversePrimary(), s);

        c.secondary = argb(SPEC.secondary(), s);
        c.onSecondary = argb(SPEC.onSecondary(), s);
        c.secondaryContainer = argb(SPEC.secondaryContainer(), s);
        c.onSecondaryContainer = argb(SPEC.onSecondaryContainer(), s);

        c.tertiary = argb(SPEC.tertiary(), s);
        c.onTertiary = argb(SPEC.onTertiary(), s);
        c.tertiaryContainer = argb(SPEC.tertiaryContainer(), s);
        c.onTertiaryContainer = argb(SPEC.onTertiaryContainer(), s);

        c.error = argb(SPEC.error(), s);
        c.onError = argb(SPEC.onError(), s);
        c.errorContainer = argb(SPEC.errorContainer(), s);
        c.onErrorContainer = argb(SPEC.onErrorContainer(), s);

        c.shadow = argb(SPEC.shadow(), s);
        c.scrim = argb(SPEC.scrim(), s);

        // Derive semantic status roles strictly from the dynamic Tonal Spot scheme.
        c.success = c.tertiary;
        c.onSuccess = c.onTertiary;
        c.successContainer = c.tertiaryContainer;
        c.onSuccessContainer = c.onTertiaryContainer;

        c.warning = c.secondary;
        c.onWarning = c.onSecondary;
        c.warningContainer = c.secondaryContainer;
        c.onWarningContainer = c.onSecondaryContainer;
        return c;
    }

    private static int argb(DynamicColor role, DynamicScheme scheme) {
        return role.getArgb(scheme);
    }

    public static int resolveDynamicSeed(Context ctx) {
        boolean dark = (ctx.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return resolveDynamicSeed(ctx, dark);
    }

    /**
     * Automatically resolves a dynamic seed color from the device with zero hardcoded colors:
     * <ol>
     *   <li>Android 14+ (API 34+): reads {@code system_primary_light} / {@code system_primary_dark}
     *       when overlaid by Wallpaper &amp; Style.</li>
     *   <li>Android 12+ (API 31+): reads {@code android.R.color.system_accent1_500}.</li>
     *   <li>Android 8.1+ (API 27+): reads the primary color directly from the active wallpaper via
     *       {@link WallpaperManager#getWallpaperColors(int)}.</li>
     *   <li>Final fallback: resolves {@code android.R.attr.colorAccent} from the system theme.</li>
     * </ol>
     */
    public static int resolveDynamicSeed(Context ctx, boolean dark) {
        if (Build.VERSION.SDK_INT >= 34) {
            String roleName = dark ? "system_primary_dark" : "system_primary_light";
            int id = ctx.getResources().getIdentifier(roleName, "color", "android");
            if (id != 0) {
                try {
                    int primary = opaque(ctx.getColor(id));
                    if (Color.alpha(primary) == 255 && (primary != Color.BLACK)) {
                        return primary;
                    }
                } catch (RuntimeException ignored) {
                    // Fall through to system_accent1_500.
                }
            }
        }

        if (Build.VERSION.SDK_INT >= 31) {
            try {
                int accent = opaque(ctx.getColor(android.R.color.system_accent1_500));
                if (accent != Color.BLACK) {
                    return accent;
                }
            } catch (RuntimeException ignored) {
                // Fall through to WallpaperManager.
            }
        }

        if (Build.VERSION.SDK_INT >= 27) {
            try {
                WallpaperManager wm = WallpaperManager.getInstance(ctx);
                if (wm != null) {
                    WallpaperColors wc = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                    if (wc != null) {
                        return opaque(wc.getPrimaryColor().toArgb());
                    }
                }
            } catch (RuntimeException ignored) {
                // Fall through to theme attribute.
            }
        }

        TypedValue tv = new TypedValue();
        if (ctx.getTheme().resolveAttribute(android.R.attr.colorAccent, tv, true)) {
            if (tv.resourceId != 0) {
                return opaque(ctx.getColor(tv.resourceId));
            }
            return opaque(tv.data);
        }
        return opaque(ctx.getColor(android.R.color.holo_blue_bright));
    }

    private static int opaque(int color) {
        return Color.rgb(Color.red(color), Color.green(color), Color.blue(color));
    }

    public static String hex(int color) {
        return String.format("#%02X%02X%02X",
                Color.red(color), Color.green(color), Color.blue(color));
    }

    /** Convenience aliases for semantic states. */
    public int positiveContainer() { return successContainer; }
    public int onPositiveContainer() { return onSuccessContainer; }
    public int cautionContainer() { return warningContainer; }
    public int onCautionContainer() { return onWarningContainer; }
}
