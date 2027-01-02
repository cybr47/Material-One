package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import com.quinnobc.materialone.core.Palette;

/** Behind a play button: a circle while paused, a rounded square while playing. Asks for both as it draws. */
public abstract class PlayShape extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Motion square = new Motion(0, 500, 0.75f);
    private boolean drawn;
    private int alpha = 255;

    protected abstract boolean playing();

    protected abstract int fill();

    @Override public void draw(Canvas canvas) {
        float target = playing() ? 1 : 0;
        if (drawn && isVisible()) square.to(target);
        else square.snap(target);
        drawn = true;
        boolean more = square.step();
        Rect b = getBounds();
        float side = Math.min(b.width(), b.height()), r = side * (TileShape.OFF + (TileShape.ON - TileShape.OFF) * square.value());
        float x = b.exactCenterX(), y = b.exactCenterY(), half = side / 2;
        paint.setColor(Palette.alpha(fill(), alpha / 255f));
        canvas.drawRoundRect(x - half, y - half, x + half, y + half, r, r, paint);
        if (more) invalidateSelf();
    }

    @Override public void setAlpha(int a) {
        if (a == alpha) return;
        alpha = a;
        invalidateSelf();
    }

    @Override public int getAlpha() { return alpha; }

    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
