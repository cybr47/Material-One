package com.quinnobc.materialone.ui;

import android.app.BroadcastOptions;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Messenger;
import android.os.SystemClock;

import com.quinnobc.materialone.core.Carry;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Status;
import com.quinnobc.materialone.core.Version;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What each app is running right now, and how to restart it. */
public final class Running {
    enum State { ASKING, RESTARTING, CURRENT, OLD, CHANGED, PAUSED, SILENT }

    /** Long enough for an app that Android had put to sleep. */
    private static final long PATIENCE = 1500;

    private final Context context;
    private final SharedPreferences prefs;
    private final Runnable changed;
    private final Map<String, Bundle> answers = new HashMap<>();
    /** Asked again and not heard from yet. What they said before still stands until then. */
    private final Set<String> owing = new HashSet<>();
    /** On their way out, with when the process that has to go was started. */
    private final Map<String, Long> leaving = new HashMap<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Messenger inbox;
    private boolean waiting;
    private int round;

    Running(Context context, SharedPreferences prefs, Runnable changed) {
        this.context = context;
        this.prefs = prefs;
        this.changed = changed;
        inbox = new Messenger(new Handler(Looper.getMainLooper(), message -> {
            Bundle data = message.getData();
            String app = data.getString(Status.PACKAGE);
            if (app != null) heard(app, data);
            changed.run();
            return true;
        }));
    }

    private void heard(String app, Bundle data) {
        owing.remove(app);
        Long old = leaving.get(app);
        // The last words of the process that's being closed.
        if (old != null && old == data.getLong(Status.BORN)) return;
        leaving.remove(app);
        answers.put(app, data);
    }

    /** Also hands every app the settings as they are now. */
    private static void tell(Context context, SharedPreferences prefs, Messenger inbox) {
        String settings = Carry.write(prefs.getAll());
        List<String> all = new ArrayList<>(Arrays.asList(Parts.APPS));
        all.addAll(Arrays.asList(Parts.BRIEF));
        for (String app : all) {
            Intent ask = new Intent(Status.ASK).setPackage(app).putExtra(Status.REPLY_TO, inbox).putExtra(Status.SETTINGS, settings).addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            context.sendBroadcast(ask, null, BroadcastOptions.makeBasic().setDeferralPolicy(BroadcastOptions.DEFERRAL_POLICY_NONE).toBundle());
        }
    }

    void ask() {
        waiting = true;
        int now = ++round;
        owing.addAll(Arrays.asList(Parts.APPS));
        tell(context, prefs, inbox);
        main.postDelayed(() -> {
            if (now != round) return;
            waiting = false;
            answers.keySet().removeAll(owing);
            owing.clear();
            changed.run();
        }, PATIENCE);
    }

    void stop() { main.removeCallbacksAndMessages(null); }

    State state(String app) {
        if (leaving.containsKey(app)) return State.RESTARTING;
        Bundle b = answers.get(app);
        if (b == null) return waiting ? State.ASKING : State.SILENT;
        if (b.getInt(Status.CODE) != Version.CODE) return State.OLD;
        if (b.getInt(Status.STATE) == Status.PAUSED) return State.PAUSED;
        return b.getInt(Status.EDITS) == prefs.getInt(Prefs.EDITS + app, 0) ? State.CURRENT : State.CHANGED;
    }

    String words(String app) {
        Bundle b = answers.get(app);
        switch (state(app)) {
            case ASKING: return "Checking…";
            case RESTARTING: return early(app) > 0 ? "It only just started. It restarts by itself in about a minute" : "Restarting…";
            case OLD: return "Still on version " + b.getString(Status.NAME) + ". Restart it to load " + Version.NAME;
            case CHANGED: return "Restart it to see your changes";
            case PAUSED: return "Paused, because it crashed. See Troubleshooting";
            // An app that isn't open doesn't answer, and neither does one with a version from before 0.19.
            case SILENT: return Parts.SEARCH.equals(app) ? "Not open, or not ticked in LSPosed" : Parts.waits(app) ? "Not open. It loads " + Version.NAME + " the next time" : "No answer. Restart it to load " + Version.NAME;
            default:
                if (b.getInt(Status.STATE) == Status.OFF) return "Running without Material One";
                int failures = b.getInt(Status.FAILURES);
                return "Up to date" + (failures == 0 ? "" : "  ·  " + failures + (failures == 1 ? " part" : " parts") + " didn't load, see the LSPosed log");
        }
    }

    /** The part inside Android itself, which only a restart changes. A soft one is enough, and keeps root that doesn't survive a full one. Null when all is well. */
    static String system() {
        String[] now = System.getProperty(Status.SYSTEM_HERE, "").split(":");
        if (now.length != 3) return "Not running, so the screen turns off One UI's way. Tick System Framework for Material One in LSPosed, then restart the phone. A soft reboot is enough";
        int running = Integer.parseInt(now[0]);
        if (running < Version.SYSTEM || running > Version.CODE) return "Still on version " + now[1] + ". A soft reboot loads " + Version.NAME;
        return now[2].equals(String.valueOf(Status.PAUSED)) ? "Paused, because it went wrong twice. See Troubleshooting" : null;
    }

    /** @return a few words if there's nothing to do anywhere, or null */
    String well() {
        boolean on = prefs.getBoolean(Prefs.MASTER, true), sleep = on && prefs.getBoolean(Prefs.SLEEP, true), asking = false;
        if (restarting() || !behind().isEmpty() || sleep && system() != null || on && !Parts.missing(context, prefs).isEmpty()) return null;
        for (String app : Parts.APPS) {
            Bundle b = answers.get(app);
            State s = state(app);
            asking |= s == State.ASKING;
            if (s == State.PAUSED || b != null && b.getInt(Status.FAILURES) > 0) return null;
        }
        return asking ? "Checking…" : "One UI Home, SystemUI" + (sleep ? ", Settings and System Framework" : " and Settings") + " are up to date";
    }

