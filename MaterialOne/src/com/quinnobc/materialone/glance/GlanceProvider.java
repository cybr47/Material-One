package com.quinnobc.materialone.glance;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;

import com.quinnobc.materialone.core.Carry;
import com.quinnobc.materialone.core.Glance;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Status;

import java.util.Arrays;

/**
 * Tells One UI Home and SystemUI which cards are on, and when that changes. The apps that only run when they're needed get all settings here, see
 * {@link Status#PROMPT_APP}. Nobody else gets an answer.
 */
public final class GlanceProvider extends ContentProvider {
    public static void changed(Context context) { context.getContentResolver().notifyChange(Uri.parse("content://" + Glance.AUTHORITY), null); }

    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        boolean cards = Glance.STATE.equals(method);
        if (!cards && !Status.SETTINGS.equals(method)) return null;
        String who = known(cards ? new String[]{Glance.HOME, Glance.SYSTEMUI} : new String[]{Status.PROMPT_APP, Status.SHOT_APP}, extras == null ? null : extras.getString(Status.PACKAGE));
        if (who == null) throw new SecurityException("That's only for a few parts of the system");
        long token = Binder.clearCallingIdentity();
        try {
            return cards ? state(getContext()) : settings(getContext(), who, extras == null ? 0 : extras.getInt(Status.CODE));
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    /**
     * @param claims who it says it is. The system's own apps share one user, so that alone doesn't tell which one it is.
     * @return which of these is asking, or null. The app itself counts as the first.
     */
    private String known(String[] allowed, String claims) {
        int uid = Binder.getCallingUid();
        if (uid == Process.myUid()) return allowed[0];
        PackageManager packages = getContext().getPackageManager();
        String[] names = packages.getPackagesForUid(uid);
        if (names == null) return null;
        for (String name : names) {
            if (!Arrays.asList(allowed).contains(name) || claims != null && !claims.equals(name)) continue;
            try {
                // The one that came with the phone, not something else by that name.
                return (packages.getApplicationInfo(name, 0).flags & ApplicationInfo.FLAG_SYSTEM) != 0 ? name : null;
            } catch (PackageManager.NameNotFoundException e) {
                return null;
            }
        }
        return null;
    }

    private static Bundle settings(Context context, String who, int version) {
        context.getSharedPreferences(Status.SEEN, Context.MODE_PRIVATE).edit().putInt(who, version).apply();
        Bundle out = new Bundle();
        out.putString(Status.SETTINGS, Carry.write(Prefs.open(context).getAll()));
        return out;
    }

    static Bundle state(Context context) {
        SharedPreferences prefs = Prefs.open(context);
        Bundle out = new Bundle();
        for (String card : Glance.CARDS) out.putBoolean(card, prefs.getBoolean(card, true));
        out.putBoolean(Glance.LOCK, prefs.getBoolean(Glance.LOCK, true));
        return out;
    }

    @Override public Cursor query(Uri uri, String[] columns, String which, String[] args, String order) { return null; }

    @Override public String getType(Uri uri) { return null; }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }

    @Override public int delete(Uri uri, String which, String[] args) { return 0; }

    @Override public int update(Uri uri, ContentValues values, String which, String[] args) { return 0; }
}
