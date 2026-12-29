package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** The app drawer's sheet: round at the top, with a small handle, and open at the bottom. */
public final class Sheet extends Drawable {
    public static final float RADIUS = 28, HANDLE_WIDTH = 32, HANDLE_HEIGHT = 4, HANDLE_TOP = 14;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private int top, side, color, handle;

    public Sheet(float density) { this.density = density; }

    public void set(int top, int side, int color, int handle) {
        if (this.top == top && this.side == side && this.color == color && this.handle == handle) return;
        this.top = top;
        this.side = side;
        this.color = color;
        this.handle = handle;
        invalidateSelf();
    }

    public int color() { return color; }

    public int side() { return side; }

    @Override public void draw(Canvas canvas) {
        int width = getBounds().width(), height = getBounds().height();
        float r = RADIUS * density;
        paint.setColor(color);
        canvas.drawRoundRect(side, top, width - side, height + r, r, r, paint);
        float w = HANDLE_WIDTH * density / 2, h = HANDLE_HEIGHT * density, y = top + HANDLE_TOP * density;
        paint.setColor(handle);
        canvas.drawRoundRect(width / 2f - w, y, width / 2f + w, y + h, h / 2, h / 2, paint);
    }

    @Override public void setAlpha(int alpha) {}

    @Override public void setColorFilter(ColorFilter filter) {}

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
