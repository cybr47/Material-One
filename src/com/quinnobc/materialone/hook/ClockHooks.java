package com.quinnobc.materialone.hook;

import android.app.AndroidAppHelper;
import android.content.Context;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.view.View;
import android.view.ViewGroup;

import com.quinnobc.materialone.core.ClockLook;
import com.quinnobc.materialone.draw.Face;
import com.quinnobc.materialone.draw.Ink;
import com.quinnobc.materialone.glance.Feed;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Finds One UI's lock screen and the clock on it. They're part of the Always On Display app, which SystemUI loads as a plugin, so its classes only exist
 * once that has happened. {@link LockPage} is in charge, whichever clock One UI has. Where it can't be, on the inner screen with One UI's widgets, One UI
 * still says where things go, and {@link LockClock} takes the place of its digital clocks. What it looks like is up to the app.
 */
final class ClockHooks {
    private static final String CLOCKS = "com.samsung.android.uniform.widget.clock.", FACE = "com.samsung.android.app.facewidget.";
    private static final String TWO_ROWS = CLOCKS + "DigitalVerticalClockView";
    private static final Set<String> OURS = Set.of(CLOCKS + "DigitalHorizontalClockView", TWO_ROWS);
    /** The lock screen, and Always On Display. The others are for covers with a window. */
    private static final Set<String> PLACES = Set.of("LOCK_SCREEN", "AOD");

    static ClockLook look = ClockLook.of(Collections.emptyMap());
    private static AssetManager assets;
    private static boolean blurred;
    private static Face face;
    /** One UI's clocks. */
    private static final Set<ViewGroup> clocks = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<ClassLoader> loaders = Collections.newSetFromMap(new WeakHashMap<>());
    /** Notifications come before there's a lock screen to show them on. */
    private static final Map<String, StatusBarNotification> early = new LinkedHashMap<>();

    /** What One UI told its clock, because it's told some of it before the new one is in there. */
    private static final class Told {
        private static final String KEY = "materialone_told";

        boolean blur;
        private int blurring;
        LockClock mine;

        static Told by(Object clock) {
            Told told = (Told) XposedHelpers.getAdditionalInstanceField(clock, KEY);
            if (told == null) XposedHelpers.setAdditionalInstanceField(clock, KEY, told = new Told());
            return told;
        }
    }

    private ClockHooks() {}

    static void assets(String modulePath) throws Exception { assets = FontHooks.assets(modulePath); }

