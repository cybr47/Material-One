package com.quinnobc.materialone.hook;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import java.util.ArrayList;
import java.util.List;

/** Unlocking to the home screen: the dock appears first, then each row above it. */
final class HomeReveal {
    /** From the first row to the last, and how long one takes. Together what a Pixel needs. */
    private static final long SPREAD = 180, FADE = 150;
    /** Anything flatter than this part of the screen is a row's worth; taller things are looked into. */
    private static final float FLAT = 0.34f;

    private static ValueAnimator now;

    private HomeReveal() {}

    static int play(View home, long delay) {
        if (now != null) now.end();
        HomeDepth.drop();
        List<View> parts = new ArrayList<>();
        collect(home, home.getHeight(), 0, parts);
        if (parts.isEmpty()) return 0;
        float[] starts = new float[parts.size()];
        int[] at = new int[2];
        home.getLocationInWindow(at);
        int top = at[1];
        for (int i = 0; i < starts.length; i++) {
            View part = parts.get(i);
            part.getLocationInWindow(at);
            float middle = (at[1] - top + part.getHeight() / 2f) / Math.max(1, home.getHeight());
            starts[i] = (1 - Math.max(0, Math.min(1, middle))) * SPREAD;
            part.setTransitionAlpha(0);
        }
        ValueAnimator show = ValueAnimator.ofFloat(0, SPREAD + FADE).setDuration(SPREAD + FADE);
        show.setInterpolator(new LinearInterpolator());
        show.setStartDelay(delay);
        show.addUpdateListener(a -> {
            float time = (Float) a.getAnimatedValue();
            for (int i = 0; i < starts.length; i++) parts.get(i).setTransitionAlpha(Math.max(0, Math.min(1, (time - starts[i]) / FADE)));
        });
        show.addListener(new AnimatorListenerAdapter() {
            // Also after a cancel.
            @Override public void onAnimationEnd(Animator done) {
                for (View part : parts) part.setTransitionAlpha(1);
                if (now == done) now = null;
            }
        });
        now = show;
        show.start();
        return parts.size();
    }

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
