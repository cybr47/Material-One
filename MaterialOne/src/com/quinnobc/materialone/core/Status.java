package com.quinnobc.materialone.core;

/** What the app asks the hooked processes, and what they answer. */
public final class Status {
    public static final String ASK = "com.quinnobc.materialone.ASK_STATUS";
    /** Only an app signed with this module's key can hold it, so nobody else gets an answer. */
    public static final String PERMISSION = "com.quinnobc.materialone.permission.STATUS";
    public static final String REPLY_TO = "reply_to";
    public static final String PACKAGE = "package", CODE = "code", NAME = "name", STATE = "state", EDITS = "edits", FAILURES = "failures", VALUES = "values";
    /** How large the lock screen's clock was the last time, in words. Empty for the large one, missing if it hasn't been seen yet. */
    public static final String CLOCK = "clock_size", CLOCK_OFF = "that's the setting";
    /** When the process started, to tell a new one from one that wouldn't go. */
    public static final String BORN = "born";
    /** With the question come all settings, as {@link Carry} writes them. */
    public static final String SETTINGS = "settings";
    /** The part inside Android itself can't be asked. It leaves "code:name:state" in this system property, and the app sees it as its own. */
    public static final String SYSTEM = "debug.materialone.system", SYSTEM_HERE = "materialone.system";
    /**
     * What apps show to ask for a fingerprint, and the bar after a screenshot. Both only run when they're needed, so nobody can tell them
     * about new settings. They ask for them instead, each time they start, and start over by themselves when that changes something.
     */
    public static final String PROMPT_APP = "com.samsung.android.biometrics.app.setting", SHOT_APP = "com.samsung.android.app.smartcapture";
    /** One UI's "Wallpaper and style". It only has a row that goes to the app. */
    public static final String STYLE_APP = "com.samsung.android.app.dressroom";
    /** Where Wallpaper and style wants to go in the app. */
    public static final String PAGE = "page", PAGE_LOCK = "lock";
    /** Which of them have ever asked, and with which version. If one never has, it isn't ticked in LSPosed. */
    public static final String SEEN = "seen";
    public static final int ON = 0, OFF = 1, PAUSED = 2;

    private Status() {}
}
