package com.quinnobc.materialone.core;

/** What the app, One UI Home and SystemUI need to know about each other for At a Glance. */
public final class Glance {
    /** The app says here which cards are on. */
    public static final String AUTHORITY = "com.quinnobc.materialone.glance", STATE = "state";

    // Switches, all on to begin with. They work right away, without a restart.
    public static final String WEATHER = "glance_weather", CALENDAR = "glance_calendar", ALARM = "glance_alarm", LIVE = "glance_live", LIGHT = "glance_light", DEVICES = "glance_devices", GOOGLE = "glance_google", BATTERY = "glance_battery", MUSIC = "glance_music";
    /** Whether the lock screen has it, too. */
    public static final String LOCK = "glance_lock";
    public static final String[] CARDS = {WEATHER, CALENDAR, ALARM, MUSIC, BATTERY, LIVE, LIGHT, DEVICES, GOOGLE};

    /** One UI Home asks SystemUI for what's in the calendar, and SystemUI says when that has changed. */
    public static final String ASK = "com.quinnobc.materialone.ASK_EVENTS", CHANGED = "com.quinnobc.materialone.EVENTS_CHANGED", SYSTEMUI = "com.android.systemui", HOME = "com.sec.android.app.launcher";
    /** Only parts of the system have these, One UI Home the first and SystemUI the second. So no app can ask, or answer. */
    public static final String FROM_HOME = "android.permission.BIND_APPWIDGET", FROM_SYSTEMUI = "android.permission.STATUS_BAR_SERVICE";
    /** Upcoming events, as a list of bundles. */
    public static final String EVENTS = "events", ID = "id", TITLE = "title", WHERE = "where", BEGIN = "begin", END = "end";

    private Glance() {}
}
