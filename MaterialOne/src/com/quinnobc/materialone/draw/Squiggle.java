package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Google's media progress bar: a wave up to an upright handle, then a plain line. */
public final class Squiggle {
    private static final float STROKE = 2, GAP = 0, HANDLE = 4, HANDLE_HEIGHT = 16, WAVELENGTH = 20, AMPLITUDE = 1.5f;
    /** Dp a second. */
    private static final float SPEED = 8;

    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path PATH = new Path();

    private Squiggle() {}

    /**
     * @param cy       middle of the line
     * @param fraction how far along, 0 to 1
     * @param motion   1 while playing, 0 while paused, in between while changing
     * @param handle   false when the position can't be moved
     * @param room     how much there is above and below the line
     */
    public static void draw(Canvas canvas, float cy, float width, float fraction, float motion, long millis, int active, int rest, boolean handle, float room, float dp) {
        float stroke = STROKE * dp, cap = stroke / 2, half = HANDLE * dp / 2;
        fraction = Math.max(0, Math.min(1, fraction));
        PAINT.setStyle(Paint.Style.STROKE);
        PAINT.setStrokeCap(Paint.Cap.ROUND);
        PAINT.setStrokeJoin(Paint.Join.ROUND);
        PAINT.setStrokeWidth(stroke);
        float x = half + (width - 2 * half) * fraction;
        float before = handle ? x - half - GAP * dp - cap : x - half - cap, after = handle ? x + half + GAP * dp + cap : x + half + GAP * dp + cap;

        PAINT.setColor(rest);
        if (after <= width - cap) canvas.drawLine(after, cy, width - cap, cy, PAINT);
        PAINT.setColor(active);
        if (before >= cap) wave(canvas, cap, before, cy, AMPLITUDE * dp * Math.max(0, Math.min(1, motion)), millis, dp);
        if (!handle) return;
        PAINT.setStyle(Paint.Style.FILL);
        float tall = Math.min(HANDLE_HEIGHT * dp / 2, room);
        canvas.drawRoundRect(x - half, cy - tall, x + half, cy + tall, half, half, PAINT);
    }

    /** The length isn't known. */
    public static void plain(Canvas canvas, float cy, float width, int rest, float dp) {
        float cap = STROKE * dp / 2;
        PAINT.setStyle(Paint.Style.STROKE);
        PAINT.setStrokeCap(Paint.Cap.ROUND);
        PAINT.setStrokeWidth(2 * cap);
        PAINT.setColor(rest);
        canvas.drawLine(cap, cy, width - cap, cy, PAINT);
    }

    private static void wave(Canvas canvas, float from, float to, float cy, float amplitude, long millis, float dp) {
        if (amplitude < 0.1f * dp) {
            canvas.drawLine(from, cy, to, cy, PAINT);
            return;
        }
        double k = 2 * Math.PI / (WAVELENGTH * dp), shift = 2 * Math.PI * ((millis * SPEED / 1000 / WAVELENGTH) % 1);
        PATH.rewind();
        PATH.moveTo(from, cy + amplitude * (float) Math.sin(from * k + shift));
        for (float x = from + dp; x < to; x += dp) PATH.lineTo(x, cy + amplitude * (float) Math.sin(x * k + shift));
        PATH.lineTo(to, cy + amplitude * (float) Math.sin(to * k + shift));
        canvas.drawPath(PATH, PAINT);
    }
}
