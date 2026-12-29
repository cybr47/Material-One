package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;

/** Shared plumbing for the hand-drawn Material controls. */
public abstract class M3Drawable extends Drawable {
    protected final Resources res;
    protected final boolean night;
    protected final float dp;
    protected final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    protected int alpha = 255;
    protected boolean enabled = true, checked, pressed;

    protected M3Drawable(Resources res, boolean night) {
        this.res = res;
        this.night = night;
        this.dp = res.getDisplayMetrics().density;
    }

    /** Same drawable, fresh state. */
    protected abstract M3Drawable copy();

    protected final int color(Role role) { return Palette.color(res, role, night); }

    protected final int color(Role role, float a) { return Palette.alpha(color(role), a); }

    /** Applies this drawable's own alpha on top of a colour. */
    protected final void ink(int color) {
        paint.setColor(alpha == 255 ? color : Palette.alpha(color, alpha / 255f));
    }

    @Override public boolean isStateful() { return true; }

    @Override protected boolean onStateChange(int[] state) {
        boolean e = false, c = false, p = false;
        for (int s : state) {
            if (s == android.R.attr.state_enabled) e = true;
            else if (s == android.R.attr.state_checked) c = true;
            else if (s == android.R.attr.state_pressed) p = true;
        }
        if (e == enabled && c == checked && p == pressed) return false;
        enabled = e;
        checked = c;
        pressed = p;
        onStateUpdated(isVisible() && getCallback() != null);
        invalidateSelf();
        return true;
    }

    protected void onStateUpdated(boolean animate) {}

    @Override public void setAlpha(int a) {
        if (a == alpha) return;
        alpha = a;
        invalidateSelf();
    }

    @Override public int getAlpha() { return alpha; }

    @Override public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    @Override public final ConstantState getConstantState() {
        return new ConstantState() {
            @Override public Drawable newDrawable() { return copy(); }
            @Override public int getChangingConfigurations() { return 0; }
        };
    }
}
