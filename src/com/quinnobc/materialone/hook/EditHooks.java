package com.quinnobc.materialone.hook;

import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.draw.EditBar;
import com.quinnobc.materialone.draw.EditMark;

import java.util.HashMap;
import java.util.Map;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * One UI Home after a long press on the wallpaper: the row of buttons becomes a floating toolbar with Material icons.
 * Page cards and the widget list are colors, in Overrides. The home and delete buttons and the plus come from ResourceHooks.
 */
final class EditHooks {
    private static final String EDIT = "com.honeyspace.ui.honeypots.homescreen.pageedit.";
    /** By the names of One UI's views, typo included. */
    private static final Map<String, String> SYMBOLS = new HashMap<>();
    static {
        SYMBOLS.put("wallpapaer_button", "wallpaper");
        SYMBOLS.put("theme_button", "palette");
        SYMBOLS.put("widget_button", "widgets");
        SYMBOLS.put("home_setting_button", "settings");
        SYMBOLS.put("homeup_button", "tune");
    }

    private static boolean logged;

    private EditHooks() {}

    static void hook(ClassLoader loader) {
        // The buttons' own class has a scrambled name, but what it's the parent of doesn't.
        Class<?> button = XposedHelpers.findClass(EDIT + "WallpaperButton", loader).getSuperclass();
        Calls.hook(button, "setButtonIcon", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("edit mode icon", () -> icon((TextView) param.thisObject));
            }
        });
        Calls.hook(XposedHelpers.findClass(EDIT + "PageEditPanel", loader), "onAttachedToWindow", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("edit mode", () -> dress((ViewGroup) param.thisObject));
            }
        });
    }

    static void dress(ViewGroup panel) {
        if (panel.getBackground() != null || panel.getChildCount() == 0 || !(panel.getChildAt(0) instanceof ViewGroup)) return;
        ViewGroup row = (ViewGroup) panel.getChildAt(0);
        EditBar bar = new EditBar(panel, row);
        panel.setBackground(bar);
        bar.ink();
        for (int i = 0; i < row.getChildCount(); i++) if (row.getChildAt(i) instanceof TextView) icon((TextView) row.getChildAt(i));
        View.OnLayoutChangeListener moved = (v, l, t, r, b, ol, ot, or, ob) -> Entry.guard("edit mode", () -> {
            bar.place();
            tell(panel, bar);
        });
        row.addOnLayoutChangeListener(moved);
        panel.addOnLayoutChangeListener(moved);
        bar.place();
    }

    /** Same size and place as One UI's own icon. */
    private static void icon(TextView button) {
        Drawable stock = button.getCompoundDrawables()[1];
        if (stock == null || stock instanceof EditMark || button.getId() == View.NO_ID) return;
        Resources res = button.getResources();
        String symbol = SYMBOLS.get(res.getResourceEntryName(button.getId()));
        if (symbol == null) return;
        EditMark mark = EditMark.symbol(res, symbol);
        mark.setBounds(stock.getBounds());
        button.setCompoundDrawables(null, mark, null, null);
    }

    private static void tell(View panel, EditBar bar) {
        if (logged || bar.card().isEmpty() || !panel.isShown() || panel.getAlpha() < 1) return;
        logged = true;
        float dp = panel.getResources().getDisplayMetrics().density;
        Entry.log("edit mode on screen, buttons on a " + Math.round(bar.card().width() / dp) + "x" + Math.round(bar.card().height() / dp) + "dp card in "
                + Math.round(panel.getWidth() / dp) + "x" + Math.round(panel.getHeight() / dp) + "dp, " + (Palette.isNight(panel.getResources()) ? "dark" : "light"));
    }
}
