package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;

import com.quinnobc.materialone.core.Role;

/** 52x32dp pill. The switch widget cross-fades an on and an off copy of it by itself. */
public final class SwitchTrack extends M3Drawable {
    public SwitchTrack(Resources res, boolean night) { super(res, night); }

    @Override protected M3Drawable copy() { return new SwitchTrack(res, night); }

    @Override public int getIntrinsicWidth() { return Math.round(52 * dp); }

    @Override public int getIntrinsicHeight() { return Math.round(32 * dp); }

    @Override public void draw(Canvas canvas) {
        float l = getBounds().left, t = getBounds().top, r = getBounds().right, b = getBounds().bottom;
        float radius = (b - t) / 2;
        paint.setStyle(Paint.Style.FILL);
        if (checked) {
            ink(enabled ? color(Role.PRIMARY) : color(Role.ON_SURFACE, 0.12f));
            canvas.drawRoundRect(l, t, r, b, radius, radius, paint);
            return;
        }
        ink(enabled ? color(Role.CONTAINER_HIGHEST) : color(Role.CONTAINER_HIGHEST, 0.12f));
        canvas.drawRoundRect(l, t, r, b, radius, radius, paint);
        float inset = dp;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * dp);
        ink(enabled ? color(Role.OUTLINE) : color(Role.ON_SURFACE, 0.12f));
        canvas.drawRoundRect(l + inset, t + inset, r - inset, b - inset, radius - inset, radius - inset, paint);
    }
}
