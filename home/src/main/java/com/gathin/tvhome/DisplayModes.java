package com.gathin.tvhome;

import android.content.ContentResolver;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;

/** Manual display presets. Restoring a saved theme never writes TV settings. */
final class DisplayModes {
    enum Mode {
        CINEMA(100), NIGHT(0);

        final int backlight;
        Mode(int backlight) { this.backlight = backlight; }
    }

    private static final String PREFERENCES = "display_modes";
    private static final String SELECTED = "selected";
    private static final String SHOW_IN_QUICK_MENU = "show_in_quick_menu";
    private static final String XIAOMI_BACKLIGHT = "picture_backlight";

    private DisplayModes() {}

    static boolean showInQuickMenu(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean(SHOW_IN_QUICK_MENU, true);
    }

    static void setShowInQuickMenu(Context context, boolean show) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean(SHOW_IN_QUICK_MENU, show).apply();
    }

    static Mode saved(Context context) {
        String name = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getString(SELECTED, "");
        return modeForSelection(name);
    }

    /** Resolve the default without persisting the choice or changing hardware settings. */
    static Mode modeForSelection(String name) {
        return Mode.NIGHT.name().equals(name) ? Mode.NIGHT : Mode.CINEMA;
    }

    static void save(Context context, Mode mode) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putString(SELECTED, mode.name()).apply();
    }

    static boolean applyBacklight(Context context, Mode mode) {
        // The OEM key controls the physical panel on this tested model. Do not guess on other hardware.
        if (!"Xiaomi".equalsIgnoreCase(Build.MANUFACTURER) || !"MiTV-MSSP1".equals(Build.MODEL)) return false;
        ContentResolver resolver = context.getContentResolver();
        try {
            if (Settings.Global.getString(resolver, XIAOMI_BACKLIGHT) == null) return false;
            return Settings.Global.putInt(resolver, XIAOMI_BACKLIGHT, mode.backlight)
                    && Settings.Global.getInt(resolver, XIAOMI_BACKLIGHT, -1) == mode.backlight;
        } catch (SecurityException e) {
            return false;
        }
    }
}
