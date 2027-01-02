package com.quinnobc.materialone.hook;

import android.content.Context;
import android.content.res.Configuration;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Gives the full quick panel Google's sizes. PanelHooks does the shapes and colours.
 *
 * On a Pixel a tile is always 72dp tall with 8dp around it, and the screen's edges are 16dp away. One UI's rows grow with the
 * width, small tiles are exactly square, and on the cover screen a tenth of the width stays empty at the sides. Everything here
 * changes a number One UI works with, so moving, resizing and folding still go through its own layout code.
 */
final class PanelSizes {
    private static final String GRID = PanelHooks.QP + "base.spannablegrid.";
    private static final String ITEM = PanelHooks.QP + "tilebox.QuickTileBoxItemLayoutKt";
    private static final String ICON = PanelHooks.TILES + "RoundIconKt";
    private static final String TILE = PanelHooks.TILES + "IconTextTileKt";

    /** Google's small tile on a normal phone, width over height. */
    static final float PILL = 1.24f;
    /** One UI's cells are 0.917 as tall as they're wide. This brings them to 0.83, for when their width isn't known. */
    static final float ROW = 0.905f;
    /** One UI has a mode with rows at 0.75 already. Those are low enough. */
    private static final float LOW = 0.8f;
    /** Google's tile, what's around it, and the way to the screen's edge, in dp. */
    static final float TALL = 72, AROUND = 4, SIDE = 16;
    /** Inside a wide tile: the box with the icon, from the edge to it, from it to the words, and around the picture in it. */
    static final float BOX = 56, START = 8, WORDS = 6, INSIDE = 8, INSIDE_SMALL = 4.2f;
    /** One UI leaves room for an outline inside everything it draws a box around. Ours is clear, so it only looks like a bigger gap. Tiles do without it, see PanelHooks. */
    private static final float RIM = 1;
    /** Smallest gap between two pills in the tile box, and the narrowest column that gets them, in dp. */
    private static final float GAP = 8, NARROW = 64;
    /** See {@link #times}, in dp. */
    static final float TIMES = 5.2f;
    private static final long ONE_CELL = 1L << 32 | 1;

    private static boolean loggedRows, loggedMargins, shorter;

    private PanelSizes() {}

    static void hook(ClassLoader loader) {
        Entry.guard("shade margins", () -> margins(loader));
        Entry.guard("quick panel tile margins", () -> insets(loader));
        Entry.guard("quick panel wide tiles", () -> wide(loader));
        Entry.guard("quick panel rows", () -> rows(loader));
        Entry.guard("quick panel small icons", () -> centre(loader));
        Entry.guard("quick panel tile box", () -> box(loader));
        Entry.guard("media player times", () -> times(loader));
    }

    private interface Size { Object of(Context context, float dp) throws ReflectiveOperationException; }

