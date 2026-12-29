package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.TextView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;

/**
 * The card behind Wallpaper, Themes, Widgets and Settings after a long press on the wallpaper: Material's floating
 * toolbar. It's the background of One UI's panel and wraps the row of buttons wherever One UI put it.
 */
public final class EditBar extends Drawable {
    /** Above and below the buttons, and free under the card: the page dots are in the top of the same panel. */
    private static final float PADDING = 10, FLOOR = 5, CORNER = 28;

    private final View panel;
    private final ViewGroup row;
    private final Resources res;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF card = new RectF();

    public EditBar(View panel, ViewGroup row) {
        this.panel = panel;
        this.row = row;
        res = panel.getResources();
    }

    public RectF card() { return card; }

    /**
     * Finds the card and puts it, with the buttons, at the bottom of the panel. One UI centers its buttons there, which is
     * fine without a card, but one would reach up to the page dots. Call after each layout.
     */
    public void place() {
        float dp = res.getDisplayMetrics().density;
        int left = Integer.MAX_VALUE, top = Integer.MAX_VALUE, right = 0, bottom = 0;
        for (int i = 0; i < row.getChildCount(); i++) {
            View v = row.getChildAt(i);
            if (v.getVisibility() == View.GONE || v.getWidth() == 0) continue;
            left = Math.min(left, v.getLeft());
            right = Math.max(right, v.getRight());
            top = Math.min(top, v.getTop() + v.getPaddingTop());
            bottom = Math.max(bottom, v.getBottom() - v.getPaddingBottom());
        }
        card.setEmpty();
        if (right > left && bottom > top) {
            float tall = bottom - top, free = panel.getHeight() - tall;
            float pad = Math.max(4 * dp, Math.min(PADDING * dp, free / 2)), under = Math.max(0, Math.min(floor(dp), free - 2 * pad));
            float end = panel.getHeight() - under, move = Math.round(end - pad - tall - (row.getTop() + top));
            row.setTranslationY(move);
            card.set(row.getLeft() + left, row.getTop() + top + move - pad, row.getLeft() + right, row.getTop() + top + move + tall + pad);
        }
        invalidateSelf();
    }

    /** Navigation buttons leave more room under the panel than the thin line does, so the card can go all the way down, away from the page dots. */
    private float floor(float dp) {
        WindowInsets insets = panel.getRootWindowInsets();
        return insets != null && insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom > 24 * dp ? 0 : FLOOR * dp;
    }

    @Override public void draw(Canvas canvas) {
        if (card.isEmpty()) return;
        boolean night = Palette.isNight(res);
        int ink = EditMark.ink(res, night);
        for (int i = 0; i < row.getChildCount(); i++) {
            // The panel outlives a switch to dark mode.
            if (!(row.getChildAt(i) instanceof TextView) || ((TextView) row.getChildAt(i)).getCurrentTextColor() == ink) continue;
            panel.post(this::ink);
            break;
        }
        paint.setColor(Overrides.card(res, night, 0.94f));
        float corner = CORNER * res.getDisplayMetrics().density;
        canvas.drawRoundRect(card, corner, corner, paint);
    }

    /** White labels go dark on the light card. */
    public void ink() {
        int ink = EditMark.ink(res, Palette.isNight(res));
        for (int i = 0; i < row.getChildCount(); i++) if (row.getChildAt(i) instanceof TextView) ((TextView) row.getChildAt(i)).setTextColor(ink);
    }

    @Override public void setAlpha(int alpha) {}

    @Override public void setColorFilter(ColorFilter filter) {}

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
