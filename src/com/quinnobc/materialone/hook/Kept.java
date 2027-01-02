package com.quinnobc.materialone.hook;

import com.quinnobc.materialone.core.Carry;
import com.quinnobc.materialone.core.ClockLook;
import com.quinnobc.materialone.core.Prefs;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.Map;

import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * The settings this process starts with.
 *
 * They come two ways. LSPosed lets an app read the module's own file, but One UI Home kept starting with old settings that way: it
 * restarted, asked for another restart, and so on. So the app also hands them over itself, and each app keeps them in a file of its own.
 * Whichever was changed last counts.
 */
final class Kept {
    private static File file;

    private final Map<String, ?> all;

    private Kept(Map<String, ?> all) { this.all = all; }

    static Kept read(XC_LoadPackage.LoadPackageParam lp) {
        Map<String, ?> shared = Collections.emptyMap(), own = Collections.emptyMap();
        try {
            shared = new XSharedPreferences(Entry.PACKAGE, Prefs.FILE).getAll();
        } catch (RuntimeException e) {
            Entry.log("settings from LSPosed: " + e);
        }
        try {
            file = new File(lp.appInfo.deviceProtectedDataDir, Carry.FILE);
            if (file.exists()) own = Carry.read(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            Entry.log("settings from the app: " + e);
        }
        long theirs = Carry.revision(shared), ours = Carry.revision(own);
        boolean mine = ours > theirs;
        // Says which way works on this phone.
        if (lp.packageName.equals(lp.processName)) {
            Entry.log(lp.processName + " settings: " + (mine ? "handed over by the app, LSPosed's " + (shared.isEmpty() ? "are empty" : theirs == 0 ? "have no date" : "are " + (ours - theirs) / 1000 + " s older")
                    : shared.isEmpty() ? "nothing was ever changed" : "from LSPosed" + (own.isEmpty() ? "" : ours == theirs ? ", same as handed over" : ", the ones handed over are older")));
        }
        return new Kept(mine ? own : shared);
    }

    /** False when what's there is as new. */
    static boolean save(String text) throws IOException {
        if (file == null) return false;
        long now = Carry.revision(Carry.read(text));
        if (file.exists() && Carry.revision(Carry.read(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8))) >= now) return false;
        // Never half a file, whatever happens in between.
        File fresh = new File(file.getPath() + ".new");
        Files.write(fresh.toPath(), text.getBytes(StandardCharsets.UTF_8));
        Files.move(fresh.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        return true;
    }

    boolean getBoolean(String key, boolean or) { return bool(all, key, or); }

    int getInt(String key, int or) { return number(all, key, or); }

    ClockLook clock() { return ClockLook.of(all); }

    static boolean bool(Map<String, ?> all, String key, boolean or) { return all.get(key) instanceof Boolean ? (Boolean) all.get(key) : or; }

    static int number(Map<String, ?> all, String key, int or) { return all.get(key) instanceof Integer ? (Integer) all.get(key) : or; }
}
