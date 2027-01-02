package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;

/**
 * The sun on the brightness bar, where Android 17 has it: at the far end of the empty part, or at the end of the filled part once the
 * empty one gets too short. It has three phases, for up to 20%, from 80% and in between.
 *
 * Paths are Material Symbols (Rounded, weight 400; Apache 2.0). The numbers are those of AOSP's BrightnessSlider: 28dp with 6dp around
 * it in a 40dp bar, gone in 50 ms, and back in 100 ms after a wait of 33.
 */
public final class Sun {
    private static final String LOW = "M346,800L240,800Q207,800 183.5,776.5Q160,753 160,720L160,614L83,536Q72,524 66,509.5Q60,495 60,480Q60,465 66,450.5Q72,436 83,424L160,346L160,240Q160,207 183.5,183.5Q207,160 240,160L346,160L424,83Q436,72 450.5,66Q465,60 480,60Q495,60 509.5,66Q524,72 536,83L614,160L720,160Q753,160 776.5,183.5Q800,207 800,240L800,346L877,424Q888,436 894,450.5Q900,465 900,480Q900,495 894,509.5Q888,524 877,536L800,614L800,720Q800,753 776.5,776.5Q753,800 720,800L614,800L536,877Q524,888 509.5,894Q495,900 480,900Q465,900 450.5,894Q436,888 424,877L346,800ZM480,680Q563,680 621.5,621.5Q680,563 680,480Q680,397 621.5,338.5Q563,280 480,280Q397,280 338.5,338.5Q280,397 280,480Q280,563 338.5,621.5Q397,680 480,680ZM480,600Q430,600 395,565Q360,530 360,480Q360,430 395,395Q430,360 480,360Q530,360 565,395Q600,430 600,480Q600,530 565,565Q530,600 480,600ZM380,720L480,820L580,720L720,720L720,580L820,480L720,380L720,240L580,240L480,140L380,240L240,240L240,380L140,480L240,580L240,720L380,720Z",
            MEDIUM = "M346,800L240,800Q207,800 183.5,776.5Q160,753 160,720L160,614L83,536Q72,524 66,509.5Q60,495 60,480Q60,465 66,450.5Q72,436 83,424L160,346L160,240Q160,207 183.5,183.5Q207,160 240,160L346,160L424,83Q436,72 450.5,66Q465,60 480,60Q495,60 509.5,66Q524,72 536,83L614,160L720,160Q753,160 776.5,183.5Q800,207 800,240L800,346L877,424Q888,436 894,450.5Q900,465 900,480Q900,495 894,509.5Q888,524 877,536L800,614L800,720Q800,753 776.5,776.5Q753,800 720,800L614,800L536,877Q524,888 509.5,894Q495,900 480,900Q465,900 450.5,894Q436,888 424,877L346,800ZM380,720L480,820L580,720L720,720L720,580L820,480L720,380L720,240L580,240L480,140L380,240L240,240L240,380L140,480L240,580L240,720L380,720ZM480,680Q563,680 621.5,621.5Q680,563 680,480Q680,397 621.5,338.5Q563,280 480,280L480,680Z",
            HIGH = "M346,800L240,800Q207,800 183.5,776.5Q160,753 160,720L160,614L83,536Q72,524 66,509.5Q60,495 60,480Q60,465 66,450.5Q72,436 83,424L160,346L160,240Q160,207 183.5,183.5Q207,160 240,160L346,160L424,83Q436,72 450.5,66Q465,60 480,60Q495,60 509.5,66Q524,72 536,83L614,160L720,160Q753,160 776.5,183.5Q800,207 800,240L800,346L877,424Q888,436 894,450.5Q900,465 900,480Q900,495 894,509.5Q888,524 877,536L800,614L800,720Q800,753 776.5,776.5Q753,800 720,800L614,800L536,877Q524,888 509.5,894Q495,900 480,900Q465,900 450.5,894Q436,888 424,877L346,800ZM480,680Q563,680 621.5,621.5Q680,563 680,480Q680,397 621.5,338.5Q563,280 480,280Q397,280 338.5,338.5Q280,397 280,480Q280,563 338.5,621.5Q397,680 480,680ZM380,720L480,820L580,720L720,720L720,580L820,480L720,380L720,240L580,240L480,140L380,240L240,240L240,380L140,480L240,580L240,720L380,720ZM480,480L480,480L480,480L480,480L480,480L480,480L480,480L480,480L480,480L480,480L480,480L480,480L480,480L480,480L480,480L480,480L480,480Z";
    private static final float BOX = 960, TRACK = 40, SIZE = 28;
    private static final int OUT = 50, WAIT = 33, IN = 100;

