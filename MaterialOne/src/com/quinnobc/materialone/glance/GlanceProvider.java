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

import com.quinnobc.materialone.core.Glance;
import com.quinnobc.materialone.core.Prefs;

/** Tells One UI Home which cards are on, and when that changes. Nobody else gets an answer. */
public final class GlanceProvider extends ContentProvider {
    public static void changed(Context context) { context.getContentResolver().notifyChange(Uri.parse("content://" + Glance.AUTHORITY), null); }

    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (!Glance.STATE.equals(method)) return null;
        if (!known()) throw new SecurityException("Only One UI Home can ask this");
        long token = Binder.clearCallingIdentity();
        try {
            return state(getContext());
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    private boolean known() {
        int uid = Binder.getCallingUid();
        if (uid == Process.myUid()) return true;
        PackageManager packages = getContext().getPackageManager();
        String[] names = packages.getPackagesForUid(uid);
        if (names == null) return false;
        for (String name : names) {
            if (!Glance.HOME.equals(name)) continue;
            try {
                // The one that came with the phone, not something else by that name.
                return (packages.getApplicationInfo(name, 0).flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            } catch (PackageManager.NameNotFoundException e) {
                return false;
            }
        }
        return false;
    }

    static Bundle state(Context context) {
        SharedPreferences prefs = Prefs.open(context);
        Bundle out = new Bundle();
        for (String card : Glance.CARDS) out.putBoolean(card, prefs.getBoolean(card, true));
        return out;
    }

    @Override public Cursor query(Uri uri, String[] columns, String which, String[] args, String order) { return null; }

    @Override public String getType(Uri uri) { return null; }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }

    @Override public int delete(Uri uri, String which, String[] args) { return 0; }

    @Override public int update(Uri uri, ContentValues values, String which, String[] args) { return 0; }
}
