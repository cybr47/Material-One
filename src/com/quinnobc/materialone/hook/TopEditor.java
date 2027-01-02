package com.quinnobc.materialone.hook;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.core.TopPlan;
import com.quinnobc.materialone.draw.TileEditor;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * "Edit top quick settings". One UI's page for it wants exactly six tiles and knows no sizes, so {@link TileEditor} takes its place on the same page. One UI
 * still opens and closes it, finds the tiles there are, and keeps the list.
 */
final class TopEditor {
    private static final String EDIT = "com.android.systemui.qs.customize.";

    private static boolean told;

    private TopEditor() {}

    static final TileEditor.Look LOOK = new TileEditor.Look() {
        private Resources res() { return PanelHooks.resources(); }

        private boolean night() { return !ShadeHooks.paper(res()); }

        @Override public int on() { return TopTiles.COLORS.on() | 0xFF000000; }

        @Override public int onInk() { return TopTiles.COLORS.onInk(); }

        /** Solid, because tiles are dragged over others here. */
        @Override public int off() { return Palette.over(TopTiles.COLORS.off(), sheet()); }

        @Override public int offInk() { return TopTiles.COLORS.offInk(); }

        @Override public int box() { return Palette.over(TopTiles.COLORS.box(), sheet()); }

        @Override public int unavailable() { return TopTiles.COLORS.unavailable(); }

        @Override public int sheet() { return Overrides.sheet(res(), night()) | 0xFF000000; }

        @Override public int text() { return Palette.color(res(), Role.ON_SURFACE, night()); }

        @Override public int faint() { return Palette.color(res(), Role.ON_SURFACE_VARIANT, night()); }
    };

    private static final class Open {
        TileEditor editor;
        Object host, pager;
        List<String> had;
    }

