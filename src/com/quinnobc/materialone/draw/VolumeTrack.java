package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.view.View;

/**
 * One volume slider's drawing. Its icon sits at the far end, on whichever part is there, so the handle has the whole length. One UI's bar is a horizontal one turned on its side, so this draws left to right. The
 * view itself is a square as tall as the bar is long, with the bar running through its middle.
 */
public final class VolumeTrack {
    /** Google's handle, in dp. */
    public static final int THICKNESS = 52, HANDLE = 16;

    private final View bar;
    private final float dp;
    private final Motion held = new Motion(0, 800, 0.8f);

    public VolumeTrack(View bar) {
        this.bar = bar;
        this.dp = bar.getResources().getDisplayMetrics().density;
    }

    public void hold(boolean down) {
        held.to(down ? 1 : 0);
        bar.invalidate();
    }

    /** How far the filled part reaches from the start. The handle and its gaps take the next {@link #HANDLE} dp. */
    public float filled(float fraction) { return BigSlider.filled(bar.getWidth(), THICKNESS * dp, fraction, dp, true); }

    public void draw(Canvas canvas, float fraction, int fill, int track) {
        boolean more = held.step();
        float down = (bar.getHeight() - THICKNESS * dp) / 2;
        canvas.translate(0, down);
        BigSlider.draw(canvas, bar.getWidth(), THICKNESS * dp, fraction, false, false, fill, track, fill, dp, Math.max(0, Math.min(1, held.value())), true);
        canvas.translate(0, -down);
        if (more) bar.postInvalidateOnAnimation();
    }
}
