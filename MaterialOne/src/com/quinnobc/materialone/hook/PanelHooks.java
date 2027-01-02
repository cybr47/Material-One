package com.quinnobc.materialone.hook;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewParent;
import android.widget.AbsSeekBar;
import android.widget.ImageView;
import android.widget.TextView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.draw.BigSlider;
import com.quinnobc.materialone.draw.TileShape;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Pixel shapes for quick settings.
 *
 * One UI has two panels. The compact row above the notifications is ordinary views, so it gets new drawables.
 * The full panel is Compose, where nearly everything passes through two functions: BoxWithOutline paints every
 * tile, icon circle and bar container, and drawBidirectionalBar... paints the brightness and volume bars.
 *
 * Colours come from SystemUI's own resources, so this works with "Shade and quick settings" on or off.
 */
final class PanelHooks {
    static final String UI = "com.android.systemui.";
    static final String QP = UI + "samsung.quicksetting.ui.";
    static final String TILES = QP + "tiles.";
    private static final String BARS = TILES + "BidirectionalBarKt";
    private static final String BOX = QP + "common.uielement.BoxWithOutlineKt";
    private static final String HEADER = QP + "panel.SecQuickSettingHeaderKt";
    private static final String QS_UTIL = UI + "samsung.quicksetting.SecQSPanelComposeUtilKt";
    private static final String CLICK = "androidx.compose.foundation.ClickableKt";
    /**
     * The wide tiles where Google fills just the icon, because the rest opens a page. One UI has more with a page behind the label, but on a Pixel
     * those fill in completely. Tapping the icon or the label still does what it did.
     */
    static final List<String> SPLIT = Arrays.asList("Wifi", "Bluetooth", "MobileData", "Dnd");

    private static final long CLEAR = 0L;

