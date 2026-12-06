package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.graphics.Typeface;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Remote-friendly settings owned by the launcher; system settings stay one row away. */
public final class LauncherSettingsActivity extends Activity {
    private Runnable refreshAirPlayPermissions = () -> {};

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));   // locale
    }

    static final String EXTRA_REORDER = "com.gathin.tvhome.extra.REORDER_FROM_SETTINGS";
    private static final int THEME_PICKER_REQUEST = 702;
    private static final String SAVED_CATEGORY = "settings_category";
    private SharedPreferences choices;
    private final TextView[] columnChoices = new TextView[4];
    private final TextView[] rowChoices = new TextView[4];
    private static final int[] DOCK_OPACITIES = {100, 70, 50, 30};
    private final TextView[] dockChoices = new TextView[DOCK_OPACITIES.length];
    private static final String[] CLOCK_FORMATS = {"system", "12", "24"};
    private final TextView[] clockChoices = new TextView[CLOCK_FORMATS.length];
    private SettingsCategoryNavigation categoryNavigation;
    private SettingsAuroraView aurora;
    private SettingsThemePreview themePreview;
    private ImageView themeArt;
    private TextView themeChoice;
    private TextView displayModeChoice;
    private Config previewConfig;
    private boolean previewNeedsRefresh = true;
    private boolean reduceMotion;
    private boolean resumed;
    private boolean wideAppearance;
    private TextView toolbarButtonsChoice;
    private TextView wallpaperChoice;
    private Switch animationsChoice;
    private Switch advancedChoice;
    private TextView followThemeChoice;
    private TextView openOnStartChoice;
    private int columns;
    private int rowsBelowDock;
    private int dockOpacity;
    private String clockFormat;
    private boolean animations;
    private boolean advancedEffects;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_launcher_settings);
        choices = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        Config config = Config.load(this);
        aurora = findViewById(R.id.settingsAurora);
        reduceMotion = config.reducedMotion;
        themePreview = findViewById(R.id.settingsThemePreview);
        themeArt = findViewById(R.id.settingsThemeArt);
        // Clip the artwork and focus overlay to the same rounded card background.
        ((View) themeArt.getParent()).setClipToOutline(true);
        previewConfig = config;
        setupAppearanceWidth();
        adaptMetricWidth(R.id.settingsMetricColumns);
        adaptMetricWidth(R.id.settingsMetricRows);
        adaptMetricWidth(R.id.settingsMetricDock);
        View reorderChoice = findViewById(R.id.reorderChoice);
        reorderChoice.setVisibility(config.launcherSettingsButton ? View.VISIBLE : View.GONE);
        reorderChoice.setOnClickListener(v -> {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_REORDER, true));
            finish();
        });
        columns = config.columns;
        rowsBelowDock = config.rowsBelowDock;
        dockOpacity = config.dockOpacity;
        clockFormat = config.clockFormat;
        animations = config.animations;
        advancedEffects = config.animations && config.advancedEffects;

        int[] ids = {R.id.columns4, R.id.columns5, R.id.columns6, R.id.columns7};
        for (int i = 0; i < ids.length; i++) {
            final int value = i + 4;
            columnChoices[i] = findViewById(ids[i]);
            columnChoices[i].setOnClickListener(v -> {
                if (columns == value) return;
                columns = value;
                choices.edit().putInt("columns", value).apply();
                changed();
                refresh();
            });
        }
        int[] rowIds = {R.id.rows0, R.id.rows1, R.id.rows2, R.id.rows3};
        for (int i = 0; i < rowIds.length; i++) {
            final int value = i;
            rowChoices[i] = findViewById(rowIds[i]);
            rowChoices[i].setOnClickListener(v -> {
                if (rowsBelowDock == value) return;
                rowsBelowDock = value;
                choices.edit().putInt(Config.ROWS_BELOW_DOCK_KEY, value).apply();
                changed();
                refresh();
            });
        }
        int[] dockIds = {R.id.dock100, R.id.dock70, R.id.dock50, R.id.dock30};
        for (int i = 0; i < dockIds.length; i++) {
            final int value = DOCK_OPACITIES[i];
            dockChoices[i] = findViewById(dockIds[i]);
            dockChoices[i].setOnClickListener(v -> {
                if (dockOpacity == value) return;
                dockOpacity = value;
                choices.edit().putInt(Config.DOCK_OPACITY_KEY, value).apply();
                changed();
                refresh();
            });
        }
        int[] clockIds = {R.id.clockSystem, R.id.clock12, R.id.clock24};
        for (int i = 0; i < clockIds.length; i++) {
            final String value = CLOCK_FORMATS[i];
            clockChoices[i] = findViewById(clockIds[i]);
            clockChoices[i].setOnClickListener(v -> {
                if (value.equals(clockFormat)) return;
                clockFormat = value;
                choices.edit().putString(Config.CLOCK_FORMAT_KEY, value).apply();
                changed();
                refresh();
            });
        }
        // Mirror text alignment without globally opting the launcher into RTL. Numeric rows
        // still need explicit ordering in Android's no-supportsRtl compatibility mode.
        if (getResources().getBoolean(R.bool.rtl_menu_bar))
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        if (getResources().getBoolean(R.bool.rtl_app_grid)) {
            reverseRow(columnChoices);
            reverseRow(rowChoices);
            reverseRow(dockChoices);
            reverseRow(clockChoices);
        }
        Switch airPlayFeature = findViewById(R.id.airplayFeatureChoice);
        airPlayFeature.setChecked(AirPlayStatus.isFeatureEnabled(this));
        showAirPlayOptions(airPlayFeature.isChecked());
        airPlayFeature.setOnCheckedChangeListener((view, enabled) -> {
            AirPlayStatus.setFeatureEnabled(this, enabled);
            showAirPlayOptions(enabled);
            if (enabled) refreshAirPlayPermissions.run();
        });
        displayModeChoice = findViewById(R.id.displayModeChoice);
        displayModeChoice.setOnClickListener(v -> showDisplayModePicker());
        Switch displayModeShortcut = findViewById(R.id.displayModeShortcut);
        displayModeShortcut.setChecked(DisplayModes.showInQuickMenu(this));
        displayModeShortcut.setOnCheckedChangeListener((view, enabled) ->
                DisplayModes.setShowInQuickMenu(this, enabled));
        ClockScreensaverSettings.bind(this, findViewById(R.id.screensaverSystemChoice),
                findViewById(R.id.screensaverNowPlayingChoice), findViewById(R.id.screensaverAuroraChoice));
        toolbarButtonsChoice = findViewById(R.id.toolbarButtonsChoice);
        toolbarButtonsChoice.setOnClickListener(v -> showToolbarButtonsPicker());
        themeChoice = findViewById(R.id.themeLibraryChoice);
        themeChoice.setOnClickListener(v -> startActivityForResult(
                new Intent(this, ThemePickerActivity.class), THEME_PICKER_REQUEST));
        wallpaperChoice = findViewById(R.id.wallpaperChoice);
        wallpaperChoice.setOnClickListener(v -> showWallpaperPicker());
        animationsChoice = findViewById(R.id.animationsChoice);
        animationsChoice.setOnCheckedChangeListener((view, enabled) -> {
            if (animations == enabled) return;
            animations = enabled;
            if (!animations) advancedEffects = false;
            choices.edit().putBoolean("animations", animations)
                    .putBoolean("advanced_effects", advancedEffects).apply();
            changed();
            refresh();
        });
        advancedChoice = findViewById(R.id.advancedChoice);
        advancedChoice.setOnCheckedChangeListener((view, enabled) -> {
            if (advancedEffects == enabled) return;
            if (!enabled) {
                setAdvanced(false);
            } else {
                view.setChecked(false);
                new AlertDialog.Builder(this)
                        .setTitle(R.string.advanced_effects)
                        .setMessage(R.string.advanced_effects_warning)
                        .setPositiveButton(R.string.enable, (dialog, which) -> setAdvanced(true))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            }
        });
        openOnStartChoice = findViewById(R.id.openOnStartChoice);
        if (config.openOnStartChoice) {
            openOnStartChoice.setVisibility(View.VISIBLE);
            openOnStartChoice.setOnClickListener(v -> showOpenOnStartPicker());
        }
        followThemeChoice = findViewById(R.id.followThemeChoice);
        followThemeChoice.setOnClickListener(v -> {
            if (!hasOnTvChoices()) return;
            choices.edit().remove("columns").remove(Config.ROWS_BELOW_DOCK_KEY).remove("animations")
                    .remove("advanced_effects").remove(Config.WALLPAPER_CHOICE_KEY)
                    .remove(Config.DOCK_OPACITY_KEY).remove(Config.CLOCK_FORMAT_KEY)
                    .remove(ToolbarButtonStyle.KEY).remove(OpenOnStart.KEY).commit();
            Config current = Config.load(this);
            previewConfig = current;
            previewNeedsRefresh = true;
            reduceMotion = current.reducedMotion;
            columns = current.columns;
            rowsBelowDock = current.rowsBelowDock;
            dockOpacity = current.dockOpacity;
            clockFormat = current.clockFormat;
            animations = current.animations;
            advancedEffects = current.animations && current.advancedEffects;
            changed();
            refresh();
        });
        findViewById(R.id.defaultHomeChoice).setOnClickListener(v ->
                open(new Intent(this, HomeSettingsActivity.class)));
        findViewById(R.id.tvSettingsChoice).setOnClickListener(v ->
                open(SystemSettings.intent(this, Settings.ACTION_SETTINGS)));
        View root = findViewById(android.R.id.content);
        categoryNavigation = new SettingsCategoryNavigation(root,
                state == null ? SettingsCategoryNavigation.HOME : state.getInt(SAVED_CATEGORY),
                this::refreshAppearancePreview);
        refresh();
    }

    private void showAirPlayOptions(boolean enabled) {
        LinearLayout options = findViewById(R.id.settingsAirPlayOptions);
        if (enabled && options.getChildCount() == 0
                && getApplication() instanceof AirPlaySettingsPanel.Host) {
            AirPlaySettingsPanel panel = new AirPlaySettingsPanel(this, options);
            refreshAirPlayPermissions = ((AirPlaySettingsPanel.Host) getApplication()).bindAirPlaySettings(panel);
        }
        options.setVisibility(enabled ? View.VISIBLE : View.GONE);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        refreshAirPlayPermissions.run();
        updateMotion();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        refreshAirPlayPermissions.run();
    }

    @Override protected void onPause() {
        resumed = false;
        updateMotion();
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (categoryNavigation != null) outState.putInt(SAVED_CATEGORY, categoryNavigation.selected());
        super.onSaveInstanceState(outState);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        return categoryNavigation != null && categoryNavigation.onKey(event, getCurrentFocus())
                || super.dispatchKeyEvent(event);
    }

    private void updateMotion() {
        if (aurora != null) aurora.setMotionEnabled(resumed && animations && !reduceMotion);
    }

    private void setupAppearanceWidth() {
        LinearLayout columnsLayout = findViewById(R.id.settingsAppearanceColumns);
        View controls = findViewById(R.id.settingsAppearanceControls);
        columnsLayout.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            float density = getResources().getDisplayMetrics().density;
            boolean wide = SettingsViewport.showAppearanceSideBySide(right - left, density,
                    getResources().getConfiguration().fontScale);
            if (wide == wideAppearance) return;
            wideAppearance = wide;
            columnsLayout.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            controls.setLayoutParams(new LinearLayout.LayoutParams(
                    wide ? 0 : LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                    wide ? 0.9f : 0f));
            LinearLayout.LayoutParams previewLayout = new LinearLayout.LayoutParams(
                    wide ? 0 : LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                    wide ? 1.1f : 0f);
            previewLayout.setMarginStart(wide ? Math.round(16 * density) : 0);
            previewLayout.topMargin = wide ? 0 : Math.round(14 * density);
            themePreview.setLayoutParams(previewLayout);
        });
    }

    private void adaptMetricWidth(int id) {
        LinearLayout row = findViewById(id);
        View label = row.getChildAt(0);
        View choices = row.getChildAt(1);
        row.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            float density = getResources().getDisplayMetrics().density;
            boolean stacked = (right - left) / density < (getResources().getConfiguration().fontScale > 1.25f ? 510 : 425);
            if (stacked == (row.getOrientation() == LinearLayout.VERTICAL)) return;
            row.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    stacked ? LinearLayout.LayoutParams.MATCH_PARENT : 0, LinearLayout.LayoutParams.WRAP_CONTENT,
                    stacked ? 0f : 1f);
            labelParams.setMarginEnd(stacked ? 0 : Math.round(10 * density));
            label.setLayoutParams(labelParams);
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            chipParams.gravity = android.view.Gravity.END;
            chipParams.topMargin = stacked ? Math.round(6 * density) : 0;
            choices.setLayoutParams(chipParams);
        });
    }

    private void refreshAppearancePreview() {
        if (categoryNavigation == null || categoryNavigation.selected() != SettingsCategoryNavigation.APPEARANCE
                || !previewNeedsRefresh) return;
        previewNeedsRefresh = false;
        themePreview.bind(previewConfig, themeArt);
    }

    private void wallpaperChanged() {
        previewConfig = Config.load(this);
        previewNeedsRefresh = true;
        changed();
        refresh();
    }

    private void reverseRow(TextView[] views) {
        LinearLayout row = (LinearLayout) views[0].getParent();
        row.removeAllViews();
        for (int i = views.length - 1; i >= 0; i--) row.addView(views[i]);
    }

    private void showDisplayModePicker() {
        DisplayModes.Mode current = DisplayModes.saved(this);
        String[] labels = {getString(R.string.display_mode_cinema), getString(R.string.display_mode_night)};
        new AlertDialog.Builder(this)
                .setTitle(R.string.display_mode)
                .setSingleChoiceItems(labels, current.ordinal(), (dialog, index) -> {
                    dialog.dismiss();
                    DisplayModes.Mode mode = DisplayModes.Mode.values()[index];
                    boolean backlightChanged = DisplayModes.applyBacklight(this, mode);
                    DisplayModes.save(this, mode);
                    changed();
                    refresh();
                    if (!backlightChanged) {
                        Toast.makeText(this, R.string.display_mode_failed, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showToolbarButtonsPicker() {
        ToolbarButtonStyle current = ToolbarButtonStyle.read(this);
        ToolbarButtonStyle[] options = ToolbarButtonStyle.values();
        String[] labels = new String[options.length];
        for (int i = 0; i < options.length; i++) labels[i] = getString(options[i].label);
        new AlertDialog.Builder(this)
                .setTitle(R.string.toolbar_buttons_title)
                .setSingleChoiceItems(labels, current.ordinal(), (dialog, index) -> {
                    dialog.dismiss();
                    ToolbarButtonStyle selected = options[index];
                    if (current == selected) return;
                    SharedPreferences.Editor editor = choices.edit();
                    if (selected == ToolbarButtonStyle.THEME) editor.remove(ToolbarButtonStyle.KEY);
                    else editor.putString(ToolbarButtonStyle.KEY, selected.name());
                    editor.apply();
                    changed();
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == THEME_PICKER_REQUEST && resultCode == RESULT_OK) recreate();
    }

    private void showWallpaperPicker() {
        File dir = ThemeLibrary.activeDirectory(this);
        List<File> images = new java.util.ArrayList<>(WallpaperRotation.images(
                dir == null ? null : new File(dir, "wallpapers")));
        // A theme with a single wallpaper.jpg offers that picture too (Config maps the choice back to it).
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile()) images.add(0, single);
        String[] labels = new String[images.size() + 1];
        for (int i = 0; i < images.size(); i++) labels[i] = images.get(i).getName();
        labels[images.size()] = getString(R.string.wallpaper_none);
        String current = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        int checked = "none".equals(current) ? images.size()
                : indexOf(images, current);
        new AlertDialog.Builder(this)
                .setTitle(R.string.wallpaper_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == images.size()) {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY, "none").apply();
                    } else {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY,
                                images.get(which).getName()).apply();
                    }
                    wallpaperChanged();
                    Toast.makeText(this, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton(R.string.wallpaper_theme_default, (dialog, which) -> {
                    choices.edit().remove(Config.WALLPAPER_CHOICE_KEY).apply();
                    wallpaperChanged();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Off, then every app with a TV entry point by name. Saved at once; it is read on the next boot. */
    private void showOpenOnStartPicker() {
        PackageManager pm = getPackageManager();
        List<String[]> apps = new ArrayList<>();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(tv, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean seen = false;
            for (String[] a : apps) seen |= a[1].equals(pkg);
            if (!seen) apps.add(new String[]{r.loadLabel(pm).toString(), pkg});
        }
        Collections.sort(apps, (a, b) -> a[0].compareToIgnoreCase(b[0]));
        String[] labels = new String[apps.size() + 1];
        labels[0] = getString(R.string.off);
        String current = choices.getString(OpenOnStart.KEY, "");
        int checked = 0;
        for (int i = 0; i < apps.size(); i++) {
            labels[i + 1] = apps.get(i)[0];
            if (apps.get(i)[1].equals(current)) checked = i + 1;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.open_on_start_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == 0) choices.edit().remove(OpenOnStart.KEY).apply();
                    else {
                        OpenOnStart.skipThisBoot(this);
                        choices.edit().putString(OpenOnStart.KEY, apps.get(which - 1)[1]).apply();
                    }
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** The picked app's name, its package when it is gone, or Off. */
    private String openOnStartLabel() {
        String pkg = choices.getString(OpenOnStart.KEY, "");
        if (pkg.isEmpty()) return getString(R.string.off);
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private static int indexOf(List<File> images, String name) {
        if (name == null) return -1;
        for (int i = 0; i < images.size(); i++) {
            if (images.get(i).getName().equals(name)) return i;
        }
        return -1;
    }

    /**
     * A choice was saved. Home rebuilds when it next resumes because the change count moved, whether these
     * settings are left with Back or with the remote's Home button (which cancels the activity result).
     */
    private void changed() {
        setResult(RESULT_OK);
        choices.edit().putLong(Config.SETTINGS_REVISION_KEY,
                choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
    }

    private void setAdvanced(boolean enabled) {
        advancedEffects = enabled;
        choices.edit().putBoolean("advanced_effects", enabled).apply();
        changed();
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < columnChoices.length; i++) {
            columnChoices[i].setSelected(columns == i + 4);
        }
        for (int i = 0; i < rowChoices.length; i++) {
            rowChoices[i].setSelected(rowsBelowDock == i);
        }
        for (int i = 0; i < dockChoices.length; i++) {
            dockChoices[i].setSelected(dockOpacity == DOCK_OPACITIES[i]);
        }
        for (int i = 0; i < clockChoices.length; i++) {
            clockChoices[i].setSelected(CLOCK_FORMATS[i].equals(clockFormat));
        }
        animationsChoice.setChecked(animations);
        updateMotion();
        advancedChoice.setChecked(advancedEffects);
        advancedChoice.setEnabled(animations);
        advancedChoice.setAlpha(animations ? 1f : 0.5f);
        String wallpaperCurrent = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        setCardText(themeChoice, R.string.settings_active_theme, ThemeLibrary.activeTitle(this));
        setCardText(wallpaperChoice, R.string.wallpaper_label,
                "none".equals(wallpaperCurrent) ? getString(R.string.wallpaper_none)
                        : wallpaperCurrent != null ? wallpaperCurrent
                        : getString(previewConfig.wallpaperMoods.isEmpty()
                                ? R.string.wallpaper_theme_default : R.string.settings_wallpaper_by_time));
        setCardText(displayModeChoice, R.string.display_mode,
                getString(DisplayModes.saved(this) == DisplayModes.Mode.NIGHT
                        ? R.string.display_mode_night : R.string.display_mode_cinema));
        refreshAppearancePreview();
        openOnStartChoice.setText(getString(R.string.open_on_start_state, openOnStartLabel()));
        toolbarButtonsChoice.setText(getString(R.string.toolbar_buttons_state,
                getString(ToolbarButtonStyle.read(this).label)));
        followThemeChoice.setSelected(!hasOnTvChoices());
    }

    private void setCardText(TextView view, int title, String value) {
        String label = getString(title);
        SpannableString text = new SpannableString(label + "\n" + value);
        text.setSpan(new StyleSpan(Typeface.BOLD), 0, label.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (!value.isEmpty()) text.setSpan(new RelativeSizeSpan(0.86f), label.length() + 1,
                text.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setText(text);
    }

    private boolean hasOnTvChoices() {
        return choices.contains("columns") || choices.contains(Config.ROWS_BELOW_DOCK_KEY)
                || choices.contains("animations") || choices.contains("advanced_effects")
                || choices.contains(Config.WALLPAPER_CHOICE_KEY) || choices.contains(Config.DOCK_OPACITY_KEY)
                || choices.contains(Config.CLOCK_FORMAT_KEY) || choices.contains(OpenOnStart.KEY)
                || choices.contains(ToolbarButtonStyle.KEY);
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }
}
