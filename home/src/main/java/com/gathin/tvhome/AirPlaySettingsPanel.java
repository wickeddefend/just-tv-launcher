package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** Native TV rows. Editable fields exist only inside an explicitly opened dialog. */
public final class AirPlaySettingsPanel {
    public interface Host {
        Runnable bindAirPlaySettings(AirPlaySettingsPanel panel);
    }

    public interface Commit { boolean save(String value); }
    public interface Toggle { void save(boolean value); }

    private final Activity activity;
    private final LinearLayout parent;

    AirPlaySettingsPanel(Activity activity, LinearLayout parent) {
        this.activity = activity;
        this.parent = parent;
    }

    public Activity activity() { return activity; }

    public AirPlaySettingsPanel[] mainColumns() {
        android.content.res.Configuration config = activity.getResources().getConfiguration();
        if (!SettingsViewport.showAppearanceSideBySide(config.screenWidthDp - 68, 1, config.fontScale)) {
            return new AirPlaySettingsPanel[]{this, this};
        }
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
        AirPlaySettingsPanel[] columns = new AirPlaySettingsPanel[2];
        for (int i = 0; i < columns.length; i++) {
            LinearLayout column = new LinearLayout(activity);
            column.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i == 0) params.setMarginEnd(dp(12));
            row.addView(column, params);
            columns[i] = new AirPlaySettingsPanel(activity, column);
        }
        return columns;
    }

    public AirPlaySettingsPanel section(CharSequence title) {
        LinearLayout card = inflate(R.layout.airplay_settings_group, parent);
        ((TextView) card.findViewById(R.id.airplayGroupTitle)).setText(title);
        parent.addView(card);
        return new AirPlaySettingsPanel(activity, card);
    }

    public void toggle(CharSequence label, boolean value, Toggle save) {
        Switch row = inflate(R.layout.airplay_settings_toggle, parent);
        row.setText(label);
        row.setChecked(value);
        row.setOnCheckedChangeListener((button, checked) -> save.save(checked));
        parent.addView(row);
    }

    public TextView action(CharSequence label, Runnable onClick) {
        TextView row = inflate(R.layout.airplay_settings_action, parent);
        row.setText(label);
        row.setOnClickListener(v -> onClick.run());
        parent.addView(row);
        return row;
    }

    public void slider(CharSequence label, int min, int max, int step, int value,
                       java.util.function.IntFunction<CharSequence> display,
                       java.util.function.IntConsumer onChange) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundResource(R.drawable.settings_choice_bg);
        row.setAddStatesFromChildren(true);
        row.setPadding(dp(18), dp(10), dp(18), dp(4));

        TextView title = new TextView(activity, null, 0, R.style.SettingsFieldLabel);
        title.setPadding(0, 0, 0, 0);
        title.setText(display.apply(value));
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(title, new LinearLayout.LayoutParams(-1, -2));

        SeekBar bar = new SeekBar(activity);
        bar.setFocusable(true);
        bar.setContentDescription(label);
        bar.setMax((max - min) / step);
        bar.setProgress(Math.round((value - min) / (float) step));
        bar.setKeyProgressIncrement(1);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar view, int progress, boolean fromUser) {
                if (!fromUser) return;
                int next = min + progress * step;
                title.setText(display.apply(next));
                onChange.accept(next);
            }
            @Override public void onStartTrackingTouch(SeekBar view) {}
            @Override public void onStopTrackingTouch(SeekBar view) {}
        });
        row.addView(bar, new LinearLayout.LayoutParams(-1, dp(36)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(6);
        parent.addView(row, params);
    }

    public void choices(CharSequence title, CharSequence[] labels, int selected,
                        java.util.function.IntConsumer onPick) {
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setSingleChoiceItems(labels, selected, (dialog, index) -> {
                    dialog.dismiss();
                    onPick.accept(index);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public void edit(CharSequence title, String value, CharSequence hint, boolean numeric, Commit save) {
        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setInputType(numeric ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setText(value);
        input.setHint(hint);
        input.setSelectAllOnFocus(true);
        LinearLayout body = new LinearLayout(activity);
        int inset = dp(24);
        body.setPadding(inset, dp(8), inset, 0);
        body.addView(input, new LinearLayout.LayoutParams(-1, -2));
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(body)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        Runnable submit = () -> {
            if (save.save(input.getText().toString().trim())) dialog.dismiss();
            else input.setError(activity.getString(R.string.airplay_invalid_value));
        };
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
            submit.run();
            return true;
        });
        dialog.setOnShowListener(d -> {
            input.requestFocus();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> submit.run());
        });
        dialog.show();
    }

    public void advanced(CharSequence title, java.util.function.Consumer<AirPlaySettingsPanel> bind) {
        LinearLayout card = inflate(R.layout.airplay_settings_group, parent);
        card.findViewById(R.id.airplayGroupTitle).setVisibility(View.GONE);
        parent.addView(card);
        AirPlaySettingsPanel wrapper = new AirPlaySettingsPanel(activity, card);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setVisibility(View.GONE);
        boolean[] built = {false};
        wrapper.action(title, () -> {
            boolean opening = content.getVisibility() != View.VISIBLE;
            if (opening && !built[0]) {
                bind.accept(new AirPlaySettingsPanel(activity, content));
                built[0] = true;
            }
            content.setVisibility(opening ? View.VISIBLE : View.GONE);
        });
        card.addView(content, new LinearLayout.LayoutParams(-1, -2));
    }

    @SuppressWarnings("unchecked")
    private <T extends View> T inflate(int layout, LinearLayout root) {
        return (T) LayoutInflater.from(activity).inflate(layout, root, false);
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
