package com.quinnobc.materialone.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

/** Any color there is: a square for how strong and how light it is, and a strip below it for the hue. */
final class ColorField extends View {
    interface OnColor { void to(int color); }

    /** In dp. */
    private static final float FIELD = 176, GAP = 16, STRIP = 24, EDGE = 14;
    private static final int[] WHEEL = {0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF field = new RectF(), strip = new RectF();
    private final OnColor moving, done;
    private final float dp;
    /** Hue, strength and lightness. The hue is kept for black, white and grays, which have none. */
    private final float[] hsv = new float[3];
    private Shader wheel;
    private boolean onStrip;

    /** @param done when the finger lifts */
    ColorField(Context context, int color, OnColor moving, OnColor done) {
        super(context);
        this.moving = moving;
        this.done = done;
        dp = getResources().getDisplayMetrics().density;
        set(color);
    }

    /** Without telling anybody. */
    void set(int color) {
        if (color == color()) return;
        float hue = hsv[0];
        Color.colorToHSV(color, hsv);
        if (hsv[1] == 0) hsv[0] = hue;
        invalidate();
    }

    int color() { return Color.HSVToColor(hsv); }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(MeasureSpec.getSize(w), Math.round((FIELD + GAP + STRIP + 8) * dp)); }

    @Override protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
        field.set(0, 0, w, FIELD * dp);
        strip.set(0, (FIELD + GAP) * dp, w, (FIELD + GAP + STRIP) * dp);
        wheel = new LinearGradient(EDGE * dp, 0, w - EDGE * dp, 0, WHEEL, null, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        float r = 16 * dp, edge = EDGE * dp;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF000000);
        paint.setShader(new LinearGradient(edge, 0, field.right - edge, 0, 0xFFFFFFFF, Color.HSVToColor(new float[]{hsv[0], 1, 1}), Shader.TileMode.CLAMP));
        canvas.drawRoundRect(field, r, r, paint);
        paint.setShader(new LinearGradient(0, edge, 0, field.bottom - edge, 0, 0xFF000000, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(field, r, r, paint);
        paint.setShader(wheel);
        canvas.drawRoundRect(strip, strip.height() / 2, strip.height() / 2, paint);
        paint.setShader(null);
        knob(canvas, edge + hsv[1] * (field.width() - 2 * edge), edge + (1 - hsv[2]) * (field.height() - 2 * edge), 12 * dp, color());
        knob(canvas, edge + hsv[0] / 360 * (strip.width() - 2 * edge), strip.centerY(), 14 * dp, Color.HSVToColor(new float[]{hsv[0], 1, 1}));
    }

    private void knob(Canvas canvas, float x, float y, float r, int color) {
        paint.setColor(0x40000000);
        canvas.drawCircle(x, y, r + dp, paint);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(x, y, r, paint);
        paint.setColor(color);
        canvas.drawCircle(x, y, r - 3 * dp, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) return false;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            onStrip = e.getY() > field.bottom + GAP / 2 * dp;
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        float edge = EDGE * dp, x = part((e.getX() - edge) / (getWidth() - 2 * edge));
        // The end of the strip is the same red as its start.
        if (onStrip) hsv[0] = Math.min(359.9f, 360 * x);
        else {
            hsv[1] = x;
            hsv[2] = 1 - part((e.getY() - edge) / (field.height() - 2 * edge));
        }
        invalidate();
        moving.to(color());
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) done.to(color());
        return true;
    }

    private static float part(float v) { return Math.max(0, Math.min(1, v)); }
}
