package com.quinnobc.materialone.glance;

import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Process;
import android.text.TextUtils;
import android.util.SizeF;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * The weather, from Samsung Weather. It has no other way to share it, so this reads the big weather widget: the
 * temperature, the picture and the line under it, like "Rain likely tonight". Place, unit and language are whatever
 * is set up in Samsung Weather.
 */
final class Weather extends Guest {
    static final String APP = "com.sec.android.daemonapp";
    private static final String WIDGET = "com.sec.android.daemonapp.appwidget.WeatherAppWidget";
    /** The widget at four by two cells, in dp. That's the one with the line. */
    private static final int WIDE = 410, HIGH = 152;

    /** What it said last. */
    static final class Sky {
        final String degrees, words;
        final Bitmap picture;

        Sky(String degrees, String words, Bitmap picture) {
            this.degrees = degrees;
            this.words = words;
            this.picture = picture;
        }

        boolean same(Sky other) {
            return other != null && degrees.equals(other.degrees) && Objects.equals(words, other.words) && (picture == null ? other.picture == null : other.picture != null && picture.sameAs(other.picture));
        }
    }

    private final Runnable changed;
    private Sky sky;
    private AppWidgetHostView view;
    private String told = "";

    Weather(Context context, Feed.Log log, Runnable changed) {
        super(context, log, 0x4D32, "weather_widget");
        this.changed = changed;
    }

    @Override String name() { return "Samsung Weather"; }

    @Override AppWidgetProviderInfo choose(AppWidgetManager widgets) {
        for (AppWidgetProviderInfo each : widgets.getInstalledProvidersForPackage(APP, Process.myUserHandle())) if (each.provider.getClassName().equals(WIDGET)) return each;
        return null;
    }

