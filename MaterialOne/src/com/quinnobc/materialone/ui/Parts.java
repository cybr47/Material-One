package com.quinnobc.materialone.ui;

import android.content.SharedPreferences;

import com.quinnobc.materialone.R;
import com.quinnobc.materialone.core.Prefs;

import java.util.ArrayList;
import java.util.List;

/** Every switch, by the place where you'd see what it does. */
final class Parts {
    static final String SYSTEMUI = "com.android.systemui", HOME = "com.sec.android.app.launcher", SETTINGS = "com.android.settings", SEARCH = "com.android.settings.intelligence";
    /** In the order they're shown and restarted. SystemUI last, since that takes the screen away for a moment. */
    static final String[] APPS = {SETTINGS, SEARCH, HOME, SYSTEMUI};
    private static final String[] EVERYWHERE = APPS, PANEL = {SYSTEMUI}, LAUNCHER = {HOME}, BOTH = {HOME, SYSTEMUI}, PAGES = {SETTINGS, SEARCH};

    static final class Part {
        final String key, title, summary;
        final String[] apps;
        /** Another part this one needs, or null. */
        final String needs;

        Part(String key, String title, String summary, String[] apps, String needs) {
            this.key = key;
            this.title = title;
            this.summary = summary;
            this.apps = apps;
            this.needs = needs;
        }
    }

    static final class Group {
        final String title, summary;
        final int icon;
        final List<Part> parts = new ArrayList<>();

        Group(String title, String summary, int icon) {
            this.title = title;
            this.summary = summary;
            this.icon = icon;
        }

        Group add(String key, String title, String summary, String... apps) { return with(null, key, title, summary, apps); }

        Group with(String needs, String key, String title, String summary, String... apps) {
            parts.add(new Part(key, title, summary, apps, needs));
            return this;
        }

        int on(SharedPreferences prefs) {
            int on = 0;
            for (Part part : parts) if (prefs.getBoolean(part.key, Prefs.startsOn(part.key))) on++;
            return on;
        }

        /** How many are on when nothing has been changed. */
        int usual() {
            int on = 0;
            for (Part part : parts) if (Prefs.startsOn(part.key)) on++;
            return on;
        }
    }

