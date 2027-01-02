package com.quinnobc.materialone.glance;

import android.Manifest;
import android.app.ActivityOptions;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.hardware.camera2.CameraManager;
import android.icu.text.MeasureFormat;
import android.icu.util.Measure;
import android.icu.util.MeasureUnit;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.view.View;

import com.quinnobc.materialone.core.Glance;
import com.quinnobc.materialone.draw.Symbol;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Everything At a Glance knows. For the home screen it lives in One UI Home, and for the lock screen in SystemUI. Both already hear about
 * notifications, alarms, the flashlight and Bluetooth. The weather comes from Samsung Weather, what's in Samsung Calendar comes from SystemUI, and
 * nothing is looked up while nobody's looking.
 */
public final class Feed {
    /** Errors go to the module's log. */
    public interface Log { void failed(String what, Throwable t); void say(String words); }

    /** False when nothing on the phone takes it. */
    interface Opener { boolean open(Intent intent); }

    /** The lock screen: what's different there. */
    public interface Lock {
        /** Things only open once the phone is unlocked. */
        void open(Intent intent);

        void send(PendingIntent intent);

        /**
         * The first card's own things have a place of their own there, below or next to the clock.
         *
         * @param wanted whether there should be weather. Then it can still be missing, before the first unlock for one
         */
        void day(CharSequence date, View.OnClickListener calendar, Card.Bit weather, Card.Bit alarm, boolean wanted);

        /** Whether the words have to be dark. */
        boolean dark();

        /** Whether everybody who picks up the phone may read what's in here. */
        boolean open();
    }

    private static final long MINUTE = 60_000, HOUR = 60 * MINUTE;
    private static final String CALENDAR = "com.samsung.android.calendar";
    private static final Set<String> CLOCKS = Set.of("com.sec.android.app.clockpackage", "com.google.android.deskclock");
    private static final String SAMSUNG = "android.ongoingActivityNoti.";

    private final Context context;
    private final Log log;
    private final Lock lock;
    private final Handler main = new Handler(Looper.getMainLooper()), work;
    private final Set<GlanceView> views = new LinkedHashSet<>();
    private final Runnable show = this::show;
    private final Weather weather;
    private final Google google;
    private final Music music;

    // Only touched on the main thread.
    private Bundle state = Bundle.EMPTY;
    private List<Bundle> events = new ArrayList<>();
    private long looked;
    private boolean asked, heard, silent;
    private final Set<String> torches = new LinkedHashSet<>();
    private final Map<String, StatusBarNotification> live = new LinkedHashMap<>();
    private final Map<String, Long> joined = new LinkedHashMap<>();
    private boolean watching;
    // What the battery last said. The time is in milliseconds, or below zero when nobody knows.
    private int level = -1;
    private boolean charging;
    private long left = -1;

    public Feed(Context context, Log log) { this(context, log, null); }

