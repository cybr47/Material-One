package com.quinnobc.materialone.hook;

import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewTreeObserver;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

import de.robv.android.xposed.XposedHelpers;

/**
 * Samsung's live blur behind one view, set up the way SystemUI does it for quick settings and notifications. The numbers are One UI's own
 * for the open panel: a radius of 250, and what's behind it pulled a little towards the middle.
 *
 * The blur is made by the part of Android that puts the windows together. It follows the view around, but knows nothing of it fading out
 * or being inside something that does. So before each frame it's told.
 */
final class Glass {
    private static final int RADIUS = 250;

    private static Constructor<?> of;
    private static Method put, radius, corner, adjust, build;
    private static boolean missing;

    private Glass() {}

    private static boolean ready() {
        if (put != null || missing) return !missing;
        try {
            Class<?> info = Class.forName("android.view.SemBlurInfo"), builder = Class.forName("android.view.SemBlurInfo$Builder");
            of = builder.getConstructor(int.class);
            radius = builder.getMethod("setRadius", int.class);
            corner = builder.getMethod("setBackgroundCornerRadius", float.class);
            build = builder.getMethod("build");
            try {
                adjust = builder.getMethod("setBGColorAdjustment", float.class, float.class, float.class);
            } catch (NoSuchMethodException e) {
                adjust = null;
            }
            put = View.class.getMethod("semSetBlurInfo", info);
        } catch (ReflectiveOperationException | LinkageError e) {
            missing = true;
            Entry.log("no live blur here: " + e);
        }
        return !missing;
    }

    /** False where there's none. The blur takes the place of the view's background and is as big as the view. */
    static boolean behind(View view, float round, boolean night) {
        if (!ready()) return false;
        try {
            Object builder = of.newInstance(0);
            radius.invoke(builder, RADIUS);
            corner.invoke(builder, round);
            if (adjust != null) adjust.invoke(builder, 0.1f, 0.18f, night ? 0.75f : 0.85f);
            put.invoke(view, build.invoke(builder));
            follow(view);
            return true;
        } catch (ReflectiveOperationException e) {
            missing = true;
            Entry.log("live blur failed: " + e);
            return false;
        }
    }

    private static final String FADE = "materialone_fade";

    private static void follow(View view) {
        if (XposedHelpers.getAdditionalInstanceField(view, FADE) != null) return;
        Fade fade = new Fade(view);
        XposedHelpers.setAdditionalInstanceField(view, FADE, fade);
        view.addOnAttachStateChangeListener(fade);
        if (view.isAttachedToWindow()) fade.onViewAttachedToWindow(view);
    }

    private static final class Fade implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
        private final View view;
        private ViewTreeObserver at;
        private Drawable told;
        private int alpha;

        Fade(View view) { this.view = view; }

        @Override public boolean onPreDraw() {
            Drawable blur = view.getBackground();
            if (blur == null || !blur.getClass().getSimpleName().equals("BackgroundBlurDrawable")) return true;
            float seen = 1;
            for (Object each = view; each instanceof View; each = ((View) each).getParent()) seen *= ((View) each).getAlpha() * ((View) each).getTransitionAlpha();
            int now = Math.round(255 * Math.max(0, Math.min(1, seen)));
            if (blur == told && now == alpha) return true;
            told = blur;
            alpha = now;
            blur.setAlpha(now);
            return true;
        }

        @Override public void onViewAttachedToWindow(View v) {
            leave();
            at = v.getViewTreeObserver();
            at.addOnPreDrawListener(this);
        }

        @Override public void onViewDetachedFromWindow(View v) { leave(); }

        private void leave() {
            if (at != null && at.isAlive()) at.removeOnPreDrawListener(this);
            at = null;
        }
    }

    static void clear(View view) {
        Fade fade = (Fade) XposedHelpers.getAdditionalInstanceField(view, FADE);
        if (fade != null) {
            fade.leave();
            view.removeOnAttachStateChangeListener(fade);
            XposedHelpers.setAdditionalInstanceField(view, FADE, null);
        }
        if (put == null) return;
        try {
            put.invoke(view, (Object) null);
        } catch (ReflectiveOperationException e) {
            Entry.log("live blur stays: " + e);
        }
    }
}
