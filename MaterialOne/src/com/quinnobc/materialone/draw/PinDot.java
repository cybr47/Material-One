package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** The shapes a Pixel shows for each digit of a PIN. Which one comes up depends only on its place in the row. */
public final class PinDot {
    /** In an order where neighbours look different. */
    private static final int[] ORDER = {5, 1, 2, 4, 6, 0};
    private static final Path[] SHAPES = new Path[ORDER.length];

    private PinDot() {}

    /** @param size from 0 while it's appearing to 1 */
    public static void draw(Canvas canvas, Paint paint, int place, float x, float y, float radius, float size) {
        int i = place % ORDER.length;
        if (SHAPES[i] == null) SHAPES[i] = Loading.shape(ORDER[i]);
        int save = canvas.save();
        canvas.translate(x, y);
        canvas.rotate(-90 * (1 - size));
        canvas.scale(radius * size, radius * size);
        canvas.drawPath(SHAPES[i], paint);
        canvas.restoreToCount(save);
    }
}
