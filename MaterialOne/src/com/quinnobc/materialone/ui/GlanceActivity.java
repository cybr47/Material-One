package com.quinnobc.materialone.ui;

import android.view.View;
import android.widget.LinearLayout;

import com.quinnobc.materialone.core.Glance;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.glance.GlanceProvider;

import java.util.ArrayList;
import java.util.List;

/** Which cards At a Glance has. */
public final class GlanceActivity extends Page {
    private static final String[][] CARDS = {
            {Glance.WEATHER, "Weather", "The temperature and what's coming, from Samsung Weather. A tap opens it"},
            {Glance.CALENDAR, "Calendar", "From Samsung Calendar: events in the next three hours, and tomorrow's first one in the evening"},
            {Glance.ALARM, "Next alarm", "When it's within 12 hours"},
            {Glance.MUSIC, "Now playing", "The song and who it's by, while it plays. A tap opens the player."},
            {Glance.BATTERY, "Battery", "While it charges, with the time until it's full, and when it's low"},
            {Glance.LIVE, "Timers and live updates", "Timers, rides, deliveries, directions and scores, from their notifications"},
            {Glance.LIGHT, "Flashlight", "When it's on, with a tap to turn it off"},
            {Glance.DEVICES, "Bluetooth devices", "Their battery after they connect, or when it's low"},
            {Glance.GOOGLE, "Google's cards", "Flights, packages, the way to work: whatever the Google app's own At a Glance has for you"}};

    @Override void fill(LinearLayout page) {
        header(page, "At a Glance");
        boolean home = prefs.getBoolean(Prefs.GLANCE, true), lock = prefs.getBoolean(Prefs.CLOCK, true) && prefs.getBoolean(Glance.LOCK, true), on = prefs.getBoolean(Prefs.MASTER, true) && (home || lock);
        String words = !on ? "At a Glance is switched off." : (home ? "It's in the first row of your home page, and that row stays free for it. What was there moves to the next free spot. " + (lock ? "The lock screen has the same cards. " : "") : "It's on the lock screen. ") + "With more than one card, swipe left or right on it.";
        page.addView(text(words, 14, 400, Role.ON_SURFACE_VARIANT), margins(8, 0, 8, 16));
        List<View> rows = new ArrayList<>();
        for (String[] card : CARDS) rows.add(toggle(card[0], card[1], card[2], on, Role.ON_SURFACE, Role.ON_SURFACE_VARIANT));
        block(page, rows);
        page.addView(text("Place and unit are the ones in Samsung Weather. Your events stay on this phone.", 12, 400, Role.ON_SURFACE_VARIANT), margins(8, 12, 8, 0));
    }

    /** Works without a restart. */
    @Override void changed(String key) {
        GlanceProvider.changed(this);
        refresh();
    }

    @Override void status() {}
}
