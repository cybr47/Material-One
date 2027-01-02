package com.quinnobc.materialone.ui;

import android.content.SharedPreferences;

import com.quinnobc.materialone.R;
import com.quinnobc.materialone.core.Glance;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Status;

import java.util.ArrayList;
import java.util.List;

/** Every switch, by the place where you'd see what it does. */
final class Parts {
    static final String SYSTEMUI = "com.android.systemui", HOME = "com.sec.android.app.launcher", SETTINGS = "com.android.settings", SEARCH = "com.android.settings.intelligence";
    /** In the order they're shown and restarted. SystemUI last, since that takes the screen away for a moment. */
    static final String[] APPS = {SETTINGS, SEARCH, HOME, SYSTEMUI};
    /** These come and go by themselves, so there's nothing to restart: see {@link Status#PROMPT_APP}. */
    static final String[] BRIEF = {Status.PROMPT_APP, Status.SHOT_APP};
    private static final String[] EVERYWHERE = APPS, WITH_BRIEF = {SETTINGS, SEARCH, HOME, SYSTEMUI, Status.PROMPT_APP, Status.SHOT_APP}, PANEL = {SYSTEMUI}, LAUNCHER = {HOME}, BOTH = {HOME, SYSTEMUI}, PAGES = {SETTINGS, SEARCH};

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
        // The way through the phone: what you see first comes first.
        GROUPS.add(new Group("Lock screen", "Clock styles and colors, At a Glance, PIN pad, shortcuts", R.drawable.ic_lock)
                .add(Prefs.CLOCK, "Pixel clock", "On the lock screen and Always On Display, instead of One UI's own", PANEL)
                .with(Prefs.CLOCK, Prefs.CLOCK_LARGE, "Large when there's room", "In the middle of the screen. With notification cards, widgets or the open player, it's small at the top. On the inner screen it stays large next to the cards. Samsung's other two styles, Icons and Dot, leave it large, too", PANEL)
                .with(Prefs.CLOCK, Glance.LOCK, "On the lock screen", "Everything it has on the home screen: events, timers, rides, deliveries, music, flashlight, battery and more. Swipe through it when there's more than one", PANEL)
                .add(Prefs.LOCK, "PIN pad and shortcuts", "Pixel keys and dots, the lock icon, and the two shortcuts at the bottom", PANEL)
                .add(Prefs.SLEEP, "Turning the screen off", "It gets dark from the top down. This one needs System Framework ticked in LSPosed, and then a restart of the phone"));
        GROUPS.add(new Group("Home screen and app drawer", "At a Glance, folders, menus, widgets, drawer, search bar", R.drawable.ic_home)
                .add(Prefs.GLANCE, "At a Glance", "The date, Samsung Weather, your calendar and what's next, in the first row of the home page", BOTH)
                .add(Prefs.HOME, "Home screen", "Round folders, page dots, long-press menus, widget list and recents", LAUNCHER)
                .with(Prefs.HOME, Prefs.ALL_FOLDERS, "Circle behind every folder", "Also for folders with a see-through background", LAUNCHER)
                .add(Prefs.DRAWER, "App drawer", "A see-through sheet with search on top and suggested apps, for One UI's A to Z list", LAUNCHER)
                .add(Prefs.HOME_SEARCH, "Search bar under the dock", "Google's search bar as a pill, with the background you pick below", LAUNCHER)
                .with(Prefs.HOME_SEARCH, Prefs.DOTS, "Always show the page dots", "Between the apps and the dock. Without this they come when you swipe and go again, as on a Pixel. Works right away", LAUNCHER));
        GROUPS.add(new Group("Quick settings and notifications", "Shade, tiles, notifications, media, volume, power menu", R.drawable.ic_panel)
                .add(Prefs.SHADE, "Shade background", "A light or dark sheet over the blur, with palette color on cards and tiles", PANEL)
                .with(Prefs.SHADE, Prefs.EXACT, "Exactly a Pixel's colors", "On the shade, cards, tiles, folders, the app drawer and the volume panel. Without this there's more of your wallpaper's color in them, as before 0.40", BOTH)
                .add(Prefs.PANEL, "Tiles and sliders", "Pixel shapes and sizes. The shade only turns light with this on", PANEL)
                .with(Prefs.PANEL, Prefs.TOP_TILES, "Two rows of tiles above notifications", "Four small tiles to a row, or wide ones with their name. Change them in quick settings under \"Edit top quick settings\". For One UI's \"Together\" layout", PANEL)
                .with(Prefs.PANEL, Prefs.INNER, "Side by side on the inner screen", "Quick settings and music on one half, notifications on the other. For One UI's \"Together\" layout, while the phone is open and held the usual way", PANEL)
                .with(Prefs.PANEL, Prefs.TILE_STATE, "Shape shows what's on", "A rounded square when it's on and a pill when it's off, as on a Pixel. Without this wide tiles are always square and small ones always pills", PANEL)
                .add(Prefs.NOTIFICATIONS, "Notification cards", "Grouped, with small gaps and corners in between, and \"Clear all\" under them", PANEL)
                .add(Prefs.MEDIA, "Media player", "Wavy progress bar and a filled play button", PANEL)
                .with(Prefs.MEDIA, Prefs.PLAYER, "Laid out like a Pixel's", "Every button where Google has it, and the artwork behind everything. Without this it's One UI's player with Pixel parts", PANEL)
                .add(Prefs.VOLUME, "Volume panel", "Slider on a card, with a sound mode button", PANEL)
                .add(Prefs.POWER, "Power menu", "Wallpaper-colored buttons on a card, with emergency in red", PANEL));
        GROUPS.add(new Group("Status bar and navigation", "Signal, battery, animations, back and home buttons", R.drawable.ic_status)
                .add(Prefs.STATUS, "Status bar icons", "Pixel signal, Wi-Fi and the other icons", PANEL)
                .add(Prefs.BATTERY, "Battery", "A Pixel's, with Google's digits. Turn this off if another module draws the battery", PANEL)
                .add(Prefs.MOTION, "Animations", "Opening and closing apps, home pages, unlocking and the shade", BOTH)
                .with(Prefs.MOTION, Prefs.SWIPE, "Sideways swipe", "Notifications leave before quick settings come in, and back. Turn this off if another module moves these panels", PANEL)
                .add(Prefs.NAV, "Navigation buttons", "Google's triangle, circle and square, in the order from One UI's settings. On the home screen they match light and dark mode", BOTH)
                .with(Prefs.NAV, Prefs.NAV_COLOR, "Material You colors", "The buttons in your wallpaper's color, for light and for dark mode. Works right away", BOTH)
                .with(Prefs.NAV, Prefs.NAV_HOME, "Stand out on the home screen", "Dark buttons in light mode and light ones in dark mode, as in apps. Works right away", LAUNCHER));
        GROUPS.add(new Group("Colors, font and icons", "Wallpaper colors, Google Sans Flex, corners, round icons", R.drawable.ic_look)
                .add(Prefs.COLORS, "Wallpaper colors", "On surfaces, text and accents", EVERYWHERE)
                .add(Prefs.GLASS, "Blur tint", "Palette color in menus, folders and other blurred panels", EVERYWHERE)
                .add(Prefs.FONT, "Google Sans Flex", "Replaces One UI Sans and Roboto", WITH_BRIEF)
                .add(Prefs.SHAPES, "Corners", "Pill buttons and Material card corners", EVERYWHERE)
                .add(Prefs.ICONS, "Round app icons", "Circles in One UI Home, notifications and Settings", EVERYWHERE));
        GROUPS.add(new Group("Buttons and pop-ups", "Switches, sliders, checkboxes, dialogs, menus", R.drawable.ic_controls)
                .add(Prefs.SWITCHES, "Switches", "Tick and cross in the thumb", EVERYWHERE)
                .add(Prefs.SLIDERS, "Sliders", "Thick track, gap and bar handle", EVERYWHERE)
                .add(Prefs.PROGRESS, "Progress", "Wavy bars and the shape-shifting loader", EVERYWHERE)
                .add(Prefs.CHECKS, "Checkboxes and radio buttons", "Square checkboxes, Material radios", EVERYWHERE)
                .add(Prefs.DIALOGS, "Dialogs", "Centered, big title, buttons on the right", EVERYWHERE)
                .add(Prefs.MENUS, "Pop-up menus", "Tighter corners and Material spacing", EVERYWHERE));
        GROUPS.add(new Group("Samsung apps", "Settings, fingerprint prompt, screenshots", R.drawable.ic_settings)
                .add(Prefs.SETTINGS, "Settings", "Separate rows, pastel icons and a second line on the main page. The search page needs Settings search ticked in LSPosed", PAGES)
                .with(Prefs.SETTINGS, Prefs.SETTINGS_BLACK, "Black background", "Pure black behind the cards in dark mode, on every page that has them. The cards stay gray", PAGES)
                .add(Prefs.PROMPT, "Fingerprint and PIN prompt", "What apps show to check that it's you", Status.PROMPT_APP)
                .add(Prefs.SHOT, "After a screenshot", "Pixel buttons at the bottom left, with the picture above them", Status.SHOT_APP));
    }

    private Parts() {}

    /**
     * Writes down which settings each app would start with now, as one number. An app that started with another number
     * needs a restart. Settings that were never touched don't count, so a fresh start is 0 everywhere, and neither do those that work
     * right away.
     */
    static void stamp(SharedPreferences prefs) {
        SharedPreferences.Editor edit = prefs.edit();
        List<String> all = new ArrayList<>(java.util.Arrays.asList(APPS));
        all.addAll(java.util.Arrays.asList(BRIEF));
        for (String app : all) {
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
            if (strength != 100 && (HOME.equals(app) || SYSTEMUI.equals(app))) stamp += strength * 104729;
            edit.putInt(Prefs.EDITS + app, stamp);
        }
        edit.putLong(Prefs.REVISION, System.currentTimeMillis()).apply();
    }

    /** Only runs once somebody opens it, so no answer is no reason to restart it. */
    static boolean waits(String app) { return SETTINGS.equals(app) || SEARCH.equals(app); }

    static String name(String app) { return SYSTEMUI.equals(app) ? "SystemUI" : HOME.equals(app) ? "One UI Home" : SEARCH.equals(app) ? "Settings search" : Status.PROMPT_APP.equals(app) ? "Biometrics" : Status.SHOT_APP.equals(app) ? "Samsung capture" : "Settings"; }

    /** Which page a part is on. */
    static int group(String key) {
        for (int i = 0; i < GROUPS.size(); i++) for (Part part : GROUPS.get(i).parts) if (part.key.equals(key)) return i;
        return -1;
    }

    /** Of those that come and go, the ones that have something to do but never asked for it. */
    static List<String> missing(android.content.Context context, SharedPreferences prefs) {
        List<String> found = new ArrayList<>();
        String[] needs = {Prefs.PROMPT, Prefs.SHOT};
        for (int i = 0; i < BRIEF.length; i++) if (prefs.getBoolean(needs[i], true) && !seen(context, BRIEF[i])) found.add(BRIEF[i]);
        return found;
    }

    /** Whether it has ever asked for its settings. */
    static boolean seen(android.content.Context context, String app) { return context.getSharedPreferences(Status.SEEN, android.content.Context.MODE_PRIVATE).contains(app); }
}
