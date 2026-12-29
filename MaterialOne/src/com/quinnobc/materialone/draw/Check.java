package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;

import com.quinnobc.materialone.core.Role;

/** Material checkbox (rounded square) or radio button, inside Samsung's 32dp footprint. */
public final class Check extends M3Drawable {
    private final boolean radio;
    private final Motion on = new Motion(0, 1400, 0.85f);
    private final Path tick = new Path(), part = new Path();
    private final PathMeasure measure = new PathMeasure();

    public Check(Resources res, boolean night, boolean radio) {
        super(res, night);
        this.radio = radio;
        tick.moveTo(-5.2f, 0.2f);
        tick.lineTo(-1.8f, 3.6f);
        tick.lineTo(5.3f, -3.6f);
        measure.setPath(tick, false);
    }

    @Override protected M3Drawable copy() { return new Check(res, night, radio); }

    @Override public int getIntrinsicWidth() { return Math.round(32 * dp); }

    @Override public int getIntrinsicHeight() { return Math.round(32 * dp); }

    @Override protected void onStateUpdated(boolean animate) {
        on.to(checked ? 1 : 0);
        if (!animate) jumpToCurrentState();
    }

    @Override public void jumpToCurrentState() {
        on.snap(checked ? 1 : 0);
        invalidateSelf();
    }

    @Override public void draw(Canvas canvas) {
        boolean more = on.step();
        float t = Math.max(0, on.value());
        int lit = enabled ? color(Role.PRIMARY) : color(Role.ON_SURFACE, 0.38f);
        int idle = enabled ? color(Role.ON_SURFACE_VARIANT) : color(Role.ON_SURFACE, 0.38f);
        int save = canvas.save();
        canvas.translate(getBounds().exactCenterX(), getBounds().exactCenterY());
        canvas.scale(dp, dp);
        paint.setStrokeWidth(2);
        paint.setStrokeCap(Paint.Cap.BUTT);
        if (radio) {
            paint.setStyle(Paint.Style.STROKE);
            ink(checked ? lit : idle);
            canvas.drawCircle(0, 0, 9, paint);
            if (t > 0) {
                paint.setStyle(Paint.Style.FILL);
                ink(lit);
                canvas.drawCircle(0, 0, 5 * t, paint);
            }
        } else {
            if (t < 1) {
                paint.setStyle(Paint.Style.STROKE);
                ink(idle);
                canvas.drawRoundRect(-8, -8, 8, 8, 1.5f, 1.5f, paint);
            }
            if (t > 0) {
                paint.setStyle(Paint.Style.FILL);
                ink(lit);
                float s = 9 * Math.min(1.08f, 0.6f + 0.4f * t);
                canvas.drawRoundRect(-s, -s, s, s, 2, 2, paint);
                part.rewind();
                measure.getSegment(0, measure.getLength() * Math.min(1, t), part, true);
                paint.setStyle(Paint.Style.STROKE);
                ink(enabled ? color(Role.ON_PRIMARY) : color(Role.SURFACE));
                canvas.drawPath(part, paint);
            }
        }
        canvas.restoreToCount(save);
        if (more) invalidateSelf();
    }
}
