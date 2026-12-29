package com.quinnobc.materialone.ui;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Role;

/** One choice for the search bar: a piece of wallpaper with the bar on it. */
final class BarSample extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path cut = new Path();
    private final RectF box = new RectF();
    private final Resources res;
    private final boolean night;
    private final int style;
    private final float dp;
    private boolean chosen;

    BarSample(Resources res, boolean night, int style) {
        this.res = res;
        this.night = night;
        this.style = style;
        dp = res.getDisplayMetrics().density;
    }

    void setChosen(boolean on) {
        chosen = on;
        invalidateSelf();
    }

    private int color(Role role, boolean dark) { return Palette.color(res, role, dark); }

    @Override public void draw(Canvas canvas) {
        box.set(getBounds());
        int save = canvas.save();
        if (chosen) {
            paint.setColor(color(Role.PRIMARY, night));
            canvas.drawRoundRect(box, 16 * dp, 16 * dp, paint);
            box.inset(2.5f * dp, 2.5f * dp);
            paint.setColor(Overrides.row(res, night));
            canvas.drawRoundRect(box, 13.5f * dp, 13.5f * dp, paint);
            box.inset(2 * dp, 2 * dp);
        }
        float r = (chosen ? 11.5f : 16) * dp;
        cut.rewind();
        cut.addRoundRect(box, r, r, Path.Direction.CW);
        canvas.clipPath(cut);
        paint.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom, color(Role.PRIMARY, true), color(Role.PRIMARY, false), Shader.TileMode.CLAMP));
        canvas.drawRect(box, paint);
        paint.setShader(null);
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
        canvas.restoreToCount(save);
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

    @Override public void setAlpha(int alpha) {}

    @Override public void setColorFilter(ColorFilter filter) {}

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