    static final List<Group> GROUPS = new ArrayList<>();
    static {
        GROUPS.add(new Group("Quick settings and notifications", "Shade, tiles, notifications, media, volume, power menu", R.drawable.ic_panel)
                .add(Prefs.SHADE, "Shade background", "A light or dark sheet over the blur, with palette color on cards and tiles", PANEL)
                .add(Prefs.PANEL, "Tiles and sliders", "Pixel shapes and sizes. The shade only turns light with this on", PANEL)
                .add(Prefs.NOTIFICATIONS, "Notification cards", "Grouped, with small gaps and corners in between", PANEL)
                .add(Prefs.MEDIA, "Media player", "Wavy progress bar and a filled play button", PANEL)
                .add(Prefs.VOLUME, "Volume panel", "Slider on a card, with a sound mode button", PANEL)
                .add(Prefs.POWER, "Power menu", "Wallpaper-colored buttons on a card, with emergency in red", PANEL));
        GROUPS.add(new Group("Home screen and app drawer", "At a Glance, folders, menus, widgets, drawer, search bar", R.drawable.ic_home)
                .add(Prefs.GLANCE, "At a Glance", "The date, Samsung Weather, your calendar and what's next, in the first row of the home page", BOTH)
                .add(Prefs.HOME, "Home screen", "Round folders, page dots, long-press menus, widget list and recents", LAUNCHER)
                .with(Prefs.HOME, Prefs.ALL_FOLDERS, "Circle behind every folder", "Also for folders with a see-through background", LAUNCHER)
                .add(Prefs.DRAWER, "App drawer", "A see-through sheet with search on top and suggested apps, for One UI's A to Z list", LAUNCHER)
                .add(Prefs.HOME_SEARCH, "Search bar under the dock", "Google's search bar as a pill, with the background you pick below", LAUNCHER));
        GROUPS.add(new Group("Status bar, lock screen and navigation", "Signal, battery, PIN pad, animations, back and home buttons", R.drawable.ic_lock)
                .add(Prefs.STATUS, "Status bar icons", "Pixel signal, Wi-Fi and the other icons", PANEL)
                .add(Prefs.BATTERY, "Battery", "A Pixel's, with Google's digits. Turn this off if another module draws the battery", PANEL)
                .add(Prefs.LOCK, "Lock screen", "Pixel PIN pad, shortcuts and lock icon", PANEL)
                .add(Prefs.MOTION, "Animations", "Opening and closing apps, home pages, unlocking and the shade", BOTH)
                .with(Prefs.MOTION, Prefs.SWIPE, "Sideways swipe", "Notifications leave before quick settings come in, and back. Turn this off if another module moves these panels", PANEL)
                .add(Prefs.SLEEP, "Turning the screen off", "It gets dark from the top down. This one needs System Framework ticked in LSPosed, and then a restart of the phone")
                .add(Prefs.NAV, "Navigation buttons", "Google's triangle, circle and square, in the order from One UI's settings. On the home screen they match light and dark mode", BOTH)
                .with(Prefs.NAV, Prefs.NAV_COLOR, "Material You colors", "The buttons in your wallpaper's color, for light and for dark mode. Works right away", BOTH)
                .with(Prefs.NAV, Prefs.NAV_HOME, "Stand out on the home screen", "Dark buttons in light mode and light ones in dark mode, as in apps. Works right away", LAUNCHER));
        GROUPS.add(new Group("Colors, font and icons", "Wallpaper colors, Google Sans Flex, corners, round icons", R.drawable.ic_look)
                .add(Prefs.COLORS, "Wallpaper colors", "On surfaces, text and accents", EVERYWHERE)
                .add(Prefs.GLASS, "Blur tint", "Palette color in menus, folders and other blurred panels", EVERYWHERE)
                .add(Prefs.FONT, "Google Sans Flex", "Replaces One UI Sans and Roboto", EVERYWHERE)
                .add(Prefs.SHAPES, "Corners", "Pill buttons and Material card corners", EVERYWHERE)
                .add(Prefs.ICONS, "Round app icons", "Circles in One UI Home, notifications and Settings", EVERYWHERE));
        GROUPS.add(new Group("Buttons and pop-ups", "Switches, sliders, checkboxes, dialogs, menus", R.drawable.ic_controls)
                .add(Prefs.SWITCHES, "Switches", "Tick and cross in the thumb", EVERYWHERE)
                .add(Prefs.SLIDERS, "Sliders", "Thick track, gap and bar handle", EVERYWHERE)
                .add(Prefs.PROGRESS, "Progress", "Wavy bars and the shape-shifting loader", EVERYWHERE)
                .add(Prefs.CHECKS, "Checkboxes and radio buttons", "Square checkboxes, Material radios", EVERYWHERE)
                .add(Prefs.DIALOGS, "Dialogs", "Centered, big title, buttons on the right", EVERYWHERE)
                .add(Prefs.MENUS, "Pop-up menus", "Tighter corners and Material spacing", EVERYWHERE));
        GROUPS.add(new Group("Samsung apps", "Settings", R.drawable.ic_settings)
                .add(Prefs.SETTINGS, "Settings", "Separate rows, pastel icons and a second line on the main page. The search page needs Settings search ticked in LSPosed", PAGES)
                .with(Prefs.SETTINGS, Prefs.SETTINGS_BLACK, "Black background", "Pure black behind the cards in dark mode, on every page that has them. The cards stay gray", PAGES));
    }

    private Parts() {}

    /**
     * Writes down which settings each app would start with now, as one number. An app that started with another number
     * needs a restart. Settings that were never touched don't count, so a fresh start is 0 everywhere, and neither do those that work
     * right away.
     */
    static void stamp(SharedPreferences prefs) {
        SharedPreferences.Editor edit = prefs.edit();
        for (String app : APPS) {
            int stamp = prefs.getBoolean(Prefs.MASTER, true) ? 0 : 7919;
            for (Group group : GROUPS) {
                for (Part part : group.parts) {
                    if (Prefs.live(part.key)) continue;
                    boolean on = prefs.getBoolean(part.key, Prefs.startsOn(part.key));
                    if (on != Prefs.startsOn(part.key) && java.util.Arrays.asList(part.apps).contains(app)) stamp += part.key.hashCode() * 31;
                }
            }
            // The app drawer's sheet has the shade's strength.
            int strength = prefs.getInt(Prefs.SHADE_STRENGTH, 100);
            if (strength != 100 && !waits(app)) stamp += strength * 104729;
            edit.putInt(Prefs.EDITS + app, stamp);
        }
        edit.putLong(Prefs.REVISION, System.currentTimeMillis()).apply();
    }

    static String name(String app) { return SYSTEMUI.equals(app) ? "SystemUI" : HOME.equals(app) ? "One UI Home" : SEARCH.equals(app) ? "Settings search" : "Settings"; }

    /** Only runs once somebody opens it, so no answer is no reason to restart it. */
    static boolean waits(String app) { return SETTINGS.equals(app) || SEARCH.equals(app); }
}
