package com.gathin.tvhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;

/** Options for both launcher's clock screens; the system still owns dream selection. */
final class ClockScreensaverSettings {
    private static final String PREFERENCES = "clock_screensaver";
    private static final String SHOW_NOW_PLAYING = "show_now_playing";

    private ClockScreensaverSettings() {}

    static boolean showNowPlaying(Context context) {
        return preferences(context).getBoolean(SHOW_NOW_PLAYING, true);
    }

    static void bind(Activity activity, TextView systemChoice, TextView nowPlayingChoice) {
        systemChoice.setText(R.string.clock_saver_system_settings);
        systemChoice.setOnClickListener(v -> openSystemSettings(activity));
        updateLabel(nowPlayingChoice, showNowPlaying(activity));
        nowPlayingChoice.setOnClickListener(v -> {
            boolean show = !showNowPlaying(activity);
            preferences(activity).edit().putBoolean(SHOW_NOW_PLAYING, show).apply();
            updateLabel(nowPlayingChoice, show);
        });
    }

    private static void updateLabel(TextView view, boolean show) {
        view.setText(show ? R.string.clock_saver_now_playing_on : R.string.clock_saver_now_playing_off);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    private static void openSystemSettings(Activity activity) {
        // Open the platform picker and never write which screensaver the TV should use.
        try {
            activity.startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            // OEM firmware may expose the screensaver page inside its own settings only.
            try {
                activity.startActivity(SystemSettings.intent(activity, Settings.ACTION_SETTINGS));
                Toast.makeText(activity, R.string.clock_saver_find_in_tv_settings, Toast.LENGTH_LONG).show();
            } catch (ActivityNotFoundException | SecurityException noSettings) {
                Toast.makeText(activity, R.string.not_available, Toast.LENGTH_LONG).show();
            }
        }
    }
}
