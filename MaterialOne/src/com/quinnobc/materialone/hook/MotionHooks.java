package com.quinnobc.materialone.hook;

import android.animation.ValueAnimator;
import android.graphics.Path;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;

import java.lang.ref.Reference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * How One UI Home moves: opening and closing apps, swiping between pages, and coming in after unlocking.
 *
 * One UI keeps the numbers for opening and closing apps in one place, with an "off" for most things (its cheaper phones use
 * those). It gets Google's numbers instead. The blur behind apps exists too, but only for people who swipe to go home, and
 * it blurs every icon by itself; HomeDepth does it once for all of them.
 */
final class MotionHooks {
    private static final String MOVE = "com.honeyspace.transition.", UI = "com.honeyspace.ui.";
    /** How much home fades while it's behind an app that opens. One UI takes it away completely. */
    static final float DIM = 0.25f;
    /** Google's pages settle in four fifths of the time One UI's do after a throw. The curve is the same, and so is the time after a slow swipe. */
    private static final float SETTLE = 0.8f;
    private static final long OPEN = 500, FADE_IN = 200;

    private static boolean toldOpen, toldClose, toldPage, toldUnlock;

    private MotionHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("app opening numbers", () -> numbers(loader));
        Entry.guard("app opening curve", () -> curve(loader));
        Entry.guard("home behind apps", () -> behind(loader));
        Entry.guard("home coming back", () -> back(loader));
        Entry.guard("page swiping", () -> pages(loader));
        Entry.guard("unlocking to home", () -> unlock(loader));
    }

    /** Android's "emphasized" curve: a short wind-up, then most of the way at once, then a long soft landing. */
    static Interpolator emphasized() {
        Path path = new Path();
        path.cubicTo(0.05f, 0, 0.133333f, 0.06f, 0.166666f, 0.4f);
        path.cubicTo(0.208333f, 0.82f, 0.25f, 1, 1, 1);
        return new PathInterpolator(path);
    }

    private static void numbers(ClassLoader loader) throws Exception {
        Class<?> params = XposedHelpers.findClass(MOVE + "data.AppTransitionParams", loader), lazy = XposedHelpers.findClass("kotlin.Lazy", loader);
        Class<?> opens = params.getMethod("getOpenParams").getReturnType(), closes = params.getMethod("getCloseParams").getReturnType();
        Field open = XposedHelpers.findField(params, "openParams$delegate"), close = XposedHelpers.findField(params, "closeParams$delegate");
        Map<String, Object> away = new HashMap<>(), home = new HashMap<>();
        // The wallpaper stays where it is, both ways.
        away.put("getWallpaperScaleEnabled", false);
        away.put("getWallpaperScale", 1f);
        home.put("getWallpaperScaleEnabled", false);
        // Its own blur, icon by icon, stays off.
        away.put("getIconBlur", false);
        away.put("getWallpaperBlur", false);
        away.put("getWindowPositionDuration", OPEN);
        away.put("getWindowPositionInterpolatorX1", 0.2f);
        away.put("getWindowPositionInterpolatorY1", 0f);
        away.put("getWindowPositionInterpolatorX2", 0f);
        away.put("getWindowPositionInterpolatorY2", 1f);
        away.put("getHomeDuration", 250L);
        away.put("getHomeInterpolatorX1", 0f);
        away.put("getHomeInterpolatorY1", 0.6f);
        away.put("getHomeInterpolatorX2", 0.4f);
        away.put("getHomeInterpolatorY2", 1f);
        check(opens, away);
        check(closes, home);
        // The getters are short enough to have been copied into everything that asks, so what they read is replaced.
        XposedBridge.hookAllConstructors(params, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("app opening numbers", () -> {
                    open.set(param.thisObject, later(lazy, open.get(param.thisObject), opens, away));
                    close.set(param.thisObject, later(lazy, close.get(param.thisObject), closes, home));
                });
            }
        });
        ShadeHooks.unInline(XposedHelpers.findClass(MOVE + "data.AppTransitionParams_Factory", loader), "newInstance");
        ShadeHooks.unInline(XposedHelpers.findClass(MOVE + "data.AppTransitionParams_Factory", loader), "get");
    }

    /** A wrong name or type here would only show once an app opens. */
    private static void check(Class<?> type, Map<String, Object> values) throws NoSuchMethodException {
        for (Map.Entry<String, Object> value : values.entrySet()) {
            Class<?> wants = type.getMethod(value.getKey()).getReturnType();
            Object is = value.getValue();
            if (!(wants == long.class ? is instanceof Long : wants == float.class ? is instanceof Float : wants == boolean.class && is instanceof Boolean))
                throw new NoSuchMethodException(wants + " " + value.getKey());
        }
    }

    /** One UI only works its numbers out when they're first needed, and that stays so. */
    private static Object later(Class<?> lazy, Object stock, Class<?> type, Map<String, Object> values) {
        Object[] made = new Object[1];
        return Proxy.newProxyInstance(lazy.getClassLoader(), new Class<?>[]{lazy}, (self, method, args) -> {
            if (!method.getName().equals("getValue")) return pass(stock, method, args);
            if (made[0] == null) made[0] = with(type, pass(stock, method, args), values);
            return made[0];
        });
    }

    static Object with(Class<?> type, Object stock, Map<String, Object> values) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (self, method, args) -> {
            if (method.getName().equals("equals")) return self == args[0];
            Object ours = args == null ? values.get(method.getName()) : null;
            return ours != null ? ours : pass(stock, method, args);
        });
    }

    private static Object pass(Object to, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(to, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static void curve(ClassLoader loader) {
        Class<?> window = XposedHelpers.findClass(MOVE + "anim.floating.calculator.ValueBaseCalculator", loader);
        Field curve = XposedHelpers.findField(window, "positionInterpolator"), input = XposedHelpers.findField(window, "input");
        XposedBridge.hookAllConstructors(window, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("app opening curve", () -> {
                    if ((Boolean) XposedHelpers.callMethod(input.get(param.thisObject), "isForward")) curve.set(param.thisObject, emphasized());
                });
            }
        });
    }

    private static void behind(ClassLoader loader) throws Exception {
        Class<?> blur = XposedHelpers.findClass(MOVE + "anim.BlurAnimator", loader);
        Field root = XposedHelpers.findField(blur, "spaceRootView");
        // "Only for swiping home." It's asked once per animation, and everything after it is replaced below.
        Calls.hook(blur, "supportBlur", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) { param.setResult(true); }
        });
        ShadeHooks.unInline(blur, "start");
        // (how far, which way, whether you end up on the home screen)
        Calls.hook(blur, "applyBlur", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("home behind apps", () -> {
                    String way = ((Enum<?>) param.args[1]).name();
                    Reference<?> held = (Reference<?>) root.get(param.thisObject);
                    View home = held == null ? null : (View) held.get();
                    // One UI clears up after itself then.
                    if (way.equals("END") || home == null) return;
                    param.setResult(null);
                    boolean opens = way.equals("OPEN");
                    HomeDepth.go(home, opens, (Boolean) param.args[2]);
                    if (opens ? toldOpen : toldClose) return;
                    if (opens) toldOpen = true; else toldClose = true;
                    Entry.log((opens ? "app opens over" : "app closes to") + " a blurred home, " + home.getWidth() + "x" + home.getHeight());
                });
            }
        });
        Calls.hook(blur, "reset", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guardOnce("home behind apps", HomeDepth::done); }
        });
        ShadeHooks.unInline(blur, "end");
        // One UI makes home smaller and fades it out completely under an app that opens, and grows it back by itself.
        Class<?> frame = XposedHelpers.findClass("com.honeyspace.sdk.transition.ContentsAnimation$AnimationParams", loader);
        Constructor<?> make = null;
        for (Constructor<?> c : frame.getDeclaredConstructors()) if (c.getParameterCount() == 8) make = c;
        if (make == null) throw new NoSuchMethodException("AnimationParams");
        Constructor<?> maker = make;
        maker.setAccessible(true);
        Constructor<?> tuning = XposedHelpers.findClass("com.honeyspace.sdk.transition.ContentsAnimation$TuningData", loader).getConstructor(int.class, float.class, int.class);
        String[] parts = {"type", "progress", "end", "needCloseAlphaAnim", "byGesture", "touchOngoing", "itemTouchEvent", "tuningData"};
        Field[] fields = new Field[parts.length];
        for (int i = 0; i < parts.length; i++) fields[i] = XposedHelpers.findField(frame, parts[i]);
        Calls.hook(XposedHelpers.findClass(UI + "honeypots.homescreen.presentation.HomescreenPot", loader), "playContentAnimator", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("home under an app", () -> {
                    Object now = param.args[0];
                    if (now == null || fields[2].getBoolean(now)) return;
                    String what = ((Enum<?>) fields[0].get(now)).name();
                    boolean opens = what.equals("AppLaunch");
                    if (!opens && !what.equals("AppClose")) return;
                    Object[] values = new Object[fields.length];
                    for (int i = 0; i < values.length; i++) values[i] = fields[i].get(now);
                    // Only a little darker.
                    if (opens) values[1] = (Float) values[1] * DIM;
                    // Good Lock can set three things here: shrink or move, how small, how far. One UI only listens to it on the way back after a swipe.
                    values[4] = true;
                    values[7] = tuning.newInstance(0, 1f, 0);
                    param.args[0] = maker.newInstance(values);
                });
            }
        });
        // The app drawer shrinks a little too, when an app opens from there.
        Calls.hook(XposedHelpers.findClass(UI + "honeypots.appscreen.presentation.AppscreenPot", loader), "playContentAnimator", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("app drawer under an app", () -> {
                    Object now = param.args[0];
                    if (now != null && !fields[2].getBoolean(now) && ((Enum<?>) fields[0].get(now)).name().equals("AppLaunch")) param.setResult(null);
                });
            }
        });
    }

    /** Home's own fade when an app closes. The rest is HomeDepth's. */
    private static void back(ClassLoader loader) {
        Calls.hook(XposedHelpers.findClass(MOVE + "anim.ContentsAnimator", loader), "create", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("home coming back", () -> {
                    // (screens, what for, how long, with a swipe, the touch)
                    if (!((Enum<?>) param.args[1]).name().equals("AppClose") || (Boolean) param.args[3] || !(param.getResult() instanceof ValueAnimator)) return;
                    ValueAnimator fade = (ValueAnimator) param.getResult();
                    fade.setDuration(FADE_IN);
                    fade.setInterpolator(new LinearInterpolator());
                });
            }
        });
    }

    private static void pages(ClassLoader loader) throws NoSuchMethodException {
        Class<?> pages = XposedHelpers.findClass(UI + "common.FastRecyclerView", loader);
        Method slow = Calls.find(pages, "getPageSnapDuration");
        // (page, distance, time)
        XposedBridge.hookMethod(pages.getDeclaredMethod("snapToPage", int.class, int.class, int.class), new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                int stock = (Integer) param.args[2];
                int[] usual = {0};
                Entry.guardOnce("page swiping", () -> usual[0] = (Integer) slow.invoke(param.thisObject));
                // That's a page that was let go of, not thrown.
                if (stock <= 0 || stock == usual[0]) return;
                param.args[2] = Math.max(1, Math.round(stock * SETTLE));
                if (toldPage) return;
                toldPage = true;
                Entry.log("page swipe settles in " + param.args[2] + " ms, One UI's " + stock);
            }
        });
    }

    /** SystemUI tells home when to come in. One UI has it jump out from three quarters of its size, all at once. */
    private static void unlock(ClassLoader loader) {
        Class<?> told = XposedHelpers.findClass("com.android.systemui.shared.system.smartspace.ILauncherUnlockAnimationController$Stub", loader);
        Set<Class<?>> seen = new HashSet<>();
        // One UI's own part has no readable name. It's whatever answers SystemUI.
        XposedBridge.hookAllConstructors(told, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("unlocking to home", () -> {
                    if (!seen.add(param.thisObject.getClass())) return;
                    boolean found = false;
                    for (Method m : param.thisObject.getClass().getDeclaredMethods()) {
                        Class<?>[] takes = m.getParameterTypes();
                        if (takes.length != 3 || takes[0] != View.class || takes[1] != long.class || takes[2] != long.class) continue;
                        XposedBridge.hookMethod(m, IN);
                        found = true;
                    }
                    if (!found) Entry.log("unlocking stays One UI's: its animation has moved");
                });
            }
        });
    }

    /** (home, how long, after how long). One UI's springs start from the size it's at, so from here they have nothing to do. */
    private static final XC_MethodHook IN = new XC_MethodHook() {
        @Override protected void beforeHookedMethod(MethodHookParam param) {
            Entry.guardOnce("unlocking to home", () -> {
                View home = (View) param.args[0];
                home.setScaleX(1);
                home.setScaleY(1);
                int parts = HomeReveal.play(home, Math.max(0, (Long) param.args[2]));
                if (toldUnlock) return;
                toldUnlock = true;
                Entry.log("unlocked to home, " + parts + " parts");
            });
        }
    };
}
