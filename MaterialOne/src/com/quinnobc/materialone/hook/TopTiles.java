package com.quinnobc.materialone.hook;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.core.TopPlan;
import com.quinnobc.materialone.draw.TopTile;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Two rows of Pixel tiles above the notifications, in place of One UI's one row of six circles.
 *
 * They're still One UI's: its views get the taps, know the state and hold the icon. Only where they go and what's drawn behind the icon is different. The full
 * panel, which has its own tiles, is PanelHooks.
 */
final class TopTiles {
    private static final String QS = "com.android.systemui.qs.";

    /** A setting. */
    static boolean on = true;

    private static boolean told;
    /** Edited, or the setting was read before the phone was unlocked. */
    private static Set<String> wide;
    private static boolean read;

    private TopTiles() {}

    static final TopTile.Colors COLORS = new TopTile.Colors() {
        private Resources res() { return PanelHooks.resources(); }

        @Override public int on() { return PanelHooks.on(res()); }

        @Override public int onInk() { return PanelHooks.onInk(res()); }

        @Override public int off() { return PanelHooks.off(res()); }

        @Override public int offInk() { return PanelHooks.offInk(res()); }

        @Override public int box() { return Overrides.exact ? Palette.mix(res(), Palette.LAYER_2, !ShadeHooks.paper(res())) : Palette.alpha(offInk(), 0.1f); }

        @Override public int unavailable() { return Overrides.exact ? Palette.alpha(Palette.color(res(), Role.SURFACE, !ShadeHooks.paper(res())), 0.18f) : off(); }
    };

    static boolean splits(String spec) { return PanelHooks.SPLIT.contains(spec); }

    /** After they've been edited. */
    static void forget() { read = false; }

    private static java.lang.ref.WeakReference<View> shown = new java.lang.ref.WeakReference<>(null);

    /** Measures them again. */
    static void refresh() {
        View view = shown.get();
        if (view != null) view.post(view::requestLayout);
    }

    static Set<String> chosen(Context context) {
        if (!read) wide = TopPlan.chosen(context.getContentResolver());
        read = true;
        return wide;
    }

