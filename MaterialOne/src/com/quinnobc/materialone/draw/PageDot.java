package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;

/**
 * A page of the home screen: a dot that stretches into a pill for the page you're on.
 *
 * One UI selects the marker around it and fades the others, and tints them all white or black to suit the wallpaper,
 * so only the shape is ours. It fits One UI's 17dp slot, so the row never moves.
 */
public final class PageDot extends M3Drawable {
    private final Motion stretch = new Motion(0, 500, 0.8f);
    private boolean here;

    public PageDot(Resources res) { super(res, false); }

    @Override protected M3Drawable copy() { return new PageDot(res); }

    @Override public int getIntrinsicWidth() { return Math.round(17 * dp); }

    @Override public int getIntrinsicHeight() { return Math.round(17 * dp); }

    @Override protected boolean onStateChange(int[] state) {
        boolean on = false;
        for (int s : state) if (s == android.R.attr.state_selected) on = true;
        if (on == here) return false;
        here = on;
        if (isVisible() && getCallback() != null) stretch.to(here ? 1 : 0);
        else stretch.snap(here ? 1 : 0);
        invalidateSelf();
        return true;
    }

    @Override public void draw(Canvas canvas) {
        boolean more = stretch.step();
        Rect b = getBounds();
        float unit = Math.min(b.width(), b.height()) / 17f, x = b.exactCenterX(), y = b.exactCenterY();
        float half = (3 + 4 * stretch.value()) * unit, r = 3 * unit;
        ink(Color.WHITE);
        canvas.drawRoundRect(x - half, y - r, x + half, y + r, r, r, paint);
        if (more) invalidateSelf();
    }
}
