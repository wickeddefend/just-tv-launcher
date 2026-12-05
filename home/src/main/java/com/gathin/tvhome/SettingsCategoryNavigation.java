package com.gathin.tvhome;

import android.view.KeyEvent;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;

/** Category selection is separate from TV remote focus. All five panels share one scroll viewport. */
final class SettingsCategoryNavigation {
    static final int HOME = 0;
    static final int APPEARANCE = 1;

    private final TextView[] tabs;
    private final View[] pages;
    private final ScrollView scroll;
    private final Runnable changed;
    private int selected = -1;

    SettingsCategoryNavigation(View root, int current, Runnable changed) {
        this.changed = changed;
        scroll = root.findViewById(R.id.settingsPageScroll);
        int[] tabIds = {R.id.settingsHomeTab, R.id.settingsAppearanceTab, R.id.settingsClockTab,
                R.id.settingsAirPlayTab, R.id.settingsSystemTab};
        int[] pageIds = {R.id.settingsHomePage, R.id.settingsAppearancePage, R.id.settingsClockPage,
                R.id.settingsAirPlayPage, R.id.settingsSystemPage};
        tabs = new TextView[tabIds.length];
        pages = new View[pageIds.length];
        for (int i = 0; i < tabs.length; i++) {
            tabs[i] = root.findViewById(tabIds[i]);
            pages[i] = root.findViewById(pageIds[i]);
            final int index = i;
            tabs[i].setOnClickListener(v -> select(index));
        }
        select(current >= 0 && current < tabs.length ? current : HOME);
        tabs[selected].requestFocus();
    }

    int selected() {
        return selected;
    }

    private void select(int index) {
        if (selected == index) return;
        selected = index;
        for (int i = 0; i < tabs.length; i++) {
            boolean active = i == index;
            tabs[i].setSelected(active);
            pages[i].setVisibility(active ? View.VISIBLE : View.GONE);
        }
        scroll.scrollTo(0, 0);
        changed.run();
    }

    boolean onKey(KeyEvent event, View focus) {
        if (event.getAction() != KeyEvent.ACTION_DOWN || focus == null) return false;
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_DPAD_DOWN && isTab(focus)) {
            for (View target : pages[selected].getFocusables(View.FOCUS_FORWARD)) {
                if (target.isShown() && target.isEnabled() && target.requestFocus()) return true;
            }
        }
        if (code == KeyEvent.KEYCODE_DPAD_UP && !isTab(focus)) {
            View above = focus.focusSearch(View.FOCUS_UP);
            if (isTab(above)) return tabs[selected].requestFocus();
        }
        return false;
    }

    private boolean isTab(View view) {
        if (view == null) return false;
        for (TextView tab : tabs) if (view == tab) return true;
        return false;
    }
}