    /** Apps that show something else than what's set here. */
    List<String> behind() {
        List<String> found = new ArrayList<>();
        for (String app : Parts.APPS) {
            State s = state(app);
            if (s == State.OLD || s == State.CHANGED || s == State.SILENT && !Parts.waits(app)) found.add(app);
        }
        return found;
    }

    /** Why the lock screen's clock was small the last time: empty if it was large, null if nobody knows. */
    String clock() {
        Bundle b = answers.get(Parts.SYSTEMUI);
        return b == null || b.getInt(Status.CODE) != Version.CODE ? null : b.getString(Status.CLOCK);
    }

    boolean restarting() { return !leaving.isEmpty(); }

    interface Done { void with(boolean root); }

    /** For a shell: "keep" and an app's name puts the settings where that app will look for them when it starts, see hook/Kept.java. */
    private static String keep(String settings) {
        return "s='" + settings.replace("'", "") + "'\nkeep() { d=/data/user_de/0/$1; n=$d/" + Carry.FILE + "; [ -d $d ] || return; printf '%s' \"$s\" > $n.new && chown $(stat -c %u:%g $d) $n.new && chmod 600 $n.new"
                + " && chcon $(stat -c %C $d) $n.new; mv -f $n.new $n; }\n";
    }

    /** LSPosed takes it for a crash when SystemUI ends within its first minute, and after two of them it switches every module off. */
    private static final int CALM = 90;

    /** In milliseconds: how long SystemUI has to go on before it may restart. The others can at any time. */
    long early(String app) {
        Long old = leaving.get(app);
        Bundle b = answers.get(app);
        long born = old != null ? old : b == null ? -1 : b.getLong(Status.BORN, -1);
        return !Parts.SYSTEMUI.equals(app) || born <= 0 ? 0 : Math.max(0, born + CALM * 1000L - SystemClock.elapsedRealtime());
    }

    /**
     * What root has to do. The settings go straight into each app's own storage first, so it finds them however soon it starts again:
     * One UI Home is back within a tenth of a second. Then the app is closed, and if a process of it is still there, that's ended too.
     */
    static String command(List<String> apps, List<String> missing, String settings) {
        StringBuilder out = new StringBuilder(keep(settings)).append("gone() { sleep 0.2; for p in $*; do [ -d /proc/$p ] && kill -9 $p; done; }\n");
        for (String app : Parts.APPS) {
            if (!apps.contains(app) || Parts.SYSTEMUI.equals(app)) continue;
            // By process number: a search by name would also find the shell that runs this.
            out.append("keep ").append(app).append("; o=$(pidof ").append(app).append("); am force-stop ").append(app).append("; gone $o\n");
        }
        // Once they've been ticked, these have to start over a first time. Not in the middle of a screen recording, though.
        for (String app : missing) {
            out.append("keep ").append(app).append("; o=$(pidof ").append(app).append("); [ -z \"$o\" ] || dumpsys activity services ").append(app).append(" | grep -q isForeground=true || kill $o\n");
        }
        // Last, because it may have to wait. How old it is comes from the system itself: when it started is number 22, in hundredths of a second.
        if (apps.contains(Parts.SYSTEMUI)) {
            String app = Parts.SYSTEMUI;
            out.append("age() { set -- $(sed 's/.*) //' /proc/$1/stat); u=$(cut -d. -f1 /proc/uptime); echo $((u - ${20} / 100)); }\n")
                    .append("i=0; while [ $i -lt 3 ]; do i=$((i + 1)); o=$(pidof ").append(app).append("); [ -n \"$o\" ] || break; a=$(age $o); [ \"$a\" -lt ").append(CALM).append(" ] || break; sleep $((").append(CALM).append(" - a)); done\n")
                    .append("keep ").append(app).append("; o=$(pidof ").append(app).append("); kill $o || pkill -f '^").append(app).append("$'; gone $o\n");
        }
        return out.append("true").toString();
    }

    /** Needs root. */
    void restart(List<String> wanted, Done done) {
        // Once is enough, however often somebody taps.
        List<String> apps = new ArrayList<>(wanted);
        apps.removeAll(leaving.keySet());
        if (apps.isEmpty()) return;
        for (String app : apps) {
            // These only open again when somebody opens them.
            Bundle b = Parts.waits(app) ? answers.remove(app) : answers.get(app);
            if (!Parts.waits(app)) leaving.put(app, b == null ? -1 : b.getLong(Status.BORN));
        }
        changed.run();
        root(command(apps, Parts.missing(context, prefs), Carry.write(prefs.getAll())), root -> {
            done.with(root);
            if (!root) {
                leaving.clear();
                changed.run();
                return;
            }
            // They need a moment to come back, SystemUI the longest.
            for (int wait : new int[]{1200, 3000, 6000, 10_000}) main.postDelayed(() -> { if (restarting() || !behind().isEmpty() || waiting) ask(); }, wait);
            main.postDelayed(() -> {
                leaving.clear();
                changed.run();
            }, 12_000);
        });
    }

    private void root(String command, Done done) {
        new Thread(() -> {
            // What was just changed has to be on disk before an app reads it.
            prefs.edit().commit();
            int code;
            try {
                code = Runtime.getRuntime().exec(new String[]{"su", "-c", command}).waitFor();
            } catch (IOException | InterruptedException e) {
                code = -1;
            }
            boolean root = code == 0;
            main.post(() -> done.with(root));
        }).start();
    }
}
