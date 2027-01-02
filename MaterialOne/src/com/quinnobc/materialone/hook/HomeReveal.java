package com.quinnobc.materialone.hook;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import java.util.ArrayList;
import java.util.List;

/**
 * Unlocking to the home screen: everything fades in together, out of focus for the first moment, and grows the last bit to its place.
 *
 * The numbers are from a Pixel, recorded at 120 frames a second.
 */
final class HomeReveal {
    /** In milliseconds: until everything is all there, until it's in focus, and until it has settled. */
    private static final long FADE = 440, SHARP = 140, ALL = 620;
    private static final float BLUR_DP = 16;
    /** How much smaller it starts, and how quickly a spring without any bounce takes that away. */
    private static final float SMALLER = 0.124f, PACE = 11.7f;
    /** Anything flatter than this part of the screen fades by itself; taller things are looked into. Fading the whole screen at once would cost a lot more. */
    private static final float FLAT = 0.34f;

    private static ValueAnimator now;

    private HomeReveal() {}

    static int play(View home, long delay) {
        end();
        HomeDepth.drop();
        List<View> parts = new ArrayList<>();
        collect(home, home.getHeight(), 0, parts);
        if (parts.isEmpty()) return 0;
        for (View part : parts) part.setTransitionAlpha(0);
        ValueAnimator show = ValueAnimator.ofFloat(0, ALL).setDuration(ALL);
        show.setInterpolator(new LinearInterpolator());
        show.setStartDelay(delay);
        Matrix size = new Matrix();
        int[] blurred = {0};
        float most = BLUR_DP * home.getResources().getDisplayMetrics().density;
        show.addUpdateListener(a -> Entry.guardOnce("unlocking to home", () -> {
            float time = (Float) a.getAnimatedValue(), seen = Math.min(1, time / FADE), scale = scale(time);
            for (View part : parts) part.setTransitionAlpha(seen);
            size.setScale(scale, scale, home.getWidth() / 2f, home.getHeight() / 2f);
            home.setAnimationMatrix(size);
            int radius = Math.round(most * Math.max(0, 1 - time / SHARP));
            if (radius == blurred[0]) return;
            blurred[0] = radius;
            home.setRenderEffect(radius == 0 ? null : RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL));
        }));
        show.addListener(new AnimatorListenerAdapter() {
            // Also after a cancel.
            @Override public void onAnimationEnd(Animator done) {
                for (View part : parts) part.setTransitionAlpha(1);
                home.setAnimationMatrix(null);
                home.setRenderEffect(null);
                if (now == done) now = null;
            }
        });
        now = show;
        show.start();
        return parts.size();
    }

    static float scale(float time) {
        float way = PACE * time / 1000;
        return 1 - SMALLER * (1 + way) * (float) Math.exp(-way);
    }

    /** Something else is about to move the home screen. */
    static void end() { if (now != null) now.end(); }

    private static void collect(View view, int screen, int depth, List<View> into) {
        if (view.getVisibility() != View.VISIBLE || view.getWidth() == 0 || view.getHeight() == 0 || !view.getGlobalVisibleRect(new Rect())) return;
        if (!(view instanceof ViewGroup) || depth > 0 && view.getHeight() <= FLAT * screen || depth > 14) {
            into.add(view);
            return;
        }
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), screen, depth + 1, into);
    }
}
