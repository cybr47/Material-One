package com.quinnobc.materialone.hook;

import android.app.AndroidAppHelper;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Role;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * The search bar under the dock.
 *
 * One UI has one, with Google's own search widget in it. This turns it on through One UI's own setting, once, so it
 * can still be turned off there. Then it swaps the glass for Pixel's plain pill, in the color that's picked in our app. One UI puts it
 * above the dock; {@link DockHooks} swaps the two.
 */
final class SearchHooks {
    private static final String QSB = "com.honeyspace.ui.common.qsb.";
    /** In One UI Home's own storage: whether the bar is on because of us. */
    private static final String FILE = "materialone", MINE = "home_search_on";

    /** The background, one of Prefs.SEARCH_... */
    static int style;
    private static boolean asked, active;
    private static int told = -1;
    /** What the pill is painted on. */
    private static final Set<View> bars = Collections.newSetFromMap(new WeakHashMap<>());
    /** One UI's own keeper of the bar's colors. */
    private static WeakReference<Object> model = new WeakReference<>(null);

    private SearchHooks() {}

    static void hook(ClassLoader loader, boolean on) {
        Entry.guard("home search bar", () -> XposedBridge.hookAllConstructors(XposedHelpers.findClass(QSB + "QSBViewModel", loader), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                model = new WeakReference<>(param.thisObject);
                if (asked) return;
                for (Object arg : param.args) {
                    if (arg == null || XposedHelpers.findMethodExactIfExists(arg.getClass(), "updateQSBEnabled", type(loader), boolean.class) == null) continue;
                    asked = true;
                    // One UI first has to read its settings and look for Google's widget.
                    new Handler(Looper.getMainLooper()).postDelayed(() -> Entry.guard("home search bar", () -> turn(loader, arg, on)), 4000);
                }
            }
        }));
        if (!on) return;
        active = true;
        Entry.guard("home search bar colors", () -> colors(loader));
        Entry.guard("home search bar look", () -> look(loader));
        Entry.guard("search bar under the dock", () -> DockHooks.hook(loader));
        Entry.guard("inner screen's search bar", () -> InnerDock.bar(loader));
    }

    private static Class<?> type(ClassLoader loader) { return XposedHelpers.findClass("com.honeyspace.common.qsb.QSBType", loader); }

    /** Only when the switch in our app changed since last time. */
    private static void turn(ClassLoader loader, Object settings, boolean on) {
        Context context = AndroidAppHelper.currentApplication().createDeviceProtectedStorageContext();
        SharedPreferences ours = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        Object now = XposedHelpers.callMethod(XposedHelpers.callMethod(settings, "getQsbSetting"), "getValue");
        boolean shown = (Boolean) XposedHelpers.callMethod(now, "getEnabledGoogle"), mine = ours.getBoolean(MINE, false);
        Object google = XposedHelpers.callMethod(XposedHelpers.callMethod(settings, "getGoogleQSBProviderState"), "getValue");
        if (on != mine) {
            if (on != shown) XposedHelpers.callMethod(settings, "updateQSBEnabled", XposedHelpers.getStaticObjectField(type(loader), "GOOGLE"), on);
            ours.edit().putBoolean(MINE, on).apply();
        }
        if (on) Entry.log("home search bar: " + (shown ? "on" : mine ? "turned off in Home screen settings" : "turned on") + ", Google's widget " + String.valueOf(google).toLowerCase(java.util.Locale.ROOT));
    }

    private static Resources res() { return AndroidAppHelper.currentApplication().getResources(); }

    /** Whether what's on the bar has to be light. */
    static boolean dark(Resources res) {
        return style == Prefs.SEARCH_BLACK || style != Prefs.SEARCH_WHITE && Palette.isNight(res);
    }

    /** See-through only for the blur, which has the same tint as quick settings and the app drawer. */
    static int pill(Resources res) {
        boolean dark = dark(res);
        switch (style) {
            case Prefs.SEARCH_WHITE: case Prefs.SEARCH_BLACK: case Prefs.SEARCH_AUTO: return dark ? 0xFF000000 : 0xFFFFFFFF;
            case Prefs.SEARCH_BLUR: return Drawer.glass(res, dark);
            // The drawer's own color: light with a tint of the wallpaper, and dark in dark mode.
            default: return Overrides.page(res, dark);
        }
    }

    /** Another background was picked in our app. Works right away. */
    static void restyle(int wanted) {
        if (style == wanted) return;
        style = wanted;
        if (!active) return;
        for (View bar : new ArrayList<>(bars)) fill(bar);
        Entry.guard("home search bar colors", () -> {
            Object keeper = model.get();
            if (keeper == null) return;
            ((Map<?, ?>) XposedHelpers.getObjectField(keeper, "backgroundInfoMap")).clear();
            Object live = XposedHelpers.callMethod(keeper, "getQsbBackgroundInfo"), now = XposedHelpers.callMethod(live, "getValue");
            // Made once more from the same numbers, it goes through the hook below again, and One UI hands Google's widget the new colors.
            if (now != null) XposedHelpers.callMethod(live, "setValue", again(now));
        });
        ThemedHooks.logos();
    }

    private static final String[] INFO = {"state", "outlineColor", "iconTintColor", "blurPreset", "luminance", "blurLuminance", "blurPresetFactor", "fillColorByNonBlur"};

    private static Object again(Object info) throws ReflectiveOperationException {
        Object[] args = new Object[INFO.length];
        for (int i = 0; i < args.length; i++) args[i] = XposedHelpers.getObjectField(info, INFO[i]);
        for (Constructor<?> c : info.getClass().getDeclaredConstructors()) {
            if (c.getParameterCount() != args.length) continue;
            c.setAccessible(true);
            return c.newInstance(args);
        }
        throw new NoSuchMethodException(info.getClass() + " with " + args.length);
    }

    /** Google's widget picks its colors from what One UI says about the background. */
    private static void colors(ClassLoader loader) {
        XposedBridge.hookAllConstructors(XposedHelpers.findClass(QSB + "QSBBackgroundInfo", loader), new XC_MethodHook() {
            /** State, outline, icons, blur, brightness, brightness behind the blur, blur curve, fill. */
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("home search bar colors", () -> {
                    if (param.args.length != 8) return;
                    Resources res = res();
                    boolean dark = dark(res);
                    // Behind the blur there's a wallpaper, but the tint decides.
                    int light = Math.round(lightness(style == Prefs.SEARCH_BLUR ? Overrides.page(res, dark) : pill(res)));
                    param.args[1] = 0;
                    param.args[2] = Palette.color(res, Role.PRIMARY, dark);
                    param.args[4] = light;
                    if ((Integer) param.args[5] != -1) param.args[5] = light;
                });
            }
        });
    }

    /** CIE lightness, 0 to 100, which is what One UI measures too. */
    static float lightness(int color) {
        float y = android.graphics.Color.luminance(color);
        return y <= 0.008856f ? 903.3f * y : 116 * (float) Math.cbrt(y) - 16;
    }

    private static void look(ClassLoader loader) throws Exception {
        // The glass, behind Google's bar and behind Samsung's.
        for (String view : new String[]{"com.honeyspace.ui.common.widget.QSBHostViewContainer", QSB + "HomeSearchBar"}) {
            Class<?> owner = XposedHelpers.findClass(view, loader);
            for (String blur : new String[]{"applyCapturedBlur", "applyRealtimeBlur"}) {
                Calls.hook(owner, blur, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam param) { param.setResult(null); }
                });
            }
        }
        Class<?> host = XposedHelpers.findClass("com.honeyspace.ui.common.widget.QSBHostViewContainer", loader);
        Field dim = XposedHelpers.findField(host, "dimBackgroundView");
        Calls.hook(host, "updateBorder", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("home search bar edge", () -> {
                    param.setResult(null);
                    fill((View) dim.get(param.thisObject));
                });
            }
        });
        Class<?> back = XposedHelpers.findClass(QSB + "QSBDimBackground", loader);
        Calls.hook(back, "updateColor", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("home search bar color", () -> {
                    fill((View) param.thisObject);
                    param.setResult(null);
                });
            }
        });
        // One UI hides it once there's a blur to show instead.
        Calls.hook(back, "updateVisibility", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) { ((View) param.thisObject).setVisibility(View.VISIBLE); }
        });
    }

    private static final String LOOK = "materialone_look";

    private static void fill(View view) {
        if (bars.add(view)) view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            // The blur has to know how round it is.
            if (b - t != ob - ot && style == Prefs.SEARCH_BLUR) v.post(() -> Entry.guardOnce("home search bar color", () -> fill(v)));
        });
        Resources res = view.getResources();
        boolean dark = dark(res), blur = style == Prefs.SEARCH_BLUR && view.getHeight() > 0 && !solid(view);
        int color = blur || style != Prefs.SEARCH_BLUR ? pill(res) : Overrides.page(res, dark);
        String look = color + (blur ? " blur " + view.getHeight() + dark : ""), before = (String) XposedHelpers.getAdditionalInstanceField(view, LOOK);
        // One UI may have painted over it since.
        if (look.equals(before) && (blur ? view.getForeground() : view.getBackground()) instanceof GradientDrawable) return;
        XposedHelpers.setAdditionalInstanceField(view, LOOK, look);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(1000);
        if (blur && Glass.behind(view, view.getHeight() / 2f, dark)) {
            view.setForeground(shape);
        } else {
            if (before != null && before.contains("blur")) Glass.clear(view);
            view.setForeground(null);
            view.setBackground(shape);
        }
        if (told == style || view.getWidth() == 0) return;
        told = style;
        Entry.log("home search bar on screen: " + view.getWidth() + "x" + view.getHeight() + ", #" + Integer.toHexString(color) + (blur ? " over a blur" : ""));
    }

    /** With One UI's "Reduce transparency and blur" on there's nothing to see through. */
    private static boolean solid(View view) {
        return Settings.System.getInt(view.getContext().getContentResolver(), "accessibility_reduce_transparency", 0) == 1;
    }
}
