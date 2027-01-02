package com.quinnobc.materialone.glance;

import android.graphics.drawable.Drawable;
import android.icu.text.MeasureFormat;
import android.icu.util.Measure;
import android.icu.util.MeasureUnit;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** One page of At a Glance: a big line, and small ones next to each other under it. */
public final class Card {
    /** An icon with a few words. */
    public static final class Bit {
        public final Drawable icon;
        public final boolean tint;
        public final CharSequence words;
        public final View.OnClickListener tap;

        /** @param tint whether the icon takes the text's color */
        public Bit(Drawable icon, boolean tint, CharSequence words, View.OnClickListener tap) {
            this.icon = icon;
            this.tint = tint;
            this.words = words;
            this.tap = tap;
        }
    }

    public final String key;
    /** The highest comes first. */
    public final int rank;
    public final CharSequence title;
    public final View.OnClickListener tap;
    public final List<Bit> bits = new ArrayList<>();
    /** For a running clock instead of a title: when it started or ends, on the phone's uptime, and which way it goes. */
    long base;
    int count;
    /** Someone else's finished page. */
    View view;

    public Card(String key, int rank, CharSequence title, View.OnClickListener tap) {
        this.key = key;
        this.rank = rank;
        this.title = title;
        this.tap = tap;
    }

    public Card add(Drawable icon, boolean tint, CharSequence words, View.OnClickListener tap) {
        bits.add(new Bit(icon, tint, words, tap));
        return this;
    }

    /** @param up a stopwatch, and not a timer */
    public Card clock(long base, boolean up) {
        this.base = base;
        count = up ? 1 : -1;
        return this;
    }

    public Card holding(View view) {
        this.view = view;
        return this;
    }

    /** @param rare it's only looked at once a minute, so seconds would be wrong most of the time */
    CharSequence title(boolean rare) {
        if (count == 0) return title;
        long seconds = Math.max(0, count > 0 ? (SystemClock.elapsedRealtime() - base) / 1000 : (base - SystemClock.elapsedRealtime() + 999) / 1000);
        if (rare) {
            long minutes = count > 0 ? seconds / 60 : (seconds + 59) / 60;
            MeasureFormat words = MeasureFormat.getInstance(Locale.getDefault(), MeasureFormat.FormatWidth.SHORT);
            Measure rest = new Measure(minutes % 60, MeasureUnit.MINUTE);
            return minutes < 60 ? words.format(rest) : words.formatMeasures(new Measure(minutes / 60, MeasureUnit.HOUR), rest);
        }
        return seconds >= 3600 ? String.format("%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60) : String.format("%02d:%02d", seconds / 60, seconds % 60);
    }

    /** Whether a page would come out the same. Of the icons only the weather can change without its words. */
    boolean same(Card other) {
        if (!key.equals(other.key) || !Objects.equals(text(title), text(other.title)) || count != other.count || base / 500 != other.base / 500 || view != other.view || bits.size() != other.bits.size()) return false;
        for (int i = 0; i < bits.size(); i++) {
            Bit a = bits.get(i), b = other.bits.get(i);
            if (!Objects.equals(text(a.words), text(b.words)) || !a.tint && !Objects.equals(a.icon, b.icon)) return false;
        }
        return true;
    }

    private static String text(CharSequence s) { return s == null ? null : s.toString(); }
}
