package com.quinnobc.materialone.ui;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.quinnobc.materialone.R;
import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.draw.SwitchThumb;
import com.quinnobc.materialone.draw.SwitchTrack;

import java.util.List;

/** What the app's screens have in common: settings, colors, and rows in groups with small gaps. It looks like Settings with the module on. */
abstract class Page extends Activity {
    private static final float END = 20, INNER = 4, GAP = 2;
    private static Typeface face;

    SharedPreferences prefs;
    /** Whether LSPosed lets the hooked apps read the settings, which it only does for modules that are on. */
    boolean shared, night;
    Running running;
    private LinearLayout page;
    private FrameLayout frame;
    private int bars;

    /** Adds this screen's rows. Runs again whenever something changed. */
    abstract void fill(LinearLayout page);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Prefs.open(this);
        shared = Prefs.shared(this);
        // From before 0.30. Without a date the apps can't tell that these are newer than what they have.
        if (!prefs.contains(Prefs.REVISION)) Parts.stamp(prefs);
        Palette.probe(getResources());
        night = Palette.isNight(getResources());
        running = new Running(this, prefs, this::status);

        page = column();
        page.setPadding(dp(16), dp(8), dp(16), dp(32));
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(page);
        frame = new FrameLayout(this);
        frame.setBackgroundColor(Overrides.page(getResources(), night));
        frame.addView(scroll);
        // Or something to type in would take it, and the page would open there.
        frame.setFocusableInTouchMode(true);
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets in = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()), keys = insets.getInsets(WindowInsets.Type.ime());
            // On the inner screen lines would get too long to read.
            int side = Math.max(0, (getResources().getDisplayMetrics().widthPixels - in.left - in.right - dp(640)) / 2);
            bars = in.bottom;
            scroll.setPadding(in.left + side, in.top, in.right + side, Math.max(in.bottom, keys.bottom));
            View typing = keys.bottom > in.bottom ? getCurrentFocus() : null;
            // Above the keyboard, with a little room.
            if (typing != null && typing != frame) scroll.post(() -> typing.requestRectangleOnScreen(new Rect(0, 0, typing.getWidth(), typing.getHeight() + dp(24))));
            return insets;
        });
        setContentView(frame);
        int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        getWindow().getInsetsController().setSystemBarsAppearance(night ? 0 : light, light);
        fill(page);
    }

    @Override protected void onResume() {
        super.onResume();
        running.ask();
        refresh();
    }

    /** An app has answered, or hasn't for a while. */
    void status() { refresh(); }

    @Override protected void onDestroy() {
        running.stop();
        super.onDestroy();
    }

    void refresh() {
        page.removeAllViews();
        fill(page);
    }

    /** A setting was changed. Others may be greyed out because of it. */
    void changed(String key) {
        Parts.stamp(prefs);
        // Hands the change to the running apps, for what works without a restart.
        running.ask();
        if (key == null || Prefs.MASTER.equals(key) || Prefs.HOME.equals(key) || Prefs.SHADE.equals(key) || Prefs.NAV.equals(key) || Prefs.CLOCK.equals(key) || Prefs.GLANCE.equals(key) || Prefs.HOME_SEARCH.equals(key)) refresh();
        else status();
    }

    void restart(List<String> apps) {
        if (apps.contains(Parts.SYSTEMUI) && !running.restarting() && running.early(Parts.SYSTEMUI) > 0) toast("SystemUI only just started, so it restarts by itself in about a minute. LSPosed would take it for a crash now.");
        running.restart(apps, root -> toast(root ? "Restarting" : "No root here. Allow it for Material One in KernelSU, or restart the phone."));
    }

    // ---- bar at the bottom

    private View notice;

    /** Says which apps still have to restart, over the bottom of the page. Null takes it away. */
    void notice(String words, String action, Runnable run) {
        if (notice != null) frame.removeView(notice);
        notice = null;
        page.setPadding(page.getPaddingLeft(), page.getPaddingTop(), page.getPaddingRight(), dp(words == null ? 32 : 112));
        if (words == null) return;
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(20), dp(10), dp(10), dp(10));
        bar.setBackground(shape(color(Role.PRIMARY_CONTAINER), 28, 28));
        bar.setElevation(dp(3));
        bar.addView(text(words, 14, 500, Role.ON_PRIMARY_CONTAINER), new LinearLayout.LayoutParams(0, -2, 1));
        View button = button(action, true, run);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMarginStart(dp(12));
        bar.addView(button, p);
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(Math.min(dp(608), getResources().getDisplayMetrics().widthPixels - dp(32)), -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        at.bottomMargin = bars + dp(12);
        frame.addView(bar, at);
        notice = bar;
    }

    static String list(List<String> apps) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < apps.size(); i++) out.append(i == 0 ? "" : i == apps.size() - 1 ? " and " : ", ").append(Parts.name(apps.get(i)));
        return out.toString();
    }

    // ---- builders

    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    int color(Role role) { return Palette.color(getResources(), role, night); }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout.LayoutParams margins(float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    /** Rows that belong together: round at the ends of the block, nearly square inside it. */
    void block(LinearLayout page, List<? extends View> rows) {
        for (int i = 0; i < rows.size(); i++) {
            View row = rows.get(i);
            row.setBackground(ripple(Overrides.row(getResources(), night), i == 0 ? END : INNER, i == rows.size() - 1 ? END : INNER));
            page.addView(row, margins(0, 0, 0, i == rows.size() - 1 ? 24 : GAP));
        }
    }

    /** The round arrow and the big title at the top of a page. */
    void header(LinearLayout page, String title) {
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setImageTintList(ColorStateList.valueOf(color(Role.ON_SECONDARY_CONTAINER)));
        back.setPadding(dp(12), dp(12), dp(12), dp(12));
        back.setBackground(ripple(color(Role.SECONDARY_CONTAINER), 24, 24));
        back.setContentDescription("Back");
        back.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(48), dp(48));
        p.topMargin = dp(8);
        page.addView(back, p);
        page.addView(text(title, 32, 400, Role.ON_SURFACE), margins(8, 20, 8, 20));
    }

    /** Words on the left and a button on the right. */
    View action(String title, String summary, String label, Runnable run) {
        LinearLayout row = row();
        row.addView(words(title, summary, Role.ON_SURFACE, Role.ON_SURFACE_VARIANT));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMarginStart(dp(12));
        View button = button(label, false, run);
        button.setContentDescription(label + ", " + title);
        row.addView(button, p);
        return row;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setMinimumHeight(dp(72));
        l.setPadding(dp(16), dp(12), dp(16), dp(12));
        return l;
    }

    /** A dark symbol on a pale circle. */
    ImageView badge(int icon, Role circle, Role ink) {
        ImageView v = new ImageView(this);
        v.setImageResource(icon);
        v.setImageTintList(ColorStateList.valueOf(color(ink)));
        v.setPadding(dp(8), dp(8), dp(8), dp(8));
        v.setBackground(shape(color(circle), 20, 20));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(40), dp(40));
        p.setMarginEnd(dp(16));
        v.setLayoutParams(p);
        return v;
    }

    ImageView glyph(int icon, Role ink) {
        ImageView v = new ImageView(this);
        v.setImageResource(icon);
        v.setImageTintList(ColorStateList.valueOf(color(ink)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(24), dp(24));
        p.setMarginStart(dp(12));
        v.setLayoutParams(p);
        return v;
    }

    LinearLayout words(String title, String summary, Role ink, Role second) {
        LinearLayout words = column();
        words.addView(text(title, 16, 500, ink));
        if (summary != null) words.addView(text(summary, 14, 400, second), margins(0, 2, 0, 0));
        words.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        return words;
    }

    /** The whole row is the switch, for a finger and for TalkBack. */
    LinearLayout toggle(String key, String title, String summary, boolean usable, Role ink, Role second) {
        boolean on = prefs.getBoolean(key, Prefs.startsOn(key));
        LinearLayout row = row();
        LinearLayout words = words(title, summary, ink, second);
        row.addView(words);
        Switch s = new Switch(this);
        s.setThumbDrawable(new SwitchThumb(getResources(), night));
        s.setTrackDrawable(new SwitchTrack(getResources(), night));
        s.setShowText(false);
        s.setSwitchMinWidth(dp(52));
        s.setBackground(null);
        s.setChecked(on);
        // Already in place when the page opens, instead of sliding there.
        s.jumpDrawablesToCurrentState();
        s.setClickable(false);
        s.setFocusable(false);
        s.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMarginStart(dp(16));
        row.addView(s, p);
        row.setStateDescription(on ? "On" : "Off");
        if (!usable) {
            words.setAlpha(0.38f);
            s.setAlpha(0.38f);
            row.setEnabled(false);
            return row;
        }
        row.setOnClickListener(v -> {
            s.setChecked(!s.isChecked());
            row.setStateDescription(s.isChecked() ? "On" : "Off");
            prefs.edit().putBoolean(key, s.isChecked()).apply();
            // After the thumb has slid over, or a new page would cut that short.
            row.postDelayed(() -> changed(key), 250);
        });
        return row;
    }

    GradientDrawable shape(int fill, float topRadius, float bottomRadius) {
        GradientDrawable shape = new GradientDrawable();
        float t = dp(topRadius), b = dp(bottomRadius);
        shape.setCornerRadii(new float[]{t, t, t, t, b, b, b, b});
        shape.setColor(fill);
        return shape;
    }

    Drawable ripple(int fill, float topRadius, float bottomRadius) {
        return new RippleDrawable(ColorStateList.valueOf(Palette.alpha(color(Role.ON_SURFACE), 0.12f)), shape(fill, topRadius, bottomRadius), null);
    }

    TextView heading(String s) {
        TextView v = text(s, 14, 600, Role.PRIMARY);
        v.setPadding(dp(8), dp(4), dp(8), dp(10));
        v.setAccessibilityHeading(true);
        return v;
    }

    TextView text(String s, float sp, int weight, Role ink) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(color(ink));
        v.setTypeface(Typeface.create(font(), weight, false));
        return v;
    }

    private Typeface font() {
        if (face == null) {
            Typeface built = Typeface.DEFAULT;
            try {
                built = Fonts.build(getAssets());
            } catch (Exception ignored) {
                // The app is fine in the system font.
            }
            face = built;
        }
        return face;
    }

    /** Filled for the one thing to do next, tonal for the rest. */
    TextView button(String label, boolean filled, Runnable action) {
        TextView b = text(label, 14, 500, filled ? Role.ON_PRIMARY : Role.ON_SECONDARY_CONTAINER);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        b.setPadding(dp(20), 0, dp(20), 0);
        b.setBackground(ripple(color(filled ? Role.PRIMARY : Role.SECONDARY_CONTAINER), 24, 24));
        b.setOnClickListener(v -> action.run());
        b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
        return b;
    }
}
