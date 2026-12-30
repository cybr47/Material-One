package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import com.quinnobc.materialone.core.Palette;

/**
 * Pixel's slider: a thick track cut in two by a tall handle. A bar with a fixed icon at the start of the filled part never lets that
 * part get shorter than the icon needs. A "free" one has its icon elsewhere, or one that moves, and its handle goes all the way. The
 * brightness bar is one of those: its {@link Sun} is at the other end.
 */
public final class BigSlider {
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path PATH = new Path();
    private static final float GAP = 6, HANDLE = 4, ICON = 14;

    private BigSlider() {}

    /** The end of the filled part to the start of the empty one, in dp. */
    public static final float BETWEEN = 2 * GAP + HANDLE;

    /** Too short for a handle, so it's drawn as one square. */
    public static boolean square(float length, float thickness) { return length < thickness * 1.4f; }

    /** Where the filled part ends, measured from the start of the bar. */
    public static float filled(float length, float thickness, float fraction, float dp, boolean free) {
        return handle(length, thickness, fraction, dp, free) - (HANDLE / 2 + GAP) * dp;
    }

    private static float handle(float length, float thickness, float fraction, float dp, boolean free) {
        float min = free ? HANDLE / 2 * dp : thickness / 2 + (ICON + GAP + HANDLE / 2) * dp, max = length - HANDLE / 2 * dp;
        // The whole range shares the space past the icon, so every level still looks different.
        return Math.min(min, max) + Math.max(0, max - min) * Math.max(0, Math.min(1, fraction));
    }

    /**
     * UI thread only. {@code reversed} is for right-to-left. Vertical bars fill from the bottom. {@code free} is for a bar whose icon makes
     * room for the handle.
     */
    public static void draw(Canvas canvas, float width, float height, float fraction, boolean vertical, boolean reversed,
            int fill, int track, int handle, float dp, boolean free) {
        draw(canvas, width, height, fraction, vertical, reversed, fill, track, handle, dp, 0, free);
    }

    private static final Sun.Bar BAR = new Sun.Bar();

    /** The brightness bar. {@code keep} is taken at the far end by something else. */
    public static void brightness(Canvas canvas, float width, float height, float fraction, boolean vertical, boolean reversed,
            int fill, int track, int handle, int onFill, int onTrack, float dp, Sun sun, float keep) {
        draw(canvas, width, height, fraction, vertical, reversed, fill, track, handle, dp, 0, true);
        BAR.width = width;
        BAR.height = height;
        BAR.vertical = vertical;
        BAR.reversed = reversed && !vertical;
        BAR.onFill = onFill;
        BAR.onTrack = onTrack;
        float length = vertical ? height : width, thickness = vertical ? width : height;
        if (square(length, thickness)) {
            if (keep == 0) Sun.middle(canvas, BAR, fraction);
            return;
        }
        float x = handle(length, thickness, fraction, dp, true), away = (HANDLE / 2 + GAP) * dp;
        sun.draw(canvas, BAR, body(thickness), x - away, x + away, length - keep, fraction);
    }

    /** Google's 40dp track in a 52dp handle. */
    private static float body(float thickness) { return thickness * 40 / 52; }

    /** {@code held} goes from 0 to 1 as a finger lands on it: the handle gets thinner, like Google's. */
    static void draw(Canvas canvas, float width, float height, float fraction, boolean vertical, boolean reversed,
            int fill, int track, int handle, float dp, float held, boolean free) {
        int save = canvas.save();
        float length = vertical ? height : width, thickness = vertical ? width : height;
        if (vertical) {
            canvas.translate(0, height);
            canvas.rotate(-90);
        } else if (reversed) {
            canvas.scale(-1, 1, width / 2, 0);
        }
        if (square(length, thickness)) {
            square(canvas, length, thickness, Math.max(0, Math.min(1, fraction)), fill);
            canvas.restoreToCount(save);
            return;
        }
        float body = body(thickness), top = (thickness - body) / 2;
        float outer = Math.min(12 * dp * Math.max(1, body / (40 * dp)), body / 2), inner = 2 * dp;
        float x = handle(length, thickness, fraction, dp, free), half = HANDLE / 2 * dp;
        bar(canvas, 0, x - half - GAP * dp, top, top + body, outer, inner, fill);
        // Both ends shrink until nothing is left. Leaving one out as soon as it's shorter than its corners looks like it broke.
        bar(canvas, x + half + GAP * dp, length, top, top + body, inner, outer, track);
        PAINT.setColor(handle);
        half *= 1 - held / 2;
        canvas.drawRoundRect(x - half, 0, x + half, thickness, half, half, PAINT);
        canvas.restoreToCount(save);
    }

    /**
     * Shrunk to one square there's no room for a handle past the icon: every level would look nearly full. So
     * the level runs across the whole square, over a paler tone the dark icon can still be read on.
     */
    private static void square(Canvas canvas, float length, float thickness, float fraction, int fill) {
        float r = Math.min(length, thickness) * TileShape.ON;
        PATH.rewind();
        PATH.addRoundRect(0, 0, length, thickness, r, r, Path.Direction.CW);
        PAINT.setColor(Palette.alpha(fill, 0.5f));
        canvas.drawPath(PATH, PAINT);
        canvas.clipPath(PATH);
        PAINT.setColor(fill);
        canvas.drawRect(0, 0, length * fraction, thickness, PAINT);
    }

    private static void bar(Canvas canvas, float l, float r, float t, float b, float start, float end, int color) {
        float size = r - l;
        if (size <= 0) return;
        // The corners by the handle are the small ones. The others get what's left.
        float small = Math.min(Math.min(start, end), size / 2), big = Math.min(Math.max(start, end), size - small);
        float s = start < end ? small : big, e = start < end ? big : small;
        PATH.rewind();
        PATH.addRoundRect(l, t, r, b, new float[]{s, s, e, e, e, e, s, s}, Path.Direction.CW);
        PAINT.setColor(color);
        canvas.drawPath(PATH, PAINT);
    }
}
