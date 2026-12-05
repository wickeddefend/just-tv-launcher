package com.gathin.tvhome;

import android.content.Context;

/** A local override for Wi-Fi and Inputs labels; by default the theme decides. */
enum ToolbarButtonStyle {
    THEME(R.string.wallpaper_theme_default),
    ICONS(R.string.toolbar_buttons_icons),
    LABELS(R.string.toolbar_buttons_labels);

    static final String KEY = "toolbar_button_style";
    final int label;

    ToolbarButtonStyle(int label) {
        this.label = label;
    }

    static ToolbarButtonStyle read(Context context) {
        String saved = context.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE)
                .getString(KEY, "");
        return parse(saved);
    }

    static ToolbarButtonStyle parse(String saved) {
        if (ICONS.name().equals(saved)) return ICONS;
        if (LABELS.name().equals(saved)) return LABELS;
        return THEME;
    }

    boolean iconOnly(boolean themeValue) {
        return this == ICONS || (this == THEME && themeValue);
    }
}
