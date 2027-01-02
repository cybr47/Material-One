package com.quinnobc.materialone.ui;

import static com.quinnobc.materialone.draw.LockPlan.*;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

import com.quinnobc.materialone.core.ClockLook;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.draw.Face;
import com.quinnobc.materialone.draw.Ink;

/** Four small lock screens with the clock as it's set: an empty one, one with At a Glance, one with notifications, and one with both. */
final class LockSample extends Drawable {
    /** In dp. */
    private static final float LABEL = 26, ROUND = 14;
    private static final String[] LABELS = {"Large", "With At a Glance", "With notifications", "With both"};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF(), card = new RectF();
    private final Path shape = new Path();
    private final Face.Spot spot = new Face.Spot();
    private final Resources res;
    private final boolean night;
    private final Typeface font;
    private final String date;
    private final float dp;
    private ClockLook shown;
    private Face face;
    private Ink ink;
    private boolean large, glance;

    LockSample(Resources res, boolean night, Typeface font, String date) {
        this.res = res;
        this.night = night;
        this.font = font;
        this.date = date;
        dp = res.getDisplayMetrics().density;
    }

    /** How high it has to be for a width. */
    static int high(int wide, float dp) { return Math.round(each(wide, dp) * HEIGHT / WIDTH + LABEL * dp); }

    private static float gap(float dp) { return 10 * dp; }

    /** They're smaller than there's room for when that's a lot. */
    private static float each(int wide, float dp) { return Math.min(120 * dp, (wide - 3 * gap(dp)) / 4); }

    void show(ClockLook look, boolean glance) {
        if (shown == null || shown.style != look.style || shown.weight != look.weight) face = ClockSample.face(res, look.style, look.weight);
        shown = look;
        ink = Ink.of(res, look, false, 0);
        large = look.large;
        this.glance = glance;
        invalidateSelf();
    }

    private int color(Role role, boolean dark) { return Palette.color(res, role, dark); }

    @Override public void draw(Canvas canvas) {
        if (face == null) return;
        float wide = each(getBounds().width(), dp), high = wide * HEIGHT / WIDTH, x = getBounds().exactCenterX() - 2 * wide - 1.5f * gap(dp);
        for (int i = 0; i < 4; i++) {
            box.set(x, getBounds().top, x + wide, getBounds().top + high);
            boolean with = i % 2 == 1 && glance;
            int save = canvas.save();
            shape.rewind();
            shape.addRoundRect(box, ROUND * dp, ROUND * dp, Path.Direction.CW);
            canvas.clipPath(shape);
            canvas.translate(box.left, box.top);
            canvas.scale(wide / WIDTH, wide / WIDTH);
            screen(canvas, i > 1, with);
            canvas.restoreToCount(save);
            words(canvas, i % 2 == 1 && !glance ? "At a Glance is off" : LABELS[i], box.centerX(), box.bottom + 17 * dp, 10.5f * dp, color(Role.ON_SURFACE_VARIANT, night), Paint.Align.CENTER);
            x += wide + gap(dp);
        }
    }

    /** Everything's in dp here, on a screen as large as the real one. */
    private void screen(Canvas canvas, boolean busy, boolean with) {
        int behind = color(Role.PRIMARY, false), white = 0xFFFFFFFF;
        paint.setShader(new LinearGradient(0, 0, WIDTH, HEIGHT, Palette.blend(behind, 0xFF000000, 0.45f), Palette.blend(behind, 0xFF000000, 0.8f), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, WIDTH, HEIGHT, paint);
        paint.setShader(null);
        boolean big = large && !busy;
        float size = Math.min(face.large(), WIDE * WIDTH / face.wide(ClockSample.TIME)), high = face.high() * size, top = MIDDLE * HEIGHT - high / 2;
        spot.small(LEFT, CLOCK - face.small() / 2, face.small()).large(WIDTH / 2, top, size).at(big ? 1 : 0);
        face.draw(canvas, ClockSample.TIME, spot, 0, ink, 1, 0);
        paint.clearShadowLayer();
        paint.setTypeface(font);
        paint.setTextSize(TEXT);
        float next = LEFT + face.width(ClockSample.TIME) * face.small() + NEXT, wide = paint.measureText(date);
        boolean under = next + wide > WIDEST * WIDTH;
        if (big) words(canvas, date, WIDTH / 2, stand(top + high + FOOT), TEXT, white, Paint.Align.CENTER);
        else words(canvas, date, under ? START : next, stand(under ? UNDER : (DATE + SKY) / 2), TEXT, white, Paint.Align.LEFT);
        float lower = under && !big ? LOWER : 0;
        if (with) {
            float middle = big ? GLANCE_LARGE : GLANCE_SMALL + lower;
            paint.setColor(white);
            canvas.drawCircle(START + ICON / 2, middle, ICON * 0.4f, paint);
            words(canvas, "Lunch at 12:30", START + ICON + 6.6f, middle + 18 * CAPITAL / 2, 18, white, Paint.Align.LEFT);
        }
        if (busy) cards(canvas, FIRST + lower + (with ? MORE : 0));
    }

    private static float stand(float middle) { return middle + TEXT * CAPITAL / 2; }

    private void cards(Canvas canvas, float top) {
        float each = 76, side = 16, gap = 2;
        for (int i = 0; i < 2; i++) {
            float y = top + i * (each + gap), middle = y + each / 2;
            card.set(side, y, WIDTH - side, y + each);
            // The corners between two of them are nearly square.
            float above = i == 0 ? 28 : 4, below = i == 0 ? 4 : 28;
            shape.rewind();
            shape.addRoundRect(card, new float[]{above, above, above, above, below, below, below, below}, Path.Direction.CW);
            paint.setColor(Palette.alpha(color(Role.PRIMARY_CONTAINER, night), 0.92f));
            canvas.drawPath(shape, paint);
            paint.setColor(color(Role.PRIMARY, night));
            canvas.drawCircle(side + 36, middle, 18, paint);
            paint.setColor(Palette.alpha(color(Role.ON_PRIMARY_CONTAINER, night), 0.7f));
            canvas.drawRoundRect(side + 72, middle - 16, side + 200, middle - 6, 5, 5, paint);
            paint.setColor(Palette.alpha(color(Role.ON_PRIMARY_CONTAINER, night), 0.35f));
            canvas.drawRoundRect(side + 72, middle + 5, WIDTH - side - 60, middle + 15, 5, 5, paint);
        }
    }

    private void words(Canvas canvas, String words, float x, float y, float size, int color, Paint.Align side) {
        paint.setTypeface(font);
        paint.setTextSize(size);
        paint.setTextAlign(side);
        paint.setColor(color);
        canvas.drawText(words, x, y, paint);
    }

    @Override public void setAlpha(int alpha) {}

    @Override public void setColorFilter(ColorFilter filter) {}

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
