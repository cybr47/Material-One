package com.quinnobc.materialone.hook;

import android.app.Application;
import android.content.Context;
import android.content.res.Resources;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.quinnobc.materialone.core.IconSize;
import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Status;
import com.quinnobc.materialone.core.Version;
import com.quinnobc.materialone.draw.NavMark;
import com.quinnobc.materialone.glance.Agenda;
import com.quinnobc.materialone.glance.Feed;

import java.util.HashSet;
import java.util.Set;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookZygoteInit, IXposedHookLoadPackage {
    static final String PACKAGE = "com.quinnobc.materialone";
    private static final String[] KEYS = {Prefs.COLORS, Prefs.GLASS, Prefs.SHADE, Prefs.PANEL, Prefs.NOTIFICATIONS, Prefs.MEDIA, Prefs.VOLUME, Prefs.POWER, Prefs.STATUS, Prefs.BATTERY, Prefs.LOCK, Prefs.CLOCK, Prefs.PROMPT, Prefs.SHOT, Prefs.HOME, Prefs.DRAWER, Prefs.HOME_SEARCH, Prefs.ICONS, Prefs.GLANCE, Prefs.NAV, Prefs.MOTION, Prefs.SWIPE, Prefs.SETTINGS, Prefs.FONT, Prefs.SHAPES, Prefs.SWITCHES, Prefs.SLIDERS,
            Prefs.PROGRESS, Prefs.CHECKS, Prefs.DIALOGS, Prefs.MENUS};

    private static String modulePath;

    @Override public void initZygote(StartupParam param) { modulePath = param.modulePath; }

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (PACKAGE.equals(lp.packageName)) {
            System.setProperty(Prefs.ACTIVE, "1");
            guard("state of the system part", () -> System.setProperty(Status.SYSTEM_HERE, (String) XposedHelpers.callStaticMethod(Class.forName("android.os.SystemProperties"), "get", Status.SYSTEM)));
            return;
        }
        // Android itself. There's one small thing to do, and nothing below is for it.
        if (lp.appInfo == null && ("android".equals(lp.packageName) || "system".equals(lp.packageName))) {
            guard("turning the screen off", () -> SleepHooks.hook(lp.classLoader));
            return;
        }
        // Extra packages inside a shared process are left alone.
        if (!lp.isFirstApplication || lp.appInfo == null || "android".equals(lp.packageName)) return;
        // Settings' search asks this one for a few words every now and then, in a process of its own.
        if (Status.STYLE_APP.equals(lp.packageName) && !lp.packageName.equals(lp.processName)) return;

        long begin = SystemClock.uptimeMillis();
        Kept prefs = Kept.read(lp);
        int edits = prefs.getInt(Prefs.EDITS + lp.packageName, 0);
        if (!prefs.getBoolean(Prefs.MASTER, true)) {
            idle(lp, Status.OFF, edits);
            return;
        }
        Set<String> on = new HashSet<>();
        for (String key : KEYS) if (prefs.getBoolean(key, true)) on.add(key);
        boolean home = HomeHooks.HOME.equals(lp.packageName);
        if (!home) {
            on.remove(Prefs.HOME);
            on.remove(Prefs.DRAWER);
            on.remove(Prefs.HOME_SEARCH);
        }
        // SystemUI knows what's in the calendar.
        if (!home && !ShadeHooks.SYSTEMUI.equals(lp.packageName)) on.remove(Prefs.GLANCE);
        if (!home && !ShadeHooks.SYSTEMUI.equals(lp.packageName)) on.remove(Prefs.NAV);
        if (!home && !ShadeHooks.SYSTEMUI.equals(lp.packageName)) on.remove(Prefs.MOTION);
        if (!on.contains(Prefs.MOTION)) on.remove(Prefs.SWIPE);
        boolean search = FinderHooks.SEARCH.equals(lp.packageName);
        if (!search && !SettingsHooks.SETTINGS.equals(lp.packageName)) on.remove(Prefs.SETTINGS);
        // These two start in the middle of something, so they only get what they need.
        if (PromptHooks.APP.equals(lp.packageName)) on.retainAll(Set.of(Prefs.PROMPT, Prefs.FONT));
        else on.remove(Prefs.PROMPT);
        if (ShotHooks.APP.equals(lp.packageName)) on.retainAll(Set.of(Prefs.SHOT, Prefs.FONT));
        else on.remove(Prefs.SHOT);
        boolean picker = Status.STYLE_APP.equals(lp.packageName);
        if (picker) on.retainAll(Set.of(Prefs.CLOCK));
        if (on.isEmpty()) {
            idle(lp, Status.OFF, edits);
            return;
        }

        Overrides.shade = prefs.getInt(Prefs.SHADE_STRENGTH, 100) / 100f;
        Overrides.exact = prefs.getBoolean(Prefs.EXACT, Prefs.startsOn(Prefs.EXACT));
        PanelHooks.byState = prefs.getBoolean(Prefs.TILE_STATE, Prefs.startsOn(Prefs.TILE_STATE));
        PlayerHooks.on = prefs.getBoolean(Prefs.PLAYER, Prefs.startsOn(Prefs.PLAYER));
        Overrides.tiles = on.contains(Prefs.PANEL);
        TopTiles.on = Overrides.topTiles = Overrides.tiles && prefs.getBoolean(Prefs.TOP_TILES, Prefs.startsOn(Prefs.TOP_TILES));
        Overrides.paper = Overrides.tiles && on.contains(Prefs.SHADE);
        Overrides.launcher = on.contains(Prefs.HOME);
        Overrides.settings = on.contains(Prefs.SETTINGS);
        Overrides.black = Overrides.settings && prefs.getBoolean(Prefs.SETTINGS_BLACK, Prefs.startsOn(Prefs.SETTINGS_BLACK));
        Overrides.search = Overrides.settings && search;
        HomeBars.standOut = prefs.getBoolean(Prefs.NAV_HOME, Prefs.startsOn(Prefs.NAV_HOME));
        NavMark.colored = prefs.getBoolean(Prefs.NAV_COLOR, Prefs.startsOn(Prefs.NAV_COLOR));
        ClockHooks.choose(prefs.clock());
        HomeDots.keep = prefs.getBoolean(Prefs.DOTS, Prefs.startsOn(Prefs.DOTS));
        SearchHooks.style = prefs.getInt(Prefs.SEARCH_STYLE, Prefs.SEARCH_PALETTE);
        if (ShadeHooks.SYSTEMUI.equals(lp.packageName)) IconSize.load(key -> prefs.getInt(key, 0));
        HomeHooks.everyFolder = prefs.getBoolean(Prefs.ALL_FOLDERS, Prefs.startsOn(Prefs.ALL_FOLDERS));

        SafetyStop stop = new SafetyStop(lp, prefs.getInt(Prefs.RETRY, 0));
        if (stop.tripped()) {
            log(lp.packageName + " crashed, so the module is sitting this one out. Use \"Try again\" in the app.");
            idle(lp, Status.PAUSED, edits);
            return;
        }
        stop.arm();
        Entry.guardOnce("palette memory", () -> Palette.remember(XposedHelpers.findField(Resources.class, "mResourcesImpl")));

        guard("early " + lp.packageName, () -> {
            if (on.contains(Prefs.COLORS)) PaletteOverlay.hook(lp.packageName);
            if (on.contains(Prefs.SLIDERS)) SliderHooks.hook(lp.classLoader);
            if (on.contains(Prefs.DIALOGS)) DialogHooks.hook();
            if (on.contains(Prefs.SHADE) && ShadeHooks.SYSTEMUI.equals(lp.processName)) {
                ShadeHooks.hook(lp.classLoader);
                LightPanel.hook(lp.classLoader);
            }
            if (on.contains(Prefs.PANEL) && ShadeHooks.SYSTEMUI.equals(lp.processName)) PanelHooks.hook(lp.classLoader);
            if (on.contains(Prefs.SWITCHES) && ShadeHooks.SYSTEMUI.equals(lp.processName)) PanelSwitches.hook(lp.classLoader);
            if (on.contains(Prefs.NOTIFICATIONS) && ShadeHooks.SYSTEMUI.equals(lp.processName)) {
                NotificationHooks.hook(lp.classLoader);
                CardHooks.hook(lp.classLoader);
                HoldHooks.hook(lp.classLoader);
                LiveHooks.hook(lp.classLoader);
            }
            if (on.contains(Prefs.MEDIA) && ShadeHooks.SYSTEMUI.equals(lp.processName)) {
                MediaHooks.hook(lp.classLoader);
                PlayerHooks.hook(lp.classLoader);
            }
            InnerShade.on = on.contains(Prefs.PANEL) && on.contains(Prefs.SHADE) && prefs.getBoolean(Prefs.INNER, Prefs.startsOn(Prefs.INNER));
            if (ShadeHooks.SYSTEMUI.equals(lp.processName)) InnerShade.hook(lp.classLoader);
            if (on.contains(Prefs.VOLUME) && ShadeHooks.SYSTEMUI.equals(lp.processName)) VolumeHooks.hook(lp.classLoader);
            if (on.contains(Prefs.POWER) && ShadeHooks.SYSTEMUI.equals(lp.processName)) PowerHooks.hook(lp.classLoader);
            if ((on.contains(Prefs.STATUS) || on.contains(Prefs.BATTERY)) && ShadeHooks.SYSTEMUI.equals(lp.processName)) StatusBarHooks.hook(lp.classLoader, on.contains(Prefs.STATUS), on.contains(Prefs.BATTERY));
            if (on.contains(Prefs.LOCK) && ShadeHooks.SYSTEMUI.equals(lp.processName)) LockHooks.hook(lp.classLoader);
            if (on.contains(Prefs.CLOCK) && ShadeHooks.SYSTEMUI.equals(lp.processName)) guard("lock screen clock", () -> ClockHooks.hook(lp.classLoader, modulePath));
            if (on.contains(Prefs.CLOCK) && picker) guard("Wallpaper and style", () -> PickerHooks.hook(lp.classLoader));
            if (on.contains(Prefs.MOTION) && ShadeHooks.SYSTEMUI.equals(lp.processName)) ShadeMotion.hook(lp.classLoader, on.contains(Prefs.SWIPE));
            if (on.contains(Prefs.HOME)) HomeHooks.hook(lp.classLoader);
            if (on.contains(Prefs.MOTION) && home) MotionHooks.hook(lp.classLoader);
            if (on.contains(Prefs.DRAWER)) DrawerHooks.hook(lp.classLoader);
            if (home) SearchHooks.hook(lp.classLoader, on.contains(Prefs.HOME_SEARCH));
            if (on.contains(Prefs.SETTINGS)) {
                if (search) FinderHooks.hook(lp.classLoader);
                else SettingsHooks.hook(lp.classLoader);
            }
            if (on.contains(Prefs.ICONS) || home) IconHooks.hook(lp.classLoader, lp.packageName, on.contains(Prefs.ICONS));
            if (home) guard("search bar logo", () -> ThemedHooks.logo(lp.classLoader));
            if (on.contains(Prefs.GLANCE) && home) GlanceHooks.hook(lp.classLoader);
            if (on.contains(Prefs.PROMPT)) PromptHooks.hook(lp.classLoader);
            if (on.contains(Prefs.SHOT) && ShotHooks.APP.equals(lp.processName)) ShotHooks.hook(lp.classLoader);
        });

        long hooked = SystemClock.uptimeMillis() - begin;
        attached(lp, (app, context) -> {
            long since = SystemClock.uptimeMillis();
            Resources res = context.getResources();
            guard("palette", () -> Palette.probe(res));
            if (on.contains(Prefs.FONT)) guard("font", () -> FontHooks.install(modulePath));
            long font = SystemClock.uptimeMillis() - since;
            if ((on.contains(Prefs.GLANCE) || on.contains(Prefs.CLOCK)) && ShadeHooks.SYSTEMUI.equals(lp.processName)) new Handler(Looper.getMainLooper()).post(() -> guard("calendar for At a Glance", () -> Agenda.serve(app, LOG)));
            if (!picker) guard("resources", () -> ResourceHooks.install(app, context, lp, on));
            if (on.contains(Prefs.NAV) && home && lp.packageName.equals(lp.processName)) guard("navigation buttons at home", () -> HomeBars.hook(app, lp.classLoader));
            stop.watch();
            if (lp.packageName.equals(lp.processName)) Link.start(app, context, lp.packageName, Status.ON, edits);
            long all = hooked + SystemClock.uptimeMillis() - since;
            log(lp.processName + " ready in " + all + " ms: hooks " + hooked + ", font " + font + ", values " + (all - hooked - font));
        });
    }

    private interface Attached { void run(Application app, Context context); }

    /** Nothing is changed in this process, but the app can still ask it how things are. */
    private static void idle(XC_LoadPackage.LoadPackageParam lp, int state, int edits) {
        if (lp.packageName.equals(lp.processName)) attached(lp, (app, context) -> Link.start(app, context, lp.packageName, state, edits));
    }

    private static void attached(XC_LoadPackage.LoadPackageParam lp, Attached then) {
        XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
            private boolean done;

            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Context context = (Context) param.args[0];
                if (done || !lp.packageName.equals(context.getPackageName())) return;
                done = true;
                then.run((Application) param.thisObject, context);
            }
        });
    }

    interface Step { void run() throws Throwable; }

    /** A broken step must never take the host app down with it. */
    static void guard(String what, Step step) {
        try {
            step.run();
        } catch (Unfit e) {
            log(what + ": " + e.getMessage());
        } catch (Throwable t) {
            Link.failures++;
            log(what + " failed");
            XposedBridge.log(t);
        }
    }

    private static final Set<String> failed = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** For steps that run on every frame: the log gets the first failure only. */
    static void guardOnce(String what, Step step) {
        try {
            step.run();
        } catch (Throwable t) {
            if (!failed.add(what)) return;
            if (t instanceof Unfit) {
                log(what + ": " + t.getMessage());
                return;
            }
            Link.failures++;
            log(what + " failed");
            XposedBridge.log(t);
        }
    }

    /** For the parts that don't know about hooks. */
    static final Feed.Log LOG = new Feed.Log() {
        @Override public void failed(String what, Throwable t) { guardOnce(what, () -> { throw t; }); }

        @Override public void say(String words) { log(words); }
    };

    private static final Set<String> SAID = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static void logOnce(String message) { if (SAID.add(message)) log(message); }

    static void log(String message) { XposedBridge.log("[Material One " + Version.NAME + "] " + message); }
}
