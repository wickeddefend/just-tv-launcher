package com.gathin.tvhome;

/** Appearance columns depend on the space available to their content, not the TV's reported resolution. */
final class SettingsViewport {
    private static final float TWO_COLUMN_WIDTH_DP = 736f;
    private static final float MAX_TWO_COLUMN_FONT_SCALE = 1.3f;

    private SettingsViewport() {}

    static boolean showAppearanceSideBySide(int widthPixels, float density, float fontScale) {
        return widthPixels > 0 && density > 0f && widthPixels / density >= TWO_COLUMN_WIDTH_DP
                && fontScale <= MAX_TWO_COLUMN_FONT_SCALE;
    }
}
