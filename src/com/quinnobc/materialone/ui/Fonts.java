package com.quinnobc.materialone.ui;

import android.content.res.AssetManager;
import android.graphics.Typeface;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import android.graphics.fonts.FontStyle;

/** Builds one typeface with every weight from the bundled variable font. */
public final class Fonts {
    private static final String[] FILES = {"gsf_latin.ttf", "gsf_latin_ext.ttf", "gsf_vietnamese.ttf"};

    private static Typeface here;

    private Fonts() {}

    /** The one this app's texts have been given, for the views the module adds itself. */
    public static void use(Typeface sans) { here = sans; }

    /** Asking for a font by name isn't enough: with precompiled code the answer can come from before the module. */
    public static Typeface face(int weight) { return Typeface.create(here != null ? here : Typeface.create("sans-serif", Typeface.NORMAL), weight, false); }

    public static Typeface build(AssetManager assets) throws Exception {
        Typeface.CustomFallbackBuilder builder = null;
        for (String file : FILES) {
            FontFamily.Builder family = null;
            for (int weight = 100; weight <= 900; weight += 100) {
                Font font = new Font.Builder(assets, "fonts/" + file)
                        .setFontVariationSettings("'wght' " + weight)
                        .setWeight(weight)
                        .setSlant(FontStyle.FONT_SLANT_UPRIGHT)
                        .build();
                if (family == null) family = new FontFamily.Builder(font);
                else family.addFont(font);
            }
            if (builder == null) builder = new Typeface.CustomFallbackBuilder(family.build());
            else builder.addCustomFallback(family.build());
        }
        // Emoji, CJK, Arabic and so on still come from the phone's own fonts.
        return builder.setSystemFallback("sans-serif").setStyle(new FontStyle()).build();
    }
}
