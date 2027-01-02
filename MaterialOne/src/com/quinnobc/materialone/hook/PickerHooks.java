package com.quinnobc.materialone.hook;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import com.quinnobc.materialone.core.Status;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * One UI's Wallpaper and style. Whoever looks for the lock screen's clock there finds the way to Material One, where everything about it is. The rest of it
 * stays as it is. "x9.j" is what this version's code was scrambled to.
 */
final class PickerHooks {
    private static final String FRONT = "materialone_lock";

    private PickerHooks() {}

    /** One more row, that goes to the page about the lock screen. */
    static void hook(ClassLoader loader) {
        Class<?> preference = XposedHelpers.findClass("androidx.preference.Preference", loader);
        XposedHelpers.findAndHookMethod("x9.j", loader, "onCreatePreferences", Bundle.class, String.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("Material One in Wallpaper and style", () -> {
                    Object list = XposedHelpers.callMethod(param.thisObject, "getPreferenceScreen"), before = XposedHelpers.callMethod(param.thisObject, "findPreference", "flip_suit_case");
                    if (list == null || XposedHelpers.callMethod(param.thisObject, "findPreference", FRONT) != null) return;
                    Object row = preference.getConstructor(Context.class).newInstance((Context) XposedHelpers.callMethod(list, "getContext"));
                    XposedHelpers.callMethod(row, "setKey", FRONT);
                    XposedHelpers.callMethod(row, "setTitle", "Lock screen in Material One");
                    XposedHelpers.callMethod(row, "setSummary", "Clock styles and colors, At a Glance, PIN pad and shortcuts");
                    XposedHelpers.callMethod(row, "setPersistent", false);
                    XposedHelpers.callMethod(row, "setIntent", new Intent().setClassName(Entry.PACKAGE, Entry.PACKAGE + ".ui.MainActivity").putExtra(Status.PAGE, Status.PAGE_LOCK));
                    // On a card of its own like the others, in the place of one that this phone doesn't have.
                    XposedHelpers.callMethod(row, "seslSetRoundedBg", 15);
                    if (before != null) XposedHelpers.callMethod(row, "setOrder", XposedHelpers.callMethod(before, "getOrder"));
                    XposedHelpers.callMethod(list, "addPreference", row);
                });
            }
        });
        Entry.log("Wallpaper and style: a row for the lock screen");
    }
}
