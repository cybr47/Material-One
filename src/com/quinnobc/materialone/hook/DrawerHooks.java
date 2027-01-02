package com.quinnobc.materialone.hook;

import android.content.Context;
import android.graphics.Point;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Where {@link Drawer} hears from One UI Home: a new drawer, its movement, and the space above the list's first line. */
final class DrawerHooks {
    private static final String APPS = "com.honeyspace.ui.honeypots.appscreen.";
    /** The drawer whose movement One UI is working out right now. */
    private static Drawer moving;

    private DrawerHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("drawer", () -> {
            Drawer.icon = XposedHelpers.findClass("com.honeyspace.ui.common.iconview.IconViewImpl", loader);
            XposedBridge.hookAllConstructors(XposedHelpers.findClass(APPS + "presentation.AppscreenContainerView", loader), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("drawer", () -> new Drawer((ViewGroup) param.thisObject));
                }
            });
        });
        Entry.guard("drawer movement", () -> movement(loader));
        Entry.guard("space beside the drawer", () -> sides(loader));
        // The search bar stays where it is, so it shouldn't hide while the list scrolls.
        Entry.guard("drawer search bar", () -> Calls.hook(XposedHelpers.findClass(APPS + "presentation.AppscreenPot", loader), "isFloatingState", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("drawer search bar", () -> {
                    Drawer d = drawer(param.thisObject);
                    if (d != null && d.active) param.setResult(false);
                });
            }
        }));
        Entry.guard("drawer first line", () -> Calls.hook(XposedHelpers.findClass("androidx.recyclerview.widget.RecyclerView", loader), "getItemDecorInsetsForChild", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Drawer d = Drawer.of((View) param.thisObject);
                if (d == null) return;
                // One UI has no spacing of its own here, and hands out the same Rect until the item changes.
                Entry.guardOnce("drawer first line", () -> ((Rect) param.getResult()).top = d.space((View) param.args[0]));
            }
        }));
    }

    /** One UI's measurements for the inner screen's drawer. The name is scrambled and only right for this One UI Home. */
    private static final String SIZES = "gh.a0";

    /** Wider margins next to the list. Everything One UI works out from them follows: columns, icons, drags and picking. */
    private static void sides(ClassLoader loader) {
        Class<?> type = XposedHelpers.findClassIfExists(SIZES, loader);
        Constructor<?> maker = type == null || type.getDeclaredConstructors().length != 1 ? null : type.getDeclaredConstructors()[0];
        if (maker == null || maker.getParameterCount() != 1 || XposedHelpers.findMethodExactIfExists(type, "s") == null) throw unknown();
        Field side = null;
        // The margin is the only thing this one has of its own.
        for (Field f : type.getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers())) {
            if (side != null || f.getType() != int.class) throw unknown();
            side = f;
        }
        if (side == null) throw unknown();
        side.setAccessible(true);
        Field margin = side, width = XposedHelpers.findField(maker.getParameterTypes()[0], "b"), grid = XposedHelpers.findField(maker.getParameterTypes()[0], "e");
        if (width.getType() != int.class || grid.getType() != Point.class) throw unknown();
        XposedBridge.hookAllConstructors(type, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (param.args.length != 1) return;
                Entry.guardOnce("space beside the drawer", () -> {
                    int stock = margin.getInt(param.thisObject), columns = ((Point) grid.get(param.args[0])).x;
                    if (!"VerticalApplistLayoutInfo".equals(XposedHelpers.callMethod(param.thisObject, "getTAG")) || columns < 1) throw unknown();
                    Context context = (Context) XposedHelpers.callMethod(param.thisObject, "getContext");
                    margin.setInt(param.thisObject, Drawer.margin(width.getInt(param.args[0]), columns, stock, context.getResources().getDisplayMetrics().density));
                });
            }
        });
    }

    private static IllegalStateException unknown() { return new IllegalStateException("this One UI Home measures its drawer in another way, it stays full width"); }

    private static Drawer drawer(Object pot) {
        Object view = XposedHelpers.callMethod(pot, "getRootView");
        return view instanceof View ? Drawer.of((View) view) : null;
    }

    private static void movement(ClassLoader loader) {
        Calls.hook(XposedHelpers.findClass(APPS + "presentation.AppscreenPot", loader), "play", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("drawer movement", () -> moving = drawer(param.thisObject));
            }

            @Override protected void afterHookedMethod(MethodHookParam param) { moving = null; }
        });
        // Both have scrambled names, but nothing else in this class takes these arguments.
        int found = 0;
        for (Method m : XposedHelpers.findClass(APPS + "viewmodel.AppscreenViewModel", loader).getDeclaredMethods()) {
            Class<?>[] a = m.getParameterTypes();
            if (m.getName().startsWith("$") || a.length != 3 || a[0] != float.class || a[1] != boolean.class || m.getReturnType() != void.class) continue;
            boolean in = a[2].getName().equals("kotlin.jvm.functions.Function0");
            if (!in && a[2] != boolean.class) continue;
            found++;
            XposedBridge.hookMethod(m, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Drawer d = moving;
                    // The last argument is for moving only what's inside.
                    if (d == null || !in && (Boolean) param.args[2]) return;
                    Entry.guardOnce("drawer movement", () -> d.move(in, (Float) param.args[0]));
                }
            });
        }
        if (found != 2) throw new NoSuchMethodError("AppscreenViewModel's movements: found " + found);
    }
}
