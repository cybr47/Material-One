package com.quinnobc.materialone.draw;

import android.content.res.AssetManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/** The time in words: "nine" above "thirty". */
final class WordFace extends Face {
    private static final String[] SMALL = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
    private static final String[] TENS = {"", "", "twenty", "thirty", "forty", "fifty"};
    /** In the small one: how large the words are, and where the two lines stand. */
    private static final float WORDS = 0.56f, FIRST = 0.42f, SECOND = 0.97f;
    /** In the large one: from one line to the next, how high a word is without what hangs below it, and the space between the letters. */
    private static final float LINE = 1.02f, HIGH = 0.74f;

    private final Typeface[] fonts = new Typeface[5];

    WordFace(AssetManager assets, float heft) {
        float strong = 600 + (heft < 0 ? 400 : 300) * Math.max(-1, Math.min(1, heft)), thin = Math.max(200, strong * 0.6f);
        // Text can't change its weight little by little without being a new font every time.
        for (int i = 0; i < fonts.length; i++) fonts[i] = new Typeface.Builder(assets, "fonts/gsf_latin.ttf").setFontVariationSettings("'wght' " + Math.round(strong + (thin - strong) * i / (fonts.length - 1))).build();
        font(0);
    }

    private void font(float doze) {
        Typeface now = fonts[Math.round(doze * (fonts.length - 1))];
        if (paint.getTypeface() != now) paint.setTypeface(now);
        paint.setLetterSpacing(-0.02f);
    }

    private static String number(int n) { return n < 20 ? SMALL[n] : n % 10 == 0 ? TENS[n / 10] : TENS[n / 10] + "-" + SMALL[n % 10]; }

    private static String minutes(int minute) { return minute == 0 ? "o\u2019clock" : minute < 10 ? "oh " + SMALL[minute] : number(minute); }

    /** Long ones take two lines. */
    private static String[] lines(int minute) { return minute > 20 && minute % 10 != 0 ? new String[]{TENS[minute / 10], SMALL[minute % 10]} : new String[]{minutes(minute)}; }

    @Override public float small() { return 62; }

    @Override public float large() { return 80; }

    private float measure(String words, float size) {
        paint.setTextSize(100);
        return paint.measureText(words) / 100 * size;
    }

    /** Always the lock screen's, so nothing moves on the way to Always On Display. */
    @Override public float width(Time time) {
        font(0);
        return Math.max(measure(number(time.hour), WORDS), measure(minutes(time.minute), WORDS));
    }

    @Override public float wide(Time time) {
        font(0);
        float most = measure(number(time.hour), 1);
        for (String line : lines(time.minute)) most = Math.max(most, measure(line, 1));
        return most;
    }

    /** Always as high as three lines, so the date doesn't move every few minutes. */
    @Override public float high() { return 2 * LINE + HIGH; }

    @Override void draw(Canvas canvas, Time time, Spot spot, float doze, Ink ink) {
        font(doze);
        String[] lines = lines(time.minute);
        String hour = number(time.hour), all = minutes(time.minute);
        float first = spot.top + ((2 - lines.length) * LINE / 2 + HIGH) * spot.large, small = WORDS * spot.small;
        float size = spot.mix(small, spot.large);
        paint.setTextAlign(Paint.Align.LEFT);
        words(canvas, hour, spot.mix(spot.x, spot.middle - measure(hour, spot.large) / 2), spot.mix(spot.y + FIRST * spot.small, first), size, ink.main, 1);
        if (spot.t < 0.5f) words(canvas, all, spot.x, spot.y + SECOND * spot.small, small, ink.soft, 1 - 2 * spot.t);
        if (spot.t > 0.5f) for (int i = 0; i < lines.length; i++) words(canvas, lines[i], spot.middle - measure(lines[i], spot.large) / 2, first + (i + 1) * LINE * spot.large, spot.large, ink.soft, 2 * spot.t - 1);
    }

    private void words(Canvas canvas, String words, float x, float y, float size, int color, float shown) {
        Paint paint = ink(color, shown);
        paint.setTextSize(size);
        canvas.drawText(words, x, y, paint);
    }
}