    private static void cover(ViewGroup page, TileEditor editor) {
        for (int i = 0; i < page.getChildCount(); i++) page.getChildAt(i).setVisibility(View.GONE);
        page.addView(editor, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private static final String OPEN = "materialone_editor";
    private static java.lang.ref.WeakReference<Open> open = new java.lang.ref.WeakReference<>(null);

    static void hook(ClassLoader loader) {
        Entry.guard("tile editor", () -> {
            Class<?> owner = XposedHelpers.findClass(EDIT + "viewcontroller.QSTileCustomizerController", loader), base = XposedHelpers.findClass(EDIT + "viewcontroller.ViewControllerBase", loader);
            Class<?> adapter = XposedHelpers.findClass(EDIT + "SecQSCustomizerTileAdapter", loader), info = XposedHelpers.findClass(EDIT + "SecTileQueryHelper$TileInfo", loader);
            Class<?> pager = XposedHelpers.findClass(EDIT + "CustomizerTileViewPager", loader), icon = XposedHelpers.findClass("com.android.systemui.plugins.qs.QSTile$Icon", loader);
            Field view = XposedHelpers.findField(base, "view"), tiles = XposedHelpers.findField(owner, "mTileAdapter"), rest = XposedHelpers.findField(owner, "mAvailableTileLayout"), shown = XposedHelpers.findField(base, "isShown");
            Field active = XposedHelpers.findField(adapter, "mActiveTiles"), others = XposedHelpers.findField(adapter, "mAvailableTiles"), host = XposedHelpers.findField(adapter, "mHost"), specs = XposedHelpers.findField(adapter, "mCurrentSpecs");
            Field spec = XposedHelpers.findField(info, "spec"), state = XposedHelpers.findField(info, "state");
            Field whenDone = XposedHelpers.findField(base, "doneCallback"), callback = XposedHelpers.findField(owner, "mDoneCallBack");
            Class<?> prefs = XposedHelpers.findClass("com.android.systemui.Prefs", loader);
            java.lang.reflect.Method keep = Calls.find(prefs, "putBoolean", Context.class, String.class, boolean.class), close = Calls.find(owner, "close"), drawable = Calls.find(icon, "getDrawable", Context.class);

            class Reader {
                List<TileEditor.Item> items(Context context, Object list) throws ReflectiveOperationException {
                    List<TileEditor.Item> out = new ArrayList<>();
                    if (list instanceof List) for (Object each : (List<?>) list) {
                        Object now = state.get(each), picture = null;
                        String name = (String) spec.get(each);
                        if (now == null || name == null) continue;
                        Object supplier = XposedHelpers.getObjectField(now, "iconSupplier");
                        if (supplier instanceof Supplier) picture = ((Supplier<?>) supplier).get();
                        if (picture == null) picture = XposedHelpers.getObjectField(now, "icon");
                        out.add(new TileEditor.Item(name, (CharSequence) XposedHelpers.getObjectField(now, "label"), picture == null ? null : (Drawable) drawable.invoke(picture, context), !name.startsWith("custom(")));
                    }
                    return out;
                }
            }
            Reader reader = new Reader();

            de.robv.android.xposed.XposedBridge.hookAllConstructors(owner, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("tile editor", () -> {
                        Object controller = param.thisObject, all = tiles.get(controller);
                        ViewGroup page = (ViewGroup) view.get(controller);
                        if (page == null || all == null) return;
                        Context context = page.getContext();
                        Open now = new Open();
                        now.host = host.get(all);
                        now.pager = rest.get(controller);
                        now.had = new ArrayList<>((List<String>) specs.get(all));
                        List<TileEditor.Item> on = reader.items(context, active.get(all));
                        List<String> names = new ArrayList<>(), usual = new ArrayList<>();
                        for (TileEditor.Item each : on) names.add(each.spec);
                        Set<String> wide = TopTiles.chosen(context);
                        if (wide == null) {
                            wide = TopPlan.usual(names);
                            List<TileEditor.Item> sorted = new ArrayList<>();
                            for (String each : TopPlan.usualOrder(names, wide)) sorted.add(on.get(names.indexOf(each)));
                            on = sorted;
                        }
                        Object first = XposedHelpers.callMethod(now.host, "getDefaultTileList");
                        if (first instanceof List) for (Object each : (List<?>) first) if (usual.size() < 6) usual.add((String) each);
                        boolean inner = TopPlan.inner(context.getResources().getConfiguration());
                        now.editor = new TileEditor(context, LOOK, inner ? 28 : 0, () -> Entry.guard("tile editor", () -> {
                            whenDone.set(controller, callback.get(controller));
                            close.invoke(controller);
                        }));
                        now.editor.now(on, wide, usual);
                        now.editor.rest(reader.items(context, others.get(all)));
                        cover(page, now.editor);
                        XposedHelpers.setAdditionalInstanceField(controller, OPEN, now);
                        XposedHelpers.setAdditionalInstanceField(page, OPEN, now);
                        open = new java.lang.ref.WeakReference<>(now);
                        if (!told) Entry.log("tile editor: " + on.size() + " tiles, " + (others.get(all) == null ? "the others come later" : ((List<?>) others.get(all)).size() + " others"));
                        told = true;
                    });
                }
            });
            // The others arrive when One UI has asked every one of them for its name.
            Calls.hook(pager, "addTiles", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("tile editor", () -> {
                        Open now = open.get();
                        if (now != null && now.pager == param.thisObject) now.editor.rest(reader.items(now.editor.getContext(), param.args[0]));
                    });
                }
            });
            // Turned on its side, the page throws out everything on it and starts again.
            Calls.hook(XposedHelpers.findClass(EDIT + "view.QSTileCustomizerBase", loader), "onConfigurationChanged", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("tile editor", () -> {
                        Object made = XposedHelpers.getAdditionalInstanceField(param.thisObject, OPEN);
                        if (made instanceof Open && ((Open) made).editor.getParent() == null) cover((ViewGroup) param.thisObject, ((Open) made).editor);
                    });
                }
            });
            // As on a Pixel, what has been changed stays changed, however the page is left.
            Calls.hook(owner, "close", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("saving the tiles", () -> {
                        Object made = XposedHelpers.getAdditionalInstanceField(param.thisObject, OPEN);
                        if (!(made instanceof Open) || !shown.getBoolean(param.thisObject)) return;
                        ((Open) made).editor.animate().alpha(0).setDuration(150).start();
                        if (!((Open) made).editor.changed()) return;
                        Open now = (Open) made;
                        Context context = now.editor.getContext();
                        List<String> order = now.editor.order();
                        TopPlan.choose(context.getContentResolver(), now.editor.wide());
                        TopTiles.forget();
                        keep.invoke(null, context, "QQsHasEditedQuickTileList", true);
                        if (!order.equals(now.had)) XposedHelpers.callMethod(now.host, "changeTilesByUser", now.had, order);
                        TopTiles.refresh();
                        Entry.log("tiles changed: " + order.size() + ", " + now.editor.wide().size() + " wide");
                    });
                }
            });
            // One UI's Done button counts to six, and its Reset asks a question first. Neither can be seen, but the page's own save would write its old list back.
            Calls.hook(owner, "save", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (XposedHelpers.getAdditionalInstanceField(param.thisObject, OPEN) != null) param.setResult(null);
                }
            });
        });
    }
}
