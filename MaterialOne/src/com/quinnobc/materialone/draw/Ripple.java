package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;

import com.quinnobc.materialone.core.Palette;

/** Material's answer to a finger: a light tint on the whole card, and a soft circle that keeps growing from the finger while it's held. */
public final class Ripple {
    private static final float TINT = 0.04f, CIRCLE = 0.11f;
    /** As long as it takes until holding counts as a long press, so something moves all the way there. */
    private static final long GROW = 520, IN = 90, OUT = 260;

    /** What a card looks like once the circle has covered it. */
    public static int held(int card, int ink) { return Palette.blend(card, ink, 1 - (1 - TINT) * (1 - CIRCLE)); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private final Matrix place = new Matrix();
    private RadialGradient circle;
    private int inked;
    private float x = Float.NaN, y;
    private long from = -1, left = -1;

    /** Where the finger is. Comes just before the press. */
    public void spot(float x, float y) {
        if (from >= 0 && left < 0) return;
        this.x = x;
        this.y = y;
    }

    /** @return whether that's news */
    public boolean press(boolean on) {
        if (on == (from >= 0 && left < 0)) return false;
        long now = SystemClock.uptimeMillis();
        if (on) {
            from = now;
            left = -1;
        } else {
            left = now;
        }
        return true;
    }

    /**
     * @param radii eight of them, like a GradientDrawable's
     * @return whether there's more to come
     */
    public boolean draw(Canvas canvas, Rect bounds, float[] radii, int ink) {
        if (from < 0 || bounds.isEmpty()) return false;
        long now = SystemClock.uptimeMillis();
        float out = left < 0 ? 0 : Math.min(1, (now - left) / (float) OUT);
        if (out >= 1) {
            from = left = -1;
            x = Float.NaN;
            return false;
        }
        float in = Math.min(1, (now - from) / (float) IN), grown = Math.min(1, (now - from) / (float) GROW);
        // A bit quicker at first. Once it's let go, the rest of the way goes by much faster.
        grown = grown * (1.5f - 0.5f * grown);
        grown += (1 - grown) * out;
        float cx = Float.isNaN(x) ? bounds.exactCenterX() : x, cy = Float.isNaN(x) ? bounds.exactCenterY() : y;
        float far = (float) Math.hypot(Math.max(cx - bounds.left, bounds.right - cx), Math.max(cy - bounds.top, bounds.bottom - cy));
        shape.rewind();
        shape.addRoundRect(new RectF(bounds), radii, Path.Direction.CW);
        paint.setShader(null);
        paint.setColor(Palette.alpha(0xFF000000 | ink, TINT * in * (1 - out)));
        canvas.drawPath(shape, paint);
        if (circle == null || ink != inked) {
            int full = 0xFF000000 | ink, none = ink & 0xFFFFFF;
            circle = new RadialGradient(0, 0, 1, new int[]{full, full, none}, new float[]{0, 0.8f, 1}, Shader.TileMode.CLAMP);
            inked = ink;
        }
        // The soft edge has to be past the last corner, too.
        float size = far * (0.12f + 1.13f * grown);
        place.setScale(size, size);
        place.postTranslate(cx, cy);
        circle.setLocalMatrix(place);
        paint.setShader(circle);
        paint.setColor(0xFF000000);
        paint.setAlpha(Math.round(255 * CIRCLE * in * (1 - out)));
        canvas.drawPath(shape, paint);
        paint.setShader(null);
        return left >= 0 || grown < 1 || in < 1;
    }
}
