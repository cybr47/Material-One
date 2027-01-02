package com.quinnobc.materialone.hook;

import android.content.res.Resources;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.draw.ExpandPill;
import com.quinnobc.materialone.draw.Pill;
import com.quinnobc.materialone.ui.Fonts;

import java.lang.ref.WeakReference;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * What's on a notification card, and the row of buttons under the cards.
 *
 * One UI fills cards from the same layouts as Google and only has other numbers in them: a bigger icon, smaller words, and an arrow in the middle of the
 * card instead of a small pill in its corner. Each number here is the one in Google's framework. Views that an app brings itself are left alone.
 *
 * The buttons are One UI's "Notification settings" and "Clear", put in a row like a Pixel's: a symbol, "Clear all" across the middle and another symbol.
 */
final class CardHooks {
    private static final String BASE = "com.android.systemui.statusbar.", ANDROID = "android";
    /** One UI's icon and where it starts, and Google's. */
    private static final float ICON_STOCK = 44, START_STOCK = 14, ICON = 40, START = 16;
    /** The arrow's pill. */
    private static final float WIDE = 26, HIGH = 18, ARROW = 16, INSIDE = 5;
    /** The buttons: a symbol's width, the gap, and how tall they look. */
    private static final float SYMBOL = 60, GAP = 8, TALL = 40;
    private static final int GLYPH = 20;

    private static ClassLoader loader;
    private static boolean loggedCard, loggedRow;

    private CardHooks() {}

