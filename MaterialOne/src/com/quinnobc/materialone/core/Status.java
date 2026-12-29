package com.quinnobc.materialone.core;

/** What the app asks the hooked processes, and what they answer. */
public final class Status {
    public static final String ASK = "com.quinnobc.materialone.ASK_STATUS";
    /** Only an app signed with this module's key can hold it, so nobody else gets an answer. */
    public static final String PERMISSION = "com.quinnobc.materialone.permission.STATUS";
    public static final String REPLY_TO = "reply_to";
    public static final String PACKAGE = "package", CODE = "code", NAME = "name", STATE = "state", EDITS = "edits", FAILURES = "failures", VALUES = "values";
    /** When the process started, to tell a new one from one that wouldn't go. */
    public static final String BORN = "born";
    /** With the question come all settings, as {@link Carry} writes them. */
    public static final String SETTINGS = "settings";
    /** The part inside Android itself can't be asked. It leaves "code:name:state" in this system property, and the app sees it as its own. */
    public static final String SYSTEM = "debug.materialone.system", SYSTEM_HERE = "materialone.system";
    public static final int ON = 0, OFF = 1, PAUSED = 2;

    private Status() {}
}
