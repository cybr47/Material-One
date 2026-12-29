package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * The space between two rows of a list, as on a Pixel: a 2dp gap with small round corners on both sides. It's painted
 * over the rows in the page's color, which is how One UI rounds its own cards, so rows keep their size and their touch area.
 */
public final class Seams {
    private static final float GAP = 2, CORNER = 4;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();

    /** @param y where one row ends and the next begins */
    public void draw(Canvas canvas, int left, int right, int y, float dp, int page) {
        if (right <= left) return;
        int gap = Math.max(1, Math.round(GAP * dp));
        float top = y - gap / 2, bottom = top + gap, r = CORNER * dp;
        path.rewind();
        path.setFillType(Path.FillType.EVEN_ODD);
        path.addRect(left, top - r, right, bottom + r, Path.Direction.CW);
        // What's left of the row above, then of the row below. Only the ends facing the gap are round.
        box.set(left, top - r, right, top);
        path.addRoundRect(box, new float[]{0, 0, 0, 0, r, r, r, r}, Path.Direction.CW);
        box.set(left, bottom, right, bottom + r);
        path.addRoundRect(box, new float[]{r, r, r, r, 0, 0, 0, 0}, Path.Direction.CW);
        paint.setColor(page);
        canvas.drawPath(path, paint);
    }
}
