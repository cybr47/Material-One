package com.quinnobc.materialone.hook;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.PatternMatcher;
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import com.quinnobc.materialone.core.Carry;
import com.quinnobc.materialone.core.IconSize;
import com.quinnobc.materialone.core.ClockLook;
import com.quinnobc.materialone.core.Glance;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Status;
import com.quinnobc.materialone.core.Version;
import com.quinnobc.materialone.draw.NavMark;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import de.robv.android.xposed.XposedHelpers;

/**
 * Tells the module's app what's really running in this process, and starts over after an update.
 *
 * An app keeps the module it started with. After an update One UI Home could go on with the old one for days, since
 * nothing ever closes it. It can be closed at any time without losing anything, because Android opens it again right
 * away. Settings, and any other app, waits until nobody is looking at it. SystemUI is left to a button in the app: without it the screen
 * goes black for a moment.
 */
final class Link {
    /** Gives LSPosed time to notice the new version. */
    private static final long SETTLE = 2500;
    /** How long an app that only runs when it's needed is left alone. */
    private static final long REST = 20_000;

    private final String packageName;
    private final int state, edits;
    private int open;
    private boolean leaving, told;
    private Application app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable again = this::leave;
    /** How many steps failed since this process started. */
    static volatile int failures;
    /** The last count of values in place, in words. */
    static volatile String values = "";

    private Link(String packageName, int state, int edits) {
        this.packageName = packageName;
        this.state = state;
        this.edits = edits;
    }

    /** Runs before the app's own code, so it only leaves a note for after that. */
    static void start(Application app, Context context, String packageName, int state, int edits) {
        Link link = new Link(packageName, state, edits);
        new Handler(Looper.getMainLooper()).post(() -> Entry.guard("link to the app", () -> link.listen(app)));
        if (!HomeHooks.HOME.equals(packageName) && !ShadeHooks.SYSTEMUI.equals(packageName)) link.count(app);
    }

    /** They're not there most of the time, see {@link Status#PROMPT_APP}. */
    private static boolean brief(String packageName) { return Status.PROMPT_APP.equals(packageName) || Status.SHOT_APP.equals(packageName); }

    /** Runs beside everything else: Material One may have to be started for it first. */
    private void fetch(Application app) {
        Bundle ask = new Bundle();
        ask.putInt(Status.CODE, Version.CODE);
        // More than one of them can have the same user.
        ask.putString(Status.PACKAGE, packageName);
        String settings;
        try {
            Bundle got = app.getContentResolver().call(Glance.AUTHORITY, Status.SETTINGS, null, ask);
            settings = got == null ? null : got.getString(Status.SETTINGS);
        } catch (RuntimeException e) {
            // Before the first unlock, for one. It has the ones from last time.
            Entry.log("no settings from the app yet: " + e);
            return;
        }
        if (settings == null) return;
        main.post(() -> Entry.guard("settings from the app", () -> {
            boolean news = Kept.save(settings);
            apply(Carry.read(settings));
            if (news && Kept.number(Carry.read(settings), Prefs.EDITS + packageName, 0) != edits) leaveLater();
        }));
    }

    private void leaveLater() {
        leaving = true;
        leave();
    }

    /** Somebody's looking at it, it has only just been started for something, or it's busy, with a screen recording for one. */
    private boolean busy() {
        if (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime() < REST || !windows().isEmpty()) return true;
        if (!Status.SHOT_APP.equals(packageName)) return false;
        for (ActivityManager.RunningServiceInfo each : app.getSystemService(ActivityManager.class).getRunningServices(100)) if (each.pid == Process.myPid() && (each.started || each.foreground)) return true;
        return false;
    }

