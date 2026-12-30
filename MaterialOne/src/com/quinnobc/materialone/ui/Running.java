package com.quinnobc.materialone.ui;

import android.app.BroadcastOptions;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Messenger;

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
final class Running {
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
    void ask() {
        waiting = true;
        int now = ++round;
        owing.addAll(Arrays.asList(Parts.APPS));
        String settings = Carry.write(prefs.getAll());
        for (String app : Parts.APPS) {
            Intent ask = new Intent(Status.ASK).setPackage(app).putExtra(Status.REPLY_TO, inbox).putExtra(Status.SETTINGS, settings).addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            context.sendBroadcast(ask, null, BroadcastOptions.makeBasic().setDeferralPolicy(BroadcastOptions.DEFERRAL_POLICY_NONE).toBundle());
        }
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
            case RESTARTING: return "Restarting…";
            case OLD: return "Still on version " + b.getString(Status.NAME) + ". Restart it to load " + Version.NAME;
            case CHANGED: return "Restart it to see your changes";
            case PAUSED: return "Paused, because it kept crashing. See Troubleshooting";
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

    /** Apps that show something else than what's set here. */
    List<String> behind() {
        List<String> found = new ArrayList<>();
        for (String app : Parts.APPS) {
            State s = state(app);
            if (s == State.OLD || s == State.CHANGED || s == State.SILENT && !Parts.waits(app)) found.add(app);
        }
        return found;
    }

    boolean restarting() { return !leaving.isEmpty(); }

    interface Done { void with(boolean root); }

    /**
     * What root has to do. The settings go straight into each app's own storage first, so it finds them however soon it starts again:
     * One UI Home is back within a tenth of a second. Then the app is closed, and if a process of it is still there, that's ended too.
     */
    static String command(List<String> apps, String settings) {
        StringBuilder out = new StringBuilder("s='").append(settings.replace("'", "")).append("'\n")
                .append("keep() { d=/data/user_de/0/$1; n=$d/").append(Carry.FILE).append("; [ -d $d ] || return; printf '%s' \"$s\" > $n.new && chown $(stat -c %u:%g $d) $n.new && chmod 600 $n.new")
                .append(" && chcon $(stat -c %C $d) $n.new; mv -f $n.new $n; }\n")
                .append("gone() { sleep 0.2; for p in $*; do [ -d /proc/$p ] && kill -9 $p; done; }\n");
        for (String app : Parts.APPS) {
            if (!apps.contains(app)) continue;
            // By process number: a search by name would also find the shell that runs this.
            out.append("keep ").append(app).append("; o=$(pidof ").append(app).append("); ")
                    .append(Parts.SYSTEMUI.equals(app) ? "kill $o || pkill -f '^" + app + "$'" : "am force-stop " + app).append("; gone $o\n");
        }
        return out.append("true").toString();
    }

    /** Needs root. */
    void restart(List<String> apps, Done done) {
        for (String app : apps) {
            // These only open again when somebody opens them.
            Bundle b = Parts.waits(app) ? answers.remove(app) : answers.get(app);
            if (!Parts.waits(app)) leaving.put(app, b == null ? -1 : b.getLong(Status.BORN));
        }
        changed.run();
        String command = command(apps, Carry.write(prefs.getAll()));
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
            main.post(() -> {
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
        }).start();
    }
}
