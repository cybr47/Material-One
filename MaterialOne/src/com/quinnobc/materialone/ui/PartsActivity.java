package com.quinnobc.materialone.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.icu.text.DateFormat;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.TextView;

import com.quinnobc.materialone.R;
import com.quinnobc.materialone.core.ClockLook;
import com.quinnobc.materialone.core.Glance;
import com.quinnobc.materialone.core.IconSize;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.core.Status;
import com.quinnobc.materialone.draw.Check;
import com.quinnobc.materialone.draw.Ink;
import com.quinnobc.materialone.draw.Loading;
import com.quinnobc.materialone.draw.Wave;
import com.quinnobc.materialone.glance.GlanceProvider;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** One group of switches, or the troubleshooting page. */
public final class PartsActivity extends Page {
    static final String GROUP = "group";
    static final int HELP = -1;

    @Override void fill(LinearLayout page) {
        int at = getIntent().getIntExtra(GROUP, HELP);
        Parts.Group group = at >= 0 && at < Parts.GROUPS.size() ? Parts.GROUPS.get(at) : null;

        header(page, group == null ? "Troubleshooting" : group.title);
        screens = null;
        if (group == null) help(page);
        else if (at == Parts.group(Prefs.CLOCK)) lock(page, group);
        else parts(page, group);

        if (group != null) pending();
    }

    /** Leaves the switches alone, since there may be a finger on one. */
    @Override void status() {
        if (getIntent().getIntExtra(GROUP, HELP) == HELP) refresh();
        else pending();
        if (screens != null) size();
    }

    @Override void changed(String key) {
        if (Glance.LOCK.equals(key)) GlanceProvider.changed(this);
        super.changed(key);
        if (screens != null && getIntent().getIntExtra(GROUP, HELP) == Parts.group(Prefs.CLOCK)) screens();
    }

    private void pending() {
        List<String> behind = running.behind();
        if (behind.isEmpty() || !shared) notice(null, null, null);
        else notice("Restart " + list(behind) + " to see your changes", "Restart", () -> restart(behind));
    }

    // ---- the lock screen

    private LockSample screens;
    /** What's set, or while a finger is on a slider what that would be. */
    private ClockLook look;
    /** What changes its look with one of the settings. */
    private View styles, colors, sliders, picker;
    /** What the clock did the last time, and why. */
    private TextView size;

