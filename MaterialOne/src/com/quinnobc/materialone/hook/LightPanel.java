package com.quinnobc.materialone.hook;

import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Dark text and icons for the light shade.
 *
 * One UI's panel is dark in both modes, so it writes on it in white. Most of those whites are colour resources, which
 * are in Overrides. Here are the others: the status icons at the top, views that read their colour only once, and
 * whites that are written into the code.
 */
final class LightPanel {
    private static final String SHADE = "com.android.systemui.shade.SamsungShadeHeaderControllerExt";
    private static final String QP = PanelHooks.QP, LAMBDA = "$$ExternalSyntheticLambda";

    /**
     * Where the full panel has a fixed white: owner, then a method or the number of a compiler-made class. The numbers
     * are only right for this SystemUI. Elsewhere a wrong one just finds no white to change.
     */
    private static final Object[][] PLACES = {
            {"SecQuickSettingSceneKt", "DrawerHandle"},
            {"tilebox.QuickTileBoxSceneMainKt", 19}, {"tiles.QuickTileBoxKt", 11}, {"tiles.QuickTileBoxKt", 5},
            {"tiles.OneUI90EmptyMediaPlayerKt", "OneUI90EmptyMediaPlayerHeader-"}, {"tiles.OneUI90EmptyMediaPlayerKt", 5},
            {"tiles.EmptyMediaPlayerKt", "EmptyMediaPlayerHeader-I2uYgc0"}, {"tiles.EmptyMediaPlayerKt", 7},
            {"banner.DataUsageKt", "DataUsageComposeContent"}, {"banner.SecurityFooterKt", 0},
            {"panel.SecQuickSettingHeaderKt", "RoundedButton"},
            // Pages behind tiles.
            {"details.DetailPageKt", 10}, {"details.DndDetailPageKt", 4}, {"details.SecBrightnessDetailSceneKt", "BrightnessDetailMain$BrightnessRow"},
            {"details.bluetooth.BluetoothDetailContentKt", "AutoOnSection"}, {"details.bluetooth.BluetoothDetailContentKt", "BluetoothItem"},
            {"details.wifi.WifiDetailContentKt", "WifiItem"},
            // Editing.
            {"available.AvailableTileTrayButtonKt", 2}, {"available.AvailableGridTilesKt", 12}, {"available.AvailableGridTilesKt", "CategoryContent"},
            {"settings.PanelSettingViewTypeSelectorKt", "QSRadioButton"}, {"settings.PanelSettingViewTypeSelectorKt", "SeparateView"},
            {"settings.PanelSettingGroupKt", "PanelSettingGroup"}, {"settings.PanelSettingGroupKt", "SubMenuItem"},
            {"base.scroll.ScrollBarKt", 1}, {"base.spannablegrid.DrawGuideLineKt", "drawDropGuideline"}, {"base.spannablegrid.ResizeHandleBoxKt", 4},
            // Earbuds.
            {"details.soundcraft.SoundCraftMainKt", "BatteryTextWithChargingIcon"}, {"details.soundcraft.SoundCraftMainKt", "SoundCraftMain$lambda$98$PhoneSoundCraftScrollSection"},
            {"details.soundcraft.SoundCraftMainKt", 13}, {"details.soundcraft.ComposableSingletons$SoundCraftMainKt", 0},
            {"details.soundcraft.SoundCraftToggleItemKt", "SoundCraftToggleItem"}, {"details.soundcraft.SoundCraftSingleChoiceItemKt", 2},
            {"details.soundcraft.AudioEffectBoxKt", 0}, {"details.soundcraft.NoiseControlBoxKt", "NoiseControlBox"},
    };

    /** Inside those, but with whites that are right: on a tile that's on, or on a switch. */
    private static final String[][] TILES = {{"tilebox.QuickTileBoxGridKt", "QuickTileBoxGrid"}, {"base.spannablegrid.SpannableGridTileKt", "QuickSettingGridTile"},
            {"tiles.QuickTileKt", "QuickTile"}, {"common.uielement.SecQsSwitchKt", "SecQsSwitch"}};

