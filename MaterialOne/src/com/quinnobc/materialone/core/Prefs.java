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
    /** A choice inside Media: Google's layout, instead of One UI's with Google's parts. */
    public static final String PLAYER = "player";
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
    /** Whether the page dots stay when nobody's swiping. */
    public static final String DOTS = "page_dots";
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
    /** What apps show to ask for a fingerprint or PIN. */
    public static final String PROMPT = "prompt";
    /** The bar after a screenshot. */
    public static final String SHOT = "screenshot";
    /** The lock screen's and Always On Display's clock, and the choices about it. */
    public static final String CLOCK = "clock";
    public static final String CLOCK_STYLE = "clock_style";
    public static final int CLOCK_ROUND = 0, CLOCK_WIDE = 3, CLOCK_SERIF = 4, CLOCK_POSTER = 5, CLOCK_CASUAL = 6, CLOCK_STRIPES = 7, CLOCK_DOTS = 8, CLOCK_SHAPES = 9, CLOCK_DIAL = 10, CLOCK_WORDS = 11;
    /** From the wallpaper, black or white, the wallpaper's other colors, one that somebody has picked, and from HUE on many that stay the same. */
    public static final String CLOCK_COLOR = "clock_color";
    public static final int CLOCK_AUTO = 0, CLOCK_PLAIN = 1, CLOCK_THIRD = 2, CLOCK_HUE = 3, CLOCK_SECOND = 100, CLOCK_OWN = 101;
    /** The one that somebody has picked, and how strong and how light the others are, from -100 to 100. */
    public static final String CLOCK_OWN_COLOR = "clock_own_color", CLOCK_STRENGTH = "clock_strength", CLOCK_SHADE = "clock_shade";
    /** How thick, from -100 to 100. */
    public static final String CLOCK_WEIGHT = "clock_weight";
    /** All of them. */
    public static final String[] CLOCK_CHOICES = {CLOCK_STYLE, CLOCK_WEIGHT, CLOCK_COLOR, CLOCK_OWN_COLOR, CLOCK_STRENGTH, CLOCK_SHADE};
    /** Large when there's room for it. Up to 0.38 it had another name, and it stayed off for good once somebody had tried it. */
    public static final String CLOCK_LARGE = "clock_big";
    /** The Settings app's own look. */
    public static final String SETTINGS = "settings_app";
    /** A choice inside Settings: black behind the cards in dark mode. */
    public static final String SETTINGS_BLACK = "settings_black";
    /** A choice inside Home. */
    public static final String ALL_FOLDERS = "all_folders";
    /** Percent, 0 to 150. */
    public static final String SHADE_STRENGTH = "shade_strength";
    /** Google's own mixes for the shade, folders and volume, instead of more of the wallpaper's color. */
    public static final String EXACT = "pixel_colors";
    /** Tiles that are on are rounded squares and the others pills. Otherwise their size decides. */
    public static final String TILE_STATE = "tile_shape_state";
    /** The tiles above the notifications in two rows of four, wide or small, instead of a row of six. */
    public static final String TOP_TILES = "top_tiles";
    /** Quick settings and notifications next to each other on the inner screen. */
    public static final String INNER = "inner_shade";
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

    public static boolean startsOn(String key) { return !ALL_FOLDERS.equals(key) && !NAV_COLOR.equals(key) && !NAV_HOME.equals(key) && !DOTS.equals(key) && !SETTINGS_BLACK.equals(key); }

    /** Works right away: the running apps are told, and don't have to restart for it. */
    public static boolean live(String key) {
        return NAV_COLOR.equals(key) || NAV_HOME.equals(key) || SEARCH_STYLE.equals(key) || DOTS.equals(key) || CLOCK_LARGE.equals(key) || Glance.LOCK.equals(key) || java.util.Arrays.asList(CLOCK_CHOICES).contains(key);
    }
}
