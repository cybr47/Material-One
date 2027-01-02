package com.quinnobc.materialone.ui;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.SweepGradient;

import com.quinnobc.materialone.core.ClockLook;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.draw.Ink;

import java.util.function.Supplier;

/** One choice for the clock's color, the way the sliders have it: that one, and what goes with it. */
final class InkSample extends Sample {
    private static final int[] WHEEL = {0xFFFF5D5D, 0xFFFFC73B, 0xFF63D471, 0xFF3BC9DB, 0xFF5B7CFA, 0xFFD65DB1, 0xFFFF5D5D};

    private final Supplier<ClockLook> now;
    private final int choice;

    InkSample(Resources res, boolean night, Supplier<ClockLook> now, int choice) {
        super(res, night);
        this.now = now;
        this.choice = choice;
    }

    @Override void picture(Canvas canvas, RectF box) {
        ClockLook look = now.get();
        Ink ink = Ink.of(res, look.color(choice, look.own), false, 0);
        float least = Math.min(box.width(), box.height());
        if (choice == Prefs.CLOCK_OWN) {
            // All of them around the one that was picked.
            paint.setShader(new SweepGradient(box.centerX(), box.centerY(), WHEEL, null));
            canvas.drawRect(box, paint);
            paint.setShader(null);
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(box.centerX(), box.centerY(), least * 0.34f, paint);
            paint.setColor(ink.main);
            canvas.drawCircle(box.centerX(), box.centerY(), least * 0.28f, paint);
            return;
        }
        paint.setColor(ink.main);
        canvas.drawRect(box, paint);
        paint.setColor(ink.soft);
        canvas.drawCircle(box.right - box.width() * 0.2f, box.bottom - box.height() * 0.2f, least * 0.34f, paint);
    }
}
