package com.quinnobc.materialone.draw;

import android.animation.TimeInterpolator;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;

import com.quinnobc.materialone.core.Palette;

import java.lang.ref.WeakReference;

/**
 * A key on the PIN pad: round, and under a finger it squares off and lights up at once, with the number a third bigger, and then takes its time to go back.
 * All of that is as on a Pixel.
 *
 * It takes the place of the live blur One UI uses as each key's background.
 */
public final class PadKey extends M3Drawable {
    private final int fill, lit, ink, litInk;
    /** On Material Symbols' 960 grid, or null for a number, which is text of its own. */
    private final Path glyph;
    private final Path scaled = new Path();
    private final Matrix matrix = new Matrix();
    private static final long IN = 33, OUT = 300;
    private static final float BIGGER = 1.35f;
    private static final TimeInterpolator BACK = new PathInterpolator(0.2f, 0, 0, 1);

    /** How far it's pressed: where that started, where it's going, and since when. */
    private float from, to;
    private long since;
    private boolean faint;
    /** The number on it. */
    private WeakReference<View> number = new WeakReference<>(null);

    /** The view with the number, which grows along. */
    public PadKey with(View view) {
        number = new WeakReference<>(view);
        return this;
    }

    private float pressed() {
        float past = since == 0 ? 1 : Math.min(1, (SystemClock.uptimeMillis() - since) / (float) (to > from ? IN : OUT));
        return from + (to - from) * (to > from ? past : BACK.getInterpolation(past));
    }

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
        from = animate ? pressed() : pressed ? 1 : 0;
        to = pressed ? 1 : 0;
        since = animate ? SystemClock.uptimeMillis() : 0;
        View view = number.get();
        if (view == null) return;
        float size = pressed ? BIGGER : 1;
        view.animate().cancel();
        if (animate) view.animate().scaleX(size).scaleY(size).setDuration(pressed ? IN : OUT).setInterpolator(pressed ? new LinearInterpolator() : BACK);
        else {
            view.setScaleX(size);
            view.setScaleY(size);
        }
    }

    @Override public void draw(Canvas canvas) {
        float p = pressed();
        boolean more = p != to;
        Rect b = getBounds();
        float side = Math.min(b.width(), b.height()), half = side / 2, x = b.exactCenterX(), y = b.exactCenterY();
        float mix = p, r = side * (0.5f - 0.25f * p);
        ink(Palette.blend(fill, lit, mix));
        canvas.drawRoundRect(x - half, y - half, x + half, y + half, r, r, paint);
        if (glyph != null) {
            float k = side * 0.34f / 960 * (1 + (BIGGER - 1) * p);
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
