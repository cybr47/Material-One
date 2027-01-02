package com.quinnobc.materialone.hook;

import android.content.res.AssetManager;
import android.graphics.Typeface;

import com.quinnobc.materialone.ui.Fonts;

import java.util.HashMap;
import java.util.Map;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Serves Google Sans Flex wherever an app asks for One UI Sans or Roboto by name, or for nothing in particular. */
final class FontHooks {
    private FontHooks() {}

    /** What's in the module's own file. */
    static AssetManager assets(String modulePath) throws Exception {
        AssetManager assets = AssetManager.class.getConstructor().newInstance();
        XposedHelpers.callMethod(assets, "addAssetPath", modulePath);
        return assets;
    }

    static void install(String modulePath) throws Exception {
        Typeface sans = Fonts.build(assets(modulePath));
        Fonts.use(sans);
        Map<Integer, Typeface> weights = new HashMap<>();

        XposedBridge.hookAllMethods(Typeface.class, "getSystemDefaultTypeface", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args.length != 1) return;
                int weight = weightOf((String) param.args[0]);
                if (weight < 0) return;
                synchronized (weights) {
                    param.setResult(weights.computeIfAbsent(weight, w -> w == 400 ? sans : Typeface.create(sans, w, false)));
                }
            }
        });
        // Text that never names a font uses the process default.
        XposedHelpers.callStaticMethod(Typeface.class, "setDefault", sans);
    }

    /** Base weight for the sans families Samsung uses, or -1 for a font we shouldn't touch. */
    static int weightOf(String family) {
        if (family == null) return -1;
        switch (family) {
            case "sec":
            case "sec-roboto-regular":
            case "sans-serif":
            case "sans-serif-regular":
            case "roboto":
            case "google-sans":
            case "google-sans-text":
            case "google-sans-flex":
                return 400;
            case "sec-roboto-light":
            case "sans-serif-light":
                return 300;
            case "sec-roboto-medium":
            case "sans-serif-medium":
            case "google-sans-medium":
            case "google-sans-text-medium":
                return 500;
            default:
                return -1;
        }
    }
}
