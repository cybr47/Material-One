package com.quinnobc.materialone.ui;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.RectF;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Role;

/** One choice for the search bar: a piece of wallpaper with the bar on it. */
final class BarSample extends Sample {
    private final int style;

    BarSample(Resources res, boolean night, int style) {
        super(res, night);
        this.style = style;
    }

    @Override int[] behind() { return new int[]{color(Role.PRIMARY, true), color(Role.PRIMARY, false)}; }

    @Override void picture(Canvas canvas, RectF box) {
        float h = 9 * dp, in = 7 * dp;
        RectF bar = new RectF(box.left + in, box.centerY() - h, box.right - in, box.centerY() + h);
        if (style == Prefs.SEARCH_AUTO) {
            // Half and half.
            half(canvas, bar, 0xFFFFFFFF, false);
            half(canvas, bar, 0xFF000000, true);
        } else {
            boolean dark = style == Prefs.SEARCH_BLACK || style != Prefs.SEARCH_WHITE && night;
            paint.setColor(style == Prefs.SEARCH_WHITE ? 0xFFFFFFFF : style == Prefs.SEARCH_BLACK ? 0xFF000000
                    : style == Prefs.SEARCH_BLUR ? Palette.alpha(Overrides.page(res, night), night ? 0.5f : 0.6f) : Overrides.page(res, night));
            canvas.drawRoundRect(bar, h, h, paint);
            paint.setColor(color(Role.PRIMARY, dark));
            canvas.drawCircle(bar.left + h, bar.centerY(), 3.5f * dp, paint);
        }
    }

    private void half(Canvas canvas, RectF bar, int color, boolean right) {
        int save = canvas.save();
        canvas.clipRect(right ? bar.centerX() : bar.left, bar.top, right ? bar.right : bar.centerX(), bar.bottom);
        paint.setColor(color);
        canvas.drawRoundRect(bar, bar.height() / 2, bar.height() / 2, paint);
        paint.setColor(color(Role.PRIMARY, right));
        canvas.drawCircle(right ? bar.right - bar.height() / 2 : bar.left + bar.height() / 2, bar.centerY(), 3.5f * dp, paint);
        canvas.restoreToCount(save);
    }
}
