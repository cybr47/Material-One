package com.quinnobc.materialone.hook;

import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Matrix;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * How far back the home screen is: 0 when you're on it, 1 while it's behind an app. An app that opens leaves it where it is
 * and it goes out of focus; when the app closes it comes back into focus and grows the last bit to full size.
 *
 * In between it stays out of focus, although nobody sees it: on the way back home is on screen for a moment before One UI's
 * animation begins, and that moment would be sharp.
 *
 * All of it is drawn over the view One UI already has there, never set on it: no size, place or transparency of One UI's own
 * is touched, so there's nothing to put back except this. The wallpaper's blur is on an empty view of its own, underneath.
 */
final class HomeDepth {
    /** Measured in recordings of a Pixel: icons go soft but you can still tell them apart. */
    private static final float BLUR_DP = 9;
    /** Google's own numbers for the way back. */
    private static final float SMALL = 0.85f;
    private static final long AWAY = 250, BACK = 300, GROW = 1000;
    private static final TimeInterpolator OUT = new PathInterpolator(0f, 0.6f, 0.4f, 1f), IN = new PathInterpolator(0.2f, 0f, 0.2f, 1f),
            GROWING = new PathInterpolator(0.2f, 1f, 0.22f, 1f);
    /** If One UI never says an animation is over, home must not stay blurred. */
    private static final long TOO_LONG = 2500;
    /** After this long home should be out of sight, or on its way back. If not, nothing was in front of it to begin with. */
    private static final long SEEN = 400, ALONE = 200;
    private static final String PLATE = "materialone:blur";
    private static final Handler clock = new Handler(Looper.getMainLooper());

    private static HomeDepth now;
    /** Samsung's way to blur what's behind a window, here the wallpaper. */
    private static Method blurBehind;
    private static Constructor<?> blurOf;
    private static boolean noBehind, told;

    private final View home;
    private final boolean wallpaper;
    private final Matrix size = new Matrix();
    private final Runnable late = () -> Entry.guardOnce("home screen blur", this::clear), check = () -> Entry.guardOnce("home screen blur", this::check);
    private ValueAnimator focus, growth;
    private float depth, scale = 1;
    private int drawn = -1, behind = -1;
    private boolean away;
    /** An app is in front; home has been out of sight since; it's on screen again. */
    private boolean waiting, hidden, shown;
    private Application app;
    private long since;
    private View plate;

    private HomeDepth(View home, boolean wallpaper) {
        this.home = home;
        this.wallpaper = wallpaper;
    }

    /** Called on every frame One UI has for this; only a change of direction does anything. */
    static void go(View home, boolean opens, boolean wallpaper) {
        HomeDepth last = now;
        if (last != null && last.home == home && last.wallpaper == wallpaper) {
            // One UI may still have a frame or two of an app that has opened already.
            if (last.waiting && opens && !last.shown) return;
            if (last.waiting && opens) last.scale = 1;
            if (last.waiting || last.away != opens) last.turn(opens);
            return;
        }
        if (last != null) last.clear();
        HomeReveal.end();
        now = new HomeDepth(home, wallpaper);
        // An app that closes was in front, so home starts out all the way back.
        now.depth = opens ? 0 : 1;
        if (!opens && wallpaper) now.scale = SMALL;
        now.draw();
        now.turn(opens);
    }

    /** One UI is done. An app that opened covers everything by now; one that closed may still have a little to go. */
    static void done() { if (now != null && now.away && !now.waiting) now.stay(); }

    /** Home comes in some other way. */
    static void drop() { if (now != null) now.clear(); }

    private void stay() {
        // Home sits in the window itself, next to the screen's own content, and doesn't know which screen it's on.
        Context in = home.getContext().getApplicationContext();
        if (!(in instanceof Application)) {
            clear();
            return;
        }
        clock.removeCallbacks(late);
        still();
        waiting = true;
        hidden = shown = false;
        depth = 1;
        draw();
        app = (Application) in;
        app.registerActivityLifecycleCallbacks(watch);
        clock.postDelayed(check, SEEN);
    }

    private final Application.ActivityLifecycleCallbacks watch = new Application.ActivityLifecycleCallbacks() {
        @Override public void onActivityStopped(Activity gone) { on(gone, HomeDepth.this::hide); }
        @Override public void onActivityStarted(Activity back) { on(back, HomeDepth.this::show); }
        @Override public void onActivityDestroyed(Activity gone) { on(gone, HomeDepth.this::clear); }
        @Override public void onActivityCreated(Activity a, Bundle b) {}
        @Override public void onActivityResumed(Activity a) {}
        @Override public void onActivityPaused(Activity a) {}
        @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    };

    private void on(Activity screen, Runnable then) {
        Entry.guardOnce("home screen blur", () -> {
            if (screen.getWindow() == null || screen.getWindow().peekDecorView() != home.getRootView()) return;
            // The recent apps have a screen of their own, and that comes back in its own way.
            if (screen.getClass().getSimpleName().contains("Recents")) clear();
            else then.run();
        });
    }