    private static final Path[] SHAPES = new Path[3];
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path PATH = new Path();
    private static final Matrix PLACE = new Matrix();

    /** Asked for while the sun is on its way, once per frame. */
    private final Runnable again;
    /** On the filled part, or null before the first time. */
    private Boolean filled;
    private long since;

    public Sun(Runnable again) { this.again = again; }

    /** What's under it, and how to get from a place along the bar to one on the screen. */
    static final class Bar {
        float width, height;
        boolean vertical, reversed;
        int onFill, onTrack;

        float x(float along) { return vertical ? width / 2 : reversed ? width - along : along; }

        float y(float along) { return vertical ? height - along : height / 2; }
    }

    private static Path shape(float fraction) {
        int i = fraction <= 0.2f ? 0 : fraction >= 0.8f ? 2 : 1;
        if (SHAPES[i] == null) SHAPES[i] = StatusIcons.parse(i == 0 ? LOW : i == 1 ? MEDIUM : HIGH);
        return SHAPES[i];
    }

    /** {@code body} is how thick the bar is without its handle, {@code end} where the filled part ends, {@code start} where the empty one starts, and {@code last} the last place for the sun. */
    void draw(Canvas canvas, Bar bar, float body, float end, float start, float last, float fraction) {
        float size = body * SIZE / TRACK, pad = (body - size) / 2, free = last - start;
        // On a bar that's hardly longer than thick neither part has room. Then it goes to the longer one.
        boolean now = free <= body && (end > body || end > free);
        // Nor may it run into what's at the end of the bar.
        float onFill = Math.min(end, last);
        long time = SystemClock.uptimeMillis();
        if (filled == null || filled != now) {
            since = filled == null ? time - WAIT - IN : time;
            filled = now;
        }
        long gone = time - since;
        float in = Math.max(0, Math.min(1, (gone - WAIT) / (float) IN)), out = Math.max(0, 1 - gone / (float) OUT);
        Path shape = shape(fraction);
        put(canvas, shape, bar, (now ? onFill : last) - pad - size / 2, size, now ? bar.onFill : bar.onTrack, in);
        put(canvas, shape, bar, (now ? last : onFill) - pad - size / 2, size, now ? bar.onTrack : bar.onFill, out);
        if (gone < WAIT + IN) again.run();
    }

    /** In the middle of a bar that's shrunk to one square. */
    static void middle(Canvas canvas, Bar bar, float fraction) {
        float size = Math.min(bar.width, bar.height) * 0.45f;
        put(canvas, shape(fraction), bar, (bar.vertical ? bar.height : bar.width) / 2, size, bar.onFill, 1);
    }

    private static void put(Canvas canvas, Path shape, Bar bar, float along, float size, int color, float alpha) {
        if (alpha <= 0) return;
        PLACE.setScale(size / BOX, size / BOX);
        PLACE.postTranslate(bar.x(along) - size / 2, bar.y(along) - size / 2);
        shape.transform(PLACE, PATH);
        PAINT.setColor(color);
        PAINT.setAlpha(Math.round((color >>> 24) * alpha));
        canvas.drawPath(PATH, PAINT);
    }
}
