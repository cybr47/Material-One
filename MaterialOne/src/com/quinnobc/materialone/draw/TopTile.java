package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.ui.Fonts;

/** A Pixel's tile without its icon, which is One UI's own view on top of this. Small ones have no words. */
public final class TopTile extends Drawable {
    /** Asked while drawing, so tiles follow dark mode and the wallpaper. */
    public interface Colors {
        int on();

        int onInk();

        int off();

        int offInk();

        /** Behind the icon of a tile that's off, when the icon is a button of its own. */
        int box();

        int unavailable();
    }

    /** Google's numbers, in dp: the tile, the gap, the icon's box and what's around it, and where the words start and stand. */
    public static final float TALL = 72, GAP = 8, BOX = 56, INSET = 8, WORDS = 70, END = 14;
    private static final float ON_CORNER = 24, BOX_CORNER = 16, LINE = 41.1f, FIRST = 33.5f, SECOND = 49.1f;
    public static final int UNAVAILABLE = 0, OFF = 1, ON = 2;

    private final float dp, scale;
    private final Colors colors;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG), line = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Motion lit = new Motion(0, 700, 0.9f), press = new Motion(0, 1400, 1);
    private int state = -1, alpha = 255;
    private boolean wide, split;
    /** Whether the corners say that it's on. Otherwise wide ones are square and small ones round. */
    private final boolean byState;
    private CharSequence name, more;
    private CharSequence shownName, shownMore;
    private float shownRoom = -1;

    public TopTile(float dp, float fontScale, boolean byState, Colors colors) {
        this.dp = dp;
        this.scale = Math.min(1.3f, fontScale);
        this.byState = byState;
        this.colors = colors;
        title.setTextSize(14 * scale * dp);
        title.setTypeface(Fonts.face(650));
        title.setLetterSpacing(0.007f);
        line.setTextSize(12 * scale * dp);
        line.setTypeface(Fonts.face(500));
        line.setLetterSpacing(0.008f);
    }

    /** @param split whether the icon and the words do different things */
    public void size(boolean wide, boolean split) {
        if (this.wide == wide && this.split == split) return;
        this.wide = wide;
        this.split = split;
        shownRoom = -1;
        invalidateSelf();
    }

    public boolean wide() { return wide; }

    public boolean split() { return wide && split; }

    public void set(int state, CharSequence name, CharSequence more) {
        boolean first = this.state < 0;
        this.state = state;
        if (first || !isVisible() || getCallback() instanceof View && !((View) getCallback()).isShown()) lit.snap(state == ON ? 1 : 0);
        else lit.to(state == ON ? 1 : 0);
        this.name = plain(name);
        this.more = plain(more);
        shownRoom = -1;
        invalidateSelf();
    }

    /** One UI breaks some names in two for its own narrow tiles. */
    private static CharSequence plain(CharSequence text) { return text == null ? null : text.toString().replace("-\n", "").replace('\n', ' ').trim(); }

    @Override public boolean isStateful() { return true; }

    @Override protected boolean onStateChange(int[] states) {
        boolean down = false;
        for (int each : states) down |= each == android.R.attr.state_pressed;
        press.to(down ? 1 : 0);
        invalidateSelf();
        return true;
    }

    /** The icon's middle, from the start of the tile. */
    public static float icon(boolean wide, float width) { return wide ? INSET + BOX / 2 : width / 2; }

    @Override public void draw(Canvas canvas) {
        boolean again = lit.step() | press.step();
        Rect b = getBounds();
        float on = Math.max(0, Math.min(1, lit.value())), tall = b.height();
        boolean whole = !(wide && split);
        int bare = state == UNAVAILABLE ? colors.unavailable() : colors.off(), under = whole ? Palette.blend(bare, colors.on(), on) : bare;
        float square = byState ? on : wide ? 1 : 0, corner = tall / 2 + (ON_CORNER * dp - tall / 2) * square;
        if (press.value() > 0) under = Palette.over(Palette.alpha(ink(whole ? on : 0) | 0xFF000000, 0.1f * press.value()), under);
        fill(canvas, b.left, b.top, b.right, b.bottom, corner, under);
        if (wide) {
            boolean mirror = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            float box = BOX * dp, y = b.exactCenterY();
            if (split) {
                float from = mirror ? b.right - (INSET + BOX) * dp : b.left + INSET * dp, round = byState ? box / 2 + (BOX_CORNER * dp - box / 2) * on : BOX_CORNER * dp;
                fill(canvas, from, y - box / 2, from + box, y + box / 2, round, Palette.blend(colors.box(), colors.on(), on));
            }
            words(canvas, b, mirror, ink(whole ? on : 0));
        }
        if (again) invalidateSelf();
    }

    private int ink(float on) {
        int ink = Palette.blend(colors.offInk(), colors.onInk(), on);
        return state == UNAVAILABLE ? Palette.alpha(ink, 0.38f) : ink;
    }

    private void fill(Canvas canvas, float l, float t, float r, float b, float corner, int color) {
        fill.setColor(color);
        fill.setAlpha(fill.getAlpha() * alpha / 255);
        canvas.drawRoundRect(l, t, r, b, corner, corner, fill);
    }

    private void words(Canvas canvas, Rect b, boolean mirror, int ink) {
        if (TextUtils.isEmpty(name)) return;
        float room = b.width() - (WORDS + END) * dp;
        if (room != shownRoom) {
            shownRoom = room;
            shownName = TextUtils.ellipsize(name, title, room, TextUtils.TruncateAt.END);
            shownMore = TextUtils.isEmpty(more) ? null : TextUtils.ellipsize(more, line, room, TextUtils.TruncateAt.END);
        }
        title.setColor(ink);
        line.setColor(ink);
        title.setAlpha(title.getAlpha() * alpha / 255);
        line.setAlpha(line.getAlpha() * alpha / 255);
        title.setTextAlign(mirror ? Paint.Align.RIGHT : Paint.Align.LEFT);
        line.setTextAlign(mirror ? Paint.Align.RIGHT : Paint.Align.LEFT);
        float x = mirror ? b.right - WORDS * dp : b.left + WORDS * dp, y = b.exactCenterY();
        canvas.drawText(shownName, 0, shownName.length(), x, y + ((shownMore == null ? LINE : FIRST) - TALL / 2) * scale * dp, title);
        if (shownMore != null) canvas.drawText(shownMore, 0, shownMore.length(), x, y + (SECOND - TALL / 2) * scale * dp, line);
    }

    @Override public boolean onLayoutDirectionChanged(int direction) { return true; }

    @Override public void setAlpha(int alpha) {
        this.alpha = alpha;
        invalidateSelf();
    }

    @Override public int getAlpha() { return alpha; }

    @Override public void setColorFilter(ColorFilter filter) {}

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
