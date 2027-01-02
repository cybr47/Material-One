package com.quinnobc.materialone.draw;

import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;

/** Material's lock, drawn in two parts so the shackle can spring open. */
public final class LockGlyph extends M3Drawable {
    public enum Kind { CLOSED, OPEN, OPENING }

    /** What One UI's own artwork is painted in, for when nobody tints this. */
    private static final int PLAIN = 0xFFFAFAFA;

    private final Kind kind;
    private final Motion open;
    private final Path body = new Path(), shackle = new Path();
    private ColorStateList tint;
    private ColorFilter filter;

    public LockGlyph(Resources res, Kind kind) {
        super(res, false);
        this.kind = kind;
        open = new Motion(kind == Kind.OPEN ? 1 : 0, 260, 0.62f);
        // on a 24 grid
        body.addRoundRect(4.4f, 8.6f, 19.6f, 21.6f, 2.6f, 2.6f, Path.Direction.CW);
        body.addCircle(12, 15.1f, 1.9f, Path.Direction.CCW);
    }

    @Override protected M3Drawable copy() { return new LockGlyph(res, kind); }

    @Override public int getIntrinsicWidth() { return Math.round(24 * dp); }

    @Override public int getIntrinsicHeight() { return Math.round(24 * dp); }

    /** An image view restarts its drawable when it's handed over, which is when One UI wants the lock to open. */
    @Override public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = super.setVisible(visible, restart);
        if (kind == Kind.OPENING && visible && (changed || restart)) {
            open.snap(0);
            open.to(1);
            invalidateSelf();
        }
        return changed;
    }

    @Override public void setTintList(ColorStateList list) {
        tint = list;
        invalidateSelf();
    }

    @Override public void setColorFilter(ColorFilter f) {
        filter = f;
        invalidateSelf();
    }

    @Override public ColorFilter getColorFilter() { return filter; }

    @Override public void draw(Canvas canvas) {
        boolean more = open.step();
        Rect b = getBounds();
        // One UI's lock fills a little over half of its box, and Material's sits the same way on its grid.
        float unit = Math.min(b.width(), b.height()) / 24f * 0.92f, t = open.value();
        int save = canvas.save();
        canvas.translate(b.exactCenterX() - 12 * unit, b.exactCenterY() - 12.4f * unit);
        canvas.scale(unit, unit);
        paint.setColorFilter(filter);
        ink(tint != null ? tint.getColorForState(getState(), tint.getDefaultColor()) : PLAIN);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(body, paint);
        // The left leg lets go of the body and the whole shackle lifts.
        float lift = 1.7f * t, leg = 9.4f - 3.1f * Math.max(0, t);
        shackle.rewind();
        shackle.moveTo(8.1f, leg - lift * 0.3f);
        shackle.lineTo(8.1f, 6.5f - lift);
        shackle.arcTo(8.1f, 2.6f - lift, 15.9f, 10.4f - lift, 180, 180, false);
        shackle.lineTo(15.9f, 9.4f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.1f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawPath(shackle, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.restoreToCount(save);
        if (more) invalidateSelf();
    }
}
