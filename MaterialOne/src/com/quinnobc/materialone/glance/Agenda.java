package com.quinnobc.materialone.glance;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.provider.CalendarContract;

import com.quinnobc.materialone.core.Glance;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * What's in Samsung Calendar, for At a Glance. This part runs in SystemUI, which may read the calendar anyway, and only
 * answers One UI Home. The lock screen is in SystemUI as well and looks for itself. Samsung Calendar keeps its events in Android's own calendar store, so that's where they are.
 */
public final class Agenda {
    private static final long AHEAD = 36 * 3600_000L;

    /** Others in here who want to know when something changes. */
    private static final List<Runnable> watching = new CopyOnWriteArrayList<>();

    private Agenda() {}

    static void watch(Runnable who) { watching.add(who); }

    public static void serve(Context context, Feed.Log log) {
        HandlerThread thread = new HandlerThread("materialone-agenda", Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        Handler work = new Handler(thread.getLooper());
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent intent) {
                if (!isOrderedBroadcast()) return;
                try {
                    Bundle answer = new Bundle();
                    answer.putParcelableArrayList(Glance.EVENTS, events(context));
                    setResultExtras(answer);
                } catch (RuntimeException e) {
                    // The calendar store that's just being updated, for one. One UI Home asks again.
                    log.failed("calendar for At a Glance", e);
                }
            }
        }, new IntentFilter(Glance.ASK), Glance.FROM_HOME, work, Context.RECEIVER_EXPORTED);
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            log.say("SystemUI may not read the calendar here, so At a Glance has no events");
            return;
        }
        Runnable tell = () -> {
            context.sendBroadcast(new Intent(Glance.CHANGED).setPackage(Glance.HOME));
            for (Runnable each : watching) each.run();
        };
        context.getContentResolver().registerContentObserver(CalendarContract.CONTENT_URI, true, new ContentObserver(work) {
            // Syncing changes a lot of things one after another.
            @Override public void onChange(boolean self) {
                work.removeCallbacks(tell);
                work.postDelayed(tell, 1500);
            }
        });
    }

    /** What's on now and in the next day and a half, without all-day events and invitations that were turned down. */
    static ArrayList<Bundle> events(Context context) {
        ArrayList<Bundle> out = new ArrayList<>();
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return out;
        long now = System.currentTimeMillis();
        Uri.Builder when = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(when, now);
        ContentUris.appendId(when, now + AHEAD);
        String[] columns = {CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END};
        String which = CalendarContract.Instances.ALL_DAY + "=0 AND " + CalendarContract.Instances.VISIBLE + "=1 AND " + CalendarContract.Instances.SELF_ATTENDEE_STATUS + "!=" + CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED
                + " AND (" + CalendarContract.Instances.STATUS + " IS NULL OR " + CalendarContract.Instances.STATUS + "!=" + CalendarContract.Instances.STATUS_CANCELED + ")";
        try (Cursor c = context.getContentResolver().query(when.build(), columns, which, null, CalendarContract.Instances.BEGIN + " ASC")) {
            while (c != null && c.moveToNext() && out.size() < 8) {
                Bundle event = new Bundle();
                event.putLong(Glance.ID, c.getLong(0));
                event.putString(Glance.TITLE, c.getString(1));
                event.putString(Glance.WHERE, c.getString(2));
                event.putLong(Glance.BEGIN, c.getLong(3));
                event.putLong(Glance.END, c.getLong(4));
                out.add(event);
            }
        }
        return out;
    }
}
