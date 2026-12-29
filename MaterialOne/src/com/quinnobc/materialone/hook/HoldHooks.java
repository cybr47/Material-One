package com.quinnobc.materialone.hook;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.draw.Ripple;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Holding a notification. One UI lays a flat grey over the card, and then opens a white pill with corners of its own
 * on top. On a Pixel it stays one card: a ripple grows from the finger, and its settings open from the same spot.
 */
final class HoldHooks {
    private static final String ROW = "com.android.systemui.statusbar.notification.row.", PRESS = "materialone_press";
    private static final TimeInterpolator OPEN = new PathInterpolator(0.4f, 0, 0.2f, 1), SOFT = new PathInterpolator(0.05f, 0.7f, 0.1f, 1),
            SPRING = new PathInterpolator(0.3f, 1.5f, 0.6f, 1);
    /** How long One UI takes to open it is as long as Android does, but almost all of that is over after a tenth of a second. */
    private static final long REVEAL = 400;

    private static Class<?> row, panel;
    private static Method pinned;
    private static boolean told;

    private HoldHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("notification ripple", () -> ripple(loader));
        Entry.guard("holding a notification", () -> settings(loader));
    }

    private static void ripple(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> fill = XposedHelpers.findClass(ROW + "NotificationBackgroundView", loader), recoil = XposedHelpers.findClass("androidx.appcompat.graphics.drawable.SeslRecoilDrawable", loader);
        for (String field : new String[]{"mBackground", "mCornerRadii", "mClipTopAmount", "mClipBottomAmount"}) XposedHelpers.findField(fill, field);
        XposedHelpers.findField(recoil, "mTintColor");
        Method height = Calls.find(fill, "getActualHeight");
        // One UI's own answer to a finger is part of the card's background. It stays where it is, without a color.
        Calls.hook(fill, "setCustomBackground", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("notification ripple", () -> {
                    Object background = XposedHelpers.getObjectField(param.thisObject, "mBackground");
                    if (background != null) XposedHelpers.setIntField(background, "mTintColor", 0);
                });
            }
        });
        Calls.hook(fill, "drawableHotspotChanged", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("notification ripple", () -> of((View) param.thisObject).spot((Float) param.args[0], (Float) param.args[1]));
            }
        });
        Calls.hook(fill, "drawableStateChanged", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("notification ripple", () -> {
                    View view = (View) param.thisObject;
                    boolean pressed = false;
                    for (int state : view.getDrawableState()) pressed |= state == android.R.attr.state_pressed;
                    // Most cards are never touched.
                    if (!pressed && XposedHelpers.getAdditionalInstanceField(view, PRESS) == null) return;
                    if (of(view).press(pressed)) view.invalidate();
                });
            }
        });
        Calls.hook(fill, "onDraw", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Ripple ripple = (Ripple) XposedHelpers.getAdditionalInstanceField(param.thisObject, PRESS);
                if (ripple == null) return;
                Entry.guard("notification ripple", () -> {
                    View view = (View) param.thisObject;
                    Drawable background = (Drawable) XposedHelpers.getObjectField(view, "mBackground");
                    int above = Math.max(0, XposedHelpers.getIntField(view, "mClipTopAmount")), end = (Integer) height.invoke(view) - Math.max(0, XposedHelpers.getIntField(view, "mClipBottomAmount"));
                    if (background == null || above >= end) return;
                    Canvas canvas = (Canvas) param.args[0];
                    int saved = canvas.save();
                    canvas.clipRect(0, above, view.getWidth(), end);
                    boolean more = ripple.draw(canvas, background.getBounds(), (float[]) XposedHelpers.getObjectField(view, "mCornerRadii"), ink(view.getResources()));
                    canvas.restoreToCount(saved);
                    if (more) view.postInvalidateOnAnimation();
                });
            }
        });
    }

    private static Ripple of(View view) {
        Ripple ripple = (Ripple) XposedHelpers.getAdditionalInstanceField(view, PRESS);
        if (ripple == null) XposedHelpers.setAdditionalInstanceField(view, PRESS, ripple = new Ripple());
        return ripple;
    }

    private static int ink(Resources res) {
        boolean night = Palette.isNight(res);
        return Palette.blend(Palette.color(res, Role.ON_SURFACE, night), Palette.color(res, Role.PRIMARY, night), 0.6f);
    }

    // ---- the settings behind the card

    private static void settings(ClassLoader loader) throws ReflectiveOperationException {
        row = XposedHelpers.findClass(ROW + "ExpandableNotificationRow", loader);
        panel = XposedHelpers.findClass(ROW + "NotificationGuts", loader);
        pinned = Calls.find(row, "isPinned");
        XposedHelpers.findField(row, "mGuts");
        XposedHelpers.findField(row, "mRoundableState");
        XposedHelpers.findField(panel, "mGutsContent");
        // The step that opens it makes this animation and starts it.
        Calls.hook(ViewAnimationUtils.class, "createCircularReveal", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (!panel.isInstance(param.args[0]) || param.getResult() == null) return;
                Entry.guard("holding a notification", () -> param.setResult(open((ViewGroup) param.args[0], (Animator) param.getResult())));
            }
        });
        ShadeHooks.unInline(XposedHelpers.findClass(ROW + "NotificationGutsManager$$ExternalSyntheticLambda1", loader), "run");
        // The panel fades to the card below it, which has words in the same places. So its own have to go first.
        Calls.hook(panel, "animateClose", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("holding a notification", () -> {
                    View inside = inside((ViewGroup) param.thisObject);
                    if (inside != null && inside.isAttachedToWindow()) inside.animate().alpha(0).setStartDelay(0).setDuration(80).start();
                });
            }
        });
        Calls.hook(row, "applyRoundnessAndInvalidate", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("holding a notification", () -> {
                    View guts = (View) XposedHelpers.getObjectField(param.thisObject, "mGuts");
                    if (guts != null && guts.getVisibility() == View.VISIBLE) corners((View) param.thisObject, content((ViewGroup) guts));
                });
            }
        });
    }

    /** One UI has a few of these: settings, snoozing, conversations. */
    private static ViewGroup content(ViewGroup guts) {
        Object content = XposedHelpers.getObjectField(guts, "mGutsContent");
        Object view = content == null ? null : XposedHelpers.callMethod(content, "getContentView");
        return view instanceof ViewGroup ? (ViewGroup) view : null;
    }

    private static View inside(ViewGroup guts) {
        ViewGroup content = content(guts);
        return content == null || content.getChildCount() == 0 ? null : content.getChildAt(0);
    }

    private static void corners(View card, ViewGroup content) {
        Drawable shape = content == null ? null : content.getBackground();
        if (!(shape instanceof GradientDrawable)) return;
        Object state = XposedHelpers.getObjectField(card, "mRoundableState");
        float full = XposedHelpers.getFloatField(state, "maxRadius");
        float a = full * XposedHelpers.getFloatField(state, "topRoundness"), b = full * XposedHelpers.getFloatField(state, "bottomRoundness");
        ((GradientDrawable) shape.mutate()).setCornerRadii(new float[]{a, a, a, a, b, b, b, b});
    }

    /** Runs right before it's shown. */
    private static Animator open(ViewGroup guts, Animator reveal) throws ReflectiveOperationException {
        ViewGroup content = content(guts);
        View inside = inside(guts);
        if (inside == null || !row.isInstance(guts.getParent())) return reveal;
        View card = (View) guts.getParent();
        Resources res = guts.getResources();
        boolean night = Palette.isNight(res);
        int color = (Boolean) pinned.invoke(card) ? Overrides.card(res, night, 1) : 0xFF000000 | (night ? Overrides.dark(res, 0xff) : Overrides.light(res, 0xff));
        if (content.getBackground() instanceof GradientDrawable) {
            corners(card, content);
            content.setBackgroundTintList(ColorStateList.valueOf(color));
        }
        String owner = res.getResourcePackageName(guts.getId());
        ImageView off = find(content, "notification_guts_toggle_off", owner), more = find(content, "notification_guts_toggle_settings", owner);
        dress(off, Palette.color(res, Role.ERROR, night));
        dress(more, Palette.color(res, Role.PRIMARY, night));
        if (!told) Entry.log("notification settings open in the card's own shape and color #" + Integer.toHexString(color));
        told = true;

        inside.animate().cancel();
        inside.setAlpha(1);
        reveal.setDuration(REVEAL);
        reveal.setInterpolator(OPEN);
        if (XposedHelpers.getBooleanField(card, "mIsSummaryWithChildren")) under(card, Ripple.held(color, ink(res)), reveal);
        Opening all = new Opening().with(reveal);
        View icon = find(content, "notification_guts_icon", owner), name = find(content, "notification_guts_name_container", owner);
        float dp = res.getDisplayMetrics().density;
        if (icon == null || name == null) {
            all.with(move(inside, View.ALPHA, 0, 1, 60, 220, SOFT));
        } else {
            all.with(move(icon, View.SCALE_X, 0.7f, 1, 60, 300, SPRING)).with(move(icon, View.SCALE_Y, 0.7f, 1, 60, 300, SPRING));
            all.with(move(name, View.ALPHA, 0, 1, 80, 200, SOFT)).with(move(name, View.TRANSLATION_X, (guts.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -16 : 16) * dp, 0, 80, 340, SOFT));
            int delay = 100;
            for (View button : new View[]{off, more}) {
                if (button == null || button.getVisibility() != View.VISIBLE) continue;
                all.with(move(button, View.SCALE_X, 0.4f, 1, delay, 340, SPRING)).with(move(button, View.SCALE_Y, 0.4f, 1, delay, 340, SPRING));
                delay += 50;
            }
        }
        return all;
    }

    /**
     * What you see of a closed group is its first card, and One UI takes that away the moment the panel starts to open.
     * Until the panel covers everything, the group stands in for it.
     */
    private static void under(View card, int color, Animator until) {
        Object state = XposedHelpers.getObjectField(card, "mRoundableState");
        float full = XposedHelpers.getFloatField(state, "maxRadius");
        float a = full * XposedHelpers.getFloatField(state, "topRoundness"), b = full * XposedHelpers.getFloatField(state, "bottomRoundness");
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadii(new float[]{a, a, a, a, b, b, b, b});
        int over = Math.max(0, card.getHeight() - XposedHelpers.getIntField(card, "mActualHeight"));
        Drawable before = card.getBackground(), stand = new InsetDrawable(shape, 0, 0, 0, over);
        card.setBackground(stand);
        until.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator done) { if (card.getBackground() == stand) card.setBackground(before); }
        });
    }

    /** The same places and symbols, on a circle in the symbol's own color. */
    private static void dress(ImageView button, int ink) {
        if (button == null) return;
        button.setImageTintList(ColorStateList.valueOf(ink));
        // How strong the circle is comes from its own color, in Overrides.
        button.setBackgroundTintList(ColorStateList.valueOf(ink));
    }

    @SuppressWarnings("unchecked")
    private static <T extends View> T find(View in, String name, String owner) {
        int id = Ids.of(in.getResources(), "id", name, owner);
        return id == 0 ? null : (T) in.findViewById(id);
    }

    private static Animator move(View view, android.util.Property<View, Float> what, float from, float to, long after, long time, TimeInterpolator how) {
        what.set(view, from);
        ObjectAnimator a = ObjectAnimator.ofFloat(view, what, from, to);
        a.setStartDelay(after);
        a.setDuration(time);
        a.setInterpolator(how);
        // However it ends, nothing stays halfway.
        a.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator done) { what.set(view, to); }
        });
        return a;
    }

    /** One UI sets a time and a curve for what it gets back, and waits for its end. Every part of this has its own. */
    private static final class Opening extends ValueAnimator {
        private final List<Animator> parts = new ArrayList<>();
        private long longest;

        Opening with(Animator part) {
            parts.add(part);
            longest = Math.max(longest, part.getStartDelay() + part.getDuration());
            return this;
        }

        @Override public ValueAnimator setDuration(long duration) { return this; }

        @Override public void setInterpolator(TimeInterpolator how) {}

        @Override public void start() {
            setFloatValues(0, 1);
            super.setDuration(longest);
            super.start();
            for (Animator part : parts) part.start();
        }

        @Override public void cancel() {
            for (Animator part : parts) part.cancel();
            super.cancel();
        }

        @Override public void end() {
            for (Animator part : parts) part.end();
            super.end();
        }
    }
}
