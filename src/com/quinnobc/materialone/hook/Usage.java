package com.quinnobc.materialone.hook;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Guesses which apps come next from which ones were opened lately, and at this time of day. One UI Home may read that itself. */
final class Usage {
    private static final long HOUR = 3_600_000L, WEEK = 7 * 24 * HOUR;

    private final Map<String, Double> score = new HashMap<>();
    private final long now;
    private final int hour;
    private final Calendar clock = Calendar.getInstance();
    private String last;

    Usage(long now) {
        this.now = now;
        clock.setTimeInMillis(now);
        hour = clock.get(Calendar.HOUR_OF_DAY);
    }

    /** Slow: reads a week of events. Not for the main thread. */
    static List<String> top(Context context, Set<String> known, int count) {
        long now = System.currentTimeMillis();
        Usage usage = new Usage(now);
        UsageEvents events = context.getSystemService(UsageStatsManager.class).queryEvents(now - WEEK, now);
        UsageEvents.Event e = new UsageEvents.Event();
        while (events != null && events.hasNextEvent()) {
            events.getNextEvent(e);
            if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) usage.opened(e.getPackageName(), e.getTimeStamp());
        }
        return usage.best(known, count);
    }

    /** Moving between screens of one app counts once. */
    void opened(String app, long when) {
        if (app == null || app.equals(last)) return;
        last = app;
        clock.setTimeInMillis(when);
        int apart = Math.abs(clock.get(Calendar.HOUR_OF_DAY) - hour);
        boolean same = Math.min(apart, 24 - apart) <= 1;
        score.merge(app, Math.exp((when - now) / (48.0 * HOUR)) * (same ? 2 : 1), Double::sum);
    }

    List<String> best(Set<String> known, int count) {
        List<String> apps = new ArrayList<>(score.keySet());
        apps.retainAll(known);
        apps.sort((a, b) -> {
            int order = Double.compare(score.get(b), score.get(a));
            return order != 0 ? order : a.compareTo(b);
        });
        return new ArrayList<>(apps.subList(0, Math.min(count, apps.size())));
    }
}
