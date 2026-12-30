package com.quinnobc.materialone.draw;

import android.graphics.Bitmap;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Google's battery: a 24 by 13 body with a cap, the level inside, and a mark over the right edge while something's going on. */
public final class BatteryPill {
    /** What One UI wants to say about the battery. The order is also the signature a {@link Mark} leaves behind. */
    public enum Sign { NONE, CHARGING, PROTECTED, SAVING, WARNING, FAULT }

    /** One of Google's glyphs, in the units of the 24 by 13 body. */
    public static final class Glyph {
        final Path path;
        final float width, height;

        public Glyph(Path path, float width, float height) {
            this.path = path;
            this.width = width;
            this.height = height;
        }
    }

    private static final float WIDTH = 24, HEIGHT = 13, CORNER = 4, GAP = 1, CAP = 1.5f, CAP_HEIGHT = 6.03f, SPACING = 0.8f;
    /** How far a mark reaches past the body. Its last fifth lies over it. */
    private static final float MARK = 6.6f;
    private static final int GREEN = 0xFF18CC47, YELLOW = 0xFFFFC917, RED = 0xFFFF0E01;
    /** Google turns the battery red from here down. */
    private static final int LOW = 20;

    private final Glyph[] digits;
    private final Glyph bolt, plus, shield, alert;
    private final Path body = new Path(), cap = new Path();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), eraser = new Paint(Paint.ANTI_ALIAS_FLAG);

    public BatteryPill(Glyph[] digits, Glyph bolt, Glyph plus, Glyph shield) {
        this.digits = digits;
        this.bolt = bolt;
        this.plus = plus;
        this.shield = shield;
        body.addRoundRect(0, 0, WIDTH, HEIGHT, CORNER, CORNER, Path.Direction.CW);
        float r = 1.17f;
        cap.addRoundRect(0, 0, CAP, CAP_HEIGHT, new float[]{0, 0, r, r, r, r, 0, 0}, Path.Direction.CW);
        Path mark = new Path();
        mark.addRoundRect(0, 0, 2, 5.6f, 1, 1, Path.Direction.CW);
        mark.addCircle(1, 7.9f, 1.1f, Path.Direction.CW);
        alert = new Glyph(mark, 2, 9);
        // Google cuts a mark out of the body with a two unit stroke around it.
        eraser.setStyle(Paint.Style.STROKE);
        eraser.setStrokeWidth(2);
        eraser.setBlendMode(BlendMode.CLEAR);
    }

    /** @return pixels across for a battery this tall */
    public static int width(float height, boolean marked) {
        float unit = height / HEIGHT;
        return Math.round(WIDTH * unit) + (marked ? Math.round(MARK * unit) : Math.round(GAP * unit) + Math.round(CAP * unit));
    }

    private Glyph mark(Sign sign) {
        switch (sign) {
            case CHARGING: return bolt;
            case PROTECTED: return shield;
            case SAVING: return plus;
            case FAULT: return alert;
            // Red already says it.
            default: return null;
        }
    }

    /** @param white whether the bar behind is dark, so the battery is white */
    public void draw(Canvas canvas, float height, int level, boolean full, boolean white, boolean rtl, Sign sign) {
        float unit = height / HEIGHT;
        Glyph mark = mark(sign);
        boolean plugged = sign == Sign.CHARGING || sign == Sign.PROTECTED;
        boolean plain = !plugged && sign != Sign.SAVING && level > LOW;
        int fill = plugged ? GREEN : sign == Sign.SAVING ? YELLOW : !plain ? RED : white ? Color.WHITE : Color.BLACK;
        int back = white ? 0x8CFFFFFF : plain ? 0x8C000000 : 0x33000000;
        int ink = white || !plain ? 0xBF000000 : 0xE6FFFFFF;

        int save = canvas.save();
        // Across by a hair more or less, so that both ends are on whole pixels. So are the cap and the edge of the level.
        float across = Math.round(WIDTH * unit) / WIDTH;
        canvas.scale(across, unit);
        int layer = mark == null ? -1 : canvas.saveLayer(-10, -1, WIDTH + 10, HEIGHT + 1, null);
        // Right to left, the cap or mark comes first.
        if (rtl) canvas.translate(mark == null ? GAP + CAP : MARK, 0);
        paint.setColor(back);
        canvas.drawPath(body, paint);
        if (mark == null) {
            // The cap fills last, so it only takes the fill's colour once the battery is full.
            int moved = canvas.save();
            canvas.translate(rtl ? -GAP : WIDTH + GAP, Math.round((HEIGHT - CAP_HEIGHT) / 2 * unit) / unit);
            if (rtl) canvas.scale(-1, 1);
            paint.setColor(full ? fill : back);
            canvas.drawPath(cap, paint);
            canvas.restoreToCount(moved);
        }
        float reach = full ? WIDTH : (float) Math.round(Math.ceil(level / 100f * WIDTH) * across) / across;
        if (reach > 0) {
            int clipped = canvas.save();
            canvas.clipRect(rtl ? WIDTH - reach : 0, 0, rtl ? WIDTH : reach, HEIGHT);
            // Replace, or the part under the fill would show the background through its edge.
            paint.setColor(fill);
            canvas.drawPath(body, paint);
            canvas.restoreToCount(clipped);
        }
        number(canvas, level, ink);
        if (mark != null) {
            canvas.translate(rtl ? mark.width * -0.8f : WIDTH - mark.width * 0.2f, (HEIGHT - mark.height) / 2);
            canvas.drawPath(mark.path, eraser);
            paint.setColor(white ? Color.WHITE : Color.BLACK);
            canvas.drawPath(mark.path, paint);
            canvas.restoreToCount(layer);
        }
        canvas.restoreToCount(save);
    }

    private void number(Canvas canvas, int level, int ink) {
        String text = Integer.toString(level);
        float wide = SPACING * (text.length() - 1);
        for (int i = 0; i < text.length(); i++) wide += digits[text.charAt(i) - '0'].width;
        float x = (WIDTH - wide) / 2;
        paint.setColor(ink);
        for (int i = 0; i < text.length(); i++) {
            Glyph g = digits[text.charAt(i) - '0'];
            int save = canvas.save();
            canvas.translate(x, (HEIGHT - g.height) / 2);
            canvas.drawPath(g.path, paint);
            canvas.restoreToCount(save);
            x += g.width + SPACING;
        }
    }

    /**
     * Stands in for one of One UI's battery marks.
     *
     * One UI turns the mark into a bitmap before the battery is painted, and the bitmap is all that reaches the
     * painting code. So a mark also leaves a pixel in the corner, far too faint to see, that says which one it is.
     */
    public Drawable mark(Sign sign, int width, int height) { return new Mark(mark(sign) == null ? alert : mark(sign), sign, width, height); }

    /** Reads that pixel back. */
    public static Sign read(Bitmap mark) {
        if (mark == null || mark.getWidth() < 4) return Sign.NONE;
        int n = Color.alpha(mark.getPixel(0, 0));
        return n < Sign.values().length ? Sign.values()[n] : Sign.NONE;
    }

    private static final class Mark extends Drawable {
        private final Glyph glyph;
        private final Sign sign;
        private final int width, height;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), pixel = new Paint();

        Mark(Glyph glyph, Sign sign, int width, int height) {
            this.glyph = glyph;
            this.sign = sign;
            this.width = width;
            this.height = height;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            float unit = Math.min(b.width() / glyph.width, b.height() / glyph.height) * 0.9f;
            int save = canvas.save();
            canvas.translate(b.exactCenterX() - glyph.width * unit / 2, b.exactCenterY() - glyph.height * unit / 2);
            canvas.scale(unit, unit);
            canvas.drawPath(glyph.path, paint);
            canvas.restoreToCount(save);
            pixel.setColor(Color.argb(sign.ordinal(), 0, 0, 0));
            canvas.drawRect(new RectF(b.left, b.top, b.left + 1, b.top + 1), pixel);
        }

        @Override public int getIntrinsicWidth() { return width; }

        @Override public int getIntrinsicHeight() { return height; }

        @Override public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter filter) {
            paint.setColorFilter(filter);
            invalidateSelf();
        }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