    private void lock(LinearLayout page, Parts.Group group) {
        boolean master = off(page), on = master && prefs.getBoolean(Prefs.CLOCK, true);
        look = ClockLook.of(prefs.getAll());
        ImageView picture = new ImageView(this) {
            @Override protected void onMeasure(int width, int height) { setMeasuredDimension(MeasureSpec.getSize(width), LockSample.high(MeasureSpec.getSize(width), getResources().getDisplayMetrics().density)); }
        };
        screens = new LockSample(getResources(), night, text("", 12, 500, Role.ON_SURFACE).getTypeface(), DateFormat.getInstanceForSkeleton("EEEMMMd", Locale.getDefault()).format(new Date()));
        picture.setImageDrawable(screens);
        picture.setScaleType(ImageView.ScaleType.FIT_XY);
        picture.setContentDescription("The lock screen on its own, with At a Glance, with notifications, and with both");
        if (!on) picture.setAlpha(0.38f);
        page.addView(picture, margins(0, 0, 0, 16));

        page.addView(heading("Clock"));
        styles = choices("Style", FACES, ABOUT_FACES, STYLES, look.style, 104, on, i -> new ClockSample(getResources(), night, () -> look, i), i -> {
            // The one it had may be from before there was only one of them for thin and bold.
            prefs.edit().putInt(Prefs.CLOCK_STYLE, i).putInt(Prefs.CLOCK_WEIGHT, look.weight).apply();
            changed(Prefs.CLOCK_STYLE);
        });
        colors = choices("Color", INKS, ABOUT_INKS, Ink.CHOICES, look.color, 44, on, i -> new InkSample(getResources(), night, () -> look, i), i -> {
            prefs.edit().putInt(Prefs.CLOCK_COLOR, i).apply();
            changed(Prefs.CLOCK_COLOR);
        });
        View thick = sliders(on, new Tune(Prefs.CLOCK_WEIGHT, "Thickness", look.weight, new String[]{"As thin as it gets", "Thin", "Light", "Usual", "Medium", "Bold", "As bold as it gets"}));
        sliders = sliders(on, new Tune(Prefs.CLOCK_STRENGTH, "Intensity", look.strength, new String[]{"Nearly gray", "Pale", "A little paler", "Usual", "A little stronger", "Strong", "As strong as it gets"}),
                new Tune(Prefs.CLOCK_SHADE, "Shade", look.shade, new String[]{"As dark as it gets", "Dark", "A little darker", "Usual", "A little lighter", "Light", "Nearly white"}));
        picker = picker(on);
        List<View> rows = new ArrayList<>(), glances = new ArrayList<>(), others = new ArrayList<>();
        for (Parts.Part part : group.parts) {
            View row = toggle(part.key, part.title, part.summary, master && (part.needs == null || on), Role.ON_SURFACE, Role.ON_SURFACE_VARIANT);
            if (part.key.equals(Prefs.CLOCK)) rows.addAll(Arrays.asList(row, styles, thick, colors, sliders, picker));
            else (part.key.equals(Glance.LOCK) ? glances : Prefs.CLOCK.equals(part.needs) ? rows : others).add(row);
        }
        block(page, rows);
        page.addView(size = text("", 14, 500, Role.PRIMARY), margins(8, 12, 8, 0));
        page.addView(text("Everything here works right away. Each part has its fixed place, as in the pictures. On the inner screen the large clock moves to the left half when there are notification cards, and they get the right one.", 14, 400, Role.ON_SURFACE_VARIANT), margins(8, 12, 8, 24));
        page.addView(heading("At a Glance"));
        glances.add(glance(on && prefs.getBoolean(Glance.LOCK, true)));
        block(page, glances);
        page.addView(heading("Everything else"), margins(0, 24, 0, 0));
        block(page, others);
        screens();
    }

    /** They show what's set right now. */
    private void screens() {
        look = ClockLook.of(prefs.getAll());
        // White is just white, and another one's exactly as it was picked.
        sliders.setVisibility(look.tints() ? View.VISIBLE : View.GONE);
        picker.setVisibility(look.color == Prefs.CLOCK_OWN ? View.VISIBLE : View.GONE);
        size();
        show();
    }

    private void size() {
        String why = look.large && prefs.getBoolean(Prefs.MASTER, true) && prefs.getBoolean(Prefs.CLOCK, true) ? running.clock() : null;
        // It was off then, and it isn't now.
        boolean known = why != null && !why.equals(Status.CLOCK_OFF);
        size.setVisibility(known ? View.VISIBLE : View.GONE);
        if (known) size.setText(why.isEmpty() ? "The last time you looked, the clock was large." : "The last time you looked, the clock was small: " + why.replaceAll("keyguard_\\w+", "a widget").replace(" is ", " was ").replace(" are ", " were ") + ".");
    }

    private void show() {
        screens.show(look, prefs.getBoolean(Glance.LOCK, true));
        redraw(styles);
        redraw(colors);
    }

    private static void redraw(View view) {
        view.invalidate();
        if (view instanceof LinearLayout) for (int i = 0; i < ((LinearLayout) view).getChildCount(); i++) redraw(((LinearLayout) view).getChildAt(i));
    }

    /** One slider with the usual in the middle. */
    private static final class Tune {
        final String key, title;
        final int now;
        /** From one end to the other, with three on both sides of the usual. */
        final String[] words;

