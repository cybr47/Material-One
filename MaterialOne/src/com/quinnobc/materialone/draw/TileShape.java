package com.quinnobc.materialone.draw;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import com.quinnobc.materialone.core.Palette;

/**
 * A tile in the compact row, always round like every other small tile. It takes the place of the oval One UI tints and
 * fades from one tint to the next.
 */
public final class TileShape extends Drawable {
    /** Corners as a part of the height: Google's 24dp on a 72dp tile, and fully round. Buttons use both. */
    public static final float ON = 1 / 3f;
    public static final float OFF = 1 / 2f;

    private final int size;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Motion fade = new Motion(1, 700, 1);
    private int from, to, alpha = 255;
    private boolean drawn;

    public TileShape(int size) { this.size = size; }

    @Override public void setTintList(ColorStateList tint) {
        int color = tint == null ? 0 : tint.getDefaultColor();
        if (color == to) return;
        from = Palette.blend(from, to, fade.value());
        to = color;
        fade.snap(0);
        if (drawn && isVisible()) fade.to(1);
        else fade.snap(1);
        invalidateSelf();
    }

    @Override public void draw(Canvas canvas) {
        drawn = true;
        boolean more = fade.step();
        Rect b = getBounds();
        float r = Math.min(b.width(), b.height()) * OFF;
        paint.setColor(Palette.alpha(Palette.blend(from, to, fade.value()), alpha / 255f));
        canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, r, r, paint);
        if (more) invalidateSelf();
    }

    @Override public int getIntrinsicWidth() { return size; }

    @Override public int getIntrinsicHeight() { return size; }

    @Override public void setAlpha(int a) {
        if (a == alpha) return;
        alpha = a;
        invalidateSelf();
    }

    @Override public int getAlpha() { return alpha; }

    @Override public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
