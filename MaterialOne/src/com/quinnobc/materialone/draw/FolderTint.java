package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;

/**
 * An open folder's color. One UI lays a blurred picture of the home screen over its own background, so this goes on the
 * layer above that one. A folder with a color somebody picked shows that color instead.
 */
public final class FolderTint extends Drawable {
    private final View owner, picked;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int alpha = 255;

    /** @param picked One UI's layer for a picked color, or null */
    public FolderTint(View owner, View picked) {
        this.owner = owner;
        this.picked = picked;
    }

    @Override public void draw(Canvas canvas) {
        if (picked != null && picked.getVisibility() == View.VISIBLE && picked.getBackground() instanceof ColorDrawable
                && ((ColorDrawable) picked.getBackground()).getColor() >>> 24 > 0x10) return;
        Resources res = owner.getResources();
        // Looked up as it's drawn, so dark mode and a new wallpaper just work.
        paint.setColor(Palette.alpha(Overrides.card(res, Palette.isNight(res), 1), 0.94f * alpha / 255));
        float r = 28 * res.getDisplayMetrics().density;
        Rect b = getBounds();
        canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, r, r, paint);
    }

    @Override public void setAlpha(int a) {
        alpha = a;
        invalidateSelf();
    }

    @Override public int getAlpha() { return alpha; }

    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
