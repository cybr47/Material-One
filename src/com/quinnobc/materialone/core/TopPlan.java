package com.quinnobc.materialone.core;

import android.content.ContentResolver;
import android.content.res.Configuration;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The tiles above the notifications, as a Pixel has them: four columns, and a wide tile takes two.
 *
 * Which ones there are and their order is One UI's own list. It has no sizes, so the wide ones are kept here, in a setting of SystemUI's that's empty until
 * somebody has edited them.
 */
public final class TopPlan {
    private static final String KEY = "materialone_wide_tiles";
    public static final int COLUMNS = 4;
    /** Rows on the cover screen, and on the inner one, which has more room. */
    public static final int ROWS = 2, MORE_ROWS = 4;
    /** As many as there's ever room for. One UI only makes six. */
    public static final int MOST = COLUMNS * MORE_ROWS;
    /** The ones that have a second line, so they get the wide places first. */
    private static final List<String> WIDE_FIRST = Arrays.asList("Wifi", "Bluetooth", "MobileData", "Dnd", "SoundMode");

    private TopPlan() {}

    /** Null when nobody has picked any. */
    public static Set<String> chosen(ContentResolver resolver) {
        String saved = Settings.Secure.getString(resolver, KEY);
        if (saved == null) return null;
        Set<String> out = new HashSet<>();
        for (String each : saved.split(";")) if (!each.isEmpty()) out.add(each);
        return out;
    }

    public static void choose(ContentResolver resolver, Collection<String> wide) { Settings.Secure.putString(resolver, KEY, wide == null ? null : String.join(";", wide)); }

    /** For a list that nobody has edited: as many wide ones as it takes to fill two rows with the six that One UI shows. */
    public static Set<String> usual(List<String> tiles) {
        int cells = COLUMNS * ROWS, count = Math.min(tiles.size(), 6), wide = Math.min(count, cells - count);
        Set<String> out = new HashSet<>();
        for (String each : WIDE_FIRST) if (out.size() < wide && tiles.indexOf(each) >= 0 && tiles.indexOf(each) < count) out.add(each);
        for (String each : tiles.subList(0, count)) if (out.size() < wide) out.add(each);
        return out;
    }

    /** The order they're shown in while nobody has edited them: the wide ones first, so there are no gaps to fill. */
    public static List<String> usualOrder(List<String> tiles, Set<String> wide) {
        List<String> out = new ArrayList<>();
        for (String each : tiles) if (wide.contains(each)) out.add(each);
        for (String each : tiles) if (!wide.contains(each)) out.add(each);
        return out;
    }

    /**
     * Each one gets the first place it fits in, so a small one can move up into the gap a wide one has left.
     * @return column + columns * row for each, or -1 for those there's no room for
     */
    public static int[] places(boolean[] wide, int columns, int rows) {
        boolean[] taken = new boolean[columns * rows];
        int[] out = new int[wide.length];
        for (int i = 0; i < wide.length; i++) {
            out[i] = -1;
            for (int at = 0; at < taken.length && out[i] < 0; at++) {
                boolean fits = !taken[at] && (!wide[i] || at % columns < columns - 1 && !taken[at + 1]);
                if (!fits) continue;
                out[i] = at;
                taken[at] = true;
                if (wide[i]) taken[at + 1] = true;
            }
        }
        return out;
    }

    public static int rows(int[] places, int columns) {
        int last = -1;
        for (int each : places) last = Math.max(last, each / columns);
        return places.length == 0 ? 0 : last + 1;
    }

    public static boolean inner(Configuration now) { return now.smallestScreenWidthDp >= 600; }

    /** The cover screen on its side is as low as a hand: one row, but twice as long. */
    private static boolean flat(Configuration now) { return !inner(now) && now.orientation == Configuration.ORIENTATION_LANDSCAPE; }

    public static int columns(Configuration now) { return flat(now) ? 2 * COLUMNS : COLUMNS; }

    public static int rows(Configuration now) { return flat(now) ? 1 : inner(now) ? MORE_ROWS : ROWS; }
}
