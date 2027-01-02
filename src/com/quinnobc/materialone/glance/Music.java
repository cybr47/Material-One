package com.quinnobc.materialone.glance;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * What's playing. Every player's notification carries a key to its session, and both One UI Home and SystemUI hear about
 * notifications anyway, so this needs no access of its own. All calls are on the main thread.
 */
final class Music {
    private final Context context;
    private final Feed.Log log;
    private final Runnable changed;
    private final Consumer<PendingIntent> way;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Player> players = new LinkedHashMap<>();
    private boolean told;

    /** @param way what opens the player */
    Music(Context context, Feed.Log log, Runnable changed, Consumer<PendingIntent> way) {
        this.context = context;
        this.log = log;
        this.changed = changed;
        this.way = way;
    }

    private final class Player extends MediaController.Callback {
        final MediaSession.Token token;
        final MediaController controls;
        StatusBarNotification from;
        boolean playing;

        Player(MediaSession.Token token, StatusBarNotification from) {
            this.token = token;
            this.from = from;
            controls = new MediaController(context, token);
            controls.registerCallback(this, main);
            onPlaybackStateChanged(controls.getPlaybackState());
        }

        /** Also comes for every jump and speed change. */
        @Override public void onPlaybackStateChanged(PlaybackState state) {
            boolean now = state != null && (state.getState() == PlaybackState.STATE_PLAYING || playing && state.getState() == PlaybackState.STATE_BUFFERING);
            if (now == playing) return;
            playing = now;
            changed.run();
        }

        @Override public void onMetadataChanged(MediaMetadata song) { if (playing) changed.run(); }

        @Override public void onSessionDestroyed() { drop(from.getKey()); }
    }

    static boolean is(StatusBarNotification n) {
        return n.getNotification().extras != null && n.getNotification().extras.containsKey(Notification.EXTRA_MEDIA_SESSION);
    }

    void posted(StatusBarNotification n) {
        MediaSession.Token token = n.getNotification().extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token.class);
        Player known = players.get(n.getKey());
        if (known != null && known.token.equals(token)) {
            known.from = n;
            return;
        }
        drop(n.getKey());
        if (token != null) players.put(n.getKey(), new Player(token, n));
        changed.run();
    }

    void drop(String key) {
        Player gone = players.remove(key);
        if (gone == null) return;
        gone.controls.unregisterCallback(gone);
        if (gone.playing) changed.run();
    }

    private static CharSequence first(MediaMetadata song, String... keys) {
        for (String key : keys) if (!TextUtils.isEmpty(song.getText(key))) return song.getText(key).toString().trim();
        return null;
    }

    /** The song that's playing, or null. With two at once, the one that came last. */
    Card card(int rank, Drawable note) {
        Player on = null;
        for (Player each : players.values()) if (each.playing) on = each;
        if (on == null) return null;
        MediaMetadata song = on.controls.getMetadata();
        CharSequence title = song == null ? null : first(song, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        if (title == null) title = on.from.getNotification().extras.getCharSequence(Notification.EXTRA_TITLE);
        if (TextUtils.isEmpty(title)) return null;
        CharSequence artist = song == null ? null : first(song, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ALBUM);
        if (!told) log.say("At a Glance: music from " + on.from.getPackageName());
        told = true;
        Icon small = on.from.getNotification().getSmallIcon();
        Drawable icon = small == null ? null : small.loadDrawable(context);
        PendingIntent player = on.from.getNotification().contentIntent != null ? on.from.getNotification().contentIntent : on.controls.getSessionActivity();
        // Always the same key, so the next song only changes the words.
        return new Card("music", rank, title, player == null ? null : v -> way.accept(player)).add(icon == null ? note : icon, true, artist == null ? Feed.app(context, on.from.getPackageName()) : artist, player == null ? null : v -> way.accept(player));
    }
}
