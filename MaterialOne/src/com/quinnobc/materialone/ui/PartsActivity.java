package com.quinnobc.materialone.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.TextView;

import com.quinnobc.materialone.R;
import com.quinnobc.materialone.core.Glance;
import com.quinnobc.materialone.core.IconSize;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.draw.Check;
import com.quinnobc.materialone.draw.Loading;
import com.quinnobc.materialone.draw.Wave;
import com.quinnobc.materialone.glance.GlanceProvider;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;

/** One group of switches, or the troubleshooting page. */
public final class PartsActivity extends Page {
    static final String GROUP = "group";
    static final int HELP = -1;

    @Override void fill(LinearLayout page) {
        int at = getIntent().getIntExtra(GROUP, HELP);
        Parts.Group group = at >= 0 && at < Parts.GROUPS.size() ? Parts.GROUPS.get(at) : null;

        header(page, group == null ? "Troubleshooting" : group.title);
        if (group == null) help(page);
        else parts(page, group);

        if (group != null) pending();
    }

    /** Leaves the switches alone, since there may be a finger on one. */
    @Override void status() {
        if (getIntent().getIntExtra(GROUP, HELP) == HELP) refresh();
        else pending();
    }

    private void pending() {
        List<String> behind = running.behind();
        if (behind.isEmpty() || !shared) notice(null, null, null);
        else notice("Restart " + list(behind) + " to see your changes", "Restart", () -> restart(behind));
    }

    private void parts(LinearLayout page, Parts.Group group) {
        boolean master = prefs.getBoolean(Prefs.MASTER, true);
        if (!master) page.addView(text("Material One is off, so nothing here does anything right now.", 14, 400, Role.ON_SURFACE_VARIANT), margins(8, 0, 8, 16));
        List<View> rows = new ArrayList<>();
        for (Parts.Part part : group.parts) {
            boolean usable = master && (part.needs == null || prefs.getBoolean(part.needs, true));
            rows.add(toggle(part.key, part.title, part.summary, usable, Role.ON_SURFACE, Role.ON_SURFACE_VARIANT));
            if (part.key.equals(Prefs.SHADE)) rows.add(strength(master && prefs.getBoolean(Prefs.SHADE, true)));
            if (part.key.equals(Prefs.BATTERY)) rows.add(sizes(master && (prefs.getBoolean(Prefs.STATUS, true) || prefs.getBoolean(Prefs.BATTERY, true))));
            if (part.key.equals(Prefs.HOME_SEARCH)) rows.add(search(usable && prefs.getBoolean(Prefs.HOME_SEARCH, true)));
            if (part.key.equals(Prefs.GLANCE)) rows.add(glance(usable && prefs.getBoolean(Prefs.GLANCE, true)));
        }
        block(page, rows);
        for (Parts.Part part : group.parts) {
            if (part.key.equals(Prefs.ICONS)) page.addView(text("Themed icons follow One UI's own setting. While its color palette is on for app icons, every app gets one, also those that don't come with a themed icon.", 14, 400, Role.ON_SURFACE_VARIANT), margins(8, 12, 8, 0));
        }
        boolean controls = false;
        for (Parts.Part part : group.parts) controls |= part.key.equals(Prefs.SWITCHES);
        if (controls) {
            page.addView(heading("What they look like"));
            block(page, Collections.singletonList(preview()));
        }
    }

    private View glance(boolean usable) {
        LinearLayout row = row();
        row.addView(words("Cards", "Weather, calendar, alarm, timers and more", Role.ON_SURFACE, Role.ON_SURFACE_VARIANT));
        row.addView(glyph(R.drawable.ic_next, Role.ON_SURFACE_VARIANT));
        if (usable) row.setOnClickListener(v -> startActivity(new Intent(this, GlanceActivity.class)));
        else row.setAlpha(0.38f);
        return row;
    }

    private static final String[] BACKGROUNDS = {"Wallpaper", "White", "Black", "Auto", "Blur"};
    private static final String[] ABOUT = {"A light or dark tint of your wallpaper's color", "White, in light and dark mode", "Black, in light and dark mode", "White in light mode, black in dark mode", "See-through, with the blur and tint of quick settings and notifications"};

