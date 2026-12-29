package com.quinnobc.materialone.hook;

import android.annotation.SuppressLint;
import android.content.res.Resources;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Resource ids by name, each looked up once. Android searches the whole table for every name, which is too slow for code that runs every frame. */
final class Ids {
    private static final Map<String, Integer> KNOWN = new ConcurrentHashMap<>();

    private Ids() {}

    /** Zero if there's no such resource. A hooked process only ever asks about its own app, so the names can't clash. */
    @SuppressLint("DiscouragedApi")
    static int of(Resources res, String type, String name, String owner) {
        Integer id = KNOWN.get(name);
        if (id == null) KNOWN.put(name, id = res.getIdentifier(name, type, owner));
        return id;
    }
}
