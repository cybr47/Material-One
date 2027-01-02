package com.quinnobc.materialone.draw;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;
import android.widget.TextView;

import com.quinnobc.materialone.core.Palette;

/** What a Pixel has behind the arrow that opens a notification: a small pill, a faint version of the arrow's own color. */
public final class ExpandPill extends Drawable {
    private static final float STRENGTH = 0.137f;

    /** Android or One UI may color these at any time, so they're asked while drawing. */
    private final ImageView arrow;
    private final TextView number;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ExpandPill(ImageView arrow, TextView number) {
        this.arrow = arrow;
        this.number = number;
    }

    @Override public void draw(Canvas canvas) {
        ColorStateList tint = arrow == null ? null : arrow.getImageTintList();
        int color = tint != null ? tint.getDefaultColor() : number != null ? number.getCurrentTextColor() : 0xFF808080;
        paint.setColor(Palette.alpha(0xFF000000 | color, STRENGTH));
        Rect b = getBounds();
        float r = Math.min(b.width(), b.height()) / 2f;
        canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, r, r, paint);
    }

    @Override public void setAlpha(int alpha) {}

    @Override public void setColorFilter(ColorFilter filter) {}

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
