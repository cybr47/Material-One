package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;

/** Expressive slider: thick track, gap, tall handle, stop dot. Stateless; paints into any view. */
public final class Slider {
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path PATH = new Path();

    private Slider() {}

    /** UI thread only. {@code steps} is the number of tick intervals, or 0 for none. */
    public static void draw(Canvas canvas, Resources res, float left, float right, float height,
            float fraction, boolean enabled, boolean pressed, int steps) {
        boolean night = Palette.isNight(res);
        float dp = res.getDisplayMetrics().density;
        float handleHeight = Math.min(44 * dp, height);
        float track = Math.min(16 * dp, height * 0.6f);
        float handleWidth = (pressed ? 2 : 4) * dp;
        float gap = 6 * dp;
        float outer = track / 2, inner = Math.min(2 * dp, outer);
        float cy = height / 2, top = cy - track / 2, bottom = cy + track / 2;
        fraction = Math.max(0, Math.min(1, fraction));
        // Keep the handle inside the track's ends.
        float x = left + 2 * dp + fraction * (right - left - 4 * dp);

        int active = Palette.color(res, Role.PRIMARY, night);
        int inactive = Palette.color(res, Role.SECONDARY_CONTAINER, night);
        int dot = Palette.color(res, Role.ON_SECONDARY_CONTAINER, night);
        int dotOn = Palette.color(res, Role.ON_PRIMARY, night);
        if (!enabled) {
            int ink = Palette.color(res, Role.ON_SURFACE, night);
            active = Palette.alpha(ink, 0.38f);
            inactive = Palette.alpha(ink, 0.12f);
            dot = Palette.alpha(ink, 0.38f);
            dotOn = Palette.color(res, Role.SURFACE, night);
        }

        PAINT.setStyle(Paint.Style.FILL);
        float activeEnd = x - handleWidth / 2 - gap, inactiveStart = x + handleWidth / 2 + gap;
        bar(canvas, left, activeEnd, top, bottom, outer, inner, active);
        bar(canvas, inactiveStart, right, top, bottom, inner, outer, inactive);

        float r = Math.min(2 * dp, track / 4);
        if (steps > 0 && steps <= 24) {
            for (int i = 0; i <= steps; i++) {
                float tx = left + outer + (right - left - 2 * outer) * i / steps;
                if (tx > activeEnd - r && tx < inactiveStart + r) continue;
                PAINT.setColor(tx < x ? dotOn : dot);
                canvas.drawCircle(tx, cy, r, PAINT);
            }
        } else if (right - outer - r > inactiveStart) {
            PAINT.setColor(active);
            canvas.drawCircle(right - outer, cy, r, PAINT);
        }

        PAINT.setColor(active);
        canvas.drawRoundRect(x - handleWidth / 2, cy - handleHeight / 2, x + handleWidth / 2, cy + handleHeight / 2,
                handleWidth / 2, handleWidth / 2, PAINT);
    }

    private static void bar(Canvas canvas, float l, float r, float t, float b, float startRadius, float endRadius, int color) {
        if (r - l < 1) return;
        float s = Math.min(startRadius, r - l), e = Math.min(endRadius, r - l);
        PATH.rewind();
        PATH.addRoundRect(l, t, r, b, new float[]{s, s, e, e, e, e, s, s}, Path.Direction.CW);
        PAINT.setColor(color);
        canvas.drawPath(PATH, PAINT);
    }
}
