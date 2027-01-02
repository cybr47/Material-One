package com.quinnobc.materialone.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

import com.quinnobc.materialone.R;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.core.Status;
import com.quinnobc.materialone.core.Version;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The main screen: is it on, is it running everywhere, and where to change what. */
public final class MainActivity extends Page {
    /** Wallpaper and style has a row that goes to one of the pages, and only this activity can be opened from there. */
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null || !Status.PAGE_LOCK.equals(getIntent().getStringExtra(Status.PAGE))) return;
        open(Parts.group(Prefs.CLOCK));
        finish();
    }

    @Override void fill(LinearLayout page) {
        page.addView(text("Material One", 36, 400, Role.ON_SURFACE), margins(8, 32, 8, 20));
        boolean active = System.getProperty(Prefs.ACTIVE) != null && shared, on = prefs.getBoolean(Prefs.MASTER, true);

        LinearLayout master = toggle(Prefs.MASTER, "Use Material One", active ? "Version " + Version.NAME : "Turn the module on in LSPosed first, then open this app again", active, Role.ON_PRIMARY_CONTAINER, Role.ON_PRIMARY_CONTAINER);
        master.setPadding(dp(24), dp(16), dp(20), dp(16));
        master.setBackground(ripple(color(Role.PRIMARY_CONTAINER), 28, 28));
        page.addView(master, margins(0, 0, 0, 24));

        if (active) status(page);

        page.addView(heading("Customize"));
        List<View> rows = new ArrayList<>();
        for (int i = 0; i < Parts.GROUPS.size(); i++) {
            Parts.Group group = Parts.GROUPS.get(i);
            int count = group.on(prefs), usual = group.usual();
            LinearLayout row = row();
            row.addView(badge(group.icon, Role.PRIMARY_CONTAINER, Role.ON_PRIMARY_CONTAINER));
            // Only worth saying when something was turned off.
            row.addView(words(group.title, count >= usual ? group.summary : count == 0 ? "Off" : count + " of " + group.parts.size() + " on", Role.ON_SURFACE, Role.ON_SURFACE_VARIANT));
            row.addView(glyph(R.drawable.ic_next, Role.ON_SURFACE_VARIANT));
            int at = i;
            row.setOnClickListener(v -> open(at));
            if (!on) row.setAlpha(0.6f);
            rows.add(row);
        }
        block(page, rows);

        LinearLayout help = row();
        help.addView(badge(R.drawable.ic_help, Role.SECONDARY_CONTAINER, Role.ON_SECONDARY_CONTAINER));
        help.addView(words("Troubleshooting", "Restart apps, crashes, start from scratch", Role.ON_SURFACE, Role.ON_SURFACE_VARIANT));
        help.addView(glyph(R.drawable.ic_next, Role.ON_SURFACE_VARIANT));
        help.setOnClickListener(v -> open(PartsActivity.HELP));
        block(page, Collections.singletonList(help));

        page.addView(heading("Made by Quinn O'Brien-Curcie"));
        block(page, Arrays.asList(link("Instagram", "@quinnobriencurcie", "https://instagram.com/quinnobriencurcie"), link("Telegram", "@QuinnOBC", "https://t.me/QuinnOBC")));
        page.addView(text("Google Sans Flex is used under the SIL Open Font License, Material Symbols under Apache 2.0", 12, 400, Role.ON_SURFACE_VARIANT), margins(8, 0, 8, 0));
    }

    private View link(String where, String name, String address) {
        LinearLayout row = row();
        row.setMinimumHeight(dp(64));
        row.addView(words(where, name, Role.ON_SURFACE, Role.ON_SURFACE_VARIANT));
        row.addView(glyph(R.drawable.ic_next, Role.ON_SURFACE_VARIANT));
        row.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(address)));
            } catch (ActivityNotFoundException e) {
                toast("Nothing here can open " + address);
            }
        });
        return row;
    }

    private void open(int group) { startActivity(new Intent(this, PartsActivity.class).putExtra(PartsActivity.GROUP, group)); }

    /** Somebody wants to see it app by app, though all is well. */
    private boolean details;

    /** What's really running. That's one line when all is well, so the pages below are on the screen from the start. */
    private void status(LinearLayout page) {
        String words = running.well();
        if (words != null && !details) {
            LinearLayout row = row();
            row.addView(words("Running everywhere", words, Role.ON_SURFACE, Role.ON_SURFACE_VARIANT));
            row.addView(glyph(R.drawable.ic_ok, Role.PRIMARY));
            row.setOnClickListener(v -> {
                details = true;
                refresh();
            });
            block(page, Collections.singletonList(row));
            return;
        }
        page.addView(heading("Running now"));
        List<View> rows = new ArrayList<>();
        for (String app : new String[]{Parts.HOME, Parts.SYSTEMUI, Parts.SETTINGS, Parts.SEARCH}) {
            Running.State state = running.state(app);
            boolean behind = running.behind().contains(app), paused = state == Running.State.PAUSED;
            LinearLayout row = row();
            row.setMinimumHeight(dp(64));
            row.addView(words(Parts.name(app), running.words(app), Role.ON_SURFACE, behind || paused ? Role.ERROR : Role.ON_SURFACE_VARIANT));
            if (behind) row.addView(glyph(R.drawable.ic_restart, Role.ERROR));
            else if (paused) row.addView(glyph(R.drawable.ic_paused, Role.ERROR));
            else if (state == Running.State.CURRENT) row.addView(glyph(R.drawable.ic_ok, Role.PRIMARY));
            rows.add(row);
        }
        if (prefs.getBoolean(Prefs.MASTER, true) && prefs.getBoolean(Prefs.SLEEP, true)) {
            String wrong = Running.system();
            LinearLayout row = row();
            row.setMinimumHeight(dp(64));
            row.addView(words("System Framework", wrong == null ? "Up to date" : wrong, Role.ON_SURFACE, Role.ON_SURFACE_VARIANT));
            if (wrong == null) row.addView(glyph(R.drawable.ic_ok, Role.PRIMARY));
            rows.add(row);
        }
        if (prefs.getBoolean(Prefs.MASTER, true)) {
            for (String app : Parts.missing(this, prefs)) {
                LinearLayout row = row();
                row.setMinimumHeight(dp(64));
                row.addView(words(Parts.name(app), "Not seen yet. Tick " + Parts.name(app) + " for Material One in LSPosed, then restart below", Role.ON_SURFACE, Role.ON_SURFACE_VARIANT));
                rows.add(row);
            }
        }
        List<String> behind = running.behind();
        boolean going = running.restarting();
        LinearLayout last = row();
        last.setGravity(Gravity.CENTER);
        last.addView(button(going ? "Restarting…" : behind.isEmpty() ? "Restart all" : "Restart " + list(behind), !going && !behind.isEmpty(), () -> {
            if (!going) restart(behind.isEmpty() ? Arrays.asList(Parts.APPS) : behind);
        }), new LinearLayout.LayoutParams(-1, -2));
        rows.add(last);
        block(page, rows);
    }
}