    /** Where the lines between two rows, or two buttons, are a fixed white. Named like {@link #PLACES}. */
    private static final Object[][] LINES = {
            {"details.SecBrightnessDetailSceneKt", 0}, {"details.SecBrightnessDetailSceneKt", "BrightBarDetailCommandButtons"},
            {"details.rotation.RotationDetailContentKt", "RotationLockDetailContent"}, {"details.DetailContentKt", "DetailContent"},
            {"details.DetailPageKt", 10}, {"details.DndDetailPageKt", 4}, {"details.dnd.DndDetailContentKt", "DndItem"},
            {"details.ViewDetailPageKt", "DetailContent"}, {"details.ViewDetailPageKt", "ViewDetailPage$ViewDetailPageCardBody"},
            {"details.screenprivacy.ScreenPrivacyDetailContentKt", "OptionItem"}, {"details.screenprivacy.ScreenPrivacyDetailContentKt", "ScreenPrivacyDetailContent"},
            {"details.soundcraft.SoundCraftMainKt", "DetailCommandButtons"}, {"details.soundcraft.AudioEffectBoxKt", 0}, {"details.soundcraft.NoiseControlBoxKt", "NoiseControlBox"},
            {"available.AvailableGridTilesKt", "DividerContent"},
    };
    /** The strengths One UI gives those lines. */
    private static final int FAINTEST = 0x29, STRONGEST = 0x4D;

    private static WeakReference<Object> blur = new WeakReference<>(null), icons = new WeakReference<>(null);
    private static boolean told;

    private LightPanel() {}

