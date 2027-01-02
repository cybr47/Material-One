package com.quinnobc.materialone.core;

public final class Version {
    public static final int CODE = 51;
    public static final String NAME = "0.41.2";
    /** The first version whose part inside Android itself is the same as this one's. It only loads with a restart, so don't ask for one in vain. */
    public static final int SYSTEM = 46;

    private Version() {}
}