    private static void size(Class<?> owner, String name, Size size) {
        Method found = null;
        for (Method m : owner.getDeclaredMethods()) if (m.getName().equals(name) && Arrays.asList(m.getParameterTypes()).contains(Context.class)) found = m;
        if (found == null) throw new NoSuchMethodError(name);
        int at = Arrays.asList(found.getParameterTypes()).indexOf(Context.class);
        XposedBridge.hookMethod(found, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("shade margins", () -> {
                    Context context = (Context) param.args[at];
                    if (context.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT) param.setResult(size.of(context, context.getResources().getDisplayMetrics().density));
                });
            }
        });
    }

    /**
     * One object answers for all sizes on the cover screen of a wide foldable: the panel, the cards, the clock and the row of round tiles. The others
     * (normal phones, the inner screen's small panel) keep One UI's margins.
     */
    private static void margins(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> cover = XposedHelpers.findClass(PanelHooks.UI + "qs.panelresource.SecQSPanelResourceWalletPicker", loader);
        Method width = Calls.find(XposedHelpers.findClass(PanelHooks.UI + "util.DeviceState", loader), "getDisplayWidth", Context.class);
        size(cover, "getPanelWidth", (context, dp) -> {
            int all = (Integer) width.invoke(null, context);
            if (!loggedMargins) Entry.log("shade margins: 16dp on a screen of " + Math.round(all / dp) + "dp");
            loggedMargins = true;
            return all;
        });
        size(cover, "getNotificationSidePadding", (context, dp) -> Math.round(SIDE * dp));
        size(cover, "getQQSPanelStartEndPadding", (context, dp) -> Math.round(SIDE * dp));
        size(cover, "getShadeHeaderSidePadding", (context, dp) -> Math.round(SIDE * dp));
        size(cover, "getPanelClockSidePadding", (context, dp) -> Math.round(SIDE * dp));
        size(cover, "getPanelSidePadding", (context, dp) -> Math.round((SIDE - AROUND) * dp));
    }

    /** Every height in the panel is a number of rows, so the player has as many times 80dp as it has rows. */
    private static void rows(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> measurer = numbered(loader, GRID + "SpannableGridKt$SpannableGrid$", "$aspectRatio"), scope = XposedHelpers.findClass("androidx.compose.ui.unit.Density", loader);
        XposedHelpers.findField(measurer, "$name");
        XposedHelpers.findField(measurer, "$columns");
        Method density = Calls.find(scope, "getDensity"), width = Calls.find(XposedHelpers.findClass("androidx.compose.ui.unit.Constraints", loader), "getMaxWidth-impl", long.class);
        XposedBridge.hookAllConstructors(measurer, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("quick panel rows", () -> {
                    // The tray of unused tiles is the same kind of grid, with a name under each tile.
                    if (!"QuickPanel".equals(XposedHelpers.getObjectField(param.thisObject, "$name"))) return;
                    float ratio = XposedHelpers.getFloatField(param.thisObject, "$aspectRatio");
                    shorter = ratio > LOW;
                    if (!shorter) return;
                    XposedHelpers.setAdditionalInstanceField(param.thisObject, OURS, ratio);
                    XposedHelpers.setFloatField(param.thisObject, "$aspectRatio", ratio * ROW);
                });
            }
        });
        // (scope, tiles, how much room there is)
        for (Method m : measurer.getDeclaredMethods()) if (m.getName().startsWith("measure-") && m.getParameterCount() == 3) XposedBridge.hookMethod(m, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("quick panel rows", () -> {
                    Object stock = XposedHelpers.getAdditionalInstanceField(param.thisObject, OURS);
                    if (stock == null) return;
                    int columns = XposedHelpers.getIntField(param.thisObject, "$columns"), room = (Integer) width.invoke(null, param.args[2]);
                    if (columns <= 0 || room <= 0 || room == Integer.MAX_VALUE) return;
                    float cell = room / (float) columns, ratio = Math.round((TALL + 2 * AROUND) * (Float) density.invoke(param.args[0])) / cell;
                    // A column as narrow as a tile is tall, or one as wide as four, isn't a panel that Google has.
                    if (ratio > 1.1f || ratio < 0.25f) ratio = (Float) stock * ROW;
                    XposedHelpers.setFloatField(param.thisObject, "$aspectRatio", ratio);
                    if (loggedRows) return;
                    loggedRows = true;
                    Entry.log(String.format(java.util.Locale.ROOT, "quick panel rows: %.3f to %.3f, %d columns of %.0fpx", (Float) stock, ratio, columns, cell));
                });
            }
        });
        ShadeHooks.unInline(XposedHelpers.findClass(GRID + "SpannableGridKt", loader), "SpannableGrid-I6XV8Ug");
    }

    private static final String OURS = "materialone_ratio";

    /**
     * What's left around a tile, a bar or the player: Google's 4dp, together with the rim if there is one. The resize frame uses the same numbers. One UI pads a one-cell
     * tile left and right until it's square. The brightness bar's handle is 52dp tall on a Pixel, and a bar standing upright stays as wide as it was in One
     * UI's narrower columns.
     */
    private static void insets(ClassLoader loader) throws ReflectiveOperationException {
        String items = PanelHooks.UI + "samsung.quicksetting.domain.model.items.";
        Class<?> grid = XposedHelpers.findClass(GRID + "SpannableGridTileKt", loader), tile = XposedHelpers.findClass(items + "QuickTile", loader),
                bright = XposedHelpers.findClass(items + "BrightBar", loader), sound = XposedHelpers.findClass(items + "VolumeBar", loader);
        Method density = Calls.find(XposedHelpers.findClass("androidx.compose.ui.unit.Density", loader), "getDensity");
        // (item, span, size, density)
        Calls.hook(grid, "calculateQuickSettingTileResizeContentInsets-ICE2Fw8", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("quick panel tile margins", () -> {
                    Object item = param.args[0], insets = param.getResult();
                    // The tray's tiles are drawn as One UI wants them.
                    if (tile.isInstance(item) && XposedHelpers.getObjectField(item, "availableItem") != null) return;
                    float side = XposedHelpers.getFloatField(insets, "start"), top = XposedHelpers.getFloatField(insets, "top");
                    if (top <= 0) return;
                    long span = (Long) param.args[1], size = (Long) param.args[2];
                    int across = (int) (span >> 32), down = (int) span;
                    if (span == ONE_CELL && tile.isInstance(item)) side = top;
                    else if (across != down && (bright.isInstance(item) || sound.isInstance(item))) {
                        float dp = (Float) density.invoke(param.args[3]), w = Float.intBitsToFloat((int) (size >> 32)) / dp, h = Float.intBitsToFloat((int) size) / dp;
                        if (down > across) side = Math.max(side, (w - UPRIGHT) / 2);
                        else if (h >= TALL) top = (h - HANDLE) / 2;
                    }
                    float rim = tile.isInstance(item) ? 0 : RIM;
                    for (String each : new String[]{"start", "end"}) XposedHelpers.setFloatField(insets, each, Math.max(0, side - rim));
                    for (String each : new String[]{"top", "bottom"}) XposedHelpers.setFloatField(insets, each, Math.max(0, top - rim));
                });
            }
        });
        ShadeHooks.unInline(grid, "QuickSettingGridTile-fBywRag");
    }

    /** How thick a bar with its handle is, in dp. */
    private static final float HANDLE = 52, UPRIGHT = 73;

    /** Whether a tile is as tall as on a Pixel. The big screen's panel has lower rows, and tiles there keep One UI's sizes inside. */
    static boolean tall(Object scope) {
        return Float.intBitsToFloat((int) XposedHelpers.getLongField(scope, "cellSize")) >= TALL * PanelHooks.resources().getDisplayMetrics().density;
    }

    /** (scope, modifier, icon, label, ..., from the edge to the icon, from the icon to the words, the icon's size, ...) */
    private static void wide(ClassLoader loader) {
        Class<?> tile = XposedHelpers.findClass(TILE, loader);
        Calls.hook(tile, "IconTextTile-v3dQN_U", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("quick panel wide tiles", () -> {
                    if (PanelHooks.small(param.args[0]) || XposedHelpers.getBooleanField(param.args[0], "inAvailableGrid") || !tall(param.args[0])) return;
                    param.args[4] = START;
                    param.args[5] = WORDS;
                    param.args[6] = BOX;
                });
            }
        });
        // One UI's words are 15 and 13 on the cover screen.
        Class<?> cover = XposedHelpers.findClass(PanelHooks.UI + "qs.panelresource.SecQSPanelResourceWalletPicker", loader);
        size(cover, "getTileLabelMainSp", (context, dp) -> 14f);
        size(cover, "getTileLabelSubSp", (context, dp) -> 12f);
    }

    /** One UI also places a small tile's icon as if the tile were square. Tiles in the tray are centred properly. */
    private static void centre(ClassLoader loader) {
        Class<?> measurer = numbered(loader, TILE + "$IconTextTile$", "$tileIsOneCell");
        XposedHelpers.findField(measurer, "$outOfGrid");
        XposedBridge.hookAllConstructors(measurer, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("quick panel small icons", () -> {
                    if (XposedHelpers.getBooleanField(param.thisObject, "$tileIsOneCell")) XposedHelpers.setBooleanField(param.thisObject, "$outOfGrid", true);
                });
            }
        });
        ShadeHooks.unInline(XposedHelpers.findClass(TILE, loader), "IconTextTile-v3dQN_U");
    }

    /**
     * One UI adds up what the player needs and leaves the times out if it comes to more than there is. Two of our rows are
     * 43px shorter, which puts it just over with the bigger text of a cover screen, though the sum pads every line of text
     * by 30%. This takes off what our rows cost, so the times show whenever they would have at One UI's height.
     */
    private static void times(ClassLoader loader) {
        Class<?> page = XposedHelpers.findClass(PanelHooks.QP + "media.MediaPlayerResources$MediaPageRes", loader);
        // (context, density, cell, full seek bar, full buttons, gap for the dots, cover screen)
        Calls.hook(page, "oneUI90MediaHeightCalculator-41Mh2aQ", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("media player times", () -> {
                    // Only the plainest layout, the one that decides on the times. The roomier ones really don't fit.
                    if ((Boolean) param.args[3] || (Boolean) param.args[4] || (Boolean) param.args[5] || !shorter) return;
                    param.setResult((Float) param.getResult() - TIMES);
                });
            }
        });
        for (Class<?> body : PanelHooks.lambdas(loader, PanelHooks.TILES + "MediaPlayerKt", "Function3")) ShadeHooks.unInline(body, "invoke");
    }

    /** Width of the column whose tile is being composed, in dp. */
    private static float column;
    private static boolean wide;

    /** Tiles inside a tile box are drawn as icons in a square of a fixed size. */
    private static void box(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> item = XposedHelpers.findClass(PanelHooks.UI + "samsung.quicksetting.domain.model.items.QuickTile", loader);
        Class<?> painter = XposedHelpers.findClass("androidx.compose.ui.graphics.painter.Painter", loader);
        List<Class<?>> bodies = PanelHooks.lambdas(loader, ITEM, "Function3", item, painter);
        if (bodies.isEmpty()) throw new NoClassDefFoundError("tile box item");
        Widen widen = new Widen(loader);

        for (Class<?> body : bodies) {
            Calls.hook(body, "invoke", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    // The function around this one holds the same things but isn't told the column's width.
                    if (!widen.measured.isInstance(param.args[0])) return;
                    Entry.guard("quick panel tile box", () -> column = (Float) widen.maxWidth.invoke(param.args[0]));
                }

                @Override protected void afterHookedMethod(MethodHookParam param) { column = 0; }
            });
            ShadeHooks.unInline(body, "invoke");
        }
        // (modifier, colour, outline colour, icon, tint, scale, ...)
        Calls.hook(XposedHelpers.findClass(ICON, loader), "RoundIcon-It-hVyY", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                wide = false;
                Entry.guard("quick panel tile box", () -> {
                    if (column >= NARROW) param.args[0] = widen.to(param.args[0], column - GAP);
                    // An icon that runs again on its own comes with the modifier it was given last time.
                    wide = widen.made.contains(param.args[0]);
                    if (wide && param.args[5] == widen.stretch) param.args[5] = widen.fit;
                });
            }

            @Override protected void afterHookedMethod(MethodHookParam param) { wide = false; }
        });
        Calls.hook(XposedHelpers.findClass("androidx.compose.foundation.layout.AspectRatioKt", loader), "aspectRatio", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (wide && (Float) param.args[1] == 1f) param.args[1] = PILL;
                wide = false;
            }
        });
        ShadeHooks.unInline(XposedHelpers.findClass(ICON, loader), "RoundIcon-It-hVyY");
    }

    /** Lets an icon grow sideways past the square it was given, up to a limit, without moving its neighbours. */
    private static final class Widen {
        final Class<?> measured;
        final Method maxWidth;
        final Object stretch, fit;
        /** Modifiers compare by value and every tile in a box gets the same one, so this stays tiny. */
        final Set<Object> made = new HashSet<>();
        private final Method free, limit;

        Widen(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> sizes = XposedHelpers.findClass("androidx.compose.foundation.layout.SizeKt", loader);
            Class<?> modifier = XposedHelpers.findClass("androidx.compose.ui.Modifier", loader);
            Class<?> across = XposedHelpers.findClass("androidx.compose.ui.Alignment$Horizontal", loader);
            free = Calls.find(sizes, "wrapContentWidth$default", modifier, across, boolean.class, int.class, Object.class);
            limit = Calls.find(sizes, "widthIn-VpY3zN4", modifier, float.class, float.class);
            measured = XposedHelpers.findClass("androidx.compose.foundation.layout.BoxWithConstraintsScope", loader);
            maxWidth = Calls.find(measured, "getMaxWidth-D9Ej5fM");
            Class<?> scales = XposedHelpers.findClass("androidx.compose.ui.layout.ContentScale$Companion", loader);
            stretch = XposedHelpers.getStaticObjectField(scales, "FillBounds");
            fit = XposedHelpers.getStaticObjectField(scales, "Fit");
        }

        Object to(Object modifier, float most) throws ReflectiveOperationException {
            // Centred, and free to be wider than the square: the last two arguments pick the defaults to use.
            Object out = limit.invoke(null, free.invoke(null, modifier, null, true, 1, null), Float.NaN, most);
            made.add(out);
            return out;
        }
    }

    /** A class the compiler numbered, like Outer$Function$18$1, found by a field only it has. */
    private static Class<?> numbered(ClassLoader loader, String prefix, String field) {
        for (int i = 1; i < 60; i++) {
            Class<?> c = XposedHelpers.findClassIfExists(prefix + i + "$1", loader);
            if (c != null && XposedHelpers.findFieldIfExists(c, field) != null) return c;
        }
        throw new NoClassDefFoundError(prefix + "?$1 with " + field);
    }
}