    static void hook(ClassLoader loader) {
        Entry.guard("shade under the PIN pad", () -> XposedBridge.hookAllConstructors(XposedHelpers.findClass("com.android.systemui.blur.SecQpBlurController", loader), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) { blur = new WeakReference<>(param.thisObject); }
        }));
        if (!Overrides.paper) return;
        Entry.guard("shade status icons", () -> statusIcons(loader));
        Entry.guard("shade header colors", () -> header(loader));
        Entry.guard("quick panel text", () -> fixedWhites(loader));
        Entry.guard("quick panel lines", () -> lines(loader));
        Entry.guard("player without artwork", () -> player(loader));
        Entry.guard("sound page boxes", () -> soundBoxes(loader));
    }

    /** Whether the PIN pad is up. It has the shade's blur and layer behind it. */
    static boolean codeShowing() {
        Object controller = blur.get();
        return controller != null && XposedHelpers.getBooleanField(controller, "isBouncerShowing");
    }

    /** Plain text and icons on the panel. */
    static int ink(Resources res) { return ShadeHooks.paper(res) ? Palette.color(res, Role.ON_SURFACE, false) : Color.WHITE; }

    // ---- status icons at the top

    private static void statusIcons(ClassLoader loader) {
        Class<?> owner = XposedHelpers.findClass(SHADE, loader), look = XposedHelpers.findClass(SHADE + "$SamsungShadeHeaderColorModel", loader);
        Field model = XposedHelpers.findField(owner, "model"), panel = XposedHelpers.findField(model.getType(), "colorModelNormalPanel");
        for (String field : new String[]{"iconIntensity", "iconTintColor", "iconForegroundColor"}) XposedHelpers.findField(look, field);
        XposedHelpers.findAndHookMethod(owner, "updateViewColors", look, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("shade status icons", () -> {
                    if (icons.get() != param.thisObject) {
                        icons = new WeakReference<>(param.thisObject);
                        watch();
                    }
                    // On the inner screen they stay on the wallpaper, next to the panel. One UI has other colours for that.
                    if (param.args[0] != panel.get(model.get(param.thisObject))) {
                        if (!InnerShade.covers()) return;
                        // With our sheet behind them, too. Those are needed again when it's gone.
                        Object look = param.args[0];
                        param.setObjectExtra("had", new Object[]{XposedHelpers.getFloatField(look, "iconIntensity"), XposedHelpers.getIntField(look, "iconTintColor"), XposedHelpers.getIntField(look, "iconForegroundColor")});
                    }
                    tint(param.args[0], PanelHooks.resources());
                });
            }

            @Override protected void afterHookedMethod(MethodHookParam param) {
                Object[] had = (Object[]) param.getObjectExtra("had");
                if (had == null) return;
                XposedHelpers.setFloatField(param.args[0], "iconIntensity", (Float) had[0]);
                XposedHelpers.setIntField(param.args[0], "iconTintColor", (Integer) had[1]);
                XposedHelpers.setIntField(param.args[0], "iconForegroundColor", (Integer) had[2]);
            }
        });
    }

    static void tint(Object look, Resources res) {
        boolean paper = ShadeHooks.paper(res);
        XposedHelpers.setFloatField(look, "iconIntensity", paper ? 1 : 0);
        XposedHelpers.setIntField(look, "iconTintColor", ink(res));
        // Digits inside an icon.
        XposedHelpers.setIntField(look, "iconForegroundColor", paper ? 0xEEFFFFFF : 0xFF000000);
    }

    /** The sheet has come or gone behind them. */
    static void recolor() {
        Object controller = icons.get();
        if (controller != null) XposedHelpers.callMethod(controller, "updateViewColors");
    }

    private static boolean watching;

    /** One UI sets these when the panel opens or moves, not when dark mode comes on under it. */
    private static void watch() {
        if (watching) return;
        watching = true;
        PanelHooks.app().registerComponentCallbacks(new ComponentCallbacks() {
            @Override public void onConfigurationChanged(Configuration config) {
                Entry.guard("shade status icons", () -> {
                    Object controller = icons.get();
                    if (controller != null) XposedHelpers.callMethod(controller, "updateViewColors");
                });
            }

            @Override public void onLowMemory() {}
        });
    }

    // ---- the header above the notifications, which reads its colours once

    private static void header(ClassLoader loader) {
        XposedHelpers.findAndHookMethod(PanelHooks.UI + "qs.SecQuickStatusBarHeader", loader, "onConfigurationChanged", Configuration.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("shade header colors", () -> {
                    TextView clock = (TextView) XposedHelpers.getObjectField(param.thisObject, "mClockView");
                    if (clock != null) clock.setTextColor(ink(clock.getResources()));
                    PanelHooks.quiet((TextView) XposedHelpers.getObjectField(param.thisObject, "mDateView"));
                });
            }
        });
        XposedHelpers.findAndHookMethod(PanelHooks.UI + "qs.buttons.QSButtonsContainer", loader, "onConfigurationChanged", Configuration.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("shade header colors", () -> {
                    for (String button : new String[]{"mSettingsButton", "mAIContentButton"}) buttonInk((ViewGroup) XposedHelpers.getObjectField(param.thisObject, button));
                });
            }
        });
    }

    private static void buttonInk(ViewGroup button) {
        if (button == null) return;
        for (int i = 0; i < button.getChildCount(); i++) {
            if (button.getChildAt(i) instanceof ImageView) ((ImageView) button.getChildAt(i)).setColorFilter(ink(button.getResources()));
            else if (button.getChildAt(i) instanceof ViewGroup) buttonInk((ViewGroup) button.getChildAt(i));
        }
        button.invalidate();
    }

    // ---- whites written into the full panel's code

    /** How deep we are in {@link #PLACES}. Compose is all on the main thread, except for colours made while an app starts. */
    private static final ThreadLocal<int[]> inside = ThreadLocal.withInitial(() -> new int[1]);

    private static void fixedWhites(ClassLoader loader) throws ReflectiveOperationException {
        PanelHooks.Theme theme = new PanelHooks.Theme(loader, new PanelHooks.Compose(loader));
        List<String> missing = new ArrayList<>();
        for (Object[] place : PLACES) {
            boolean numbered = place[1] instanceof Integer;
            Class<?> owner = XposedHelpers.findClassIfExists(QP + place[0] + (numbered ? LAMBDA + place[1] : ""), loader);
            String method = numbered ? "invoke" : (String) place[1];
            // Only the part before the code, which differs per SystemUI.
            if (owner != null && method.endsWith("-")) for (Method m : owner.getDeclaredMethods()) if (m.getName().startsWith(method) && m.getName().indexOf('$') < 0) method = m.getName();
            if (owner == null || XposedBridge.hookAllMethods(owner, method, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) { enter(); }

                @Override protected void afterHookedMethod(MethodHookParam param) { leave(); }
            }).isEmpty()) {
                missing.add(place[0] + " " + place[1]);
                continue;
            }
            // The calls below are one-liners and may have been copied into these.
            ShadeHooks.unInline(owner, method);
        }
        for (String[] tile : TILES) {
            boolean found = false;
            for (Method m : XposedHelpers.findClass(QP + tile[0], loader).getDeclaredMethods()) {
                // Some have a hyphen and a code behind the name.
                if (!m.getName().split("-")[0].equals(tile[1])) continue;
                found = true;
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam param) {
                        param.setObjectExtra("inside", inside.get()[0]);
                        inside.get()[0] = 0;
                    }

                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        Object before = param.getObjectExtra("inside");
                        if (before != null) inside.get()[0] = (Integer) before;
                    }
                });
            }
            if (!found) missing.add(tile[0] + " " + tile[1]);
        }
        if (!missing.isEmpty()) Entry.log("quick panel text: not on this SystemUI: " + missing);

        // A colour given as a number: One UI's near-whites.
        XposedHelpers.findAndHookMethod("androidx.compose.ui.graphics.ColorKt", loader, "Color", long.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (inside.get()[0] == 0 || !(param.args[0] instanceof Long)) return;
                Entry.guardOnce("quick panel text", () -> {
                    int color = (int) (long) (Long) param.args[0], ours = swap(color, theme);
                    if (ours != color) param.args[0] = ours & 0xFFFFFFFFL;
                });
            }
        });
        // Color.White with another strength, as a tint, and as text.
        sink(loader, "androidx.compose.ui.graphics.Color", "copy-wmQWz5c$default", 1, theme);
        sink(loader, "androidx.compose.ui.graphics.ColorFilter$Companion", "tint-xETnrds$default", 1, theme);
        sink(loader, "androidx.compose.ui.text.TextStyle", "copy-p1EtxEg$default", 1, theme);
        sink(loader, "androidx.compose.material3.TextKt", "Text-Nvy7gAk", 2, theme);
        recheck(loader, "androidx.compose.material3.TextKt", "Text-Nvy7gAk", 2);
        sink(loader, "androidx.compose.material.TextKt", "Text--4IGK_g", 2, theme);
        recheck(loader, "androidx.compose.material.TextKt", "Text--4IGK_g", 2);
        recheck(loader, "androidx.compose.material3.IconKt", "Icon-ww6aTOc", 3);
        recheck(loader, "androidx.compose.foundation.ImageKt", "Image", 6);

        // One keeps its white in a field.
        Class<?> dots = XposedHelpers.findClassIfExists(QP + "details.rotation.RotationDetailContentKt" + LAMBDA + 6, loader);
        if (dots != null && XposedHelpers.findFieldIfExists(dots, "f$0") != null) Calls.hook(dots, "invoke", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("quick panel text", () -> {
                    int color = PanelHooks.Compose.unpack(XposedHelpers.getLongField(param.thisObject, "f$0"));
                    XposedHelpers.setLongField(param.thisObject, "f$0", PanelHooks.Compose.pack(swap(color, theme)));
                });
            }
        });
    }

    /** How deep we are in {@link #LINES}. */
    private static int between;
    private static boolean loggedLine;

    /** A line is either a divider or a box of 1dp filled with one colour. The cards around them have the same whites, and keep them. */
    private static void lines(ClassLoader loader) throws ReflectiveOperationException {
        PanelHooks.Theme theme = new PanelHooks.Theme(loader, new PanelHooks.Compose(loader));
        List<String> missing = new ArrayList<>();
        for (Object[] place : LINES) {
            boolean numbered = place[1] instanceof Integer;
            String method = numbered ? "invoke" : (String) place[1];
            Class<?> owner = XposedHelpers.findClassIfExists(QP + place[0] + (numbered ? LAMBDA + place[1] : ""), loader);
            if (owner == null || XposedBridge.hookAllMethods(owner, method, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) { between++; }

                @Override protected void afterHookedMethod(MethodHookParam param) { between--; }
            }).isEmpty()) {
                missing.add(place[0] + " " + place[1]);
                continue;
            }
            ShadeHooks.unInline(owner, method);
        }
        if (!missing.isEmpty()) Entry.log("quick panel lines: not on this SystemUI: " + missing);

        Class<?> size = XposedHelpers.findClass("androidx.compose.foundation.layout.SizeElement", loader), pair = XposedHelpers.findClass("androidx.compose.ui.CombinedModifier", loader);
        Field[] sizes = new Field[4], halves = {XposedHelpers.findField(pair, "outer"), XposedHelpers.findField(pair, "inner")};
        String[] names = {"minWidth", "maxWidth", "minHeight", "maxHeight"};
        for (int i = 0; i < names.length; i++) sizes[i] = XposedHelpers.findField(size, names[i]);
        // (modifier, colour, shape)
        Calls.hook(XposedHelpers.findClass("androidx.compose.foundation.BackgroundKt", loader), "background-bw27NRU", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (between == 0) return;
                boolean[] thin = new boolean[1];
                Entry.guardOnce("quick panel lines", () -> thin[0] = thin(param.args[0], size, sizes, pair, halves));
                if (thin[0]) line(param, 1, theme);
            }
        });
        // (modifier, thickness, colour, composer, changed, default)
        Calls.hook(XposedHelpers.findClass("androidx.compose.material3.DividerKt", loader), "HorizontalDivider-9IZ8Weo", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (between == 0) return;
                line(param, 2, theme);
                // One UI tells Compose that this colour never changes. See recheck.
                param.args[4] = (Integer) param.args[4] & ~(7 << 7);
            }
        });
    }

    /** Whether a modifier makes something exactly 1dp wide or high. */
    private static boolean thin(Object modifier, Class<?> size, Field[] sizes, Class<?> pair, Field[] halves) throws IllegalAccessException {
        if (pair.isInstance(modifier)) return thin(halves[0].get(modifier), size, sizes, pair, halves) || thin(halves[1].get(modifier), size, sizes, pair, halves);
        if (!size.isInstance(modifier)) return false;
        return sizes[0].getFloat(modifier) == 1 && sizes[1].getFloat(modifier) == 1 || sizes[2].getFloat(modifier) == 1 && sizes[3].getFloat(modifier) == 1;
    }

    private static void line(XC_MethodHook.MethodHookParam param, int at, PanelHooks.Theme theme) {
        Entry.guardOnce("quick panel lines", () -> {
            long packed = (Long) param.args[at];
            int color = PanelHooks.Compose.unpack(packed);
            if ((packed & 0xFFFFFFFFL) != 0 || !whitish(color) || Color.alpha(color) < FAINTEST || Color.alpha(color) > STRONGEST) return;
            param.args[at] = PanelHooks.Compose.pack(swap(color, theme));
            if (loggedLine || (Long) param.args[at] == packed) return;
            loggedLine = true;
            Entry.log("quick panel lines on a light sheet");
        });
    }

    private static void sink(ClassLoader loader, String owner, String method, int at, PanelHooks.Theme theme) {
        Calls.hook(XposedHelpers.findClass(owner, loader), method, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (inside.get()[0] == 0 || param.args.length <= at || !(param.args[at] instanceof Long)) return;
                Entry.guardOnce("quick panel text", () -> {
                    long packed = (Long) param.args[at];
                    // Only plain sRGB. "No colour given" isn't.
                    if ((packed & 0xFFFFFFFFL) != 0) return;
                    int color = PanelHooks.Compose.unpack(packed), ours = swap(color, theme);
                    if (ours != color) param.args[at] = PanelHooks.Compose.pack(ours);
                });
            }
        });
    }

    /**
     * One UI's code tells Compose that these colours never change, so it wouldn't draw anything again. After the
     * composer comes a number with three bits for each argument; with zeros there Compose compares it itself.
     */
    private static void recheck(ClassLoader loader, String owner, String method, int argument) {
        Class<?> composer = XposedHelpers.findClass("androidx.compose.runtime.Composer", loader);
        int found = 0;
        for (Method m : XposedHelpers.findClass(owner, loader).getDeclaredMethods()) {
            int at = Arrays.asList(m.getParameterTypes()).indexOf(composer);
            if (!m.getName().equals(method) || at <= argument || m.getParameterTypes()[at + 1] != int.class) continue;
            found++;
            XposedBridge.hookMethod(m, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (inside.get()[0] > 0) param.args[at + 1] = (Integer) param.args[at + 1] & ~(7 << 1 + 3 * argument);
                }
            });
        }
        if (found == 0) throw new NoSuchMethodError(owner + "." + method);
    }

    /** For the header's buttons, whose colour is already the right one. */
    static void enter() { inside.get()[0]++; }

    static void leave() { inside.get()[0]--; }

    /** Also the other way round, since Compose holds on to some colours from before dark mode came on. */
    private static int swap(int color, PanelHooks.Theme theme) throws ReflectiveOperationException {
        Resources res = PanelHooks.resources();
        int dark = Palette.color(res, Role.ON_SURFACE, false);
        boolean white = whitish(color), was = Color.alpha(color) != 0 && (color & 0xFFFFFF) == (dark & 0xFFFFFF);
        if (!white && !was) return color;
        // Whatever is being composed is composed again when the mode changes.
        theme.watch();
        boolean paper = ShadeHooks.paper(res);
        if (white == paper && !told && paper) {
            told = true;
            Entry.log("quick panel text on a light sheet");
        }
        if (paper) return white ? Color.alpha(color) << 24 | dark & 0xFFFFFF : color;
        return was ? Color.alpha(color) << 24 | 0xFFFFFF : color;
    }

    static boolean whitish(int color) { return Color.alpha(color) != 0 && Color.red(color) >= 0xFA && Color.green(color) >= 0xFA && Color.blue(color) >= 0xFA; }

    // ---- boxes that have to stay dark

    /** A player's text is white, for the artwork behind it. Without any it's on the colour of a tile box. */
    private static void player(ClassLoader loader) {
        int[] depth = {0};
        for (String kind : new String[]{"OneUI90MediaPlayerPage", "MediaPlayerPage"}) {
            Class<?> page = XposedHelpers.findClass(QP + "media.components." + kind + "Kt", loader);
            for (Method m : page.getDeclaredMethods()) {
                if (!m.getName().startsWith(kind + "-") || m.getName().contains("$")) continue;
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam param) { depth[0]++; }

                    @Override protected void afterHookedMethod(MethodHookParam param) { depth[0]--; }
                });
                ShadeHooks.unInline(page, m.getName());
            }
        }
        Calls.hook(XposedHelpers.findClass("androidx.compose.foundation.BackgroundKt", loader), "background-bw27NRU", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (depth[0] == 0) return;
                Entry.guardOnce("player without artwork", () -> {
                    Resources res = PanelHooks.resources();
                    if (ShadeHooks.paper(res) && (Long) param.args[1] == PanelHooks.Compose.pack(ShadeHooks.tile(res))) param.args[1] = PanelHooks.Compose.pack(night(res));
                });
            }
        });
    }

    /** Dark enough for white text by itself. */
    private static int night(Resources res) { return Palette.alpha(Palette.blend(Overrides.sheet(res, true), 0xFF000000 | ShadeHooks.darkTile(res), 0.16f), 0.92f); }

    /** The older page for earbuds has white text in its layouts. Its boxes are on a dark page then, see ShadeHooks. */
    private static void soundBoxes(ClassLoader loader) {
        Class<?> helper = XposedHelpers.findClass("com.android.systemui.blur.ColoredBGHelper", loader);
        XposedHelpers.findField(helper, "context");
        XposedHelpers.findAndHookMethod(helper, "getBackgroundDrawable", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("sound page boxes", () -> {
                    Resources res = ((Context) XposedHelpers.getObjectField(param.thisObject, "context")).getResources();
                    if (!(param.getResult() instanceof LayerDrawable) || !ShadeHooks.paper(res)) return;
                    boolean sound = false;
                    for (StackTraceElement step : new Throwable().getStackTrace()) sound |= step.getClassName().startsWith("com.android.systemui.audio.soundcraft.");
                    int id = res.getIdentifier("colored_bg_solid", "id", ShadeHooks.SYSTEMUI);
                    Drawable fill = !sound || id == 0 ? null : ((LayerDrawable) param.getResult()).findDrawableByLayerId(id);
                    if (fill != null) fill.setTint(ShadeHooks.darkTile(res));
                });
            }
        });
    }
}
