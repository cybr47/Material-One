package com.quinnobc.materialone.hook;

import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;

import com.quinnobc.materialone.core.Version;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Switches the module off inside an app that keeps dying. Counts Java crashes everywhere, and in SystemUI and
 * the launcher also counts starts that never made it to 20 seconds, which catches native crashes and hangs.
 *
 * When one of those two crashes soon after it started and it's this module's doing, once is enough. LSPosed takes the second time SystemUI
 * dies within its first minute as a reason to switch every module off, so there must not be one.
 */
final class SafetyStop {
    private static final int CRASHES = 3, FAILED_STARTS = 4;
    private static final long WINDOW = 5 * 60_000, SETTLED = 20_000, YOUNG = 90_000;

    private final File file;
    private final String stamp;
    private final boolean critical, main;
    private int crashes, starts;
    private long firstCrash;

    SafetyStop(XC_LoadPackage.LoadPackageParam lp, int retry) {
        main = lp.packageName.equals(lp.processName);
        critical = main && ("com.android.systemui".equals(lp.packageName) || "com.sec.android.app.launcher".equals(lp.packageName));
        String process = lp.processName.replaceAll("[^A-Za-z0-9.]", "_");
        // Readable before the first unlock, which is when SystemUI starts.
        file = new File(lp.appInfo.deviceProtectedDataDir, "materialone_guard_" + process);
        stamp = Version.CODE + ":" + retry;
        read();
    }

    private void read() {
        try {
            if (!file.exists()) return;
            String[] parts = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).trim().split(" ");
            // A new module version or "Try again" starts from zero.
            if (parts.length != 4 || !parts[0].equals(stamp)) return;
            crashes = Integer.parseInt(parts[1]);
            starts = Integer.parseInt(parts[2]);
            firstCrash = Long.parseLong(parts[3]);
        } catch (Throwable t) {
            crashes = starts = 0;
        }
    }

    private void write() {
        try {
            Files.write(file.toPath(), (stamp + " " + crashes + " " + starts + " " + firstCrash).getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    boolean tripped() { return crashes >= CRASHES || starts >= FAILED_STARTS; }

    void arm() {
        if (critical) {
            starts++;
            write();
        }
        Entry.guard("safety stop", () -> XposedHelpers.findAndHookMethod(
                "com.android.internal.os.RuntimeInit$KillApplicationHandler", null, "uncaughtException",
                Thread.class, Throwable.class, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam param) {
                        long now = System.currentTimeMillis();
                        if (now - firstCrash > WINDOW || now < firstCrash) {
                            crashes = 0;
                            firstCrash = now;
                        }
                        crashes = critical && SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime() < YOUNG && ours((Throwable) param.args[1]) ? CRASHES : crashes + 1;
                        write();
                    }
                }));
    }

    /** Whether this module was in the middle of it. What went wrong first is at the bottom of the chain. */
    static boolean ours(Throwable crash) {
        int deep = 0;
        for (Throwable t = crash; t != null && deep < 20; t = t.getCause(), deep++)
            for (StackTraceElement at : t.getStackTrace()) if (at.getClassName().startsWith(Entry.PACKAGE + ".")) return true;
        return false;
    }

    void watch() {
        if (!critical) return;
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            starts = 0;
            write();
        }, SETTLED);
    }
}
