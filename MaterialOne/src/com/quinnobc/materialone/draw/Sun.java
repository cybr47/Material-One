package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.Paint;

import com.quinnobc.materialone.core.Palette;

/**
 * One UI's sun on the brightness bar: a disc with eight rays that get longer and thicker with the level. The numbers are those of its
 * animation, brightness_icon_85. It's at the start of the bar while the filled part has room for it, and below that just past the handle.
 */
final class Sun {
    /** The animation's box, and how big One UI shows that, in dp. */
    private static final float BOX = 160, SIZE = 32;
    private static final float DISC = 23, INNER = 37.5f, RAY = 8, THIN = 6, THICK = 8, SHRUNK = 0.9f;
    /** One UI draws the icon on the volume bar at this strength. */
    private static final float INK = 0.85f;

    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    static {
        PAINT.setStrokeCap(Paint.Cap.ROUND);
    }

    private Sun() {}

    /** {@code filled} is where the filled part ends, and {@code side} how far from the start of the bar the sun is. */
    static void draw(Canvas canvas, float width, float height, boolean vertical, boolean reversed, float filled, float side, float fraction, int onFill, int onTrack, float dp) {
        float length = vertical ? height : width, size = SIZE * dp;
        boolean inside = filled >= side + size;
        float along = (inside ? side : Math.max(side, Math.min(filled + BigSlider.BETWEEN * dp, length - size))) + size / 2;
        put(canvas, vertical ? width / 2 : reversed ? width - along : along, vertical ? height - along : height / 2, size, fraction, inside ? onFill : onTrack);
    }

    /** In the middle of a bar that's shrunk to one square. */
    static void middle(Canvas canvas, float width, float height, float fraction, int ink, float dp) { put(canvas, width / 2, height / 2, SIZE * dp, fraction, ink); }

    private static void put(Canvas canvas, float x, float y, float size, float fraction, int color) {
        float level = Math.max(0, Math.min(1, fraction)), grown = level * level * (3 - 2 * level);
        int save = canvas.save();
        canvas.translate(x, y);
        canvas.scale(size / BOX, size / BOX);
        PAINT.setColor(Palette.alpha(color, INK));
        canvas.drawCircle(0, 0, DISC, PAINT);
        canvas.scale(SHRUNK + (1 - SHRUNK) * grown, SHRUNK + (1 - SHRUNK) * grown);
        PAINT.setStrokeWidth(THIN + (THICK - THIN) * grown);
        for (int i = 0; i < 8; i++) {
            // A line without any length isn't drawn, not even its round ends.
            canvas.drawLine(INNER, 0, INNER + RAY * Math.max(0.01f, grown), 0, PAINT);
            canvas.rotate(45);
        }
        canvas.restoreToCount(save);
    }
}