    static void hook(ClassLoader from) {
        loader = from;
        Entry.guard("notification sizes", () -> {
            Class<?> wrapper = XposedHelpers.findClass(BASE + "notification.row.wrapper.NotificationHeaderViewWrapper", loader);
            for (String field : new String[]{"mView", "mExpandButton", "mExpandButtonIcon", "mExpandButtonNumber"}) XposedHelpers.findField(wrapper, field);
            Calls.hook(wrapper, "onContentUpdated", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guardOnce("notification sizes", () -> card(param.thisObject)); }
            });
        });
        Entry.guard("notification buttons", () -> {
            Class<?> manager = XposedHelpers.findClass(BASE + "NotificationShelfManager", loader);
            for (String field : new String[]{"mShelfTextArea", "mSettingButton", "mClearAllButton"}) XposedHelpers.findField(manager, field);
            XC_MethodHook after = new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guardOnce("notification buttons", () -> buttons(param.thisObject)); }
            };
            // One lays them out, one sets their size of text and one their background.
            for (String name : new String[]{"updateShelfLayout", "updateResources", "updateAccessibility"}) Calls.hook(manager, name, after);
            // (button, shown, whether to fade)
            Calls.hook(manager, "startButtonAnimation", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("notification buttons", () -> {
                        View settings = (View) XposedHelpers.getObjectField(param.thisObject, "mSettingButton"), history = HISTORY.get();
                        if (history == null || param.args[0] != settings) return;
                        boolean shown = (Boolean) param.args[1];
                        history.animate().cancel();
                        if ((Boolean) param.args[2]) history.animate().alpha(shown ? 1 : 0).setDuration(300);
                        else history.setAlpha(shown ? 1 : 0);
                        history.setClickable(shown);
                    });
                }
            });
        });
    }

    // ---- cards

    private static void card(Object wrapper) {
        View card = (View) XposedHelpers.getObjectField(wrapper, "mView");
        Resources res = card.getResources();
        float dp = res.getDisplayMetrics().density;
        sizes(card, res, dp);
        View button = (View) XposedHelpers.getObjectField(wrapper, "mExpandButton");
        if (button instanceof ViewGroup) pill((ViewGroup) button, (ImageView) XposedHelpers.getObjectField(wrapper, "mExpandButtonIcon"), (TextView) XposedHelpers.getObjectField(wrapper, "mExpandButtonNumber"), res, dp);
        View count = card.findViewById(Ids.of(res, "id", "group_child_count_number", ANDROID));
        if (count instanceof TextView) number((TextView) count, dp);
        if (loggedCard) return;
        loggedCard = true;
        Entry.log("notification sizes set, " + (button == null ? "no arrow" : "arrow in a pill"));
    }

    /** Only views of Android's own layouts. */
    private static boolean androids(View view) { return view.getId() >>> 24 == 1; }

    private static void sizes(View view, Resources res, float dp) {
        if (view.getId() != View.NO_ID && !androids(view)) return;
        ViewGroup.LayoutParams at = view.getLayoutParams();
        if (at instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) at;
            int icon = Math.round(ICON_STOCK * dp), start = Math.round(START_STOCK * dp);
            boolean square = p.width == icon && p.height == icon, moved = p.getMarginStart() == start && !(view instanceof TextView);
            if (square) p.width = p.height = Math.round(ICON * dp);
            if (moved) p.setMarginStart(Math.round(START * dp));
            if (square && p.topMargin == start) p.topMargin = Math.round(START * dp);
            if (square || moved) view.setLayoutParams(p);
        }
        if (view instanceof TextView) {
            if (!androids(view)) return;
            TextView text = (TextView) view;
            // The message and the small print next to the title. Titles are 14 on both.
            float size = text.getTextSize();
            if (near(size, 13, res)) text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            else if (near(size, 11, res)) text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) sizes(group.getChildAt(i), res, dp);
        }
    }

    private static boolean near(float px, float sp, Resources res) { return Math.abs(px - TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, res.getDisplayMetrics())) < 0.6f; }

    private static void pill(ViewGroup button, ImageView arrow, TextView number, Resources res, float dp) {
        View inner = button.findViewById(Ids.of(res, "id", "expand_button_pill", ANDROID));
        if (!(inner instanceof LinearLayout) || inner.getBackground() instanceof ExpandPill) return;
        LinearLayout pill = (LinearLayout) inner;
        pill.setBackground(new ExpandPill(arrow, number));
        pill.setGravity(Gravity.CENTER);
        pill.setMinimumWidth(Math.round(WIDE * dp));
        pill.setPadding(Math.round(INSIDE * dp), 0, Math.round(INSIDE * dp), 0);
        size(pill, ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(HIGH * dp));
        if (arrow != null) size(arrow, Math.round(ARROW * dp), Math.round(ARROW * dp));
        if (number != null) {
            number.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            number.setIncludeFontPadding(false);
            size(number, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        button.setMinimumHeight(0);
        corner(button, dp);
    }

    private static void size(View view, int width, int height) {
        ViewGroup.LayoutParams at = view.getLayoutParams();
        if (at == null || at.width == width && at.height == height) return;
        at.width = width;
        at.height = height;
        view.setLayoutParams(at);
    }

    /** From the middle of a closed card to its corner, level with the title. In an open one it's next to the title already, and keeps the same middle. */
    private static void corner(View view, float dp) {
        ViewGroup.LayoutParams at = view.getLayoutParams();
        if (at instanceof FrameLayout.LayoutParams) {
            ((FrameLayout.LayoutParams) at).gravity = Gravity.TOP | Gravity.END;
            ((FrameLayout.LayoutParams) at).topMargin = Math.round(START * dp);
        } else if (at instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) at).topMargin += Math.round(3 * dp);
        } else return;
        view.setLayoutParams(at);
    }

    /** How many there are in a closed group. One UI shows it where the arrow would be. */
    private static void number(TextView count, float dp) {
        if (count.getBackground() instanceof ExpandPill) return;
        count.setBackground(new ExpandPill(null, count));
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        count.setIncludeFontPadding(false);
        count.setGravity(Gravity.CENTER);
        count.setMinWidth(Math.round(WIDE * dp));
        count.setPadding(Math.round(INSIDE * dp), 0, Math.round(INSIDE * dp), 0);
        size(count, ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(HIGH * dp));
        corner(count, dp);
    }

    // ---- the buttons under them

    private static WeakReference<View> HISTORY = new WeakReference<>(null);
    private static WeakReference<View> row = new WeakReference<>(null);

    private static void buttons(Object manager) {
        ViewGroup area = (ViewGroup) XposedHelpers.getObjectField(manager, "mShelfTextArea");
        TextView settings = (TextView) XposedHelpers.getObjectField(manager, "mSettingButton"), clear = (TextView) XposedHelpers.getObjectField(manager, "mClearAllButton");
        if (!(area instanceof LinearLayout) || settings == null || clear == null) return;
        Resources res = area.getResources();
        float dp = res.getDisplayMetrics().density;
        if (row.get() != area && !arrange((LinearLayout) area, settings, clear, dp)) return;
        boolean night = !ShadeHooks.paper(res);
        // Solid, because cards go by underneath.
        int fill = 0xFF000000 | (night ? Overrides.dark(res, 0xff) : Overrides.light(res, 0xff)), ink = Palette.color(res, Role.ON_SURFACE, night);
        if (settings.getContentDescription() == null) settings.setContentDescription(settings.getText());
        if (settings.length() > 0) settings.setText("");
        wear(settings, new Pill(res, fill, ink, Pill.SETTINGS, GLYPH));
        wear(clear, new Pill(res, fill, ink, null, 0));
        int words = Ids.of(res, "string", "clear_all_notifications_text", ShadeHooks.SYSTEMUI);
        if (words != 0) clear.setText(words);
        clear.setTextColor(ink);
        clear.setShadowLayer(0, 0, 0, 0);
        clear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        clear.setTypeface(Fonts.face(600));
        View history = HISTORY.get();
        if (history == null) return;
        wear(history, new Pill(res, fill, ink, Pill.HISTORY, GLYPH));
        // Only with "Notification history" on. Without it there's nothing to show.
        boolean kept = android.provider.Settings.Secure.getInt(area.getContext().getContentResolver(), "notification_history_enabled", 0) == 1;
        history.setVisibility(kept ? View.VISIBLE : View.GONE);
    }

    private static void wear(View view, Pill pill) { if (!pill.looksLike(view.getBackground())) view.setBackground(pill); }

    private static boolean arrange(LinearLayout area, TextView settings, TextView clear, float dp) {
        // Each has a box of its own, with an empty space in between.
        View first = (View) settings.getParent(), last = (View) clear.getParent();
        if (first.getParent() != area || last.getParent() != area) return false;
        row = new WeakReference<>(area);
        View space = null;
        for (int i = 0; i < area.getChildCount(); i++) if (area.getChildAt(i) instanceof android.widget.Space) space = area.getChildAt(i);
        if (space != null) area.removeView(space);
        area.removeView(first);
        int wide = Math.round(SYMBOL * dp), gap = Math.round(GAP * dp);
        LinearLayout.LayoutParams side = new LinearLayout.LayoutParams(wide, ViewGroup.LayoutParams.MATCH_PARENT);
        side.setMarginStart(gap);
        area.addView(first, side);
        area.updateViewLayout(last, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        for (TextView each : new TextView[]{settings, clear}) {
            each.getLayoutParams().width = ViewGroup.LayoutParams.MATCH_PARENT;
            each.setPadding(0, 0, 0, 0);
            each.setMinWidth(0);
            each.setGravity(Gravity.CENTER);
        }
        View history = new View(area.getContext());
        history.setContentDescription(area.getResources().getText(Ids.of(area.getResources(), "string", "notification_history_button_description", ShadeHooks.SYSTEMUI)));
        history.setAlpha(settings.getVisibility() == View.VISIBLE ? settings.getAlpha() : 0);
        history.setOnClickListener(v -> Entry.guardOnce("notification history", () -> LockPage.start(new android.content.Intent("android.settings.NOTIFICATION_HISTORY"), loader)));
        LinearLayout.LayoutParams start = new LinearLayout.LayoutParams(wide, Math.round(TALL * dp));
        start.setMarginEnd(gap);
        area.addView(history, 0, start);
        HISTORY = new WeakReference<>(history);
        if (!loggedRow) Entry.log("notification buttons in a row");
        loggedRow = true;
        return true;
    }
}
