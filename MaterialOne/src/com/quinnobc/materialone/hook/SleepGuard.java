package com.quinnobc.materialone.hook;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Remembers, also after Android itself has restarted, whether something went down with the last tries.
 *
 * An error in Java is caught where it happens. One in the graphics driver isn't, and in Android's own process that would
 * restart the whole system, every time the screen turns off. So a note is written down before each try and taken back once
 * it went well. Two notes left in a row, and there's no third try. Three that went well, and there are no more notes.
 */
final class SleepGuard {
    private static final int STRIKES = 2, PROVEN = 3;

    private final File file;
    private String stamp;
    /** Tries that nothing was heard of again, from before this start; tries that went well. */
    private int strikes, runs;
    /** One is under way. The screen can go on and off a few times before it's clear that it went well. */
    private boolean trying;

    SleepGuard(File file) { this.file = file; }

    /** A new version, a new system or "Try again" is a new stamp, and starts from zero. */
    void read(String now) {
        if (now.equals(stamp)) return;
        stamp = now;
        strikes = runs = 0;
        trying = false;
        try {
            if (!file.exists()) return;
            String[] parts = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).trim().split(" ");
            if (parts.length != 3 || !parts[0].equals(stamp)) return;
            int left = Integer.parseInt(parts[1]), well = Integer.parseInt(parts[2]);
            strikes = left;
            runs = well;
        } catch (IOException | RuntimeException e) {
            strikes = runs = 0;
        }
    }

    boolean tripped() { return strikes >= STRIKES; }

    void begin() {
        if (trying || runs >= PROVEN) return;
        trying = true;
        write(strikes + 1);
    }

    void fine() {
        if (!trying) return;
        trying = false;
        strikes = 0;
        runs++;
        write(0);
    }

    private void write(int left) {
        Entry.guardOnce("screen-off note", () -> Files.write(file.toPath(), (stamp + " " + left + " " + runs).getBytes(StandardCharsets.UTF_8)));
    }
}
