package com.quinnobc.materialone.core;

import android.content.Context;
import android.content.SharedPreferences;

/** Setting names shared by the app and the hooks. Everything starts on, except where {@link #startsOn} says so. */
public final class Prefs {
    public static final String FILE = "settings";
    public static final String MASTER = "master";
    public static final String COLORS = "colors";
    public static final String GLASS = "glass";
    public static final String SHADE = "shade";
    public static final String PANEL = "panel";
    public static final String NOTIFICATIONS = "notifications";
    public static final String MEDIA = "media";
    public static final String VOLUME = "volume";
    public static final String POWER = "power";
    /** Signal, Wi-Fi and the other icons, and their order. */
    public static final String STATUS = "status";
    public static final String BATTERY = "battery";
    public static final String LOCK = "lock";
    public static final String HOME = "home";
    /** The app drawer, and the search bar under the dock. */
    public static final String DRAWER = "drawer";
    public static final String HOME_SEARCH = "home_search";
    /** What's behind the search bar: one of the numbers below. */
    public static final String SEARCH_STYLE = "search_style";
    public static final int SEARCH_PALETTE = 0, SEARCH_WHITE = 1, SEARCH_BLACK = 2, SEARCH_AUTO = 3, SEARCH_BLUR = 4;
    public static final String ICONS = "icons";
    /** The date, weather and what's next at the top of the home screen. */
    public static final String GLANCE = "glance";
    /** Google's artwork for the navigation buttons. */
    public static final String NAV = "nav";
    /** A choice inside Nav: the wallpaper's color instead of black and white. */
    public static final String NAV_COLOR = "nav_color";
    /** Another one: on the home screen, dark buttons in light mode and light ones in dark mode. */
    public static final String NAV_HOME = "nav_home_stand_out";
    /** Opening and closing apps, home pages, unlocking and the shade. */
    public static final String MOTION = "motion";
    /** A choice inside Motion: from notifications to quick settings and back. Another module may move those panels itself. */
    public static final String SWIPE = "side_swipe";
    /** The screen going dark. The only one that needs System Framework in LSPosed. */
    public static final String SLEEP = "sleep";
    /** The Settings app's own look. */
    public static final String SETTINGS = "settings_app";
    /** A choice inside Settings: black behind the cards in dark mode. */
    public static final String SETTINGS_BLACK = "settings_black";
    /** A choice inside Home. */
    public static final String ALL_FOLDERS = "all_folders";
    /** Percent, 0 to 150. */
    public static final String SHADE_STRENGTH = "shade_strength";
    public static final String FONT = "font";
    public static final String SHAPES = "shapes";
    public static final String SWITCHES = "switches";
    public static final String SLIDERS = "sliders";
    public static final String PROGRESS = "progress";
    public static final String CHECKS = "checks";
    public static final String DIALOGS = "dialogs";
    public static final String MENUS = "menus";
    /** Counts changes that matter to one app, by its package name. An app that started with a lower number needs a restart. */
    public static final String EDITS = "edits_";
    /** When something was last changed, so an app with two copies of the settings knows which one is newer. */
    public static final String REVISION = "revision";
    /** Bumped by "Try again" to clear every safety stop. */
    public static final String RETRY = "retry";

    /** System property the module sets inside its own app, so the app can tell it's running. */
    public static final String ACTIVE = "materialone.active";

    private Prefs() {}

    /**
     * The app's settings, where LSPosed lets the hooked apps read them. It only does that for modules that are on.
     * Every part of the app has to open them this way: the first one to do it decides who can read the file.
     */
    @SuppressWarnings("deprecation")
    public static SharedPreferences open(Context context) {
        try {
            return context.getSharedPreferences(FILE, Context.MODE_WORLD_READABLE);
        } catch (SecurityException e) {
            return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        }
    }

    /** Whether the hooked apps can read them. */
    @SuppressWarnings("deprecation")
    public static boolean shared(Context context) {
        try {
            context.getSharedPreferences(FILE, Context.MODE_WORLD_READABLE);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    public static boolean startsOn(String key) { return !ALL_FOLDERS.equals(key) && !NAV_COLOR.equals(key) && !NAV_HOME.equals(key) && !SETTINGS_BLACK.equals(key); }

    /** Works right away: the running apps are told, and don't have to restart for it. */
    public static boolean live(String key) { return NAV_COLOR.equals(key) || NAV_HOME.equals(key) || SEARCH_STYLE.equals(key); }
}
