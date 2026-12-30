package com.quinnobc.materialone.hook;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Lookups that fail loudly.
 *
 * Kotlin puts a hyphen in some method names (BoxWithOutline-8QY48No). dex2jar turns it into an underscore, so
 * take names from the APK, not from decompiled code.
 */
final class Calls {
    private Calls() {}

    static Method find(Class<?> owner, String name, Class<?>... types) throws NoSuchMethodException {
        Method m = owner.getMethod(name, types);
        m.setAccessible(true);
        return m;
    }

    /** The code Kotlin puts behind a hyphen changes with a method's parameters, and so from one SystemUI to the next. */
    static String coded(Class<?> owner, String name) {
        for (Method m : owner.getDeclaredMethods()) if (m.getName().startsWith(name + "-") && m.getName().indexOf('$') < 0) return m.getName();
        throw new NoSuchMethodError(owner.getName() + "." + name);
    }

    /** hookAllMethods quietly does nothing when the name is wrong. */
    static void hook(Class<?> owner, String name, XC_MethodHook hook) {
        if (XposedBridge.hookAllMethods(owner, name, hook).isEmpty()) throw new NoSuchMethodError(owner.getName() + "." + name);
    }
}
