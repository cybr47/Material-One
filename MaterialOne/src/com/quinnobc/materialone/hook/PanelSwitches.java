package com.quinnobc.materialone.hook;

import android.content.res.Resources;

import com.quinnobc.materialone.draw.PanelSwitch;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Switches on the quick panel's own pages (Brightness, Auto rotate and so on). Those are drawn with Compose, so swapping drawables never
 * reaches them. One UI still does the sliding: it measures the track and the thumb it's given and works out the way between them.
 */
final class PanelSwitches {
    private static final String TEMPLATE = "com.samsung.sesl.compose.template.SeslSwitchTemplate";
    /** Google's sizes, in dp. The thumb's is the room it needs, not the circle. */
    private static final float WIDTH = 52, HEIGHT = 32;

    /** The half of a switch that's being composed right now. Compose runs on the main thread. */
    private static Half half;
    private static PanelSwitch art;
    private static boolean logged;

    private PanelSwitches() {}

    private static final class Half {
        final boolean thumb, enabled;
        final float on;
        final Object modifier;

        Half(boolean thumb, float on, Object modifier, boolean enabled) { this.thumb = thumb; this.on = on; this.modifier = modifier; this.enabled = enabled; }
    }

    static void hook(ClassLoader loader) {
        Entry.guard("quick panel switches", () -> {
            Class<?> modifier = XposedHelpers.findClass("androidx.compose.ui.Modifier", loader), function = XposedHelpers.findClass("kotlin.jvm.functions.Function1", loader);
            Method size = Calls.find(XposedHelpers.findClass("androidx.compose.foundation.layout.SizeKt", loader), "requiredSize-VpY3zN4", modifier, float.class, float.class);
            Method behind = Calls.find(XposedHelpers.findClass("androidx.compose.ui.draw.DrawModifierKt", loader), "drawBehind", modifier, function);
            Object unit = XposedHelpers.getStaticObjectField(XposedHelpers.findClass("kotlin.Unit", loader), "INSTANCE");
            PanelHooks.Ink pen = new PanelHooks.Ink(loader);

            // Both halves end in this one call: (template, modifier, what to draw).
            Calls.hook(XposedHelpers.findClass(TEMPLATE, loader), "access$seslSwitchDrawSpec", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Half now = half;
                    half = null;
                    if (now == null) return;
                    Entry.guardOnce("quick panel switches", () -> {
                        Object room = size.invoke(null, now.modifier, now.thumb ? HEIGHT : WIDTH, HEIGHT);
                        param.setResult(behind.invoke(null, room, drawing(function, unit, pen, now)));
                    });
                }
            });
            half(XposedHelpers.findClass(TEMPLATE + "$TrackScope", loader), "SeslDefaultSwitchTrack", modifier, false);
            half(XposedHelpers.findClass(TEMPLATE + "$ThumbScope", loader), "SeslDefaultSwitchThumb", modifier, true);
        });
    }

    /** (how far on, colours, ..., modifier, enabled, composer, ...) */
    private static void half(Class<?> owner, String name, Class<?> modifier, boolean thumb) {
        for (Method m : owner.getDeclaredMethods()) {
            if (!m.getName().equals(name)) continue;
            List<Class<?>> types = Arrays.asList(m.getParameterTypes());
            int on = types.indexOf(float.class), place = types.indexOf(modifier), enabled = types.indexOf(boolean.class);
            if (on < 0 || place < 0 || enabled < 0) throw new NoSuchMethodError(name);
            Calls.hook(owner, name, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    half = new Half(thumb, (Float) param.args[on], param.args[place], (Boolean) param.args[enabled]);
                }

                @Override protected void afterHookedMethod(MethodHookParam param) { half = null; }
            });
            ShadeHooks.unInline(owner, name);
            return;
        }
        throw new NoSuchMethodError(name);
    }

    private static Object drawing(Class<?> function, Object unit, PanelHooks.Ink pen, Half now) {
        return Proxy.newProxyInstance(function.getClassLoader(), new Class<?>[]{function}, (self, method, args) -> {
            switch (method.getName()) {
                case "equals": return self == args[0];
                case "hashCode": return System.identityHashCode(self);
                case "toString": return "Material One switch";
            }
            Entry.guardOnce("quick panel switch drawing", () -> draw(pen, args[0], now));
            return unit;
        });
    }

    private static void draw(PanelHooks.Ink pen, Object scope, Half now) throws ReflectiveOperationException {
        Resources res = PanelHooks.resources();
        boolean night = !ShadeHooks.paper(res);
        if (art == null || !art.fits(res, night)) art = new PanelSwitch(res, night);
        long size = (Long) pen.size.invoke(scope);
        float w = Float.intBitsToFloat((int) (size >> 32)), h = Float.intBitsToFloat((int) size);
        if (now.thumb) art.thumb(pen.canvas(scope), w, h, now.on, now.enabled);
        else art.track(pen.canvas(scope), w, h, now.on, now.enabled);
        if (logged) return;
        logged = true;
        Entry.log("quick panel switch on screen");
    }
}
