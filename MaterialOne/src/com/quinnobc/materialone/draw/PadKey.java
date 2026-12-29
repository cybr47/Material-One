package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import com.quinnobc.materialone.core.Palette;

/**
 * A key on the PIN pad: round, and under a finger it squares off and lights up, as on a Pixel.
 *
 * It takes the place of the live blur One UI uses as each key's background.
 */
public final class PadKey extends M3Drawable {
    private final int fill, lit, ink, litInk;
    /** On Material Symbols' 960 grid, or null for a number, which is text of its own. */
    private final Path glyph;
    private final Path scaled = new Path();
    private final Matrix matrix = new Matrix();
    private final Motion press = new Motion(0, 700, 0.7f);
    private boolean faint;

    public PadKey(Resources res, int fill, int ink, int lit, int litInk, String glyph) {
        this(res, fill, ink, lit, litInk, glyph == null ? null : StatusIcons.parse(glyph));
    }

    private PadKey(Resources res, int fill, int ink, int lit, int litInk, Path glyph) {
        super(res, Palette.isNight(res));
        this.fill = fill;
        this.ink = ink;
        this.lit = lit;
        this.litInk = litInk;
        this.glyph = glyph;
    }

    /** Whether a view already wears this, so it isn't swapped under a finger. */
    public boolean looksLike(Drawable other) {
        if (!(other instanceof PadKey)) return false;
        PadKey k = (PadKey) other;
        return k.fill == fill && k.ink == ink && k.lit == lit && k.litInk == litInk;
    }

    /** For a key that does nothing yet: only what's on it fades, so it looks like the others. */
    public void faint(boolean on) {
        if (faint == on) return;
        faint = on;
        invalidateSelf();
    }

    public boolean isFaint() { return faint; }

    @Override protected M3Drawable copy() {
        PadKey k = new PadKey(res, fill, ink, lit, litInk, glyph);
        k.faint = faint;
        return k;
    }

    @Override protected void onStateUpdated(boolean animate) {
        if (animate) press.to(pressed ? 1 : 0);
        else press.snap(pressed ? 1 : 0);
    }

    @Override public void draw(Canvas canvas) {
        boolean more = press.step();
        Rect b = getBounds();
        float side = Math.min(b.width(), b.height()), half = side / 2, x = b.exactCenterX(), y = b.exactCenterY();
        float p = press.value(), mix = Math.max(0, Math.min(1, p));
        float r = side * (0.5f - 0.22f * p);
        ink(Palette.blend(fill, lit, mix));
        canvas.drawRoundRect(x - half, y - half, x + half, y + half, r, r, paint);
        if (glyph != null) {
            float k = side * 0.34f / 960;
            matrix.setScale(k, k);
            matrix.postTranslate(x - 480 * k, y + 480 * k);
            glyph.transform(matrix, scaled);
            ink(Palette.blend(ink, litInk, mix));
            // Material's 38% for something that's off.
            if (faint) paint.setAlpha(Math.round(paint.getAlpha() * 0.38f));
            canvas.drawPath(scaled, paint);
        }
        if (more) invalidateSelf();
    }
}
