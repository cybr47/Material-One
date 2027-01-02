package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;

/** Lottie icons ignore colour filters, so this draws one into a layer and filters the layer instead. */
public final class Tinted extends DrawableWrapper {
    private final Paint paint = new Paint();

    public Tinted(Drawable icon) { super(icon); }

    @Override public void draw(Canvas canvas) {
        if (paint.getColorFilter() == null) {
            super.draw(canvas);
            return;
        }
        Rect b = getBounds();
        int save = canvas.saveLayer(b.left, b.top, b.right, b.bottom, paint);
        super.draw(canvas);
        canvas.restoreToCount(save);
    }

    @Override public void setColorFilter(ColorFilter filter) {
        if (filter == paint.getColorFilter()) return;
        paint.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public ColorFilter getColorFilter() { return paint.getColorFilter(); }
}
