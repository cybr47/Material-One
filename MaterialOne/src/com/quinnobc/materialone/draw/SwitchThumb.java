package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;

/** 24dp handle (28dp while pressed) with Pixel's tick and cross. */
public final class SwitchThumb extends M3Drawable {
    private final Motion size = new Motion(24, 800, 0.6f);
    private final Motion on = new Motion(0, 1400, 0.9f);
    private final Path path = new Path();

    public SwitchThumb(Resources res, boolean night) { super(res, night); }

    @Override protected M3Drawable copy() { return new SwitchThumb(res, night); }

    @Override public int getIntrinsicWidth() { return Math.round(32 * dp); }

    @Override public int getIntrinsicHeight() { return Math.round(32 * dp); }

    @Override protected void onStateUpdated(boolean animate) {
        size.to(pressed ? 28 : 24);
        on.to(checked ? 1 : 0);
        if (!animate) jumpToCurrentState();
    }

    @Override public void jumpToCurrentState() {
        size.snap(pressed ? 28 : 24);
        on.snap(checked ? 1 : 0);
        invalidateSelf();
    }

    /** For a switch that's slid by someone else: exactly this far between off and on. */
    void at(float fraction) { on.snap(fraction); }

    @Override public void draw(Canvas canvas) {
        boolean more = size.step() | on.step();
        float cx = getBounds().exactCenterX(), cy = getBounds().exactCenterY();
        float t = on.value();

        int off = enabled ? color(Role.OUTLINE) : color(Role.ON_SURFACE, 0.38f);
        int lit = enabled ? color(Role.ON_PRIMARY) : color(Role.SURFACE);
        paint.setStyle(Paint.Style.FILL);
        ink(Palette.blend(off, lit, t));
        canvas.drawCircle(cx, cy, size.value() / 2 * dp, paint);

        // 16dp icon; the cross fades out as the tick fades in.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.8f * dp);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStrokeJoin(Paint.Join.MITER);
        int tick = enabled ? color(Role.PRIMARY) : color(Role.ON_SURFACE, 0.38f);
        int cross = enabled ? color(Role.CONTAINER_HIGHEST) : color(Role.CONTAINER_HIGHEST, 0.38f);
        float u = dp * 16 / 24f;
        if (t > 0.01f) {
            path.rewind();
            path.moveTo(cx - 7.4f * u, cy + 0.6f * u);
            path.lineTo(cx - 2.6f * u, cy + 5.4f * u);
            path.lineTo(cx + 7.6f * u, cy - 4.8f * u);
            ink(Palette.alpha(tick, Math.min(1, t)));
            canvas.drawPath(path, paint);
        }
        if (t < 0.99f) {
            ink(Palette.alpha(cross, Math.min(1, 1 - t)));
            float r = 5.6f * u;
            canvas.drawLine(cx - r, cy - r, cx + r, cy + r, paint);
            canvas.drawLine(cx - r, cy + r, cx + r, cy - r, paint);
        }
        if (more) invalidateSelf();
    }
}
