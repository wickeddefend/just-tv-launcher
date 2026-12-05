package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import java.util.IdentityHashMap;
import java.util.Map;

/** Receiver state shared by Home and the screensaver. Main thread only. */
public final class AirPlayStatus {
    public enum State {
        OFF(R.string.airplay_status_off, "#777D87"),
        STARTING(R.string.airplay_status_starting, "#D5B870"),
        READY(R.string.airplay_status_ready, "#79D5A1"),
        CONNECTED(R.string.airplay_status_connected, "#8FC5FF"),
        UNAVAILABLE(R.string.airplay_status_unavailable, "#BDBFC7");

        final int label;
        final int color;

        State(int label, String color) {
            this.label = label;
            this.color = Color.parseColor(color);
        }
    }

    public static final String ACTION_START_SERVER = "io.github.jqssun.airplay.START_SERVER";
    public static final String ACTION_STOP_SERVER = "io.github.jqssun.airplay.STOP_SERVER";
    public static final String EXTRA_OPENED_BY_CAST = "com.gathin.tvhome.airplay.OPENED_BY_CAST";
    private static final String SERVICE = "io.github.jqssun.airplay.service.AirPlayService";
    private static final String PREFS = "airplay_receiver_control";
    private static final String ENABLED = "enabled";
    private static final String FEATURE_ENABLED = "feature_enabled";
    private static State state = State.UNAVAILABLE;
    private static boolean castActive;
    private static final Map<TextView, Boolean> VIEWS = new IdentityHashMap<>();

    private AirPlayStatus() {}

    static void bind(TextView view) {
        bind(view, false);
    }

    static void bindIcon(TextView view) {
        bind(view, true);
    }

    private static void bind(TextView view, boolean iconOnly) {
        if (view != null) {
            VIEWS.put(view, iconOnly);
            render(view, iconOnly);
        }
    }

    static void unbind(TextView view) {
        VIEWS.remove(view);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean isFeatureEnabled(Context context) {
        return preferences(context).getBoolean(FEATURE_ENABLED, true);
    }

    public static boolean isReceiverEnabled(Context context) {
        SharedPreferences prefs = preferences(context);
        return prefs.getBoolean(FEATURE_ENABLED, true) && prefs.getBoolean(ENABLED, true);
    }

    static void setFeatureEnabled(Context context, boolean enabled) {
        if (isFeatureEnabled(context) == enabled) return;
        SharedPreferences.Editor edit = preferences(context).edit().putBoolean(FEATURE_ENABLED, enabled);
        // Turning the feature back on also makes the receiver ready to accept new sessions.
        if (enabled) edit.putBoolean(ENABLED, true);
        edit.apply();
        updateReceiver(context);
    }

    static void setReceiverEnabled(Context context, boolean enabled) {
        if (!isFeatureEnabled(context) || isReceiverEnabled(context) == enabled) return;
        preferences(context).edit().putBoolean(ENABLED, enabled).apply();
        updateReceiver(context);
    }

    private static void updateReceiver(Context context) {
        if (isReceiverEnabled(context)) {
            ensureReceiver(context);
        } else if (state != State.UNAVAILABLE) {
            // Foreground user action; the service shuts down even while the cast window is bound.
            context.startService(serviceIntent(context, ACTION_STOP_SERVER));
        }
        refresh();
    }

    static boolean openCast(Context context) {
        if (!castActive || !isReceiverEnabled(context)) return false;
        context.startActivity(new Intent()
                .setClassName(context, "io.github.jqssun.airplay.MainActivity")
                .putExtra(EXTRA_OPENED_BY_CAST, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return true;
    }

    private static Intent serviceIntent(Context context, String action) {
        return new Intent().setClassName(context, SERVICE).setAction(action);
    }

    static void ensureReceiver(Context context) {
        if (state != State.UNAVAILABLE || !isReceiverEnabled(context)) return;
        try {
            publish(State.STARTING);
            context.startForegroundService(serviceIntent(context, ACTION_START_SERVER));
        } catch (IllegalStateException | SecurityException e) {
            publish(State.UNAVAILABLE);
            Log.w("CleanHomeAirPlay", "Unable to start AirPlay", e);
        }
    }

    public static void publishCastActive(boolean active) {
        castActive = active;
    }

    public static void publish(State next) {
        if (state == next) return;
        state = next;
        refresh();
    }

    private static void refresh() {
        for (Map.Entry<TextView, Boolean> view : VIEWS.entrySet()) render(view.getKey(), view.getValue());
    }

    private static void render(TextView view, boolean iconOnly) {
        boolean featureEnabled = isFeatureEnabled(view.getContext());
        view.setVisibility(featureEnabled ? View.VISIBLE : View.GONE);
        if (!featureEnabled) return;
        State shown = isReceiverEnabled(view.getContext()) ? state : State.OFF;
        if (iconOnly) {
            Drawable current = view.getCompoundDrawablesRelative()[0];
            AirPlayStatusIcon icon = current instanceof AirPlayStatusIcon
                    ? (AirPlayStatusIcon) current : new AirPlayStatusIcon(view.getContext());
            icon.setAirPlayState(shown);
            view.setText(null);
            view.setContentDescription(view.getResources().getText(shown.label));
            view.setCompoundDrawableTintList(null);
            view.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null);
            return;
        }
        float density = view.getResources().getDisplayMetrics().density;
        int diameter = Math.round(7 * density);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(shown.color);
        dot.setBounds(0, 0, diameter, diameter);
        Drawable icon = view.getContext().getDrawable(R.drawable.ic_airplay_glyph);
        if (icon != null) icon.setBounds(0, 0, icon.getIntrinsicWidth(), icon.getIntrinsicHeight());
        view.setText(shown.label);
        view.setCompoundDrawableTintList(null);
        view.setCompoundDrawablesRelative(icon, null, dot, null);
    }
}
