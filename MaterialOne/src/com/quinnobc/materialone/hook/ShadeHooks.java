package com.quinnobc.materialone.hook;

import android.app.Application;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Looper;
import android.view.View;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Wallpaper colour in the notification shade and quick settings, on top of One UI's own blur.
 *
 * Tile circles, icons, the brightness bar and the footer buttons are plain colour resources (see Overrides).
 * These aren't:
 *  - SecPanelBackground, a layer over the blur that One UI fades as you pull. It's hidden whenever blur is
 *    on, so we show it. The flag that hides it also sets how much the blur is darkened, so the flag itself is
 *    left alone and only the view changes.
 *  - Notification cards. With blur on, One UI gives each card its own blur and a fully transparent fill.
 *    We put the card colour back into that fill. Lock screen, media, live activity and app-coloured cards
 *    keep One UI's look.
 *  - The fill behind tiles, sliders and media, which One UI mixes from the wallpaper and darkens.
 *  - The unselected radio ring, a fixed dark grey while Color palette is on.
 *
 * One UI's panel is dark in light mode too, with white text. Here it's a light sheet then, the app drawer's, and
 * {@link LightPanel} and Overrides turn the text dark. Without quick settings' own section it stays dark in both.
 */
final class ShadeHooks {
    static final String SYSTEMUI = "com.android.systemui";
    private static final String LAYER = "com.android.systemui.statusbar.phone.SecPanelBackground";
    private static final String BINDER = "com.android.systemui.blur.ui.viewbinder.SecPanelBackgroundBinder";
    private static final String STATE =
            "com.android.systemui.blur.domain.interactor.SecDefaultPanelBackgroundDisplayInteractor$shouldShow$1";
    private static final String CARD = "com.android.systemui.statusbar.notification.row.ActivatableNotificationView";
    private static final String ROW = "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow";
    private static final String SOUND = "com.android.systemui.audio.soundcraft.view.SoundCraftViewComponent";
    private static final String CARD_COLORS = "noticolorpicker.NotificationColorPicker";
    private static final String RADIO = "com.samsung.sesl.compose.component.SeslRadioButtonColors";
    private static final String RADIO_USER = "com.android.systemui.samsung.quicksetting.ui.common.uielement.SecQsRadioButtonKt";
    private static final String TILE_COLOR =
            "com.android.systemui.blur.data.repository.ColoredBackgroundRepository$currentExtractedBackgroundColor$1";

    /** One UI's strength for the layer while blur is on. */
    private static final float STOCK = 0.3f;
    /** The least alpha a card has on the lock screen. */
    private static final int LOCKED = 0xE8;
    private static final int TILE = 0x2e, TILE_DARK = 0x80;
    private static final float TILE_LIGHT = 0.55f;
    /** SeslRadioButtonDefaults' ring colours, dark and light. */
    private static final int RING_DARK = 0xFF636368, RING_LIGHT = 0xFFA3A3A7;
    private static final String OURS = "materialone_fill";

    private static volatile Object binder;
    /** One UI's own answer to "show the layer?". */
    private static volatile boolean samsungShows;
    private static volatile boolean unlocked, code;
    private static boolean loggedLayer, loggedInline;
    /** In the shade and on the lock screen. */
    private static int loggedCards;