    private PanelHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("tile shape", () -> compactTiles(loader));
        TopTiles.hook(loader);
        Entry.guard("brightness bar", () -> compactBar(loader));
        Entry.guard("shade header", () -> compactHeader(loader));
        // Each looks up only what it needs, so one missing piece can't take the others down.
        Entry.guard("quick panel tiles", () -> tiles(loader, new Compose(loader), new Fade(loader)));
        PanelSizes.hook(loader);
        Entry.guard("quick panel bars", () -> bars(loader, new Compose(loader), new Ink(loader)));
        Entry.guard("quick panel bar icon", () -> barIcon(loader));
        Entry.guard("quick panel volume icon", () -> VolumeIcon.hook(loader, new Compose(loader), BARS));
        Entry.guard("quick panel header", () -> header(loader, new Compose(loader)));
        Entry.guard("quick panel scrolling", () -> clearHeader(loader));
    }

    // ---- colours

    private static Context systemUi;
    private static final Map<String, Integer> IDS = new HashMap<>();

    static Context app() {
        if (systemUi == null) systemUi = (Context) XposedHelpers.callStaticMethod(XposedHelpers.findClass("android.app.ActivityThread", null), "currentApplication");
        return systemUi;
    }

    static Resources resources() { return app().getResources(); }

    private static int color(Resources res, String name) {
        Integer id = IDS.get(name);
        if (id == null) IDS.put(name, id = res.getIdentifier(name, "color", ShadeHooks.SYSTEMUI));
        return id == 0 ? 0 : res.getColor(id, null);
    }

    static int on(Resources res) { return color(res, "qs_tile_round_background_on"); }

    static int onInk(Resources res) { return color(res, "qs_tile_icon_on_dim_tint_color") | 0xFF000000; }

    static int off(Resources res) { return color(res, "qs_tile_round_background_off"); }

    /** Icons and labels on a tile that's off: dark in light mode, light in dark mode. */
    static int offInk(Resources res) { return color(res, "qs_tile_icon_off_tint_color") | 0xFF000000; }

    static int fill(Resources res) { return color(res, "tw_progress_color_control_activated"); }

    /** Solid, or an app shows through the empty part while the panel steps aside for the bar. */
    static int track(Resources res) {
        int track = color(res, "tw_progress_color_control_normal"), panel = Overrides.sheet(res, !ShadeHooks.paper(res));
        return Palette.blend(panel | 0xFF000000, track | 0xFF000000, Color.alpha(track) / 255f);
    }

    /** The handle sits on the panel. On One UI's own, which is dark in light mode too, a dark fill needs a pale one. */
    static int handle(Resources res) {
        if (ShadeHooks.paper(res)) return fill(res);
        int fill = fill(res), track = track(res) | 0xFF000000;
        return Color.luminance(fill) > 0.25f || Color.luminance(track) < 0.4f ? fill : track;
    }

    // ---- the compact row

    private static void compactTiles(ClassLoader loader) {
        XposedBridge.hookAllConstructors(XposedHelpers.findClass(UI + "qs.tileimpl.SecQSCommonTileView", loader), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("tile shape", () -> {
                    ImageView view = (ImageView) XposedHelpers.getObjectField(param.thisObject, "tileBg");
                    Drawable oval = view == null ? null : view.getDrawable();
                    // One constructor calls the other, so this can run twice.
                    if (oval != null && !(oval instanceof TileShape)) view.setImageDrawable(new TileShape(oval.getIntrinsicWidth(), color -> byState && color == on(view.getResources())));
                });
            }
        });
    }

    private static void compactBar(ClassLoader loader) {
        Class<?> bar = XposedHelpers.findClass(UI + "settings.brightness.ToggleSeekBar", loader);
        XposedHelpers.findAndHookMethod(AbsSeekBar.class, "onDraw", Canvas.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (!bar.isInstance(param.thisObject)) return;
                Entry.guard("brightness bar", () -> {
                    drawCompact((AbsSeekBar) param.thisObject, (Canvas) param.args[0]);
                    param.setResult(null);
                });
            }
        });
        // This view rounds the bar's corners into a pill. The new track rounds its own.
        XposedBridge.hookAllConstructors(XposedHelpers.findClass(UI + "qs.bar.BrightnessVolumeRoundedView", loader), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) { XposedHelpers.setIntField(param.thisObject, "mRadius", 0); }
        });
        // One UI's sun is an animation. The new bar draws the same one, so that it can make room for the handle.
        XposedHelpers.findAndHookMethod(UI + "settings.brightness.BrightnessAnimationIcon", loader, "init", Context.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("brightness icon", () -> {
                    View sun = (View) XposedHelpers.getObjectField(param.thisObject, "brightnessIcon");
                    if (sun == null) return;
                    Object everything = XposedHelpers.findClass("com.airbnb.lottie.model.KeyPath", loader)
                            .getConstructor(String[].class).newInstance((Object) new String[]{"**"});
                    Object filter = XposedHelpers.getStaticObjectField(XposedHelpers.findClass("com.airbnb.lottie.LottieProperty", loader), "COLOR_FILTER");
                    Class<?> callback = XposedHelpers.findClass("com.airbnb.lottie.value.LottieValueCallback", loader);
                    Object ink = callback.getConstructor(Object.class).newInstance(NOTHING);
                    sun.getClass().getMethod("addValueCallback", everything.getClass(), Object.class, callback).invoke(sun, everything, filter, ink);
                });
            }
        });
    }

    /** One UI's own sun is painted with this, so nothing of it is left and everything around it goes on as before. */
    private static final ColorFilter NOTHING = new PorterDuffColorFilter(0, PorterDuff.Mode.SRC_IN);

    /** How far the sun is from the start of the bar on One UI, in dp: in the small header, and in the full panel on a lying and a standing bar. */
    private static final float COMPACT_SIDE = 6, SIDE = 12, FOOT = 6;

    /** The sun on the filled part. */
    private static int sunInk(Resources res) { return color(res, "animated_brightness_sun_icon_color") | 0xFF000000; }

    static void drawCompact(AbsSeekBar bar, Canvas canvas) {
        Resources res = bar.getResources();
        int range = bar.getMax() - bar.getMin();
        float f = range > 0 ? (bar.getProgress() - bar.getMin()) / (float) range : 0;
        BigSlider.brightness(canvas, bar.getWidth(), bar.getHeight(), f, false, bar.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL,
                fill(res), track(res), handle(res), sunInk(res), offInk(res), res.getDisplayMetrics().density, COMPACT_SIDE);

        // Three dots lie over the end of the bar. Nobody sees them any more, but a tap there still opens the same page.
        ImageView dots = dots(bar);
        if (dots != null && dots.getImageAlpha() != 0) dots.post(() -> dots.setImageAlpha(0));
    }

    /** The three-dot button lies over the end of the bar. */
    private static ImageView dots(View bar) {
        Object known = XposedHelpers.getAdditionalInstanceField(bar, "materialone_dots");
        if (known instanceof ImageView) return (ImageView) known;
        int id = bar.getResources().getIdentifier("brightness_detail", "id", ShadeHooks.SYSTEMUI);
        if (id == 0) return null;
        ViewParent parent = bar.getParent();
        for (int i = 0; i < 3 && parent instanceof View; i++, parent = parent.getParent()) {
            View found = ((View) parent).findViewById(id);
            if (!(found instanceof ImageView)) continue;
            XposedHelpers.setAdditionalInstanceField(bar, "materialone_dots", found);
            return (ImageView) found;
        }
        return null;
    }

    private static void compactHeader(ClassLoader loader) {
        for (String name : new String[]{"QSSettingsButton", "QSAIContentButton"}) {
            XposedHelpers.findAndHookMethod(UI + "qs.buttons." + name, loader, "onFinishInflate", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("shade header", () -> ((View) param.thisObject).setBackground(new Disc(((View) param.thisObject).getResources())));
                }
            });
        }
        XposedHelpers.findAndHookMethod(UI + "qs.SecQuickStatusBarHeader", loader, "onFinishInflate", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("shade header", () -> quiet((TextView) XposedHelpers.getObjectField(param.thisObject, "mDateView")));
            }
        });
    }

    static void quiet(TextView date) {
        if (date != null) date.setTextColor(Overrides.quiet(date.getResources(), !ShadeHooks.paper(date.getResources())));
    }

    /** The tonal circle behind a header button. Reads its colour as it draws, so it follows the wallpaper. */
    static final class Disc extends Drawable {
        private final Resources res;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int alpha = 255;

        Disc(Resources res) { this.res = res; }

        @Override public void draw(Canvas canvas) {
            paint.setColor(Palette.alpha(ShadeHooks.tile(res), alpha / 255f));
            canvas.drawCircle(getBounds().exactCenterX(), getBounds().exactCenterY(), Math.min(getBounds().width(), getBounds().height()) / 2f, paint);
        }

        @Override public void setAlpha(int a) { alpha = a; invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ---- the full panel

    /** The handful of Compose calls we make, looked up once. */
    static final class Compose {
        private final Method corners, stateValue;
        final Class<?> state;
        final Object circle;
        private final Object[] shapes = new Object[51];

        Compose(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> shapeKt = XposedHelpers.findClass("androidx.compose.foundation.shape.RoundedCornerShapeKt", loader);
            state = XposedHelpers.findClass("androidx.compose.runtime.State", loader);
            corners = Calls.find(shapeKt, "RoundedCornerShape", int.class);
            circle = shapeKt.getField("CircleShape").get(null);
            stateValue = Calls.find(state, "getValue");
        }

        static long pack(int color) { return (long) color << 32; }

        static int unpack(long color) { return (int) (color >>> 32); }

        /** 0 is a pill, 1 a rounded square. Shapes are reused so Compose can tell nothing changed. */
        Object shape(float square) throws ReflectiveOperationException {
            int percent = Math.round(100 * (TileShape.OFF + (TileShape.ON - TileShape.OFF) * Math.max(0, Math.min(BOX_SQUARE, square))));
            if (shapes[percent] == null) shapes[percent] = corners.invoke(null, percent);
            return shapes[percent];
        }

        Object square() throws ReflectiveOperationException {
            if (shapes[0] == null) shapes[0] = corners.invoke(null, 0);
            return shapes[0];
        }

        boolean owns(Object shape) {
            for (Object each : shapes) if (each == shape) return true;
            return false;
        }

        Object read(Object state) throws ReflectiveOperationException { return stateValue.invoke(state); }
    }

    /**
     * Small tiles never had a background, so nothing in One UI redraws one when dark mode or the wallpaper changes.
     * Tiles read this as they're composed, and it changes with the theme.
     */
    static final class Theme {
        private final Compose compose;
        private final Method make;
        private Object state;
        private int count;

        Theme(ClassLoader loader, Compose compose) throws ReflectiveOperationException {
            this.compose = compose;
            make = Calls.find(XposedHelpers.findClass("androidx.compose.runtime.SnapshotStateKt", loader), "mutableStateOf$default", Object.class);
        }

        void watch() throws ReflectiveOperationException {
            if (state == null) {
                state = make.invoke(null, count);
                app().registerComponentCallbacks(new android.content.ComponentCallbacks() {
                    @Override public void onConfigurationChanged(Configuration config) {
                        Entry.guard("quick panel theme", () -> XposedHelpers.callMethod(state, "setValue", ++count));
                    }

                    @Override public void onLowMemory() {}
                });
            }
            compose.read(state);
        }
    }

    /** Compose's own fades. Both are composables: each call site has to run them every time or not at all. */
    static final class Fade {
        private final Method color, number, value;

        Fade(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> composer = XposedHelpers.findClass("androidx.compose.runtime.Composer", loader);
            Class<?> spec = XposedHelpers.findClass("androidx.compose.animation.core.FiniteAnimationSpec", loader);
            color = Calls.find(XposedHelpers.findClass("androidx.compose.animation.SingleValueAnimationKt", loader), "animateColorAsState-euL9pac",
                    long.class, spec, String.class, composer, int.class, int.class);
            number = Calls.find(XposedHelpers.findClass("androidx.compose.animation.core.AnimateAsStateKt", loader), "animateFloatAsState",
                    float.class, spec, String.class, XposedHelpers.findClass("kotlin.jvm.functions.Function1", loader), composer, int.class, int.class);
            value = Calls.find(XposedHelpers.findClass("androidx.compose.runtime.State", loader), "getValue");
        }

        long to(long target, Object composer) throws ReflectiveOperationException {
            return XposedHelpers.getLongField(value.invoke(color.invoke(null, target, null, null, composer, 0, 14)), "value");
        }

        float to(float target, Object composer) throws ReflectiveOperationException {
            return (Float) value.invoke(number.invoke(null, target, null, null, null, composer, 0, 30));
        }
    }

    /** Gets an ordinary Canvas out of a Compose drawing. */
    static final class Ink {
        final Method size, density;
        private final Method drawContext;
        private Method canvas;
        private Field platform;

        Ink(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> scope = XposedHelpers.findClass("androidx.compose.ui.graphics.drawscope.DrawScope", loader);
            drawContext = Calls.find(scope, "getDrawContext");
            size = Calls.find(scope, "getSize-NH-jbRc");
            density = Calls.find(XposedHelpers.findClass("androidx.compose.ui.unit.Density", loader), "getDensity");
        }

        Canvas canvas(Object scope) throws ReflectiveOperationException {
            Object context = drawContext.invoke(scope);
            if (canvas == null) canvas = Calls.find(context.getClass(), "getCanvas");
            Object wrapper = canvas.invoke(context);
            if (platform == null) platform = XposedHelpers.findField(wrapper.getClass(), "internalCanvas");
            return (Canvas) platform.get(wrapper);
        }
    }

    /** Whether a tile's shape says that it's on. Set before the hooks go in. */
    static boolean byState = true;
    /** See {@link Compose#shape}: past 1 the corners go on getting smaller. */
    private static final float BOX_SQUARE = (TileShape.OFF - 16 / 56f) / (TileShape.OFF - TileShape.ON);

    /** What we know about a tile while the panel is being composed. */
    private static final class Tile {
        final Object state;
        final boolean split;
        /** One of its corners, for the edge everything in it is cut to. */
        Object corner;

        Tile(Object state, boolean split) { this.state = state; this.split = split; }

        /** Reads Compose state, so whoever asks is run again when the tile changes. 2 is on, 1 off, 0 unavailable. */
        int now(Compose compose) throws ReflectiveOperationException { return XposedHelpers.getIntField(compose.read(state), "state"); }

        boolean on(Compose compose) throws ReflectiveOperationException { return now(compose) == 2; }
    }

    /** The circle behind one tile's icon. */
    private static final class Spot {
        final Tile tile;
        /** Only a wide tile that has a page shows it. Everywhere else the whole tile is the button. */
        final boolean shown;
        /** On a small tile, where the tile hears that it's being pressed. Null on a wide one. */
        final Object press;
        /** How much more room there is around the picture, or NaN where One UI leaves none. */
        final float around;

        Spot(Tile tile, boolean shown, Object press, float around) { this.tile = tile; this.shown = shown; this.press = press; this.around = around; }
    }

    private static final Map<String, Tile> BY_ID = new HashMap<>();
    private static final Map<Object, Tile> BY_STATE = new WeakHashMap<>();
    /** By the Compose state that holds the circle's colour, which is all the icon is given. */
    private static final Map<Object, Spot> SPOTS = new WeakHashMap<>();
    private static final Map<Object, Boolean> PICKERS = new WeakHashMap<>();
    /** Set while a tile's background or icon is being composed. Everything here is on the main thread. */
    private static String filling;
    private static Spot icon;
    private static boolean inFill, fillingSmall, inButton, loggedTile, loggedBar;

    private static void tiles(ClassLoader loader, Compose compose, Fade fade) throws ReflectiveOperationException {
        Class<?> item = XposedHelpers.findClass(UI + "samsung.quicksetting.domain.model.items.QuickTile", loader);
        Class<?> tileState = XposedHelpers.findClass(UI + "plugins.qs.QSTile$State", loader);
        Class<?> picker = XposedHelpers.findClass(UI + "samsung.common.resources.ResourceColorPicker", loader);
        Class<?> sizes = XposedHelpers.findClass(UI + "qs.SecQSPanelResourcePicker", loader);
        Class<?> touch = XposedHelpers.findClass("androidx.compose.foundation.interaction.MutableInteractionSource", loader);
        Edge edge = new Edge(loader, compose);
        Theme theme = new Theme(loader, compose);

        // The tile's content, which knows both the tile and its state.
        List<Class<?>> bodies = lambdas(loader, TILES + "QuickTileKt", "Function3", item, picker, sizes);
        if (bodies.isEmpty()) throw new NoClassDefFoundError("tile content");
        for (Class<?> body : bodies) Calls.hook(body, "invoke", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("quick panel tiles", () -> remember(param.thisObject, item, tileState, touch, compose, edge));
            }
        });

        // Every tile has a background the size of the tile. One UI leaves it clear on small ones.
        Calls.hook(XposedHelpers.findClass(TILES + "IconTextTileBackgroundKt", loader), "IconTextTileBackground", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                inFill = true;
                // The tray of unused tiles shows the same ones, with a name under each. Those stay as they are.
                filling = XposedHelpers.getBooleanField(param.args[0], "inAvailableGrid") ? null : (String) param.args[1];
                fillingSmall = small(param.args[0]);
            }

            @Override protected void afterHookedMethod(MethodHookParam param) { inFill = false; }
        });

        // (modifier, colour, outline colour, icon, ...): the colours are functions that read one state each
        Calls.hook(XposedHelpers.findClass(TILES + "RoundIconKt", loader), "RoundIcon-It-hVyY", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("quick panel icons", () -> {
                    Object color = param.args[1] == null ? null : field(param.args[1], compose.state);
                    icon = color == null ? null : SPOTS.get(color);
                    if (icon == null || icon.around == 0) return;
                    float now = (Float) param.args[8];
                    int last = param.args.length - 1;
                    // Compose runs it again by itself when the tile changes, with what it was given here the first time. It marks that with the lowest bit.
                    if (((Integer) param.args[last - 1] & 1) != 0) return;
                    // A bit in the last number says that this one was left out.
                    boolean none = Float.isNaN(now) || ((Integer) param.args[last] & 0x100) != 0;
                    param.args[8] = (none ? 0 : now) + icon.around;
                    param.args[last] = (Integer) param.args[last] & ~0x100;
                });
            }

            @Override protected void afterHookedMethod(MethodHookParam param) { icon = null; }
        });

        // What shows under a finger. Icons have their own, a circle, so a small tile looked different pressed in the middle and at the
        // edge. There the icon now passes the press on to its tile and draws nothing.
        // (modifier, press, enabled, kind, shape, colour, padding, composer, changed, default)
        Calls.hook(XposedHelpers.findClass(QS_UTIL, loader), "qsRecoilEffect-cd68TDI", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Spot spot = icon;
                if (spot == null || spot.press == null && !spot.shown) return;
                Entry.guard("quick panel press", () -> {
                    int defaults = (Integer) param.args[9];
                    if (spot.press != null) {
                        param.args[1] = spot.press;
                        param.args[5] = CLEAR;
                        param.args[9] = defaults & ~16;
                    } else {
                        param.args[4] = compose.shape(!byState ? 1 : spot.tile.on(compose) ? BOX_SQUARE : 0);
                        param.args[9] = defaults & ~8;
                    }
                });
            }
        });
        ShadeHooks.unInline(XposedHelpers.findClass(TILES + "RoundIconKt", loader), "RoundIcon-It-hVyY");

        // (modifier, outline, width, outline colour, colour, shape, content, composer, ...)
        Calls.hook(XposedHelpers.findClass(BOX, loader), "BoxWithOutline-8QY48No", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("quick panel tiles", () -> {
                    Object before = param.args[5];
                    if (inFill) {
                        inFill = false;
                        fillTile(param.args, compose, fade, theme);
                    } else if (icon != null) {
                        Spot spot = icon;
                        icon = null;
                        iconCircle(param.args, spot, compose, fade, theme);
                    }
                    if (loggedTile || param.args[5] == before) return;
                    loggedTile = true;
                    Entry.log("quick panel tiles on screen, " + (Palette.isNight(resources()) ? "dark" : "light"));
                });
            }
        });

        // Icons of small tiles that are off use the panel's own white. Swapped just while a tile is composed.
        Class<?> tile = XposedHelpers.findClass(TILES + "QuickTileKt", loader);
        XposedBridge.hookAllConstructors(XposedHelpers.findClass(UI + "samsung.common.resources.ResourceColorPickerImpl", loader), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) { PICKERS.put(param.thisObject, true); }
        });
        Calls.hook(tile, "QuickTile", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("quick panel icons", () -> {
                    if (!XposedHelpers.getBooleanField(param.args[0], "inAvailableGrid")) param.setObjectExtra("undo", white(Compose.pack(offInk(resources()))));
                });
            }

            @Override protected void afterHookedMethod(MethodHookParam param) {
                Map<?, ?> undo = (Map<?, ?>) param.getObjectExtra("undo");
                if (undo != null) for (Map.Entry<?, ?> each : undo.entrySet()) XposedHelpers.setLongField(each.getKey(), "baseWhiteColor", (Long) each.getValue());
            }
        });
        // One UI fades an unavailable tile's icon from the colour it has when it's on.
        Class<?> colors = XposedHelpers.findClass(UI + "samsung.common.resources.ResourceColorPickerImpl", loader);
        Calls.hook(colors, "getTileIconColor-vNxB06k", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if ((Integer) param.args[0] == 0) Entry.guard("quick panel icons", () -> param.setResult(Compose.pack(Palette.alpha(offInk(resources()), UNAVAILABLE))));
            }
        });
        // ...and paints it grey inside a tile box.
        Calls.hook(colors, "getTileIconCircleColor-vNxB06k", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if ((Integer) param.args[0] == 0) Entry.guard("quick panel icons", () -> param.setResult(Compose.pack(off(resources()))));
            }
        });
        ShadeHooks.unInline(XposedHelpers.findClass(TILES + "QuickTileKt$QuickTile$iconColor$2$1", loader), "invoke");
        ShadeHooks.unInline(XposedHelpers.findClass(QP + "tilebox.QuickTileBoxItemLayoutKt", loader), "QuickTileBoxItemLayout");

        // Labels take their colour from two shared fields. They're swapped just while this label is composed.
        List<Class<?>> labels = lambdas(loader, TILES + "QuickTileKt", "Function2", picker, sizes, compose.state);
        if (labels.isEmpty()) throw new NoClassDefFoundError("tile label");
        for (Class<?> label : labels) Calls.hook(label, "invoke", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("quick panel labels", () -> param.setObjectExtra("undo", labelInk(param.thisObject, param.args[0], picker, tileState, compose, fade)));
            }

            @Override protected void afterHookedMethod(MethodHookParam param) {
                Object[] undo = (Object[]) param.getObjectExtra("undo");
                if (undo == null) return;
                XposedHelpers.setLongField(undo[0], "tileLabelMainColor", (Long) undo[1]);
                XposedHelpers.setLongField(undo[0], "tileLabelSubColor", (Long) undo[2]);
            }
        });
    }

    /** Material's strength for something that can't be used. */
    private static final float UNAVAILABLE = 0.38f;

    private static Map<Object, Long> white(long color) {
        Map<Object, Long> undo = new HashMap<>();
        for (Object picker : PICKERS.keySet()) {
            undo.put(picker, XposedHelpers.getLongField(picker, "baseWhiteColor"));
            XposedHelpers.setLongField(picker, "baseWhiteColor", color);
        }
        return undo;
    }

    /**
     * A static value read on first use. SystemUI isn't up yet when hooks go in, and setting one of its classes
     * up too early could leave it broken for good.
     */
    private static final class Late {
        private final ClassLoader loader;
        private final String owner, name;
        private boolean tried;
        private Object value;

        Late(ClassLoader loader, String owner, String name) { this.loader = loader; this.owner = owner; this.name = name; }

        Object get() {
            if (!tried) {
                tried = true;
                try {
                    value = XposedHelpers.getStaticObjectField(XposedHelpers.findClass(owner, loader), name);
                } catch (Throwable t) {
                    Entry.log("no " + name + ": " + t);
                }
            }
            return value;
        }
    }

    /**
     * One UI cuts every tile to a pill before anything of ours is drawn, which leaves a wide tile's squarer
     * corners looking bitten off. The cut comes from one shape object made for that tile, and by the time we see
     * it the cut is already set up with it, so the object itself is changed. It's also the shape a pressed tile lights up in.
     */
    private static final class Edge {
        private static final String[] CORNERS = {"topStart", "topEnd", "bottomEnd", "bottomStart"};
        private final Class<?> type;
        private final Compose compose;
        private final Field[] corners = new Field[CORNERS.length];
        private final ClassLoader loader;
        private final Class<?> size;

        Edge(ClassLoader loader, Compose compose) {
            this.loader = loader;
            size = XposedHelpers.findClass("androidx.compose.foundation.shape.CornerSize", loader);
            this.compose = compose;
            type = XposedHelpers.findClass("androidx.compose.foundation.shape.RoundedCornerShape", loader);
            for (int i = 0; i < CORNERS.length; i++) corners[i] = XposedHelpers.findField(type, CORNERS[i]);
        }

        /** @param tile whose state decides, or null where the size does */
        void fit(Object body, boolean small, Tile tile) throws ReflectiveOperationException {
            Object cut = field(body, type);
            // CircleShape is shared by all of SystemUI and the others are ours.
            if (cut == null || cut == compose.circle || compose.owns(cut)) return;
            if (tile != null && byState) {
                if (tile.corner == null) tile.corner = corner(tile);
                for (Field corner : corners) corner.set(cut, tile.corner);
                return;
            }
            Object ours = compose.shape(small ? 0 : 1);
            for (Field corner : corners) corner.set(cut, corner.get(ours));
        }

        /** Compose asks for the corner's size while it works out the edge, and does so again when a state that was read on the way changes. */
        private Object corner(Tile tile) {
            return Proxy.newProxyInstance(loader, new Class<?>[]{size}, (proxy, method, args) -> {
                if (method.getName().startsWith("toPx")) {
                    float part = TileShape.ON;
                    try {
                        part = tile.on(compose) ? TileShape.ON : TileShape.OFF;
                    } catch (Throwable t) {
                        Entry.guardOnce("tile edge", () -> { throw t; });
                    }
                    for (Object each : args) if (each instanceof Long) return part * Math.min(Float.intBitsToFloat((int) ((Long) each >> 32)), Float.intBitsToFloat((int) (long) (Long) each));
                    return 0f;
                }
                switch (method.getName()) {
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == args[0];
                    default: return "Material One";
                }
            });
        }
    }

    private static void remember(Object body, Class<?> item, Class<?> tileState, Class<?> touch, Compose compose, Edge edge) throws ReflectiveOperationException {
        Object scope = null;
        for (Field f : fields(body.getClass())) if (f.getType().getName().endsWith("SpannableGridTileScope")) scope = f.get(body);
        boolean small = scope != null && small(scope);
        Object quickTile = field(body, item), state = stateOf(body, tileState, compose);
        if (quickTile == null || state == null || XposedHelpers.getObjectField(quickTile, "availableItem") != null) {
            edge.fit(body, small, null);
            return;
        }
        String id = (String) XposedHelpers.getObjectField(quickTile, "id");
        Tile tile = BY_ID.get(id);
        if (tile == null || tile.state != state) {
            tile = new Tile(state, SPLIT.contains(XposedHelpers.callMethod(XposedHelpers.getObjectField(quickTile, "tile"), "getTileSpec")));
            BY_ID.put(id, tile);
            BY_STATE.put(state, tile);
        }
        edge.fit(body, small, tile);
        if (scope == null || XposedHelpers.getBooleanField(scope, "inAvailableGrid")) return;
        Object circle = circleOf(body, compose);
        if (circle == null) return;
        boolean shown = tile.split && !small;
        Object press = small ? field(body, touch) : null;
        // Pictures are 28dp in a wide tile and 32dp in a small one. One UI's fill less of their square, so they get 40 and 46.
        float around = !PanelSizes.tall(scope) ? 0 : small ? PanelSizes.INSIDE_SMALL : PanelSizes.INSIDE;
        Spot known = SPOTS.get(circle);
        if (known == null || known.tile != tile || known.shown != shown || known.press != press || known.around != around) SPOTS.put(circle, new Spot(tile, shown, press, around));
    }

    /** One cell. Wider and taller tiles get the rounded square. */
    static boolean small(Object scope) {
        long span = XposedHelpers.getLongField(scope, "spanSize");
        return (int) (span >> 32) == 1 && (int) span == 1;
    }

    private static final Map<Class<?>, List<Field>> STATES = new HashMap<>();

    /** The first of a tile's two colour states: the circle's, then its outline's. */
    private static Object circleOf(Object body, Compose compose) throws ReflectiveOperationException {
        for (Field f : STATES.computeIfAbsent(body.getClass(), type -> {
            List<Field> held = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                Field each = XposedHelpers.findFieldIfExists(type, "f$" + i);
                // Numbers can be missing: the compiler leaves a field out when it holds a constant.
                if (each == null) continue;
                if (compose.state.isAssignableFrom(each.getType())) held.add(each);
            }
            return held;
        })) {
            Object state = f.get(body), value = state == null ? null : compose.read(state);
            if (value != null && value.getClass().getName().equals("androidx.compose.ui.graphics.Color")) return state;
        }
        return null;
    }

    /**
     * Google's tiles: a pill that's off turns into a rounded square when it's on. The other way to tell them apart, which came first here, is that
     * wide ones are always square and small ones always pills. A wide tile with a page fills just its icon.
     */
    private static void fillTile(Object[] args, Compose compose, Fade fade, Theme theme) throws ReflectiveOperationException {
        long color = (Long) args[4];
        float square = fillingSmall ? 0 : 1;
        // Whatever happens in here, the two animations below must still run, or Compose loses its place.
        try {
            theme.watch();
            Tile tile = filling == null ? null : BY_ID.get(filling);
            if (tile != null) {
                Resources res = resources();
                int now = tile.now(compose);
                boolean whole = now == 2 && !(tile.split && Color.alpha(Compose.unpack(color)) > 0);
                color = Compose.pack(whole ? on(res) : now == 0 && Overrides.exact ? Palette.alpha(Palette.color(res, Role.SURFACE, !ShadeHooks.paper(res)), 0.18f) : off(res));
                if (byState) square = now == 2 ? 1 : 0;
            }
        } catch (Throwable t) {
            Entry.guard("tile background", () -> { throw t; });
        }
        // Without its room for an outline the tile gets exactly the size it should have. The tray's tiles keep theirs.
        if (filling != null) args[2] = 0f;
        args[4] = fade.to(color, args[7]);
        // Fades too, for a tile that's being resized.
        args[5] = compose.shape(fade.to(square, args[7]));
    }

    private static void iconCircle(Object[] args, Spot spot, Compose compose, Fade fade, Theme theme) throws ReflectiveOperationException {
        long color = CLEAR;
        float square = 1;
        try {
            theme.watch();
            Resources res = resources();
            boolean on = spot.tile.on(compose);
            if (spot.shown) color = Compose.pack(on ? on(res) : Overrides.exact ? Palette.mix(res, Palette.LAYER_2, !ShadeHooks.paper(res)) : Palette.alpha(offInk(res), 0.1f));
            // Google's 16dp on a box of 56, and a circle when it's off.
            if (byState) square = on ? BOX_SQUARE : 0;
        } catch (Throwable t) {
            Entry.guard("tile icon", () -> { throw t; });
        }
        args[2] = 0f;
        args[3] = CLEAR;
        args[4] = fade.to(color, args[7]);
        // A circle nobody sees shouldn't trim the corners of bigger icons either.
        square = byState ? fade.to(square, args[7]) : 1;
        args[5] = spot.shown ? compose.shape(square) : compose.square();
    }

    private static Object[] labelInk(Object label, Object composer, Class<?> picker, Class<?> tileState, Compose compose, Fade fade) throws ReflectiveOperationException {
        Object colors = field(label, picker), state = stateOf(label, tileState, compose);
        if (colors == null) return null;
        Tile tile = state == null ? null : BY_STATE.get(state);
        int now = tile == null ? 1 : tile.now(compose);
        long main = XposedHelpers.getLongField(colors, "tileLabelMainColor"), sub = XposedHelpers.getLongField(colors, "tileLabelSubColor");
        int ink = now == 2 && !tile.split ? onInk(resources()) : offInk(resources());
        if (now == 0) ink = Palette.alpha(ink, UNAVAILABLE);
        XposedHelpers.setLongField(colors, "tileLabelMainColor", fade.to(Compose.pack(ink), composer));
        // One UI's second line is 60%, which is hard to read on a tinted tile. Google's is as strong as the first.
        XposedHelpers.setLongField(colors, "tileLabelSubColor", fade.to(Compose.pack(Palette.alpha(ink, Overrides.exact ? 1 : 0.85f)), composer));
        return new Object[]{colors, main, sub};
    }

    private static void bars(ClassLoader loader, Compose compose, Ink pen) {
        // (scope, progress, vertical, direction, start colour, end colour, focus colour)
        Calls.hook(XposedHelpers.findClass(BARS, loader), "drawBidirectionalBarTrackProgressThumbContent-Uzs9YN0", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("quick panel bars", () -> {
                    Object scope = param.args[0];
                    long size = (Long) pen.size.invoke(scope);
                    float progress = ((Number) XposedHelpers.callMethod(param.args[1], "invoke")).floatValue();
                    Resources res = resources();
                    float w = Float.intBitsToFloat((int) (size >> 32)), h = Float.intBitsToFloat((int) size), dp = (Float) pen.density.invoke(scope);
                    boolean vertical = (Boolean) param.args[2], rtl = "Rtl".equals(((Enum<?>) param.args[3]).name());
                    boolean bright = BRIGHT.contains(param.args[1]);
                    VolumeIcon volume = bright ? null : VolumeIcon.of(param.args[1]);
                    if (volume != null) volume.level(w, h, progress, vertical, rtl, offInk(res), dp);
                    if (!bright) BigSlider.draw(pen.canvas(scope), w, h, progress, vertical, rtl, fill(res), track(res), handle(res), dp, volume != null);
                    else BigSlider.brightness(pen.canvas(scope), w, h, progress, vertical, rtl, fill(res), track(res), handle(res), sunInk(res), offInk(res), dp,
                            vertical ? FOOT : SIDE);
                    param.setResult(null);
                    if (!loggedBar) Entry.log("quick panel bars on screen");
                    loggedBar = true;
                });
            }
        });
        // The container was a grey pill that also clipped the bar. The new bar brings its own track.
        Late pill = new Late(loader, BARS, "PillShape");
        Calls.hook(XposedHelpers.findClass(BOX, loader), "BoxWithOutline-8QY48No", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[5] == null || param.args[5] != pill.get()) return;
                Entry.guard("quick panel bars", () -> {
                    param.args[5] = compose.square();
                    // The outline goes clear but stays: without it One UI draws the bar 1dp bigger on every side.
                    param.args[3] = CLEAR;
                    param.args[4] = CLEAR;
                });
            }
        });
    }

    /** The brightness bars in the full panel, known by the function each gets its level from. */
    private static final Set<Object> BRIGHT = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static boolean withSun, barText, square;

    private static void barIcon(ClassLoader loader) throws ReflectiveOperationException {
        // Every bar with an icon is put together here. The brightness bar's icon is an animation, the volume bar's isn't.
        Class<?> animation = XposedHelpers.findClass("com.airbnb.lottie.LottieComposition", loader), grid = XposedHelpers.findClass(QP + "base.spannablegrid.SpannableGridTileScope", loader);
        List<Class<?>> made = lambdas(loader, TILES + "IconProgressBarKt", "Function3", animation);
        if (made.isEmpty()) throw new NoClassDefFoundError("bar with an icon");
        for (Class<?> body : made) {
            Calls.hook(body, "invoke", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("quick panel bar icon", () -> {
                        withSun = field(param.thisObject, animation) != null;
                        barText = true;
                        // A square has no empty part, only a paler one.
                        Object tile = field(param.thisObject, grid);
                        square = tile != null && XposedHelpers.getLongField(tile, "spanSize") == (1L << 32 | 1);
                    });
                }
                @Override protected void afterHookedMethod(MethodHookParam param) { withSun = barText = false; }
            });
        }
        Calls.hook(XposedHelpers.findClass(BARS, loader), "BidirectionalBar-Ld4roP0", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (withSun) BRIGHT.add(param.args[1]);
            }
        });
        // The number is black, which is hard to read on a dark bar. It's at the far end, so it's on the empty part until the bar is nearly full.
        Class<?> composer = XposedHelpers.findClass("androidx.compose.runtime.Composer", loader), text = XposedHelpers.findClass("androidx.compose.material.TextKt", loader);
        for (Method m : text.getDeclaredMethods()) {
            int at = Arrays.asList(m.getParameterTypes()).indexOf(composer);
            if (!m.getName().equals("Text--4IGK_g") || m.getParameterTypes()[0] != String.class || at < 0) continue;
            XposedBridge.hookMethod(m, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (!barText || !(param.args[0] instanceof String) || !((String) param.args[0]).matches("\\d{1,3}")) return;
                    Entry.guardOnce("quick panel bar number", () -> {
                        Resources res = resources();
                        param.args[2] = Compose.pack(Integer.parseInt((String) param.args[0]) >= 90 || square ? sunInk(res) : offInk(res));
                        // One UI tells Compose that this color never changes. These three bits say otherwise.
                        param.args[at + 1] = (Integer) param.args[at + 1] & ~(7 << 7);
                    });
                }
            });
        }
        // One UI's own icon stays where it is and gets no color at all. The bar draws the same one.
        Class<?> bright = XposedHelpers.findClass(TILES + "BrightBarKt", loader);
        for (Method m : bright.getDeclaredMethods()) if (m.getName().startsWith("rememberColorFilterProperty")) ShadeHooks.unInline(bright, m.getName());
        Calls.hook(XposedHelpers.findClass("com.airbnb.lottie.compose.LottieDynamicPropertiesKt", loader), "rememberLottieDynamicProperty", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                String[] path = (String[]) param.args[2];
                if (path == null || path.length != 3 || !"normal 2".equals(path[1]) || !(param.args[1] instanceof ColorFilter)) return;
                param.args[2] = new String[]{"**"};
                param.args[1] = NOTHING;
            }
        });
    }

    private static void header(ClassLoader loader, Compose compose) throws ReflectiveOperationException {
        Method background = Calls.find(XposedHelpers.findClass("androidx.compose.foundation.BackgroundKt", loader), "background-bw27NRU",
                XposedHelpers.findClass("androidx.compose.ui.Modifier", loader), long.class, XposedHelpers.findClass("androidx.compose.ui.graphics.Shape", loader));
        Class<?> tip = XposedHelpers.findClass("androidx.compose.material3.TooltipState", loader);
        Class<?> touch = XposedHelpers.findClass("androidx.compose.foundation.interaction.MutableInteractionSource", loader);
        List<Class<?>> buttons = lambdas(loader, HEADER, "Function2", tip, touch, View.class);
        if (buttons.isEmpty()) throw new NoClassDefFoundError("header button");
        Theme theme = new Theme(loader, compose);
        for (Class<?> button : buttons) {
            Field ink = null;
            for (Field f : button.getDeclaredFields()) if (f.getType() == long.class) ink = f;
            Field color = ink;
            if (color != null) color.setAccessible(true);
            Calls.hook(button, "invoke", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    inButton = true;
                    LightPanel.enter();
                    // One UI looks this up once and never again.
                    if (color != null && Overrides.paper) Entry.guardOnce("quick panel header", () -> color.setLong(param.thisObject, Compose.pack(LightPanel.ink(resources()))));
                }
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    inButton = false;
                    LightPanel.leave();
                }
            });
            // The call we're after is a one-liner and may have been copied into this method.
            ShadeHooks.unInline(button, "invoke");
        }
        Calls.hook(XposedHelpers.findClass(CLICK, loader), "combinedClickable-auXiCPI$default", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (!inButton) return;
                inButton = false;
                Entry.guard("quick panel header", () -> {
                    theme.watch();
                    param.args[0] = background.invoke(null, param.args[0], Compose.pack(ShadeHooks.tile(resources())), compose.circle);
                });
            }
        });
        for (Class<?> text : lambdas(loader, HEADER, "Function1", Configuration.class, compose.state)) ShadeHooks.unInline(text, "invoke");
        XposedHelpers.findAndHookMethod(HEADER, loader, "HeaderContainer$applyStyle", TextView.class, Configuration.class, int.class, boolean.class,
                float.class, String.class, new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        // The clock is 600 and the date is 400.
                        Entry.guard("quick panel header", () -> {
                            TextView text = (TextView) param.args[0];
                            if ((Integer) param.args[2] < 500) quiet(text);
                            else if (Overrides.paper) text.setTextColor(LightPanel.ink(text.getResources()));
                        });
                    }
                });
    }

    // ---- scrolling

    /** How far above the end of the header the tiles are gone, in parts of the panel's height: 8px of 1800, below the clock and the buttons. */
    private static final float ABOVE = 0.004f;

    /**
     * Tiles scrolled up showed through the clock, the date and the buttons, because One UI only hides them from three quarters of the header's
     * height on (seven eighths when the panel is a pop-up). The volume, brightness and tile box pages do the same with their titles. The mask is
     * the same small gradient everywhere: clear, solid, solid, clear. Only where "clear" ends is moved, so nothing changes while the panel is at rest.
     */
    private static void clearHeader(ClassLoader loader) {
        Class<?> gradient = XposedHelpers.findClass("androidx.compose.ui.graphics.LinearGradient", loader);
        Calls.hook(XposedHelpers.findClass(UI + "samsung.common.FadeMaskKt", loader), "fadingEdge", new XC_MethodHook() {
            @SuppressWarnings("unchecked")
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (!gradient.isInstance(param.args[1])) return;
                Entry.guardOnce("quick panel scrolling", () -> {
                    List<Object> stops = (List<Object>) XposedHelpers.getObjectField(param.args[1], "stops");
                    if (stops == null || stops.size() != 4) return;
                    float from = (Float) stops.get(0), solid = (Float) stops.get(1), below = belowHeader(from, solid);
                    if (below <= from) return;
                    stops.set(0, below);
                    if (saidScroll) return;
                    saidScroll = true;
                    Entry.log(String.format(java.util.Locale.ROOT, "tiles are gone below the clock: from %.3f instead of %.3f, solid at %.3f", below, from, solid));
                });
            }
        });
    }

    private static boolean saidScroll;

    /** One UI's own sums backwards: the mask starts at 3/4 or 7/8 of the header and is solid 1% (tile box: 4%) after it. Anything else is left alone. */
    static float belowHeader(float from, float solid) {
        for (float part : new float[]{3 / 4f, 7 / 8f}) for (float after : new float[]{0.01f, 0.04f}) {
            float header = solid - after;
            if (from > 0 && Math.abs(header * part - from) < 0.0005f) return header - ABOVE;
        }
        return from;
    }

    // ---- finding compiler-made classes by what they hold, since their numbers change with every build

    static List<Class<?>> lambdas(ClassLoader loader, String owner, String type, Class<?>... holds) {
        List<Class<?>> found = new ArrayList<>();
        for (int i = 0, missing = 0; i < 80 && missing < 20; i++) {
            Class<?> c = XposedHelpers.findClassIfExists(owner + "$$ExternalSyntheticLambda" + i, loader);
            if (c == null) {
                missing++;
                continue;
            }
            boolean match = false;
            for (Class<?> face : c.getInterfaces()) if (face.getSimpleName().equals(type)) match = true;
            for (Class<?> hold : holds) if (match) match = has(c, hold);
            if (match) found.add(c);
        }
        return found;
    }

    private static boolean has(Class<?> c, Class<?> type) {
        for (Field f : c.getDeclaredFields()) if (f.getType() == type) return true;
        return false;
    }

    private static final Map<Class<?>, Field[]> FIELDS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Java makes a new copy of this list each time it's asked, and tiles ask every time they're composed. */
    static Field[] fields(Class<?> type) {
        return FIELDS.computeIfAbsent(type, t -> {
            Field[] all = t.getDeclaredFields();
            for (Field f : all) f.setAccessible(true);
            return all;
        });
    }

    static Object field(Object o, Class<?> type) throws IllegalAccessException {
        for (Field f : fields(o.getClass())) if (f.getType() == type) return f.get(o);
        return null;
    }

    /** The one Compose state among a lambda's fields that holds the tile's own state. */
    private static Object stateOf(Object o, Class<?> tileState, Compose compose) throws ReflectiveOperationException {
        for (Field f : fields(o.getClass())) {
            if (!compose.state.isAssignableFrom(f.getType())) continue;
            Object state = f.get(o);
            if (state != null && tileState.isInstance(compose.read(state))) return state;
        }
        return null;
    }
}