    static void hook(ClassLoader loader, String modulePath) throws Exception {
        assets(modulePath);
        Calls.hook(XposedHelpers.findClass("com.android.systemui.facewidget.plugin.PluginFaceWidgetManager", loader), "onPluginConnected", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("lock screen clock's app", () -> {
                    LockPage.manager(param.thisObject);
                    // The plugin itself can be behind a class of SystemUI's. Its context always knows where it came from.
                    ClassLoader theirs = ((Context) param.args[1]).getClassLoader();
                    if (XposedHelpers.findClassIfExists(CLOCKS + "AbsClockView", theirs) == null) theirs = param.args[0].getClass().getClassLoader();
                    if (plugin(theirs)) Entry.log("lock screen clock: found One UI's");
                });
            }
        });
        Entry.guard("At a Glance on the lock screen: notifications", () -> notifications(loader));
    }

    /** @return false if that's been done */
    static boolean plugin(ClassLoader loader) {
        if (!loaders.add(loader)) return false;
        Entry.guard("lock screen clock", () -> clocks(loader));
        Entry.guard("lock screen's fixed places", () -> places(loader));
        return true;
    }

    // ---- where everything is

    private static void places(ClassLoader loader) {
        Class<?> room = XposedHelpers.findClass(FACE + "SecKeyguardClockPositionAlgorithm", loader);
        XposedHelpers.findMethodExact(room, "getClockContainerHeightWithBottomMargin");
        // Everything below the clock goes by where the clock is, and how much room One UI has for it.
        Calls.hook(room, "getTopMargin", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("lock screen: where things start", () -> {
                    int now = LockPage.above(0) < 0 ? -1 : LockPage.above((int) XposedHelpers.callMethod(param.thisObject, "getClockContainerHeightWithBottomMargin"));
                    if (now >= 0) param.setResult(now);
                });
            }
        });
        // On the inner screen the cards aren't below the clock, so they can start higher than it is.
        Calls.hook(room, "getMinStackScrollerPadding", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("lock screen: where cards start", () -> {
                    int now = LockPage.cards();
                    if (now >= 0 && param.getResult() instanceof Float) param.setResult((float) now);
                    else if (now >= 0 && param.getResult() instanceof Integer) param.setResult(now);
                });
            }
        });
        for (String name : new String[]{"getMinStackScrollerPadding", "getLockClockPositionY", "getClockContainerPosition", "getFaceWidgetPosition", "run"}) ShadeHooks.unInline(room, name);
        XposedHelpers.findAndHookMethod(room, "getFaceWidgetPosition", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guardOnce("lock screen: where the clock is", () -> LockPage.placed((int) XposedHelpers.callMethod(param.thisObject, "getClockContainerY"))); }
        });
        Class<?> model = XposedHelpers.findClass(FACE + "FaceWidgetViewModel", loader);
        ShadeHooks.unInline(model, "N");
        // Fingers on something that can be tapped aren't there to unlock the phone.
        Calls.hook(model, "isInContentBounds", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (Boolean.FALSE.equals(param.getResult())) Entry.guardOnce("lock screen: taps", () -> { if (LockPage.wants((float) param.args[0], (float) param.args[1])) param.setResult(true); });
            }
        });
        Class<?> front = XposedHelpers.findClassIfExists(FACE + "plugin.PluginKeyguardStatusViewImpl", loader);
        if (front != null) ShadeHooks.unInline(front, "isInContentBounds");
        Calls.hook(XposedHelpers.findClass(FACE + "SecKeyguardStatusView", loader), "onAttachedToWindow", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("lock screen's fixed places", () -> {
                    ViewGroup root = (ViewGroup) param.thisObject;
                    // The plugin's own context doesn't know about fonts and colors.
                    LockPage.put(root, root.getRootView() == root ? root.getContext() : root.getRootView().getContext());
                    synchronized (early) {
                        Feed feed = LockPage.feed();
                        if (feed == null) return;
                        for (StatusBarNotification n : early.values()) feed.posted(n);
                        early.clear();
                    }
                });
            }
        });
    }

    private static void notifications(ClassLoader loader) {
        Class<?> listener = XposedHelpers.findClass("com.android.systemui.statusbar.NotificationListener", loader);
        Calls.hook(listener, "onListenerConnected", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("At a Glance on the lock screen: notifications", () -> {
                    StatusBarNotification[] all = ((NotificationListenerService) param.thisObject).getActiveNotifications();
                    if (all != null) for (StatusBarNotification n : all) posted(n);
                });
            }
        });
        XposedBridge.hookAllMethods(listener, "onNotificationPosted", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guardOnce("At a Glance on the lock screen: notification", () -> posted((StatusBarNotification) param.args[0])); }
        });
        XposedBridge.hookAllMethods(listener, "onNotificationRemoved", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("At a Glance on the lock screen: notification", () -> {
                    StatusBarNotification n = (StatusBarNotification) param.args[0];
                    if (n == null) return;
                    synchronized (early) {
                        early.remove(n.getKey());
                    }
                    if (LockPage.feed() != null) LockPage.feed().removed(n);
                });
            }
        });
    }

    private static void posted(StatusBarNotification n) {
        if (n == null) return;
        Feed feed = LockPage.feed();
        if (feed != null) {
            feed.posted(n);
            return;
        }
        synchronized (early) {
            if (Feed.wants(n)) early.put(n.getKey(), n);
            else early.remove(n.getKey());
        }
    }

    // ---- One UI's clock

    private static void clocks(ClassLoader loader) {
        // Where the short methods below are called from.
        Class<?> page = XposedHelpers.findClassIfExists(FACE + "pages.clock.FaceWidgetClockPage", loader);
        if (page != null) for (String name : new String[]{"d", "g", "t", "H", "m", "setDarkAmount"}) ShadeHooks.unInline(page, name);
        Class<?> base = XposedHelpers.findClass(CLOCKS + "AbsClockView", loader);
        Calls.hook(base, "onAttachedToWindow", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (!there(param.thisObject)) return;
                if ("LOCK_SCREEN".equals(category(param.thisObject))) LockPage.clock((View) param.thisObject);
                if (fits(param.thisObject)) Entry.guard("lock screen clock", () -> check((ViewGroup) param.thisObject));
            }
        });
        // Another font has its digits in another order.
        Calls.hook(base, "setFontType", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (fits(param.thisObject)) Entry.guardOnce("lock screen clock's digits", () -> check((ViewGroup) param.thisObject));
            }
        });
        // One UI has the date in the wallpaper's color, and the clock's comes from the app.
        Calls.hook(base, "setColorThemeAdaptiveColor", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (of(param.thisObject) != null) Entry.guardOnce("lock screen clock's color", () -> param.args[0] = ink((View) param.thisObject, (boolean) XposedHelpers.callMethod(param.thisObject, "getCurrentWhiteWallpaperState"), 0).main);
            }
        });
        Calls.hook(base, "getAODColorThemeColor", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (of(param.thisObject) != null) Entry.guardOnce("lock screen clock's dark color", () -> param.setResult(ink((View) param.thisObject, false, 1).main));
            }
        });
        ShadeHooks.unInline(base, "setColorThemeAdaptiveColor");
        // "Blur". One UI makes outlines of its digits and the date for it and draws them past the views, so they'd still be seen.
        for (String name : new String[]{"setBlurEffect", "setBlurEffectEnabled"}) {
            Calls.hook(base, name, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (!there(param.thisObject)) return;
                    Told told = Told.by(param.thisObject);
                    // One of these calls the other. The second only hears what the first one made of it.
                    if (told.blurring++ > 0) return;
                    told.blur = (boolean) param.args[0];
                    if (told.mine == null && !LockPage.covers(LockPage.root((View) param.thisObject)) || !told.blur) return;
                    param.args[0] = false;
                    if (!blurred) Entry.log("lock screen clock: One UI's blur is on, left out");
                    blurred = true;
                }

                @Override protected void afterHookedMethod(MethodHookParam param) { if (there(param.thisObject)) Told.by(param.thisObject).blurring--; }
            });
        }
        Calls.hook(base, "setDozeAmount", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (!there(param.thisObject)) return;
                LockPage.doze((float) param.args[0]);
                LockClock clock = of(param.thisObject);
                if (clock != null) clock.doze((float) param.args[0]);
            }
        });
        Calls.hook(base, "setMediaExpanded", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (!there(param.thisObject)) return;
                LockPage.media((boolean) param.args[0]);
                LockClock clock = of(param.thisObject);
                if (clock != null) clock.media((boolean) param.args[0]);
            }
        });
    }

    private static String category(Object clock) { return String.valueOf(XposedHelpers.callMethod(clock, "getCategory")); }

    private static boolean there(Object view) { return PLACES.contains(category(view)); }

    /** What's made from these two classes is a clock of another kind, with something of its own. */
    private static boolean fits(Object view) { return OURS.contains(view.getClass().getName()) && there(view); }

    private static LockClock of(Object view) { return fits(view) ? Told.by(view).mine : null; }

    private static void check(ViewGroup clock) {
        clocks.add(clock);
        Told told = Told.by(clock);
        if (told.mine == null) {
            told.mine = LockClock.in(clock, clock.getClass().getName().equals(TWO_ROWS), "AOD".equals(category(clock)));
            if (told.mine == null) {
                Entry.logOnce("lock screen clock: One UI's is built in another way");
                return;
            }
            // The hook above turns it around.
            if (told.blur) XposedHelpers.callMethod(clock, "setBlurEffectEnabled", true);
        }
        told.mine.show();
    }

    // ---- what it looks like

    static Face face() {
        if (face != null) return face;
        try {
            return face = Face.of(assets, look.style, look.weight / 100f);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** @param from whose window it's in. The plugin's own resources may not know about the palette */
    static Ink ink(View from, boolean light, float doze) {
        View top = from.getRootView();
        // Before it's on screen, One UI's clock has no others.
        Context all = top == from ? AndroidAppHelper.currentApplication() : top.getContext();
        Resources res = (all == null ? from.getContext() : all).getResources();
        return Ink.of(res, look, light, doze);
    }

    /** One UI goes a little easy on the screen on Always On Display. */
    static float dimmed() {
        for (ViewGroup clock : clocks) if (clock.isAttachedToWindow() && Told.by(clock).mine != null) return Told.by(clock).mine.dimmed();
        return 1;
    }

    static void choose(ClockLook now) {
        if (now.equals(look)) return;
        look = now;
        ClockHooks.face = null;
        LockPage.restyle();
        for (ViewGroup clock : new ArrayList<>(clocks)) if (Told.by(clock).mine != null) Told.by(clock).mine.restyle();
    }
}