    private ShadeHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("shade background", () -> {
            XposedHelpers.findAndHookMethod(LAYER, loader, "setAlpha", float.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guard("shade background", () -> { if (!tintLayer((View) param.thisObject)) param.args[0] = 0f; });
                }

                @Override protected void afterHookedMethod(MethodHookParam param) {
                    View layer = (View) param.thisObject;
                    if (loggedLayer || layer.getVisibility() != View.VISIBLE || layer.getAlpha() < 0.2f) return;
                    loggedLayer = true;
                    Entry.log(String.format("shade background on screen at %.2f, %s", layer.getAlpha(), describe(layer.getBackground())));
                }
            });
            // One UI repaints the layer near-black on every theme and wallpaper change, even while it's open.
            XposedHelpers.findAndHookMethod(BINDER, loader, "updateBackgroundColor", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("shade background", () -> {
                        for (View layer : layers(param.thisObject)) if (layer != null) tintLayer(layer);
                        showLayer();
                        // The two modes also differ in strength, and otherwise that would wait for the next pull.
                        refade(param.thisObject);
                    });
                }
            });
            // setAlpha is tiny, so these two may have been compiled with a copy of it inside.
            unInline(XposedHelpers.findClass(BINDER, loader), "setAlpha");
            unInline(XposedHelpers.findClass(BINDER + "$1$1$1$1", loader), "emit");
        });
        if (Overrides.exact) Entry.guard("shade blur strength", () -> blur(loader));
        Entry.guard("shade layer", () -> {
            Class<?> state = XposedHelpers.findClass(STATE, loader);
            XposedHelpers.findAndHookMethod(BINDER + "$1$1$2$1", loader, "emit", Object.class,
                    XposedHelpers.findClass("kotlin.coroutines.Continuation", loader), new XC_MethodHook() {
                        @Override protected void afterHookedMethod(MethodHookParam param) {
                            Entry.guard("shade layer", () -> {
                                samsungShows = (Boolean) param.args[0];
                                binder = XposedHelpers.getObjectField(param.thisObject, "this$0");
                                showLayer();
                            });
                        }
                    });
            XposedHelpers.findAndHookMethod(state, "invokeSuspend", Object.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("shade layer", () -> {
                        boolean was = code;
                        unlocked = unlocked(param.thisObject);
                        code = code(param.thisObject);
                        showLayer();
                        // One UI doesn't expect the layer to be there still when the PIN pad has gone.
                        Object binder = ShadeHooks.binder;
                        if (was != code && binder != null) layers(binder)[0].post(() -> Entry.guard("shade layer", () -> refade(binder)));
                    });
                }
            });
        });
        Entry.guard("notification cards", () -> {
            Class<?> row = XposedHelpers.findClass(ROW, loader), colors = XposedHelpers.findClass(CARD_COLORS, loader);
            XposedHelpers.findAndHookMethod(CARD, loader, "updateCurrentBackgroundDimmedAlpha", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (row.isInstance(param.thisObject)) Entry.guard("notification cards", () -> fillCard((View) param.thisObject, colors));
                }
            });
            // On the lock screen One UI's cards are see-through, and their words go by the wallpaper. Ours are the same as in the shade.
            Calls.hook(colors, "isNeedToInvert", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) { param.setResult(false); }
            });
            Calls.hook(colors, "isNeedToInvertinNightMode", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) { param.args[0] = false; }
            });
            for (String name : new String[]{"getTextColor", "updateSpanned"}) unInline(colors, name);
        });
        Entry.guard("radio ring", () -> {
            Class<?> radio = XposedHelpers.findClass(RADIO, loader);
            XposedBridge.hookAllConstructors(radio, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) { Entry.guard("radio ring", () -> ring(param.args)); }
            });
            for (Constructor<?> c : radio.getDeclaredConstructors()) unInline(c);
            unInline(XposedHelpers.findClass(RADIO_USER, loader), "SecQsRadioButton");
        });
        Entry.guard("notification icons", () -> XposedHelpers.findAndHookMethod(CARD_COLORS, loader, "getAppPrimaryColor", XposedHelpers.findClass(ROW, loader), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                // With a grey palette One UI borrows the icon colour of a tile that's on. That's white in light mode now, and so are the cards.
                Entry.guard("notification icons", () -> {
                    Resources res = ((View) param.args[0]).getResources();
                    if (!Palette.isNight(res) && (Integer) param.getResult() == Palette.color(res, Role.ON_PRIMARY, false)) param.setResult(Palette.color(res, Role.PRIMARY, false));
                });
            }
        }));
        Entry.guard("sound page", () -> {
            // On the cover screen this page paints itself with the colour of a tile that's off, under white text.
            XposedHelpers.findAndHookMethod(SOUND, loader, "onCreate", android.content.Context.class, android.view.ViewGroup.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("sound page", () -> {
                        Object made = XposedHelpers.getObjectField(param.thisObject, "binding");
                        View root = made == null ? null : (View) XposedHelpers.getObjectField(made, "root");
                        if (root != null && root.getBackground() instanceof ColorDrawable && ((ColorDrawable) root.getBackground()).getColor() != 0) root.setBackgroundColor(paper(root.getResources()) ? Overrides.sheet(root.getResources(), true) : tile(root.getResources()));
                    });
                }
            });
        });
        Entry.guard("tile color", () -> XposedHelpers.findAndHookMethod(TILE_COLOR, loader, "invokeSuspend", Object.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (!(param.getResult() instanceof Integer)) return;
                Entry.guard("tile color", () -> param.setResult(tile(param.thisObject, (Integer) param.getResult())));
            }
        }));
        Entry.guard("first tile color", () -> {
            // One UI only works the colour out after Android has reported the wallpaper's colours. Until then it's a plain black, in light mode too.
            Class<?> repository = XposedHelpers.findClass(TILE_COLOR.substring(0, TILE_COLOR.indexOf('$')), loader);
            Field changed = XposedHelpers.findField(repository, "wallPaperColorChanged");
            Method emit = Calls.find(changed.getType(), "tryEmit", Object.class);
            Object unit = XposedHelpers.getStaticObjectField(XposedHelpers.findClass("kotlin.Unit", loader), "INSTANCE");
            XposedBridge.hookAllConstructors(repository, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guard("first tile color", () -> emit.invoke(changed.get(param.thisObject), unit)); }
            });
        });
    }

    /** How far Google's blur reaches, max_shade_window_blur_radius. One UI's goes about three times as far. */
    private static final float BLUR_DP = 34;
    private static boolean loggedBlur;

    /** One UI also dims what it blurs. Google doesn't: all of that is in the sheet. The small panel on the inner screen has a blur of its own and keeps it. */
    private static void blur(ClassLoader loader) throws NoSuchMethodException {
        String blur = "com.android.systemui.blur.";
        Class<?> curve = XposedHelpers.findClass(blur + "QSColorCurve", loader), maker = XposedHelpers.findClass(blur + "domain.interactor.SecPanelWindowBlurInteractor", loader);
        Class<?> builder = XposedHelpers.findClass("android.view.SemBlurInfo$Builder", loader);
        Method popover = Calls.find(curve, "isPopover");
        XposedHelpers.findField(curve, "fraction");
        Calls.hook(maker, "getSemBlurInfoBuilder", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("shade blur strength", () -> {
                    // Behind the PIN pad there's white text. In light mode only One UI's dimming keeps that readable.
                    if ((Boolean) popover.invoke(null) || LightPanel.codeShowing() && !Palette.isNight(PanelHooks.resources())) return;
                    Object it = param.thisObject, stock = XposedHelpers.getObjectField(it, "secPanelWindowBlurRepository"), at = XposedHelpers.getObjectField(stock, "qsColorCurve");
                    int wanted = (Integer) param.args[0];
                    if ((Boolean) XposedHelpers.callMethod(XposedHelpers.getObjectField(it, "shouldBlockWindowBlur"), "getValue")) return;
                    Resources res = ((android.content.Context) XposedHelpers.getObjectField(at, "context")).getResources();
                    float far = XposedHelpers.getFloatField(at, "fraction");
                    int radius = Math.min(wanted, Math.round(BLUR_DP * res.getDisplayMetrics().density * far));
                    Object made = XposedHelpers.newInstance(builder, 0);
                    XposedHelpers.callMethod(made, "setRadius", radius);
                    // One UI skips a radius that it has just set, and goes by its own number.
                    XposedHelpers.setIntField(stock, "windowBlurRadius", wanted);
                    param.setResult(made);
                    if (loggedBlur || far < 1) return;
                    loggedBlur = true;
                    Entry.log("shade blur " + radius + "px, One UI's " + wanted);
                });
            }
        });
    }

    /** In dark mode, quick settings pulled over the lock screen, the PIN pad and apps over the lock screen all stay stock. */
    static boolean unlocked(Object state) {
        Object keyguard = XposedHelpers.getObjectField(state, "L$0");
        return XposedHelpers.getIntField(state, "I$0") == 0 && keyguard instanceof Enum && "GONE".equals(((Enum<?>) keyguard).name());
    }

    /** The PIN pad uses the same blur and layer, with white text on it. */
    private static boolean code(Object state) { return String.valueOf(XposedHelpers.getObjectField(state, "L$0")).endsWith("BOUNCER"); }

    /** Whether the panel is a light sheet right now. */
    static boolean paper(Resources res) { return Overrides.paper && !Palette.isNight(res); }

    /** SamsungBlurEverywhere marks the shade when it's painting its own background there. */
    private static boolean otherModule(View layer) {
        return XposedHelpers.getAdditionalInstanceField(layer.getRootView(), "panelblur_pages") != null;
    }

    /** The panel's layer, and the one behind the inner screen's pop-over panel if there is one. */
    private static View[] layers(Object binder) {
        View layer = (View) XposedHelpers.getObjectField(binder, "view");
        View window = (View) XposedHelpers.getObjectField(binder, "shadeWindowView");
        int id = Ids.of(layer.getResources(), "id", "qs_new_blur_background", SYSTEMUI);
        return new View[]{layer, window == null || id == 0 ? null : window.findViewById(id)};
    }

    private static String describe(Drawable background) {
        return background instanceof ColorDrawable ? String.format("#%08x", ((ColorDrawable) background).getColor()) : String.valueOf(background);
    }

    static void showLayer() {
        Object binder = ShadeHooks.binder;
        if (binder == null) return;
        View[] layers = layers(binder);
        View layer = layers[0];
        if (Looper.myLooper() != Looper.getMainLooper()) {
            layer.post(() -> Entry.guard("shade layer", ShadeHooks::showLayer));
            return;
        }
        // Dark text needs the light sheet, so in light mode it's there for every pull, also from the lock screen.
        // In dark mode it's behind everything on a Pixel, the PIN pad too.
        boolean ours = paper(layer.getResources()) ? !code : (unlocked || Overrides.exact) && !otherModule(layer);
        boolean show = samsungShows || ours, before = layer.getVisibility() == View.VISIBLE;
        for (View each : layers) if (each != null) setShown(each, show);
        if (show && !before) refade(binder);
    }

    /** One UI's own way of asking for the current fade. Until it answers, a new layer stays clear. */
    private static void refade(Object binder) {
        XposedHelpers.callMethod(XposedHelpers.getObjectField(binder, "updateBackgroundAlpha"), "tryEmit", Boolean.TRUE);
    }

    private static void setShown(View layer, boolean show) {
        if (!show && layer.getVisibility() == View.VISIBLE) layer.setAlpha(0f);
        layer.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    /**
     * Runs each time One UI fades the layer, so it also picks up a new wallpaper.
     * False if the layer should be clear: another module is painting the shade and One UI didn't ask for this one.
     */
    static boolean tintLayer(View layer) {
        Resources res = layer.getResources();
        boolean light = paper(res), pad = LightPanel.codeShowing();
        if (light ? pad && !samsungShows : otherModule(layer)) return samsungShows;
        int color = Overrides.sheet(res, !light || pad);
        Drawable background = layer.getBackground();
        if (background instanceof ColorDrawable) {
            if (((ColorDrawable) background).getColor() != color) ((ColorDrawable) background.mutate()).setColor(color);
        } else if (background instanceof GradientDrawable) {
            // the inner screen's pop-over
            ColorStateList now = ((GradientDrawable) background).getColor();
            if (now == null || now.getDefaultColor() != color) ((GradientDrawable) background.mutate()).setColor(color);
        }
        // Only One UI's normal value or our own. Battery saver and Reduce transparency ask for more.
        float max = XposedHelpers.getFloatField(layer, "mMaxAlpha"), want = Overrides.sheetStrength(res, Palette.isNight(res));
        Object ours = XposedHelpers.getAdditionalInstanceField(layer, OURS);
        if (max != want && (Math.abs(max - STOCK) < 0.005f || ours instanceof Float && (Float) ours == max)) {
            XposedHelpers.setFloatField(layer, "mMaxAlpha", want);
            XposedHelpers.setAdditionalInstanceField(layer, OURS, want);
        }
        return true;
    }

    /** One UI has just built the card's background, or moved it on or off the lock screen. */
    static void fillCard(View row, Class<?> colors) {
        Object background = XposedHelpers.getObjectField(row, "mBackgroundNormal");
        Object layers = background == null ? null : XposedHelpers.getObjectField(background, "mBackground");
        if (!(layers instanceof LayerDrawable) || ((LayerDrawable) layers).getNumberOfLayers() == 0) return;
        boolean locked = XposedHelpers.getBooleanField(row, "mDimmed"), usual = (Boolean) XposedHelpers.callStaticMethod(colors, "isNeedToUpdated", row);
        int paint = locked ? lockedPaint(row.getResources()) : paint(row.getResources());
        // One UI has just made the ordinary ones a lot clearer than they are in the shade.
        if (locked && usual && paint != 0) XposedHelpers.callMethod(background, "setDrawableAlpha", solid(paint));
        Drawable layer = ((LayerDrawable) layers).getDrawable(0);
        if (!(layer instanceof GradientDrawable)) return;
        GradientDrawable fill = (GradientDrawable) layer;
        int[] now = fill.getColors();
        if (now == null || now.length != 2 || now[0] != now[1]) return;
        // anything that isn't transparent or ours is a solid card
        Object ours = XposedHelpers.getAdditionalInstanceField(fill, OURS);
        if (now[0] != 0 && !(ours instanceof Integer && (Integer) ours == now[0])) return;
        int color = cardColor(row, usual, paint, locked);
        if (color == now[0]) return;
        fill.setColors(new int[]{color, color});
        XposedHelpers.setAdditionalInstanceField(fill, OURS, color);
        if (color == 0 || (loggedCards & (locked ? 2 : 1)) != 0) return;
        loggedCards |= locked ? 2 : 1;
        Entry.log(String.format("notification card filled%s, #%08x at alpha %d", locked ? " on the lock screen" : "", color, fill.getAlpha()));
    }

    /** The card's color, with how much of it there is in the shade. */
    private static int paint(Resources res) {
        int id = Ids.of(res, "color", "notification_material_background_color", SYSTEMUI);
        return id == 0 ? 0 : res.getColor(id, null);
    }

    /** On a Pixel's lock screen there's no blur behind a card, and it's a solid color. */
    private static int lockedPaint(Resources res) { return Overrides.exact ? 0xFF000000 | Palette.color(res, Role.CONTAINER, Palette.isNight(res)) : paint(res); }

    /** In dark mode the shade is dark behind it, too. A wallpaper can be anything, so there's more of it on that. */
    private static int solid(int paint) { return Math.max(LOCKED, Color.alpha(paint)); }

    /** Zero means leave it clear. */
    private static int cardColor(View row, boolean usual, int paint, boolean locked) {
        if (paint == 0 || !(Boolean) XposedHelpers.callMethod(row, "isBlurBackground")) return 0;
        // One UI applies this colour's alpha to ordinary cards itself.
        if (usual) return 0xFF000000 | paint;
        // Live ones and progress cards (rides, deliveries) don't get that alpha. App-coloured cards stay stock.
        Object entry = XposedHelpers.getObjectField(row, "mEntryAdapter");
        if (entry == null || !(Boolean) XposedHelpers.callMethod(entry, "isProgressStyle") && !(Boolean) XposedHelpers.callMethod(entry, "isOngoingActivity")) return 0;
        Object sbn = XposedHelpers.callMethod(entry, "getSbn");
        if (sbn == null || (Boolean) XposedHelpers.callMethod(XposedHelpers.callMethod(sbn, "getNotification"), "isColorized")) return 0;
        return locked ? paint & 0xFFFFFF | solid(paint) << 24 : paint;
    }

    /** Compose keeps an sRGB colour as ARGB in the top half of a long. */
    static void ring(Object[] args) {
        Application app = (Application) XposedHelpers.callStaticMethod(XposedHelpers.findClass("android.app.ActivityThread", null), "currentApplication");
        if (app == null) return;
        long ring = (long) Palette.color(app.getResources(), Role.ON_SURFACE_VARIANT, !paper(app.getResources())) << 32;
        for (int i = 0; i < args.length; i++) {
            if (!(args[i] instanceof Long)) continue;
            long packed = (Long) args[i];
            int color = (int) (packed >>> 32);
            if ((packed & 0xFFFFFFFFL) == 0 && (color == RING_DARK || color == RING_LIGHT))
                args[i] = ring;
        }
    }

    static void unInline(Class<?> type, String method) {
        for (Method m : type.getDeclaredMethods()) if (m.getName().equals(method)) unInline(m);
    }

    /** LSPosed can send a precompiled method back to the interpreter so it sees our hooks. Older ones can't. */
    private static void unInline(Executable method) {
        try {
            Method deoptimize = XposedBridge.class.getDeclaredMethod("deoptimizeMethod", Member.class);
            deoptimize.setAccessible(true);
            deoptimize.invoke(null, method);
        } catch (ReflectiveOperationException | LinkageError e) {
            if (!loggedInline) Entry.log("this LSPosed can't undo inlining: " + e);
            loggedInline = true;
        }
    }

    /** {@code samsung} is kept when blur is off and One UI has picked a solid-looking colour. */
    static int tile(Object source, int samsung) {
        if (XposedHelpers.getBooleanField(source, "Z$0") || XposedHelpers.getBooleanField(source, "Z$1")) return samsung;
        Object repository = XposedHelpers.getObjectField(source, "this$0");
        Resources res = ((android.content.Context) XposedHelpers.getObjectField(repository, "context")).getResources();
        return tile(res);
    }

    /** Behind header buttons and tile boxes. Tiles have their own colours. */
    static int tile(Resources res) {
        if (Palette.isNight(res)) return Overrides.dark(res, TILE_DARK);
        if (!paper(res)) return darkTile(res);
        return Overrides.exact ? Overrides.light(res, TILE_DARK) : Palette.alpha(0xFF000000 | Overrides.light(res, 0xff), TILE_LIGHT);
    }

    /** The same under something white in light mode, like a player without artwork. */
    static int darkTile(Resources res) {
        int alpha = Math.min(255, Math.round(TILE * Overrides.shade));
        return (alpha << 24) | (Palette.color(res, Role.PRIMARY, true) & 0xFFFFFF);
    }
}
