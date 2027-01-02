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
import com.quinnobc.materialone.core.Role;

/** One choice of several: a small picture with a ring around it when it's the one. */
abstract class Sample extends Drawable {
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path cut = new Path();
    private final RectF box = new RectF();
    final Resources res;
    final boolean night;
    final float dp;
    private boolean chosen;

    Sample(Resources res, boolean night) {
        this.res = res;
        this.night = night;
        dp = res.getDisplayMetrics().density;
    }

    abstract void picture(Canvas canvas, RectF box);

    /** Light at the top left, as on a wallpaper. A darker one is for things that are light themselves. */
    int[] behind() { return new int[]{Palette.blend(color(Role.PRIMARY, false), 0xFF000000, 0.35f), Palette.blend(color(Role.PRIMARY, false), 0xFF000000, 0.7f)}; }

    void setChosen(boolean on) {
        chosen = on;
        invalidateSelf();
    }

    int color(Role role, boolean dark) { return Palette.color(res, role, dark); }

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
        paint.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom, behind(), null, Shader.TileMode.CLAMP));
        canvas.drawRect(box, paint);
        paint.setShader(null);
        picture(canvas, box);
        canvas.restoreToCount(save);
    }

    @Override public void setAlpha(int alpha) {}

    @Override public void setColorFilter(ColorFilter filter) {}

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
