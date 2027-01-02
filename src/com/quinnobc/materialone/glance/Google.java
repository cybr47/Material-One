package com.quinnobc.materialone.glance;

import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.os.Bundle;
import android.os.Process;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.Locale;

/**
 * Google's own At a Glance, from the Google app, as one of the cards. Google puts things in it that only Google knows:
 * flights and packages from Gmail, the way to work, when to leave. It only gets a page when there's more in it than the
 * date and the weather, which are on the first page already.
 */
final class Google extends Guest {
    private static final String APP = "com.google.android.googlequicksearchbox";

    private final Runnable changed;
    private View view;
    private boolean worth, told;

    Google(Context context, Feed.Log log, Runnable changed) {
        super(context, log, 0x4D31, "google_widget");
        this.changed = changed;
    }

    @Override String name() { return "Google's own At a Glance"; }

    @Override AppWidgetProviderInfo choose(AppWidgetManager widgets) {
        AppWidgetProviderInfo found = null;
        for (AppWidgetProviderInfo each : widgets.getInstalledProvidersForPackage(APP, Process.myUserHandle())) {
            String name = (each.provider.getClassName() + " " + each.loadLabel(context.getPackageManager())).toLowerCase(Locale.ROOT);
            if (name.contains("smartspace") || name.contains("at a glance") || name.contains("ataglance")) found = each;
        }
        return found;
    }

    @Override Bundle size() {
        Bundle size = new Bundle();
        size.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300);
        size.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 440);
        size.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 60);
        size.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 104);
        return size;
    }

    @Override void arrived(AppWidgetHostView from, boolean good) {
        view = from;
        boolean now = good && more(from);
        if (now != worth || !told) log.say(now ? "At a Glance: Google has something, so it gets a card" : "At a Glance: Google only has the date and the weather, so there's no card for it");
        told = true;
        if (now == worth) return;
        worth = now;
        changed.run();
    }

    View page() { return allowed() && worth ? view : null; }

    /** Whether any words are left after the date and the temperature. */
    static boolean more(View view) {
        if (view.getVisibility() != View.VISIBLE) return false;
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) if (more(((ViewGroup) view).getChildAt(i))) return true;
            return false;
        }
        return view instanceof TextView && !usual(((TextView) view).getText().toString());
    }

    static boolean usual(String words) {
        String w = words.trim();
        if (w.isEmpty() || w.matches("[-−]?\\d+\\s*°\\s*[CF]?")) return true;
        // A date is a weekday or month with a number, and little else: "Sun, Dec 27", "Sunday, December 27".
        String plain = w.toLowerCase(Locale.getDefault()).replaceAll("[\\d.,·|]", " ").trim();
        if (plain.isEmpty()) return true;
        java.text.DateFormatSymbols names = java.text.DateFormatSymbols.getInstance();
        for (String part : plain.split("\\s+")) {
            boolean known = false;
            for (String[] set : new String[][]{names.getWeekdays(), names.getShortWeekdays(), names.getMonths(), names.getShortMonths()}) {
                for (String name : set) known |= !name.isEmpty() && name.toLowerCase(Locale.getDefault()).replace(".", "").equals(part);
            }
            if (!known) return false;
        }
        return true;
    }
}
