package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Path;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;

/** The fingerprint in the prompt that apps show. It turns into an exclamation mark when the finger wasn't recognized. */
public final class PromptIcon extends M3Drawable {
    /** Android's own is 100dp with a lot of air around it. */
    public static final int SIZE = 72;
    private static final float GLYPH = 40;

    private final Path finger = Symbol.path("fingerprint"), mark = Symbol.path("priority_high"), shape = new Path();
    private final Matrix place = new Matrix();
    private final Motion turn = new Motion(0, 500, 0.75f);

    public PromptIcon(Resources res, boolean night) { super(res, night); }

    public void wrong(boolean on, boolean animate) {
        if (animate) turn.to(on ? 1 : 0);
        else turn.snap(on ? 1 : 0);
        invalidateSelf();
    }

    @Override protected M3Drawable copy() { return new PromptIcon(res, night); }

    @Override public int getIntrinsicWidth() { return Math.round(SIZE * dp); }

    @Override public int getIntrinsicHeight() { return Math.round(SIZE * dp); }

    @Override public void draw(Canvas canvas) {
        boolean more = turn.step();
        float t = Math.max(0, Math.min(1, turn.value())), size = Math.min(getBounds().width(), getBounds().height());
        float x = getBounds().exactCenterX(), y = getBounds().exactCenterY();
        int error = color(Role.ERROR);
        ink(Palette.blend(color(Role.PRIMARY), error, t));
        canvas.drawCircle(x, y, size / 2, paint);
        // One shrinks away before the other grows.
        glyph(canvas, finger, x, y, size, 1 - t * 2, color(Role.ON_PRIMARY));
        glyph(canvas, mark, x, y, size, t * 2 - 1, night ? Palette.blend(error, 0xFF000000, 0.75f) : 0xFFFFFFFF);
        if (more) invalidateSelf();
    }

    private void glyph(Canvas canvas, Path from, float x, float y, float size, float shown, int color) {
        if (shown <= 0) return;
        float k = size * GLYPH / SIZE / 960 * (0.6f + 0.4f * shown);
        place.setScale(k, k);
        place.postTranslate(x - 480 * k, y + 480 * k);
        from.transform(place, shape);
        ink(Palette.alpha(color, shown));
        canvas.drawPath(shape, paint);
    }
}