    static void hook(ClassLoader loader) {
        if (!on) return;
        TopEditor.hook(loader);
        Entry.guard("top tiles", () -> {
            Class<?> layout = XposedHelpers.findClass(QS + "SecHeaderTileLayout", loader), tile = XposedHelpers.findClass(QS + "tileimpl.NoLabelTileView", loader), common = XposedHelpers.findClass(QS + "tileimpl.SecQSCommonTileView", loader);
            Class<?> record = XposedHelpers.findClass(QS + "SecQSPanelControllerBase$TileRecord", loader);
            Parts parts = new Parts(layout, tile, common, record);
            Calls.hook(tile, "init", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guardOnce("top tiles", () -> parts.prepare((ViewGroup) param.thisObject, param.args[0])); }
            });
            Calls.hook(common, "handleStateChanged", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guardOnce("top tiles", () -> parts.update(param.thisObject, param.args[0])); }
            });
            Calls.hook(layout, "onMeasure", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("top tiles", () -> { if (parts.measure((ViewGroup) param.thisObject, (Integer) param.args[0])) param.setResult(null); });
                }
            });
            Calls.hook(layout, "onLayout", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("top tiles", () -> { if (parts.layout((ViewGroup) param.thisObject, (Integer) param.args[3] - (Integer) param.args[1])) param.setResult(null); });
                }
            });
        });
    }

    /** Where everything is in One UI's classes. */
    private static final class Parts {
        private final Field records, tile, view, side, columns, common, frame, icon, background, parent;
        private final java.lang.reflect.Method measured;
        private final Class<?> tileView;

        Parts(Class<?> layout, Class<?> tileView, Class<?> commonView, Class<?> record) throws ReflectiveOperationException {
            this.tileView = tileView;
            records = XposedHelpers.findField(layout, "mRecords");
            side = XposedHelpers.findField(layout, "mSidePadding");
            columns = XposedHelpers.findField(layout, "mColumns");
            tile = XposedHelpers.findField(record, "tile");
            view = XposedHelpers.findField(record, "tileView");
            common = XposedHelpers.findField(tileView, "commonTileView");
            frame = XposedHelpers.findField(tileView, "iconFrame");
            icon = XposedHelpers.findField(tileView, "iconView");
            background = XposedHelpers.findField(commonView, "tileBg");
            parent = XposedHelpers.findField(commonView, "parentView");
            measured = View.class.getDeclaredMethod("setMeasuredDimension", int.class, int.class);
            measured.setAccessible(true);
        }

        /** One UI has just told this tile's view what it's for. */
        void prepare(ViewGroup view, Object tile) throws ReflectiveOperationException {
            Resources res = view.getResources();
            view.setBackground(new TopTile(res.getDisplayMetrics().density, res.getConfiguration().fontScale, PanelHooks.byState, COLORS));
            ((View) frame.get(view)).setBackground(null);
            ((View) background.get(common.get(view))).setVisibility(View.GONE);
            ((View) icon.get(view)).setBackground(null);

            // The icon and the words of some do different things, as in the full panel.
            Object listeners = XposedHelpers.callMethod(view, "getListenerInfo");
            View.OnClickListener click = (View.OnClickListener) XposedHelpers.getObjectField(listeners, "mOnClickListener");
            View.OnTouchListener touch = (View.OnTouchListener) XposedHelpers.getObjectField(listeners, "mOnTouchListener");
            if (click == null) return;
            Object expandable = XposedHelpers.getObjectField(click, "$expandable");
            float[] at = {-1};
            view.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) at[0] = v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? v.getWidth() - event.getX() : event.getX();
                return touch != null && touch.onTouch(v, event);
            });
            view.setOnClickListener(v -> {
                float x = at[0];
                at[0] = -1;
                boolean words = v.getBackground() instanceof TopTile && ((TopTile) v.getBackground()).split() && x > (TopTile.INSET + TopTile.BOX + 3) * v.getResources().getDisplayMetrics().density;
                if (words) Entry.guardOnce("a tile's page", () -> { if (XposedHelpers.getBooleanField(v, "allowClick")) XposedHelpers.callMethod(tile, "secondaryClick", expandable); });
                else click.onClick(v);
            });
            if (!told) Entry.log("top tiles: Pixel's, " + TopPlan.rows(res.getConfiguration()) + " rows of " + TopPlan.columns(res.getConfiguration()));
            told = true;
        }

        void update(Object commonView, Object state) throws ReflectiveOperationException {
            View view = (View) parent.get(commonView);
            if (!tileView.isInstance(view) || !(view.getBackground() instanceof TopTile)) return;
            ((TopTile) view.getBackground()).set(XposedHelpers.getIntField(state, "state"), (CharSequence) XposedHelpers.getObjectField(state, "label"), (CharSequence) XposedHelpers.getObjectField(state, "secondaryLabel"));
        }

        private static final class Plan {
            int[] places;
            boolean[] wide;
            float cell;
            int columns, rows, side;
            final List<View> views = new ArrayList<>();
        }

        private static final String PLAN = "materialone_plan";

        boolean measure(ViewGroup layout, int widthSpec) throws ReflectiveOperationException {
            List<?> all = (List<?>) records.get(layout);
            if (all.isEmpty()) return false;
            if (shown.get() != layout) shown = new java.lang.ref.WeakReference<>(layout);
            Context context = layout.getContext();
            Configuration now = context.getResources().getConfiguration();
            float dp = context.getResources().getDisplayMetrics().density;
            Plan plan = new Plan();
            plan.columns = TopPlan.columns(now);
            List<String> specs = new ArrayList<>();
            for (Object each : all) specs.add(spec(tile.get(each)));
            Set<String> wide = chosen(context);
            List<String> order = specs;
            if (wide == null) order = TopPlan.usualOrder(specs, wide = TopPlan.usual(specs));
            plan.wide = new boolean[all.size()];
            for (int i = 0; i < order.size(); i++) {
                String spec = order.get(i);
                plan.wide[i] = wide.contains(spec);
                plan.views.add((View) view.get(all.get(specs.indexOf(spec))));
            }
            plan.places = TopPlan.places(plan.wide, plan.columns, TopPlan.rows(now));
            plan.rows = TopPlan.rows(plan.places, plan.columns);
            int width = View.MeasureSpec.getSize(widthSpec);
            plan.side = Math.max(0, side.getInt(layout));
            plan.cell = (width - 2 * plan.side - (plan.columns - 1) * TopTile.GAP * dp) / plan.columns;
            int shown = 0;
            for (int i = 0; i < plan.places.length; i++) {
                View each = plan.views.get(i);
                int seen = plan.places[i] < 0 ? View.GONE : View.VISIBLE;
                if (each.getVisibility() != seen) each.setVisibility(seen);
                if (seen == View.GONE) continue;
                shown++;
                float w = plan.wide[i] ? 2 * plan.cell + TopTile.GAP * dp : plan.cell;
                if (each.getBackground() instanceof TopTile) ((TopTile) each.getBackground()).size(plan.wide[i], splits(order.get(i)));
                View icon = (View) frame.get(each);
                LinearLayout.LayoutParams size = icon.getLayoutParams() instanceof LinearLayout.LayoutParams ? (LinearLayout.LayoutParams) icon.getLayoutParams() : null;
                int gravity = plan.wide[i] ? android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL : android.view.Gravity.CENTER;
                ((LinearLayout) each).setGravity(gravity);
                int before = plan.wide[i] && size != null ? Math.round(TopTile.icon(true, 0) * dp - size.width / 2f) : 0;
                if (each.getPaddingStart() != before) each.setPaddingRelative(before, 0, 0, 0);
                each.measure(View.MeasureSpec.makeMeasureSpec(Math.round(w), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Math.round(TopTile.TALL * dp), View.MeasureSpec.EXACTLY));
            }
            columns.setInt(layout, shown);
            XposedHelpers.setAdditionalInstanceField(layout, PLAN, plan);

            int tall = Math.round((plan.rows * (TopTile.TALL + TopTile.GAP) - TopTile.GAP) * dp), had = layout.getMeasuredHeight();
            int below = Ids.of(context.getResources(), "dimen", "quick_qs_common_bottom_margin", ShadeHooks.SYSTEMUI);
            if (below != 0 && layout.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams place = (LinearLayout.LayoutParams) layout.getLayoutParams();
                int margin = context.getResources().getDimensionPixelSize(below);
                if (place.bottomMargin != margin) {
                    place.bottomMargin = margin;
                    layout.setLayoutParams(place);
                }
            }
            measured.invoke(layout, width, tall);
            // The panel around it has already decided on its own height, from the one this had before.
            if (had != tall) layout.post(() -> {
                for (android.view.ViewParent up = layout.getParent(); up instanceof View; up = up.getParent()) ((View) up).requestLayout();
                layout.requestLayout();
            });
            return true;
        }

        boolean layout(ViewGroup layout, int width) throws ReflectiveOperationException {
            Object made = XposedHelpers.getAdditionalInstanceField(layout, PLAN);
            if (!(made instanceof Plan) || ((List<?>) records.get(layout)).size() != ((Plan) made).places.length) return false;
            Plan plan = (Plan) made;
            layout.setClipBounds(new Rect(0, 0, width, 10000));
            float dp = layout.getResources().getDisplayMetrics().density, gap = TopTile.GAP * dp;
            boolean mirror = layout.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            View before = layout;
            for (int i = 0; i < plan.places.length; i++) {
                if (plan.places[i] < 0) continue;
                View each = plan.views.get(i);
                int w = each.getMeasuredWidth(), x = plan.side + Math.round(plan.places[i] % plan.columns * (plan.cell + gap)), y = Math.round(plan.places[i] / plan.columns * (TopTile.TALL + TopTile.GAP) * dp);
                if (mirror) x = width - x - w;
                each.layout(x, y, x + w, y + each.getMeasuredHeight());
                before = (View) XposedHelpers.callMethod(each, "updateAccessibilityOrder", before);
            }
            return true;
        }

        private static String spec(Object tile) {
            Object spec = tile == null ? null : XposedHelpers.callMethod(tile, "getTileSpec");
            return spec == null ? "" : spec.toString();
        }
    }
}
