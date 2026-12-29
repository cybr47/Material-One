package com.quinnobc.materialone.hook;

import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Live notifications: the flashlight, timers, recordings, deliveries. One UI gives them a card of blur with a cloud of the
 * app's color in the corner, and buttons that are only words. On a Pixel they're cards like the others, with pills for
 * buttons. The card's color is in ShadeHooks, the round icon in ResourceHooks.
 */
final class LiveHooks {
    private static final String BASE = "com.android.systemui.statusbar.notification.";
    /** Google's button and the space around it, in dp. */
    private static final int HEIGHT = 36, SPACE = 4, SIDE = 12;
    /** How much of the accent is in a button. */
    static final float TONE = 0.16f;
    private static boolean told;

    private LiveHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("live notifications", () -> {
            Calls.hook(XposedHelpers.findClass(BASE + "row.ActivatableNotificationView", loader), "applyGradientBackground", new XC_MethodHook() {
                // The layer it colors is clear until then.
                @Override protected void beforeHookedMethod(MethodHookParam param) { param.setResult(null); }
            });
            ShadeHooks.unInline(XposedHelpers.findClass(BASE + "stack.NotificationStackScrollLayout$1", loader), "onPreDraw");
        });
        Entry.guard("live notification buttons", () -> {
            Class<?> wrapper = XposedHelpers.findClass(BASE + "row.wrapper.NotificationOngoingViewWrapper", loader);
            XposedHelpers.findField(wrapper, "mView");
            // Each time its words or buttons change.
            Calls.hook(wrapper, "onContentUpdated", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("live notification buttons", () -> buttons((View) XposedHelpers.getObjectField(param.thisObject, "mView")));
                }
            });
        });
    }

    static void buttons(View view) {
        if (!(view instanceof ViewGroup)) return;
        Resources res = view.getResources();
        int text = Ids.of(res, "id", "ongoing_action_text_button", ShadeHooks.SYSTEMUI), icon = Ids.of(res, "id", "ongoing_action_button", ShadeHooks.SYSTEMUI);
        int found = dress((ViewGroup) view, text, icon);
        if (found == 0 || told) return;
        told = true;
        Entry.log("live notification with " + found + " buttons");
    }

    private static int dress(ViewGroup group, int text, int icon) {
        int found = 0;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getId() == text && child instanceof TextView) {
                pill((TextView) child);
                // One UI's thin line between two of them.
                if (group instanceof LinearLayout) ((LinearLayout) group).setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
                found++;
            } else if (child.getId() == icon && icon != 0) {
                circle(child, i > 0);
                found++;
            } else if (child instanceof ViewGroup) {
                found += dress((ViewGroup) child, text, icon);
            }
        }
        return found;
    }

    private static void pill(TextView button) {
        Resources res = button.getResources();
        float dp = res.getDisplayMetrics().density;
        int accent = Palette.color(res, Role.PRIMARY, Palette.isNight(res)), height = Math.round(HEIGHT * dp), side = Math.round(SIDE * dp);
        button.setTextColor(accent);
        button.setBackground(ground(res, accent, GradientDrawable.RECTANGLE, height / 2f));
        // It's a Button, so One UI raises it. That shadow shows through anything that isn't solid, and a Pixel's is flat.
        button.setStateListAnimator(null);
        button.setElevation(0);
        button.setTranslationZ(0);
        button.setPadding(side, 0, side, 0);
        button.setMinHeight(height);
        button.setMinimumHeight(height);
        space(button, Math.round(SPACE * dp), Math.round(SPACE * dp));
    }

    private static void circle(View button, boolean next) {
        Resources res = button.getResources();
        float dp = res.getDisplayMetrics().density;
        // The button is taller than it's wide, and all of it takes touches.
        ViewGroup.LayoutParams size = button.getLayoutParams();
        int over = Math.max(0, (size.height - size.width) / 2);
        button.setBackground(new InsetDrawable(ground(res, Palette.color(res, Role.PRIMARY, Palette.isNight(res)), GradientDrawable.OVAL, 0), 0, over, 0, over));
        button.setForeground(null);
        space(button, next ? Math.round(2 * SPACE * dp) : 0, 0);
    }

    /** The accent on the card's own color, mixed here so nothing behind the button comes through. */
    private static Drawable ground(Resources res, int accent, int shape, float corner) {
        boolean night = Palette.isNight(res);
        int card = 0xFF000000 | (night ? Overrides.dark(res, 0xff) : Overrides.light(res, 0xff));
        GradientDrawable fill = new GradientDrawable();
        fill.setShape(shape);
        fill.setColor(Palette.blend(card, accent, TONE));
        if (corner > 0) fill.setCornerRadius(corner);
        return new RippleDrawable(ColorStateList.valueOf(Palette.alpha(accent, 0.2f)), fill, null);
    }

    private static void space(View view, int start, int end) {
        if (!(view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        p.setMarginStart(start);
        p.setMarginEnd(end);
        view.setLayoutParams(p);
    }
}