    /** The same as One UI Home says for a widget of four by two cells. */
    @Override Bundle size() {
        Bundle o = new Bundle();
        o.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, WIDE);
        o.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, WIDE);
        o.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, HIGH);
        o.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, HIGH);
        o.putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, new ArrayList<>(Arrays.asList(new SizeF(WIDE, HIGH))));
        o.putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN);
        o.putInt("semAppWidgetColumnSpan", 4);
        o.putInt("semAppWidgetRowSpan", 2);
        o.putInt("semWidgetSize", 16);
        o.putIntegerArrayList("semWidgetSizes", new ArrayList<>(Arrays.asList(16)));
        o.putInt("semHostType", 1);
        o.putInt("semWidgetStyle", 1);
        o.putFloat("semShapeRadius", 24);
        o.putFloat("semDisplayDensity", context.getResources().getDisplayMetrics().density);
        o.putString("hsMode", "OneUI");
        o.putString("hsPortSpan", "4x2");
        o.putString("hsLandSpan", "4x2");
        o.putInt("hsPortAppWidgetSize", 16);
        o.putInt("hsLandAppWidgetSize", 16);
        o.putParcelable("hsHomeGrid", new Point(5, 8));
        return o;
    }

    Sky sky() { return allowed() ? sky : null; }

    @Override void arrived(AppWidgetHostView from, boolean good) {
        view = from;
        if (!good) return;
        float dp = context.getResources().getDisplayMetrics().density;
        int w = Math.round(WIDE * dp), h = Math.round(HIGH * dp);
        // It picks its content by its size, so that has to be there before anything is read.
        from.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        from.layout(0, 0, w, h);
        Sky now = read(from, dp);
        String shape = now == null ? "no temperature in it" : "temperature" + (now.words == null ? "" : ", line") + (now.picture == null ? "" : ", picture");
        if (!shape.equals(told)) {
            told = shape;
            log.say("At a Glance: Samsung Weather, " + shape + "; it has " + outline(from, dp));
        }
        // While it loads it shows dashes. What it said before is still better.
        if (now == null || now.same(sky)) return;
        sky = now;
        changed.run();
    }

    // ---- reading

    private static final class Piece {
        final View view;
        final Rect at;

        Piece(View view, Rect at) {
            this.view = view;
            this.at = at;
        }
    }

    private static void pieces(View view, int x, int y, List<Piece> out) {
        if (view.getVisibility() != View.VISIBLE || view.getAlpha() == 0) return;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View each = group.getChildAt(i);
                pieces(each, x + each.getLeft() - group.getScrollX() + Math.round(each.getTranslationX()), y + each.getTop() - group.getScrollY() + Math.round(each.getTranslationY()), out);
            }
        } else if (view.getWidth() > 0 && view.getHeight() > 0) {
            out.add(new Piece(view, new Rect(x, y, x + view.getWidth(), y + view.getHeight())));
        }
    }

    private static String words(Piece piece) { return ((TextView) piece.view).getText().toString().trim(); }

    static Sky read(View root, float dp) {
        List<Piece> all = new ArrayList<>();
        pieces(root, 0, 0, all);
        Piece degrees = null, line = null, picture = null;
        for (Piece piece : all) {
            // The clock, and the date when it's a clock too.
            if (!(piece.view instanceof TextView) || piece.view instanceof TextClock) continue;
            if (words(piece).matches("[-−–]?\\s?\\d{1,3}\\s*°\\s*[CF]?") && (degrees == null || size(piece) > size(degrees))) degrees = piece;
        }
        if (degrees == null) return null;
        for (Piece piece : all) {
            if (piece.view instanceof TextView) {
                // The place is right under the temperature. The line is what's lowest on the same side.
                if (piece.view instanceof TextClock || piece == degrees || Google.usual(words(piece)) || words(piece).contains("°") || words(piece).matches("\\d{1,2}[:.]\\d{2}.*")) continue;
                if (piece.at.top > root.getHeight() * 0.58f && (line == null || piece.at.top > line.at.top)) line = piece;
            } else if (piece.view instanceof ImageView && ((ImageView) piece.view).getDrawable() != null) {
                // Not the background, and not the little pin next to the place.
                float w = piece.at.width() / dp, h = piece.at.height() / dp;
                if (w < 24 || h < 24 || w > 130 || h > 130 || w > h * 1.6f || h > w * 1.6f) continue;
                if (picture == null || piece.at.width() * piece.at.height() > picture.at.width() * picture.at.height()) picture = piece;
            }
        }
        String said = line == null ? null : words(line).replace('\n', ' ');
        return new Sky(words(degrees).replaceAll("\\s", ""), TextUtils.isEmpty(said) ? null : said, picture == null ? null : cut(picture.view));
    }

    private static float size(Piece piece) { return ((TextView) piece.view).getTextSize(); }

    /** The picture without the empty edge around it. */
    private static Bitmap cut(View view) {
        Bitmap whole = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(whole));
        int w = whole.getWidth(), h = whole.getHeight(), left = w, top = h, right = 0, bottom = 0;
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            whole.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                if (row[x] >>> 24 < 0x18) continue;
                left = Math.min(left, x);
                right = Math.max(right, x + 1);
                top = Math.min(top, y);
                bottom = y + 1;
            }
        }
        if (right - left < 8 || bottom - top < 8) return null;
        int side = Math.max(right - left, bottom - top);
        Bitmap out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        new Canvas(out).drawBitmap(whole, (side - left - right) / 2f, (side - top - bottom) / 2f, null);
        return out;
    }

    /** One for every place it's shown in. They count as the same as long as the picture is. */
    Drawable picture() { return sky == null || sky.picture == null ? null : new Picture(context.getResources(), sky.picture); }

    private static final class Picture extends BitmapDrawable {
        Picture(Resources res, Bitmap bitmap) {
            super(res, bitmap);
            setFilterBitmap(true);
        }

        @Override public boolean equals(Object other) { return other instanceof Picture && ((Picture) other).getBitmap() == getBitmap(); }

        @Override public int hashCode() { return System.identityHashCode(getBitmap()); }
    }

    /** Where things are in it, for the log. The words themselves can say where someone lives, so only their length. */
    private static String outline(View root, float dp) {
        List<Piece> all = new ArrayList<>();
        pieces(root, 0, 0, all);
        StringBuilder out = new StringBuilder();
        for (Piece piece : all) {
            if (out.length() > 500) break;
            out.append(out.length() == 0 ? "" : ", ").append(piece.view instanceof TextClock ? "clock" : piece.view instanceof TextView ? "text of " + ((TextView) piece.view).length() : piece.view instanceof ImageView ? "image" : piece.view.getClass().getSimpleName())
                    .append(" at ").append(Math.round(piece.at.left / dp)).append(',').append(Math.round(piece.at.top / dp)).append(' ').append(Math.round(piece.at.width() / dp)).append('x').append(Math.round(piece.at.height() / dp));
        }
        return out.toString();
    }

    // ---- opening it

    /** Its icon in the app drawer can be switched off, and then only the widget still knows the way. */
    boolean open(Feed.Opener opener) {
        Intent app = context.getPackageManager().getLaunchIntentForPackage(APP);
        if (app != null && opener.open(app)) return true;
        if (view != null && tap(view)) return true;
        return opener.open(new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(APP, APP + ".app.SunnyDayMainActivity")));
    }

    private static boolean tap(View view) {
        if (view.hasOnClickListeners() && view.performClick()) return true;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) if (tap(((ViewGroup) view).getChildAt(i))) return true;
        return false;
    }
}
