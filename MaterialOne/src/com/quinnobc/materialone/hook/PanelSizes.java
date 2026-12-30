package com.quinnobc.materialone.hook;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Gives the full quick panel Google's proportions. PanelHooks does the shapes and colours.
 *
 * Google tells tiles apart by size: a small one is a pill, 1.24 times as wide as it's tall, and a wide one is a
 * rounded rectangle. One UI makes small tiles exactly square and puts them in taller rows. Everything here changes a
 * number One UI works with, so moving, resizing and folding still go through its own layout code.
 */
final class PanelSizes {
    private static final String GRID = PanelHooks.QP + "base.spannablegrid.";
    private static final String ITEM = PanelHooks.QP + "tilebox.QuickTileBoxItemLayoutKt";
    private static final String ICON = PanelHooks.TILES + "RoundIconKt";
    private static final String TILE = PanelHooks.TILES + "IconTextTileKt";

    /** Google's small tile, width over height. */
    static final float PILL = 1.24f;
    /** One UI's cells are 0.917 as tall as they're wide. This brings them to 0.83, which leaves a tile at 1.24. */
    static final float ROW = 0.905f;
    /** One UI has a mode with rows at 0.75 already. Those are low enough. */
    private static final float LOW = 0.8f;
    /** Smallest gap between two pills in the tile box, and the narrowest column that gets them, in dp. */
    private static final float GAP = 8, NARROW = 64;
    /** See {@link #times}, in dp. */
    static final float TIMES = 5.2f;
    private static final long ONE_CELL = 1L << 32 | 1;

    private static boolean loggedRows, loggedTile, shorter;

    private PanelSizes() {}

    static void hook(ClassLoader loader) {
        Entry.guard("quick panel rows", () -> rows(loader));
        Entry.guard("quick panel small tiles", () -> small(loader));
        Entry.guard("quick panel small icons", () -> centre(loader));
        Entry.guard("quick panel tile box", () -> box(loader));
        Entry.guard("media player times", () -> times(loader));
    }

    /** Every height in the panel is a number of rows, so bars and the player shrink along with the tiles. */
    private static void rows(ClassLoader loader) {
        Class<?> measurer = numbered(loader, GRID + "SpannableGridKt$SpannableGrid$", "$aspectRatio");
        XposedHelpers.findField(measurer, "$name");
        XposedBridge.hookAllConstructors(measurer, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("quick panel rows", () -> {
                    // The tray of unused tiles is the same kind of grid, with a name under each tile.
                    if (!"QuickPanel".equals(XposedHelpers.getObjectField(param.thisObject, "$name"))) return;
                    float ratio = XposedHelpers.getFloatField(param.thisObject, "$aspectRatio");
                    shorter = ratio > LOW;
                    if (shorter) XposedHelpers.setFloatField(param.thisObject, "$aspectRatio", ratio * ROW);
                    if (!loggedRows) Entry.log("quick panel rows: " + ratio + " to " + XposedHelpers.getFloatField(param.thisObject, "$aspectRatio"));
                    loggedRows = true;
                });
            }
        });
        ShadeHooks.unInline(XposedHelpers.findClass(GRID + "SpannableGridKt", loader), "SpannableGrid-I6XV8Ug");
    }

    /** One UI pads a one-cell tile left and right until it's square. The resize frame uses the same numbers. */
    private static void small(ClassLoader loader) {
        Class<?> item = XposedHelpers.findClass(PanelHooks.UI + "samsung.quicksetting.domain.model.items.QuickTile", loader);
        Class<?> grid = XposedHelpers.findClass(GRID + "SpannableGridTileKt", loader);
        // (item, span, size, density)
        Calls.hook(grid, "calculateQuickSettingTileResizeContentInsets-ICE2Fw8", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("quick panel small tiles", () -> {
                    if ((Long) param.args[1] != ONE_CELL || !item.isInstance(param.args[0])) return;
                    if (XposedHelpers.getObjectField(param.args[0], "availableItem") != null) return;
                    Object insets = param.getResult();
                    float side = XposedHelpers.getFloatField(insets, "top");
                    XposedHelpers.setFloatField(insets, "start", side);
                    XposedHelpers.setFloatField(insets, "end", side);
                    long size = (Long) param.args[2];
                    // The first ones come before anything has a size.
                    if (loggedTile || size == 0) return;
                    loggedTile = true;
                    Entry.log("quick panel cell " + Float.intBitsToFloat((int) (size >> 32)) + "x" + Float.intBitsToFloat((int) size));
                });
            }
        });
        ShadeHooks.unInline(grid, "QuickSettingGridTile-fBywRag");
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