    /** Nobody is looking, so it can be put where the way back starts. That may be home, also when the app was opened from the drawer. */
    private void hide() {
        if (!waiting) return;
        hidden = true;
        shown = false;
        clock.removeCallbacks(check);
        if (wallpaper) scale = SMALL;
        draw();
        behind(drawn);
    }

    private void show() {
        if (!waiting || !hidden) return;
        shown = true;
        since = SystemClock.uptimeMillis();
        // The window is a new one by now, and only gets its blur when that changes.
        depth = 0.95f;
        draw();
        behind(drawn);
        clock.removeCallbacks(check);
        clock.postDelayed(check, ALONE);
    }

    /** Still waiting for an animation, and it's not coming. */
    private void check() {
        if (!waiting) return;
        if (!hidden && home.getWindowVisibility() != View.VISIBLE) hide();
        else turn(false);
    }

    private void leave() {
        waiting = false;
        clock.removeCallbacks(check);
        if (app != null) app.unregisterActivityLifecycleCallbacks(watch);
        app = null;
        if (!wallpaper && behind > 0) behind(0);
    }

    private void still() {
        if (focus != null) focus.cancel();
        if (growth != null) growth.cancel();
    }

    private void turn(boolean opens) {
        if (waiting && shown && !opens && !told) {
            told = true;
            Entry.log("home was still blurred when it came back, " + (SystemClock.uptimeMillis() - since) + " ms before it came into focus");
        }
        leave();
        away = opens;
        clock.removeCallbacks(late);
        clock.postDelayed(late, TOO_LONG);
        still();
        focus = ValueAnimator.ofFloat(depth, opens ? 1 : 0).setDuration(opens ? AWAY : BACK);
        focus.setInterpolator(opens ? OUT : IN);
        focus.addUpdateListener(a -> Entry.guardOnce("home screen blur", () -> {
            depth = (Float) a.getAnimatedValue();
            draw();
            finish();
        }));
        focus.start();
        if (opens || scale == 1) return;
        growth = ValueAnimator.ofFloat(scale, 1).setDuration(GROW);
        growth.setInterpolator(GROWING);
        growth.addUpdateListener(a -> Entry.guardOnce("home screen size", () -> {
            scale = (Float) a.getAnimatedValue();
            draw();
            finish();
        }));
        growth.start();
    }

    private void finish() { if (!away && depth == 0 && scale == 1) clear(); }

    private void draw() {
        int radius = Math.round(depth * BLUR_DP * home.getResources().getDisplayMetrics().density);
        if (radius != drawn) {
            home.setRenderEffect(radius == 0 ? null : RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL));
            if (wallpaper) behind(radius);
            drawn = radius;
        }
        if (scale == 1) {
            if (!size.isIdentity()) home.setAnimationMatrix(null);
            size.reset();
            return;
        }
        size.setScale(scale, scale, home.getWidth() / 2f, home.getHeight() / 2f);
        home.setAnimationMatrix(size);
    }

    private void behind(int radius) {
        if (noBehind || radius == behind) return;
        behind = radius;
        try {
            if (blurBehind == null) {
                Class<?> info = Class.forName("android.view.SemBlurInfo"), builder = Class.forName("android.view.SemBlurInfo$Builder");
                blurOf = builder.getConstructor(int.class);
                blurBehind = View.class.getMethod("semSetBlurInfo", info);
            }
            Object info = null;
            if (radius > 0) {
                Object builder = blurOf.newInstance(0);
                builder.getClass().getMethod("setRadius", int.class).invoke(builder, radius);
                info = builder.getClass().getMethod("build").invoke(builder);
            }
            blurBehind.invoke(plate(), info);
        } catch (ReflectiveOperationException | LinkageError e) {
            noBehind = true;
            Entry.log("the wallpaper stays sharp behind apps: " + e);
        }
    }

    /**
     * An empty view under home, as big as the screen. The blur is as big as the view it's set on, and home gets smaller: that
     * left a sharp edge around it.
     */
    private View plate() {
        if (!(home.getParent() instanceof ViewGroup)) return home;
        ViewGroup around = (ViewGroup) home.getParent();
        if (plate != null && plate.getParent() == around) return plate;
        plate = around.findViewWithTag(PLATE);
        if (plate != null && plate.getParent() == around) return plate;
        plate = new View(around.getContext());
        plate.setTag(PLATE);
        plate.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        around.addView(plate, around.indexOfChild(home), new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return plate;
    }

    private void clear() {
        clock.removeCallbacks(late);
        leave();
        still();
        depth = 0;
        scale = 1;
        home.setRenderEffect(null);
        home.setAnimationMatrix(null);
        if (behind > 0) behind(0);
        if (now == this) now = null;
    }
}