    /** @param lock null for the home screen */
    public Feed(Context context, Log log, Lock lock) {
        this.context = context;
        this.log = log;
        this.lock = lock;
        HandlerThread thread = new HandlerThread("materialone-glance", Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        work = new Handler(thread.getLooper());
        weather = new Weather(context, log, this::changed);
        google = new Google(context, log, this::changed);
        music = new Music(context, log, this::changed, this::send);
        listen();
    }

    public GlanceView view(Context context) { return new GlanceView(context, this::eyes, lock != null); }

    private void eyes(GlanceView view, boolean seen) {
        if (seen ? !views.add(view) : !views.remove(view)) return;
        if (seen && views.size() == 1) {
            watch(true);
            ask(false);
            weather.start();
            google.start();
        } else if (views.isEmpty()) {
            watch(false);
            weather.stop();
            google.stop();
        }
        if (seen) show();
    }

    /** Several things often change together. */
    public void changed() {
        main.removeCallbacks(show);
        main.postDelayed(show, 80);
    }

    private void show() {
        if (views.isEmpty()) return;
        boolean dark = lock != null ? lock.dark() : Settings.System.getInt(context.getContentResolver(), "need_dark_font", 0) == 1;
        long now = System.currentTimeMillis();
        List<Card> cards = lock != null && !on(Glance.LOCK) ? new ArrayList<>() : cards(now, dark);
        if (lock != null) safely("date", () -> lock.day(date(now), day(now), sky(), alarm(now), on(Glance.WEATHER)));
        boolean first = true;
        for (GlanceView view : views) {
            // Google's page is one single view, so it can only be in one place.
            List<Card> own = cards;
            if (!first) {
                own = new ArrayList<>(cards);
                own.removeIf(c -> c.view != null);
            }
            view.show(own, dark);
            first = false;
        }
    }

    private boolean on(String card) { return state.getBoolean(card, true); }

    // ---- what to look at, and when

    private final BroadcastReceiver news = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                battery(intent);
                return;
            }
            if (Intent.ACTION_TIME_TICK.equals(intent.getAction())) ask(false);
            changed();
        }
    };

    private final BroadcastReceiver bluetooth = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
            if (device == null) return;
            if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(intent.getAction())) joined.put(device.getAddress(), SystemClock.elapsedRealtime());
            else if (BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(intent.getAction())) joined.remove(device.getAddress());
            // The battery is known a moment later.
            changed();
            main.postDelayed(show, 4000);
        }
    };

    /** Always on, since they cost nothing until something happens. */
    private void listen() {
        safely("flashlight", () -> context.getSystemService(CameraManager.class).registerTorchCallback(new CameraManager.TorchCallback() {
            @Override public void onTorchModeChanged(String camera, boolean on) {
                if (on ? torches.add(camera) : torches.remove(camera)) changed();
            }

            @Override public void onTorchModeUnavailable(String camera) {
                if (torches.remove(camera)) changed();
            }
        }, main));
        safely("bluetooth", () -> {
            IntentFilter filter = new IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED);
            filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
            filter.addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED");
            context.registerReceiver(bluetooth, filter, Context.RECEIVER_EXPORTED);
        });
        safely("app's answers", () -> context.getContentResolver().registerContentObserver(Uri.parse("content://" + Glance.AUTHORITY), true, new ContentObserver(main) {
            @Override public void onChange(boolean self) {
                asked = false;
                looked = 0;
                if (!views.isEmpty()) ask(true);
            }
        }));
        if (lock != null) {
            Agenda.watch(() -> main.post(this::again));
            return;
        }
        safely("calendar", () -> context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent intent) { again(); }
        }, new IntentFilter(Glance.CHANGED), Glance.FROM_SYSTEMUI, main, Context.RECEIVER_EXPORTED));
        safely("text color", () -> context.getContentResolver().registerContentObserver(Settings.System.getUriFor("need_dark_font"), false, new ContentObserver(main) {
            @Override public void onChange(boolean self) { changed(); }
        }));
    }

    /** Something in the calendar has changed. */
    private void again() {
        looked = 0;
        if (!views.isEmpty()) calendar();
    }

    private void watch(boolean on) {
        if (on == watching) return;
        watching = on;
        if (!on) {
            context.unregisterReceiver(news);
            return;
        }
        IntentFilter filter = new IntentFilter(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        filter.addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
        // This one is there right away, and then with every change.
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        context.registerReceiver(news, filter, Context.RECEIVER_EXPORTED);
    }

    private void battery(Intent said) {
        int scale = said.getIntExtra(BatteryManager.EXTRA_SCALE, 100), now = said.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / Math.max(1, scale);
        boolean plugged = said.getIntExtra(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_CHARGING;
        // Working out the time takes Android a moment.
        work.post(() -> {
            long[] time = {-1};
            if (plugged) safely("charging time", () -> time[0] = context.getSystemService(BatteryManager.class).computeChargeTimeRemaining());
            main.post(() -> {
                level = now;
                charging = plugged;
                left = time[0];
                changed();
            });
        });
    }

    private interface Step { void run() throws Exception; }

    private void safely(String what, Step step) {
        try {
            step.run();
        } catch (Throwable t) {
            log.failed("At a Glance: " + what, t);
        }
    }

    /** The app says which cards are on. That only changes there, and then it says so. */
    private void ask(boolean now) {
        if (!now && asked) {
            calendar();
            return;
        }
        work.post(() -> {
            Bundle[] answer = {null};
            safely("the app", () -> answer[0] = context.getContentResolver().call(Uri.parse("content://" + Glance.AUTHORITY), Glance.STATE, null, null));
            main.post(() -> {
                // Without an answer everything's on, as it is to begin with, and the next minute it asks again.
                asked = answer[0] != null;
                if (asked) state = answer[0];
                weather.allow(on(Glance.WEATHER));
                google.allow(on(Glance.GOOGLE));
                calendar();
                changed();
            });
        });
    }

    /**
     * One UI Home itself may not read the calendar, but SystemUI may, and the module's part in there answers. It's a
     * broadcast that only SystemUI gets, with the answer on its way back. Asked again now and then for the next day.
     */
    private void calendar() {
        long time = SystemClock.elapsedRealtime();
        if (!on(Glance.CALENDAR) || looked != 0 && time - looked < 15 * MINUTE) return;
        looked = time;
        if (lock != null) {
            // This is SystemUI, so it can look for itself.
            work.post(() -> safely("calendar", () -> {
                List<Bundle> got = Agenda.events(context);
                main.post(() -> {
                    events = got;
                    changed();
                });
            }));
            return;
        }
        safely("calendar", () -> context.sendOrderedBroadcast(new Intent(Glance.ASK).setPackage(Glance.SYSTEMUI).addFlags(Intent.FLAG_RECEIVER_FOREGROUND | Intent.FLAG_RECEIVER_REGISTERED_ONLY), null, new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent intent) {
                Bundle answer = getResultExtras(false);
                ArrayList<Bundle> got = answer == null ? null : answer.getParcelableArrayList(Glance.EVENTS, Bundle.class);
                if (got == null) {
                    if (!silent) log.say("At a Glance: no answer about the calendar. SystemUI has to be restarted once after an update");
                    silent = true;
                    // It may also just be starting.
                    looked = time - 14 * MINUTE;
                    return;
                }
                if (!heard) log.say("At a Glance: calendar, " + got.size() + " events until tomorrow night");
                heard = true;
                silent = false;
                events = got;
                changed();
            }
        }, main, 0, null, null));
    }

    // ---- notifications, from One UI Home's own listener

    public void posted(StatusBarNotification n) {
        main.post(() -> {
            if (n == null) return;
            if (Music.is(n)) {
                safely("music", () -> music.posted(n));
                return;
            }
            boolean counts = counts(n);
            if (!counts && !live.containsKey(n.getKey())) return;
            if (counts) {
                if (!live.containsKey(n.getKey())) log.say("At a Glance: live notification from " + n.getPackageName());
                live.put(n.getKey(), n);
            } else {
                live.remove(n.getKey());
            }
            changed();
        });
    }

    public void removed(StatusBarNotification n) {
        main.post(() -> {
            if (n == null) return;
            music.drop(n.getKey());
            if (live.remove(n.getKey()) != null) changed();
        });
    }

    /** Whether a notification has anything to do with these cards. */
    public static boolean wants(StatusBarNotification n) { return Music.is(n) || counts(n); }

    /** The ones a phone keeps in front of you while they last: timers, rides, deliveries, directions, scores. Not music and calls. */
    private static boolean counts(StatusBarNotification n) {
        Notification of = n.getNotification();
        Bundle extras = of.extras;
        if (extras == null || (of.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || !n.isOngoing()) return false;
        // The system's own are about charging and the flashlight, which have cards here.
        if (Glance.SYSTEMUI.equals(n.getPackageName())) return false;
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION) || Notification.CATEGORY_CALL.equals(of.category) || Notification.CATEGORY_TRANSPORT.equals(of.category)) return false;
        return extras.containsKey(SAMSUNG + "style") || (of.flags & Notification.FLAG_PROMOTED_ONGOING) != 0 || CLOCKS.contains(n.getPackageName()) && extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
                || Notification.CATEGORY_NAVIGATION.equals(of.category);
    }

    private static CharSequence first(Bundle extras, String... keys) {
        for (String key : keys) {
            CharSequence words = extras.getCharSequence(key);
            if (!TextUtils.isEmpty(words)) return words.toString().trim().replace('\n', ' ');
        }
        return null;
    }

    private Card live(StatusBarNotification n) {
        Notification of = n.getNotification();
        Bundle e = of.extras;
        CharSequence title = first(e, SAMSUNG + "primaryInfo", SAMSUNG + "nowbarPrimaryInfo", Notification.EXTRA_TITLE), text = first(e, SAMSUNG + "secondaryInfo", SAMSUNG + "nowbarSecondaryInfo", Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT);
        boolean clock = e.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && of.when > 0;
        if (title == null && text == null && !clock) return null;
        if (title == null) {
            title = text;
            text = null;
        }
        Icon small = of.getSmallIcon();
        Drawable icon = small == null ? null : small.loadDrawable(context);
        View.OnClickListener open = of.contentIntent == null ? null : v -> send(of.contentIntent);
        boolean ours = CLOCKS.contains(n.getPackageName());
        Card card = new Card("live " + n.getKey(), ours ? 95 : 92, title, open);
        if (clock) {
            // The clock app's own icon would be a clock for both of these.
            if (ours) icon = Symbol.of(context, e.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN) ? "hourglass" : "timer");
            card.clock(of.when - System.currentTimeMillis() + SystemClock.elapsedRealtime(), !e.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN));
            text = text == null ? title : title + "  ·  " + text;
        }
        return card.add(icon, true, text == null ? app(context, n.getPackageName()) : text, open);
    }

    static CharSequence app(Context context, String name) {
        try {
            return context.getPackageManager().getApplicationLabel(context.getPackageManager().getApplicationInfo(name, 0));
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    // ---- the cards

    List<Card> cards(long now, boolean dark) {
        List<Card> out = new ArrayList<>();
        add(out, "events", () -> events(out, now));
        if (on(Glance.LIVE)) for (StatusBarNotification n : new ArrayList<>(live.values())) if (open() || CLOCKS.contains(n.getPackageName()) || n.getNotification().visibility == Notification.VISIBILITY_PUBLIC) add(out, "live", () -> live(n));
        add(out, "flashlight", this::light);
        if (on(Glance.MUSIC)) add(out, "music", () -> music.card(46, Symbol.of(context, "music_note")));
        add(out, "battery", this::power);
        add(out, "devices", () -> {
            devices(out);
            return null;
        });
        add(out, "Google", () -> google.page() == null || !open() ? null : new Card("google", 50, "", null).holding(google.page()));
        if (lock == null) out.add(today(now));
        out.sort((a, b) -> b.rank - a.rank);
        return out;
    }

    private interface Make { Card run() throws Exception; }

    /** One card that goes wrong shouldn't take the others with it. */
    private void add(List<Card> out, String what, Make make) {
        safely(what, () -> {
            Card card = make.run();
            if (card != null) out.add(card);
        });
    }

    /** Always on the home screen. */
    private boolean open() { return lock == null || lock.open(); }

    private static CharSequence date(long now) { return DateFormat.format(DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "EEEMMMd"), now); }

    private View.OnClickListener day(long now) { return calendar(new Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build(), now))); }

    private Card today(long now) {
        Card card = new Card("today", 40, date(now), day(now));
        for (Card.Bit bit : new Card.Bit[]{sky(), alarm(now)}) if (bit != null) card.bits.add(bit);
        return card;
    }

    private Card.Bit alarm(long now) {
        if (!on(Glance.ALARM)) return null;
        AlarmManager.AlarmClockInfo next = context.getSystemService(AlarmManager.class).getNextAlarmClock();
        // Some calendars use an alarm for their own reminders, days ahead.
        if (next == null || next.getTriggerTime() <= now || next.getTriggerTime() - now >= 12 * HOUR) return null;
        return new Card.Bit(Symbol.of(context, "alarm"), true, time(next.getTriggerTime()), open(new Intent(AlarmClock.ACTION_SHOW_ALARMS)));
    }

    /** With Samsung Weather's own line, like "Rain likely tonight". Only on the card with the date. The lock screen has no room for it. */
    private Card.Bit sky() {
        Weather.Sky now = weather.sky();
        if (now == null) return null;
        return new Card.Bit(weather.picture(), false, now.words != null && lock == null ? now.degrees + "  ·  " + now.words : now.degrees, v -> weather.open(i -> start(v, i)));
    }

    /** What's on in the next three hours, and in the evening the first thing tomorrow. */
    private Card events(List<Card> out, long now) {
        if (!on(Glance.CALENDAR)) return null;
        int shown = 0;
        for (Bundle event : events) {
            long begin = event.getLong(Glance.BEGIN), end = event.getLong(Glance.END);
            boolean tomorrow = !DateUtils.isToday(begin) && begin > now && DateUtils.isToday(begin - 24 * HOUR);
            boolean evening = java.time.LocalTime.now().getHour() >= 20;
            // It stays for a while after it began, for people who are late.
            if (end <= now || now - begin > 10 * MINUTE || shown == 3 || begin - now > 3 * HOUR && !(tomorrow && evening && shown == 0)) continue;
            shown++;
            String name = event.getString(Glance.TITLE), where = event.getString(Glance.WHERE);
            if (TextUtils.isEmpty(name) || !open()) name = "Event";
            if (!open()) where = null;
            long minutes = (begin - now + MINUTE - 1) / MINUTE;
            String title = begin <= now ? name + " now" : minutes < 60 ? name + " in " + minutes + " min" : tomorrow ? name + " tomorrow" : name + " at " + time(begin);
            // "10:30 – 11:00 AM". Past midnight that would come with both dates.
            boolean late = !java.time.Instant.ofEpochMilli(begin).atZone(java.time.ZoneId.systemDefault()).toLocalDate().equals(java.time.Instant.ofEpochMilli(end).atZone(java.time.ZoneId.systemDefault()).toLocalDate());
            String when = late ? time(begin) + " – " + time(end) : DateUtils.formatDateRange(context, begin, end, DateUtils.FORMAT_SHOW_TIME);
            Intent look = new Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.getLong(Glance.ID)))
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end);
            out.add(new Card("event " + event.getLong(Glance.ID) + " " + begin, minutes <= 30 ? 100 - shown : 48 - shown, title, calendar(look))
                    .add(Symbol.of(context, "event"), true, TextUtils.isEmpty(where) ? when : when + "  ·  " + where.replace('\n', ' '), calendar(look)));
        }
        return null;
    }

    /** While it charges, behind anything that's going on. Low comes further to the front. */
    private Card power() {
        if (!on(Glance.BATTERY) || level < 0 || level >= 100 || !charging && level > 15) return null;
        String words = level + "%";
        if (charging && left > 0) {
            long minutes = (left + MINUTE - 1) / MINUTE;
            MeasureFormat time = MeasureFormat.getInstance(java.util.Locale.getDefault(), MeasureFormat.FormatWidth.SHORT);
            Measure hours = new Measure(minutes / 60, MeasureUnit.HOUR), rest = new Measure(minutes % 60, MeasureUnit.MINUTE);
            words += "  ·  Full in " + (minutes < 60 ? time.format(rest) : minutes % 60 == 0 ? time.format(hours) : time.formatMeasures(hours, rest));
        }
        View.OnClickListener look = open(new Intent(Intent.ACTION_POWER_USAGE_SUMMARY));
        return new Card("battery", charging ? 44 : 84, charging ? "Charging" : "Battery low", look).add(Symbol.of(context, charging ? "bolt" : "battery_low"), true, words, look);
    }

    private Card light() {
        if (!on(Glance.LIGHT) || torches.isEmpty()) return null;
        View.OnClickListener off = v -> safely("flashlight", () -> {
            for (String camera : new ArrayList<>(torches)) context.getSystemService(CameraManager.class).setTorchMode(camera, false);
        });
        return new Card("flashlight", 85, "Flashlight on", off).add(Symbol.of(context, "flashlight_on"), true, "Tap to turn off", off);
    }

    /** For ten minutes after one connects, and whenever its battery runs low. */
    private void devices(List<Card> out) throws Exception {
        if (!on(Glance.DEVICES) || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return;
        BluetoothManager manager = context.getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        if (adapter == null || !adapter.isEnabled()) return;
        for (BluetoothDevice device : adapter.getBondedDevices()) {
            if (!(Boolean) BluetoothDevice.class.getMethod("isConnected").invoke(device)) continue;
            int battery = (Integer) BluetoothDevice.class.getMethod("getBatteryLevel").invoke(device);
            Long since = joined.get(device.getAddress());
            boolean fresh = since != null && SystemClock.elapsedRealtime() - since < 10 * MINUTE;
            if (battery < 0 || !fresh && battery > 20) continue;
            BluetoothClass kind = device.getBluetoothClass();
            String icon = kind == null ? "bluetooth" : kind.getMajorDeviceClass() == BluetoothClass.Device.Major.AUDIO_VIDEO ? "headphones" : kind.getMajorDeviceClass() == BluetoothClass.Device.Major.WEARABLE ? "watch" : "bluetooth";
            View.OnClickListener settings = open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
            String name = device.getAlias() == null ? device.getName() : device.getAlias();
            out.add(new Card("device " + device.getAddress(), fresh && SystemClock.elapsedRealtime() - since < MINUTE ? 80 : 30, name, settings).add(Symbol.of(context, icon), true, battery + "% battery" + (battery <= 20 ? ", low" : ""), settings));
        }
    }

    // ---- words and taps

    private String time(long at) { return DateFormat.getTimeFormat(context).format(new Date(at)); }

    private View.OnClickListener open(Intent intent) { return v -> start(v, intent); }

    /** In Samsung Calendar, or in whichever one there is without it. */
    private View.OnClickListener calendar(Intent intent) {
        return v -> {
            if (!start(v, new Intent(intent).setPackage(CALENDAR))) start(v, intent);
        };
    }

    private boolean start(View from, Intent intent) {
        try {
            if (lock != null) {
                // It says nothing when nobody takes it.
                if (context.getPackageManager().resolveActivity(intent, 0) == null) throw new android.content.ActivityNotFoundException();
                lock.open(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            }
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), ActivityOptions.makeScaleUpAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle());
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            log.say("At a Glance: nothing opens " + intent.getAction() + (intent.getPackage() == null ? "" : " in " + intent.getPackage()));
            return false;
        }
    }

    private void send(PendingIntent intent) {
        try {
            if (lock != null) {
                lock.send(intent);
                return;
            }
            intent.send(ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle());
        } catch (Throwable t) {
            log.failed("At a Glance: tap", t);
        }
    }
}
