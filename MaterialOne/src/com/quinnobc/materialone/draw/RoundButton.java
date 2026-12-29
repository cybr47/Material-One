package com.quinnobc.materialone.draw;

import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import com.quinnobc.materialone.core.Palette;

/** A round button that squares off while it's pressed, or the other way round, with an icon in the middle. */
public final class RoundButton extends M3Drawable {
    private final int fill, ink, size, iconSize;
    /** On a 24 by 24 grid, or null. */
    private final Path glyph;
    private final Drawable icon;
    private final Path scaled = new Path();
    private final Matrix matrix = new Matrix();
    private final Motion square = new Motion(0, 700, 0.7f);
    /** Only a plain shape takes one. One UI keeps its press layer hidden by tinting it clear. */
    private ColorStateList tint;
    private boolean squared;

    /** Starts out as a rounded square. */
    public RoundButton squared() {
        squared = true;
        return this;
    }

    /** Sizes in dp. A clear fill still shows a faint shape while pressed. */
    public RoundButton(Resources res, int fill, int ink, int size, int iconSize, Path glyph, Drawable icon) {
        super(res, Palette.isNight(res));
        this.fill = fill;
        this.ink = ink;
        this.size = size;
        this.iconSize = iconSize;
        this.glyph = glyph;
        this.icon = icon;
        if (icon != null) icon.setTint(ink);
    }

    @Override protected M3Drawable copy() {
        RoundButton copy = new RoundButton(res, fill, ink, size, iconSize, glyph, icon);
        copy.tint = tint;
        copy.squared = squared;
        return copy;
    }

    @Override public int getIntrinsicWidth() { return Math.round(size * dp); }

    @Override public int getIntrinsicHeight() { return Math.round(size * dp); }

    @Override public void setTintList(ColorStateList t) {
        if (glyph != null || icon != null) return;
        tint = t;
        invalidateSelf();
    }

    @Override protected void onStateUpdated(boolean animate) {
        if (animate) square.to(pressed ? 1 : 0);
        else square.snap(pressed ? 1 : 0);
    }

    @Override public void draw(Canvas canvas) {
        boolean more = square.step();
        Rect b = getBounds();
        float side = Math.min(Math.min(b.width(), b.height()), size * dp), half = side / 2, x = b.exactCenterX(), y = b.exactCenterY();
        float r = side * (TileShape.OFF + (TileShape.ON - TileShape.OFF) * (squared ? 1 - square.value() : square.value()));
        int color = tint != null ? tint.getColorForState(getState(), tint.getDefaultColor()) : fill != 0 ? fill : pressed ? Palette.alpha(ink, 0.14f) : 0;
        if (color != 0) {
            ink(color);
            canvas.drawRoundRect(x - half, y - half, x + half, y + half, r, r, paint);
        }
        float k = iconSize * dp * side / (size * dp);
        if (glyph != null) {
            matrix.setScale(k / 24, k / 24);
            matrix.postTranslate(x - k / 2, y - k / 2);
            glyph.transform(matrix, scaled);
            ink(ink);
            canvas.drawPath(scaled, paint);
        } else if (icon != null) {
            icon.setBounds(Math.round(x - k / 2), Math.round(y - k / 2), Math.round(x + k / 2), Math.round(y + k / 2));
            icon.setAlpha(alpha);
            icon.draw(canvas);
        }
        if (more) invalidateSelf();
    }
}