        Tune(String key, String title, int now, String[] words) {
            this.key = key;
            this.title = title;
            this.now = now;
            this.words = words;
        }

        /** From -100 to 100. The middle is easy to find again. */
        static int of(float fraction) { return Math.abs(fraction - 0.5f) < 0.04f ? 0 : Math.round(fraction * 40) * 5 - 100; }

        String label(int value) {
            int far = Math.abs(value), step = far == 0 ? 0 : far <= 35 ? 1 : far < 100 ? 2 : 3;
            return title + "  ·  " + words[3 + (value < 0 ? -step : step)];
        }

        ClockLook on(ClockLook look, int value) {
            return key.equals(Prefs.CLOCK_WEIGHT) ? look.style(look.style, value) : key.equals(Prefs.CLOCK_STRENGTH) ? look.tint(value, look.shade) : look.tint(look.strength, value);
        }
    }

    private View sliders(boolean usable, Tune... all) {
        LinearLayout row = row();
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.START);
        for (Tune each : all) {
            TextView label = text(each.label(each.now), 16, 500, Role.ON_SURFACE);
            row.addView(label, margins(0, each == all[0] ? 0 : 12, 0, 0));
            SliderView slider = new SliderView(this, (each.now + 100) / 200f, f -> {
                label.setText(each.label(Tune.of(f)));
                // The pictures already have it. The phone gets it when the finger lifts.
                look = each.on(look, Tune.of(f));
                show();
            }, f -> {
                SharedPreferences.Editor edit = prefs.edit().putInt(each.key, Tune.of(f));
                if (each.key.equals(Prefs.CLOCK_WEIGHT)) edit.putInt(Prefs.CLOCK_STYLE, look.style);
                edit.apply();
                changed(each.key);
            }).middle();
            slider.setEnabled(usable);
            slider.setContentDescription(each.title);
            row.addView(slider, margins(0, 4, 0, 0));
        }
        if (!usable) row.setAlpha(0.38f);
        return row;
    }

    /** For a color of one's own: by hand, or as a number from somewhere else. */
    private View picker(boolean usable) {
        LinearLayout row = row(), line = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.START);
        row.addView(text("Your color", 16, 500, Role.ON_SURFACE));
        EditText code = new EditText(this);
        boolean[] busy = {false};
        Consumer<Integer> look = c -> {
            this.look = this.look.color(Prefs.CLOCK_OWN, c);
            show();
        }, keep = c -> {
            prefs.edit().putInt(Prefs.CLOCK_OWN_COLOR, c).apply();
            changed(Prefs.CLOCK_OWN_COLOR);
        };
        Consumer<Integer> write = c -> {
            busy[0] = true;
            code.setText(String.format("%06X", c & 0xFFFFFF));
            busy[0] = false;
        };
        ColorField field = new ColorField(this, this.look.own, c -> {
            write.accept(c);
            look.accept(c);
        }, keep::accept);
        field.setEnabled(usable);
        field.setContentDescription("Color. You can also type its code below");
        row.addView(field, margins(0, 12, 0, 8));
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(text("Color code  #", 14, 400, Role.ON_SURFACE_VARIANT));
        code.setTextSize(16);
        code.setTypeface(text("", 16, 500, Role.ON_SURFACE).getTypeface());
        code.setTextColor(color(Role.ON_SURFACE));
        code.setBackground(shape(color(Role.SECONDARY_CONTAINER), 12, 12));
        code.setPadding(dp(14), dp(10), dp(14), dp(10));
        code.setSingleLine();
        code.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        code.setImeOptions(EditorInfo.IME_ACTION_DONE);
        code.setFilters(new InputFilter[]{(text, from, to, into, a, b) -> text.subSequence(from, to).toString().replaceAll("[^0-9a-fA-F]", ""), new InputFilter.LengthFilter(6)});
        code.setContentDescription("Color code, six letters and digits");
        code.setEnabled(usable);
        write.accept(this.look.own);
        code.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override public void afterTextChanged(Editable s) {
                if (busy[0] || s.length() != 6) return;
                int c = 0xFF000000 | Integer.parseInt(s.toString(), 16);
                field.set(c);
                look.accept(c);
                keep.accept(c);
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(112), -2);
        p.setMarginStart(dp(8));
        line.addView(code, p);
        row.addView(line, margins(0, 0, 0, 0));
        if (!usable) row.setAlpha(0.38f);
        return row;
    }

    // ---- all the others

    /** @return whether the module is on. If it isn't, this says so. */
    private boolean off(LinearLayout page) {
        boolean master = prefs.getBoolean(Prefs.MASTER, true);
        if (!master) page.addView(text("Material One is off, so nothing here does anything right now.", 14, 400, Role.ON_SURFACE_VARIANT), margins(8, 0, 8, 16));
        return master;
    }

    private void parts(LinearLayout page, Parts.Group group) {
        boolean master = off(page);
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
        return next("Cards", "Weather, calendar, alarm, timers and more", usable, () -> startActivity(new Intent(this, GlanceActivity.class)));
    }

    /** Goes on somewhere else. */
    private View next(String title, String summary, boolean usable, Runnable run) {
        LinearLayout row = row();
        row.addView(words(title, summary, Role.ON_SURFACE, Role.ON_SURFACE_VARIANT));
        row.addView(glyph(R.drawable.ic_next, Role.ON_SURFACE_VARIANT));
        if (usable) row.setOnClickListener(v -> run.run());
        else row.setAlpha(0.38f);
        return row;
    }

    private static final String[] BACKGROUNDS = {"Wallpaper", "White", "Black", "Auto", "Blur"};
    private static final String[] ABOUT = {"A light or dark tint of your wallpaper's color", "White, in light and dark mode", "Black, in light and dark mode", "White in light mode, black in dark mode", "See-through, with the blur and tint of quick settings and notifications"};

    private View search(boolean usable) {
        return choices("Search bar background", BACKGROUNDS, ABOUT, new int[]{0, 1, 2, 3, 4}, prefs.getInt(Prefs.SEARCH_STYLE, Prefs.SEARCH_PALETTE), 44, usable, i -> new BarSample(getResources(), night, i), i -> {
            prefs.edit().putInt(Prefs.SEARCH_STYLE, i).apply();
            changed(Prefs.SEARCH_STYLE);
        });
    }

    private static final int[] STYLES = {Prefs.CLOCK_ROUND, Prefs.CLOCK_WIDE, Prefs.CLOCK_SERIF, Prefs.CLOCK_POSTER, Prefs.CLOCK_CASUAL, Prefs.CLOCK_STRIPES, Prefs.CLOCK_DOTS, Prefs.CLOCK_SHAPES, Prefs.CLOCK_DIAL, Prefs.CLOCK_WORDS};
    private static final String[] FACES = {"Default", "Wide", "Serif", "Poster", "Casual", "Stripes", "Dots", "Shapes", "Dial", "Words"};
    private static final String[] ABOUT_FACES = {"What a Pixel starts with. The slider below makes it thin or bold", "The same digits, but they take up most of the screen", "Soft, like in an old book", "Tall and narrow, like on a billboard", "Stuck on by hand",
            "Cut through, more and more on the way down", "A grid of round dots, with the minutes in a second color", "Every digit on a Material shape of its own", "Two hands and twelve marks", "The time as you'd say it, in English"};
    /** In the order of {@link Ink#CHOICES}. */
    private static final String[] INKS = {"Auto", "Muted", "Accent", "White", "Red", "Coral", "Orange", "Amber", "Yellow", "Lime", "Green", "Mint", "Teal", "Cyan", "Sky", "Blue", "Indigo", "Violet", "Purple", "Magenta", "Pink", "Rose", "Brown", "Custom"};
    private static final String[] ABOUT_INKS = new String[INKS.length];
    static {
        Arrays.setAll(ABOUT_INKS, i -> "Always " + INKS[i].toLowerCase(Locale.ENGLISH));
        ABOUT_INKS[0] = "Your wallpaper's color, light or dark so it can be read";
        ABOUT_INKS[1] = "A quieter tone of your wallpaper's color";
        ABOUT_INKS[2] = "Your wallpaper's other color";
        ABOUT_INKS[3] = "Black on a light wallpaper";
        ABOUT_INKS[INKS.length - 1] = "Pick any color below";
    }

    private interface Picture { Sample of(int choice); }

    /** Which one it is, shown by a ring and in words. */
    private interface Choice { void mark(int choice); }

    /**
     * The choices side by side, each with a small picture.
     *
     * @param values the numbers they go by
     */
    private View choices(String title, String[] names, String[] abouts, int[] values, int now, int high, boolean usable, Picture picture, IntConsumer picked) {
        LinearLayout row = row();
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.START);
        row.addView(text(title, 16, 500, Role.ON_SURFACE));
        TextView about = text("", 14, 400, Role.ON_SURFACE_VARIANT);
        row.addView(about, margins(0, 2, 0, 12));
        List<View> all = new ArrayList<>();
        // Many of them take more than one line.
        int each = names.length <= 5 || high > 60 ? 5 : 6;
        LinearLayout choices = null;
        for (int i = 0; i < names.length; i++) {
            if (i % each == 0) {
                choices = new LinearLayout(this);
                row.addView(choices, margins(0, i == 0 ? 0 : 12, 0, 0));
            }
            int pick = i;
            LinearLayout choice = column();
            choice.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView image = new ImageView(this);
            image.setImageDrawable(picture.of(values[i]));
            choice.addView(image, new LinearLayout.LayoutParams(-1, dp(high)));
            TextView name = text(names[i], 12, 500, Role.ON_SURFACE);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine();
            choice.addView(name, margins(0, 6, 0, 0));
            choice.setContentDescription(title + ": " + names[i]);
            choice.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName("android.widget.RadioButton");
                    info.setCheckable(true);
                    info.setChecked(host.isSelected());
                }
            });
            if (usable) choice.setOnClickListener(v -> {
                ((Choice) row.getTag()).mark(pick);
                picked.accept(values[pick]);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            if (i % each > 0) p.setMarginStart(dp(8));
            choices.addView(choice, p);
            all.add(choice);
        }
        // The last line is as wide as the others, with nothing at the end.
        for (int i = names.length; i % each != 0; i++) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, 1, 1);
            p.setMarginStart(dp(8));
            choices.addView(new View(this), p);
        }
        Choice mark = pick -> {
            about.setText(abouts[pick]);
            for (int j = 0; j < all.size(); j++) {
                all.get(j).setSelected(j == pick);
                ((Sample) ((ImageView) ((LinearLayout) all.get(j)).getChildAt(0)).getDrawable()).setChosen(j == pick);
            }
        };
        row.setTag(mark);
        int at = 0;
        for (int i = 0; i < values.length; i++) if (values[i] == now) at = i;
        mark.mark(at);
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
                for (Adjust each : both) if (each.value(i) != 0) words += "  ·  " + each.what + " " + each.worded(each.value(i));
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
        both[1] = new Adjust(row, "Height", "Lower", "Higher", IconSize.FURTHEST, IconSize::liftKey, tenths -> String.format(Locale.US, "%+.1f dp", tenths / 10f), usable);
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
        for (String choice : new String[]{Prefs.SHADE_STRENGTH, Prefs.SEARCH_STYLE, Prefs.MASTER}) edit.remove(choice);
        for (String choice : Prefs.CLOCK_CHOICES) edit.remove(choice);
        edit.apply();
        GlanceProvider.changed(this);
        changed(null);
        toast("Done. Restart the apps to see it.");
    }
}
