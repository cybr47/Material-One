package com.quinnobc.materialone.glance;

import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.UserManager;
import android.widget.RemoteViews;

/**
 * Another app's widget that One UI Home, or SystemUI, keeps out of sight, to read what that app knows. Apps bring their widgets up to
 * date by themselves, so this costs nothing extra, and they decide what's in there. Only listened to while At a Glance
 * can be seen.
 */
abstract class Guest {
    private static final String FILE = "materialone_glance";

    final Context context;
    final Feed.Log log;
    private final int number;
    private final String key;
    private AppWidgetHost host;
    private AppWidgetHostView view;
    private boolean allowed, running, looked;

    /** @param number any, as long as it's neither One UI Home's own nor another guest's
     *  @param key where the widget's id is kept, so it's the same one after a restart */
    Guest(Context context, Feed.Log log, int number, String key) {
        this.context = context;
        this.log = log;
        this.number = number;
        this.key = key;
    }

    /** What to call it in the log. */
    abstract String name();

    /** The widget to use, or null when the phone hasn't got it. */
    abstract AppWidgetProviderInfo choose(AppWidgetManager widgets);

    /** What One UI Home would tell it about its size. */
    abstract Bundle size();

    /** @param good false while there's nothing in it, or only "Problem loading widget" */
    abstract void arrived(AppWidgetHostView view, boolean good);

    /** Whether the card it's for is on. */
    void allow(boolean on) {
        if (on == allowed) return;
        allowed = on;
        if (running && on) start();
        else if (running && host != null) host.stopListening();
    }

    boolean allowed() { return allowed; }

    void start() {
        running = true;
        if (!allowed) return;
        try {
            if (!looked) find();
            if (host != null) host.startListening();
        } catch (Throwable t) {
            host = null;
            log.failed("At a Glance: " + name(), t);
        }
    }

    void stop() {
        running = false;
        if (host != null) host.stopListening();
    }

    private void find() {
        // Before the first unlock no app has a widget. Next time there will be.
        if (!context.getSystemService(UserManager.class).isUserUnlocked()) return;
        looked = true;
        AppWidgetManager widgets = AppWidgetManager.getInstance(context);
        AppWidgetProviderInfo found = choose(widgets);
        if (found == null) {
            log.say("At a Glance: " + name() + " isn't on this phone");
            return;
        }
        host = new AppWidgetHost(context, number) {
            @Override protected AppWidgetHostView onCreateView(Context c, int id, AppWidgetProviderInfo info) { return new Watched(c); }
        };
        SharedPreferences file = context.createDeviceProtectedStorageContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
        int id = file.getInt(key, 0);
        AppWidgetProviderInfo now = id == 0 ? null : widgets.getAppWidgetInfo(id);
        if (now == null || !now.provider.equals(found.provider)) {
            if (id != 0) host.deleteAppWidgetId(id);
            id = host.allocateAppWidgetId();
            if (!widgets.bindAppWidgetIdIfAllowed(id, found.provider, size())) {
                host.deleteAppWidgetId(id);
                host = null;
                log.say("At a Glance: not allowed to use " + name());
                return;
            }
            file.edit().putInt(key, id).apply();
        }
        view = host.createView(context, id, found);
        view.setPadding(0, 0, 0, 0);
        log.say("At a Glance: found " + name());
    }

    /** Gets looked through every time the app sends something new. */
    private final class Watched extends AppWidgetHostView {
        private boolean broken;

        Watched(Context context) { super(context); }

        @Override protected android.view.View getErrorView() {
            broken = true;
            return super.getErrorView();
        }

        @Override public void updateAppWidget(RemoteViews views) {
            broken = false;
            super.updateAppWidget(views);
            // Without views it shows how it looks before the first ones, or that it's gone.
            try {
                arrived(this, views != null && !broken);
            } catch (Throwable t) {
                log.failed("At a Glance: " + name(), t);
            }
        }
    }
}