    private void listen(Application app) {
        this.app = app;
        if (brief(packageName)) new Thread(() -> fetch(app), "Material One").start();
        app.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) { Entry.guard("status", () -> answer(intent)); }
        }, new IntentFilter(Status.ASK), Status.PERMISSION, null, Context.RECEIVER_EXPORTED);
        if (ShadeHooks.SYSTEMUI.equals(packageName)) return;
        IntentFilter updated = new IntentFilter(Intent.ACTION_PACKAGE_REPLACED);
        updated.addDataScheme("package");
        updated.addDataSchemeSpecificPart(Entry.PACKAGE, PatternMatcher.PATTERN_LITERAL);
        app.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                main.postDelayed(Link.this::leaveLater, SETTLE);
            }
        }, updated, Context.RECEIVER_EXPORTED);
    }

    private void answer(Intent intent) throws RemoteException {
        String settings = intent.getStringExtra(Status.SETTINGS);
        if (settings != null) {
            try {
                boolean news = Kept.save(settings);
                if (news && brief(packageName) && Kept.number(Carry.read(settings), Prefs.EDITS + packageName, 0) != edits) leaveLater();
            } catch (java.io.IOException e) {
                // Then LSPosed's copy has to do.
                if (!told) Entry.log("couldn't keep the settings: " + e);
                told = true;
            }
            Entry.guard("settings from the app", () -> apply(Carry.read(settings)));
        }
        Messenger to = intent.getParcelableExtra(Status.REPLY_TO, Messenger.class);
        if (to == null) return;
        Bundle b = new Bundle();
        b.putString(Status.PACKAGE, packageName);
        b.putInt(Status.CODE, Version.CODE);
        b.putString(Status.NAME, Version.NAME);
        b.putInt(Status.STATE, state);
        b.putInt(Status.EDITS, edits);
        b.putLong(Status.BORN, Process.getStartElapsedRealtime());
        b.putInt(Status.FAILURES, failures);
        b.putString(Status.VALUES, values);
        if (LockPage.last != null) b.putString(Status.CLOCK, LockPage.last);
        Message m = Message.obtain();
        m.setData(b);
        to.send(m);
    }

    /** The few settings that don't need a restart. See {@link Prefs#live}. */
    private void apply(Map<String, ?> all) {
        if (state != Status.ON) return;
        boolean colored = Kept.bool(all, Prefs.NAV_COLOR, Prefs.startsOn(Prefs.NAV_COLOR));
        if (colored != NavMark.colored) {
            NavMark.recolor(colored);
            // SystemUI's buttons don't listen to the pictures in them, so nothing would happen until the next touch.
            if (ShadeHooks.SYSTEMUI.equals(packageName)) for (View root : windows()) redraw(root);
        }
        if (ShadeHooks.SYSTEMUI.equals(packageName) && IconSize.load(key -> Kept.number(all, key, 0))) StatusBarHooks.resize();
        if (ShadeHooks.SYSTEMUI.equals(packageName)) ClockHooks.choose(ClockLook.of(all));
        if (!HomeHooks.HOME.equals(packageName)) return;
        HomeBars.standOut(Kept.bool(all, Prefs.NAV_HOME, Prefs.startsOn(Prefs.NAV_HOME)));
        HomeDots.keep(Kept.bool(all, Prefs.DOTS, Prefs.startsOn(Prefs.DOTS)));
        SearchHooks.restyle(Kept.number(all, Prefs.SEARCH_STYLE, Prefs.SEARCH_PALETTE));
    }

    @SuppressWarnings("unchecked")
    private static List<View> windows() {
        Object all = XposedHelpers.callStaticMethod(XposedHelpers.findClass("android.view.WindowManagerGlobal", null), "getInstance");
        return new ArrayList<>((List<View>) XposedHelpers.getObjectField(all, "mViews"));
    }

    static void redraw(View view) {
        if (view.getClass().getSimpleName().equals("KeyButtonView")) view.invalidate();
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) redraw(((ViewGroup) view).getChildAt(i));
    }

    private void count(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(Activity a) { open++; }

            @Override public void onActivityStopped(Activity a) {
                open--;
                if (leaving) leave();
            }

            @Override public void onActivityCreated(Activity a, Bundle state) {}
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle state) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }

    private void leave() {
        if (open > 0) return;
        if (brief(packageName) && busy()) {
            main.removeCallbacks(again);
            main.postDelayed(again, REST);
            return;
        }
        Entry.log(packageName + " starts over for the new version or settings");
        Process.killProcess(Process.myPid());
    }
}
