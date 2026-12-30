package com.quinnobc.materialone.draw;

import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.BlendMode;
import android.graphics.BlendModeColorFilter;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** One icon, centered in a box of its own size. The status bar tints it, so everything here is plain black. */
final class Framed extends Drawable {
    private final Drawable art;
    private final Path path;
    /** Drawn over the art, in pixels from the art's corner. Null for almost everything. */
    private Path stroke;
    private final int width, height;
    /** Where the art goes, in pixels at the box's own size. */
    private final RectF place = new RectF();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ColorFilter filter;
    private ColorStateList tint;
    private BlendMode mode = BlendMode.SRC_IN;

    /** An empty box. In the open shade One UI divides an icon's width by its height, so neither can ever be 0. */
    Framed(Resources res, float boxHeight) {
        art = null;
        path = null;
        width = 1;
        height = Math.max(1, Math.round(boxHeight * res.getDisplayMetrics().density));
    }

    Framed(Resources res, Drawable art, float left, float right, float boxHeight) {
        this(res, art, left, right, boxHeight, art.getIntrinsicWidth() / res.getDisplayMetrics().density,
                art.getIntrinsicHeight() / res.getDisplayMetrics().density, -1);
    }

    /** All in dp. A negative top centers the art. */
    Framed(Resources res, Drawable art, float left, float right, float boxHeight, float artWidth, float artHeight, float top) {
        float dp = res.getDisplayMetrics().density;
        this.art = art;
        path = null;
        width = Math.round((artWidth + left + right) * dp);
        height = Math.round(boxHeight * dp);
        float y = top < 0 ? (height - artHeight * dp) / 2 : top * dp;
        place.set(left * dp, y, (left + artWidth) * dp, y + artHeight * dp);
    }

    /** @param unit dp per unit of the path */
    Framed(Resources res, Path path, RectF ink, float unit, float side, float boxHeight) {
        float dp = res.getDisplayMetrics().density, scale = unit * dp;
        art = null;
        this.path = new Path();
        width = Math.round(ink.width() * scale + 2 * side * dp);
        height = Math.round(boxHeight * dp);
        // Centered on its ink sideways, and on the 24dp grid up and down so icons keep a common line.
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate(width / 2f - ink.centerX() * scale, height / 2f + 480 * scale);
        path.transform(m, this.path);
    }

    /** Adds a round-ended line over the art, from one corner towards the other, on the art's own 24 by 24 grid. */
    Framed slash(float from, float to, float thick) {
        float unit = place.width() / 24;
        Paint pen = new Paint();
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeWidth(thick * unit);
        Path line = new Path();
        line.moveTo(from * unit, from * unit);
        line.lineTo(to * unit, to * unit);
        stroke = new Path();
        pen.getFillPath(line, stroke);
        return this;
    }

    @Override public void draw(Canvas canvas) {
        if (art == null && path == null) return;
        Rect b = getBounds();
        int save = canvas.save();
        canvas.translate(b.left, b.top);
        canvas.scale(b.width() / (float) width, b.height() / (float) height);
        if (path != null) {
            canvas.drawPath(path, paint);
        } else {
            // Vectors want whole pixels for bounds, so the fraction goes into the canvas.
            canvas.translate(place.left, place.top);
            art.setBounds(0, 0, Math.round(place.width()), Math.round(place.height()));
            art.draw(canvas);
            if (stroke != null) canvas.drawPath(stroke, paint);
        }
        canvas.restoreToCount(save);
    }

    @Override public int getIntrinsicWidth() { return width; }

    @Override public int getIntrinsicHeight() { return height; }

    @Override public void setAlpha(int alpha) {
        if (art != null) art.setAlpha(alpha);
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override public int getAlpha() { return paint.getAlpha(); }

    @Override public void setColorFilter(ColorFilter f) {
        filter = f;
        if (art != null) art.setColorFilter(f);
        recolor();
    }

    @Override public ColorFilter getColorFilter() { return filter; }

    @Override public void setTintList(ColorStateList list) {
        tint = list;
        if (art != null) art.setTintList(list);
        recolor();
    }

    @Override public void setTintBlendMode(BlendMode m) {
        mode = m == null ? BlendMode.SRC_IN : m;
        if (art != null) art.setTintBlendMode(m);
        recolor();
    }

    /** A filter wins over a tint, as it does for Android's own drawables. */
    private void recolor() {
        paint.setColorFilter(filter != null ? filter
                : tint == null ? null : new BlendModeColorFilter(tint.getColorForState(getState(), tint.getDefaultColor()), mode));
        invalidateSelf();
    }

    @Override public boolean isStateful() { return tint != null && tint.isStateful(); }

    @Override protected boolean onStateChange(int[] state) {
        if (art != null) art.setState(state);
        recolor();
        return true;
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