    /** The choices side by side, each with a small picture of the bar. */
    private View search(boolean usable) {
        LinearLayout row = row();
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.START);
        int now = Math.max(0, Math.min(BACKGROUNDS.length - 1, prefs.getInt(Prefs.SEARCH_STYLE, Prefs.SEARCH_PALETTE)));
        row.addView(text("Search bar background", 16, 500, Role.ON_SURFACE));
        TextView about = text(ABOUT[now], 14, 400, Role.ON_SURFACE_VARIANT);
        row.addView(about, margins(0, 2, 0, 12));
        LinearLayout choices = new LinearLayout(this);
        List<View> all = new ArrayList<>();
        for (int i = 0; i < BACKGROUNDS.length; i++) {
            int pick = i;
            LinearLayout choice = column();
            choice.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView bar = new ImageView(this);
            BarSample sample = new BarSample(getResources(), night, i);
            sample.setChosen(i == now);
            bar.setImageDrawable(sample);
            choice.addView(bar, new LinearLayout.LayoutParams(-1, dp(44)));
            TextView name = text(BACKGROUNDS[i], 12, 500, Role.ON_SURFACE);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine();
            choice.addView(name, margins(0, 6, 0, 0));
            choice.setContentDescription("Search bar background: " + BACKGROUNDS[i]);
            choice.setSelected(i == now);
            choice.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName("android.widget.RadioButton");
                    info.setCheckable(true);
                    info.setChecked(host.isSelected());
                }
            });
            if (usable) choice.setOnClickListener(v -> {
                prefs.edit().putInt(Prefs.SEARCH_STYLE, pick).apply();
                about.setText(ABOUT[pick]);
                for (int j = 0; j < all.size(); j++) {
                    all.get(j).setSelected(j == pick);
                    ((BarSample) ((ImageView) ((LinearLayout) all.get(j)).getChildAt(0)).getDrawable()).setChosen(j == pick);
                }
                changed(Prefs.SEARCH_STYLE);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) p.setMarginStart(dp(8));
            choices.addView(choice, p);
            all.add(choice);
        }
        row.addView(choices, new LinearLayout.LayoutParams(-1, -2));
        if (!usable) row.setAlpha(0.38f);
        return row;
    }

    private View strength(boolean usable) {
        LinearLayout row = row();
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.START);
        int now = prefs.getInt(Prefs.SHADE_STRENGTH, 100);
        TextView label = text("Tint strength  ·  " + now + "%", 16, 500, Role.ON_SURFACE);
        row.addView(label);
        row.addView(text("Also for the app drawer", 14, 400, Role.ON_SURFACE_VARIANT), margins(0, 2, 0, 0));
        SliderView slider = new SliderView(this, now / 150f, f -> label.setText("Tint strength  ·  " + percent(f) + "%"), f -> {
            prefs.edit().putInt(Prefs.SHADE_STRENGTH, percent(f)).apply();
            changed(Prefs.SHADE_STRENGTH);
        });
        slider.setEnabled(usable);
        slider.setContentDescription("Tint strength");
        row.addView(slider, margins(0, 4, 0, 0));
        if (!usable) row.setAlpha(0.38f);
        return row;
    }

    /** Which icon the slider is for. Stays while the page is open. */
    private int sizing = IconSize.ALL;

    /** A menu with every status bar icon, and two sliders for the one that's picked. */
    private View sizes(boolean usable) {
        LinearLayout row = row();
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.START);
        row.addView(text("Status bar icon size and height", 16, 500, Role.ON_SURFACE));
        row.addView(text("For all icons at once, or for one of them on top of that. Works right away", 14, 400, Role.ON_SURFACE_VARIANT), margins(0, 2, 0, 12));

        TextView[] pick = new TextView[1];
        Adjust[] both = new Adjust[2];
        Runnable show = () -> {
            pick[0].setText(IconSize.NAMES[sizing] + "  ▾");
            for (Adjust each : both) each.show();
        };
        pick[0] = button("", false, () -> {
            PopupMenu menu = new PopupMenu(this, pick[0]);
            for (int i = 0; i < IconSize.NAMES.length; i++) {
                String words = "";
                for (Adjust each : both) if (each.value(i) != 0) words += "  ·  " + each.worded(each.value(i));
                menu.getMenu().add(0, i, i, IconSize.NAMES[i] + words);
            }
            menu.setOnMenuItemClickListener(item -> {
                sizing = item.getItemId();
                show.run();
                return true;
            });
            menu.show();
        });
        row.addView(pick[0]);
        both[0] = new Adjust(row, "Size", "Smaller", "Bigger", IconSize.MOST, IconSize::key, tenths -> String.format(Locale.US, "%+.1f dp", tenths / 10f), usable);
        both[1] = new Adjust(row, "Up and down", "Down", "Up", IconSize.FURTHEST, IconSize::liftKey, tenths -> String.format(Locale.US, "%.1f dp %s", Math.abs(tenths) / 10f, tenths > 0 ? "up" : "down"), usable);
        show.run();
        if (!usable) {
            row.setAlpha(0.38f);
            pick[0].setEnabled(false);
        }
        return row;
    }

    /** A slider with buttons for a tenth of a dp, which is less than a finger can do. */
    private final class Adjust {
        private final String what;
        private final int most;
        private final IntFunction<String> key, words;
        private final TextView label;
        private final SliderView slider;

        Adjust(LinearLayout into, String what, String less, String more, int most, IntFunction<String> key, IntFunction<String> words, boolean usable) {
            this.what = what;
            this.most = most;
            this.key = key;
            this.words = words;
            label = text("", 14, 500, Role.ON_SURFACE);
            label.setGravity(Gravity.END);
            slider = new SliderView(PartsActivity.this, 0.5f, f -> say(tenths(f)), f -> save(tenths(f)));

            LinearLayout top = new LinearLayout(PartsActivity.this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(text(what, 14, 500, Role.ON_SURFACE_VARIANT));
            top.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            into.addView(top, margins(0, 16, 0, 0));
            into.addView(slider, margins(0, 8, 0, 8));
            LinearLayout steps = new LinearLayout(PartsActivity.this);
            TextView down = button("− 0.1", false, () -> save(value(sizing) - 1)), up = button("+ 0.1", false, () -> save(value(sizing) + 1)), back = button("Reset", false, () -> save(0));
            down.setContentDescription(less + " by 0.1 dp");
            up.setContentDescription(more + " by 0.1 dp");
            for (TextView each : new TextView[]{down, up, back}) {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
                if (each != down) p.setMarginStart(dp(8));
                steps.addView(each, p);
                each.setEnabled(usable);
            }
            slider.setEnabled(usable);
            into.addView(steps, new LinearLayout.LayoutParams(-1, -2));
        }

        int value(int icon) { return prefs.getInt(key.apply(icon), 0); }

        String worded(int tenths) { return tenths == 0 ? "As designed" : words.apply(tenths); }

        private int tenths(float fraction) { return Math.round((fraction * 2 - 1) * most); }

        private void say(int tenths) { label.setText(worded(tenths)); }

        private void save(int tenths) {
            prefs.edit().putInt(key.apply(sizing), Math.max(-most, Math.min(most, tenths))).apply();
            show();
            changed(key.apply(sizing));
        }

        void show() {
            int now = value(sizing);
            say(now);
            slider.show((now + most) / (2f * most));
            slider.setContentDescription(what + ", " + IconSize.NAMES[sizing]);
            slider.setStateDescription(worded(now));
        }
    }

    private static int percent(float fraction) { return Math.round(fraction * 30) * 5; }

    private View preview() {
        LinearLayout card = row();
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(16), dp(20), dp(20));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        CheckBox check = new CheckBox(this);
        check.setButtonDrawable(new Check(getResources(), night, false));
        check.setChecked(true);
        check.jumpDrawablesToCurrentState();
        check.setBackground(null);
        top.addView(check);
        RadioButton radio = new RadioButton(this);
        radio.setButtonDrawable(new Check(getResources(), night, true));
        radio.setChecked(true);
        radio.jumpDrawablesToCurrentState();
        radio.setBackground(null);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, -2);
        gap.setMarginStart(dp(12));
        top.addView(radio, gap);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        ImageView loader = new ImageView(this);
        Drawable shape = new Loading(getResources(), night);
        loader.setImageDrawable(shape);
        ((Animatable) shape).start();
        top.addView(loader, new LinearLayout.LayoutParams(dp(48), dp(48)));
        card.addView(top, new LinearLayout.LayoutParams(-1, -2));
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setProgressDrawable(Wave.determinate(getResources(), night));
        bar.setMinimumHeight(dp(16));
        bar.setMax(1000);
        bar.setProgress(600);
        card.addView(new SliderView(this, 0.6f, f -> bar.setProgress(Math.round(f * 1000)), null), margins(0, 12, 0, 8));
        card.addView(bar, new LinearLayout.LayoutParams(-1, dp(16)));
        return card;
    }

    private void help(LinearLayout page) {
        page.addView(heading("Restart"));
        page.addView(text("One UI Home and Settings load an update by themselves. SystemUI needs a restart, and so does every app after you change something here. This needs root.", 14, 400, Role.ON_SURFACE_VARIANT), margins(8, 0, 8, 12));
        List<View> rows = new ArrayList<>();
        for (String app : new String[]{Parts.HOME, Parts.SYSTEMUI, Parts.SETTINGS, Parts.SEARCH}) {
            rows.add(action(Parts.name(app), running.words(app), "Restart", () -> restart(Collections.singletonList(app))));
        }
        rows.add(action("All of them", "The screen goes black for a moment", "Restart", () -> restart(Arrays.asList(Parts.APPS))));
        block(page, rows);

        page.addView(heading("Crashes"));
        block(page, Collections.singletonList(action("Try again", "If an app keeps crashing, Material One switches itself off inside it. This switches it back on and restarts them all. The screen-off animation just tries again the next time.", "Try again", () -> {
            prefs.edit().putInt(Prefs.RETRY, prefs.getInt(Prefs.RETRY, 0) + 1).apply();
            restart(Arrays.asList(Parts.APPS));
        })));

        page.addView(heading("Start from scratch"));
        block(page, Collections.singletonList(action("Reset all switches", "Everything back to how it was after installing", "Reset", () -> new AlertDialog.Builder(this)
                .setMessage("Put all switches, the tint strength and the status bar icons back to how they were after installing?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", (d, w) -> reset())
                .show())));
    }

    private void reset() {
        SharedPreferences.Editor edit = prefs.edit();
        for (Parts.Group group : Parts.GROUPS) for (Parts.Part part : group.parts) edit.remove(part.key);
        for (String card : Glance.CARDS) edit.remove(card);
        for (int i = 0; i < IconSize.NAMES.length; i++) edit.remove(IconSize.key(i)).remove(IconSize.liftKey(i));
        edit.remove(Prefs.SHADE_STRENGTH).remove(Prefs.SEARCH_STYLE).remove(Prefs.MASTER).apply();
        GlanceProvider.changed(this);
        changed(null);
        toast("Done. Restart the apps to see it.");
    }
}
