package com.quinnobc.materialone.hook;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.media.session.MediaSession;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.quinnobc.materialone.draw.Player;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Puts {@link Player} where One UI has its own two: in the notification above the others, made of views, and in the full panel, made in Compose.
 *
 * One UI still finds out what's playing, by itself, and fills its own player with it. This reads the same data. Its own parts stay where they are, but are
 * moved out of the way, or left out where that's all it takes. Taps and long presses on the card are still One UI's.
 */
final class PlayerHooks {
    private static final String MEDIA = "com.android.systemui.media.", QS = "com.android.systemui.samsung.quicksetting.", PARTS = QS + "ui.media.components.";

    /** A setting. */
    static boolean on = true;
    /** Whether songs come in here. */
    static boolean hooked;
    /** Now Bar's card has the same size as the one in the shade, but isn't ours. */
    private static boolean bar;
    private static boolean told, toldPanel;

    private PlayerHooks() {}

    static void hook(ClassLoader loader) {
        if (!on) return;
        Entry.guard("Pixel player", () -> {
            Reader reader = new Reader(loader);
            Entry.guard("Pixel player in the shade", () -> {
                shade(loader, reader);
                hooked = true;
            });
            Entry.guard("Pixel player in quick settings", () -> panel(loader, reader));
        });
    }

    // ---- what One UI knows about a song

    static final class Reader {
        private final Field song, artist, appIcon, artwork, semantic, actions, device, token, explicit, user, location, stopped, tap;
        private final Field play, next, back, first, second, icon, run, name, kind, deviceName, deviceIcon;
        private final Class<?> convert, starter;
        private final Map<Object, Drawable> icons = new WeakHashMap<>();

        Reader(ClassLoader loader) {
            String model = MEDIA + "controls.shared.model.";
            Class<?> data = XposedHelpers.findClass(model + "MediaData", loader), buttons = XposedHelpers.findClass(model + "MediaButton", loader);
            Class<?> action = XposedHelpers.findClass(model + "MediaAction", loader), output = XposedHelpers.findClass(model + "MediaDeviceData", loader);
            song = XposedHelpers.findField(data, "song");
            artist = XposedHelpers.findField(data, "artist");
            appIcon = XposedHelpers.findField(data, "appIcon");
            artwork = XposedHelpers.findField(data, "artwork");
            semantic = XposedHelpers.findField(data, "semanticActions");
            actions = XposedHelpers.findField(data, "actions");
            device = XposedHelpers.findField(data, "device");
            token = XposedHelpers.findField(data, "token");
            explicit = XposedHelpers.findField(data, "isExplicit");
            user = XposedHelpers.findField(data, "userId");
            location = XposedHelpers.findField(data, "playbackLocation");
            stopped = XposedHelpers.findField(data, "resumeProgress");
            tap = XposedHelpers.findField(data, "clickIntent");
            play = XposedHelpers.findField(buttons, "playOrPause");
            next = XposedHelpers.findField(buttons, "nextOrCustom");
            back = XposedHelpers.findField(buttons, "prevOrCustom");
            first = XposedHelpers.findField(buttons, "custom0");
            second = XposedHelpers.findField(buttons, "custom1");
            icon = XposedHelpers.findField(action, "icon");
            run = XposedHelpers.findField(action, "action");
            name = XposedHelpers.findField(action, "contentDescription");
            kind = XposedHelpers.findField(action, "playBackStateAction");
            deviceName = XposedHelpers.findField(output, "name");
            deviceIcon = XposedHelpers.findField(output, "icon");
            convert = XposedHelpers.findClass(MEDIA + "controls.domain.pipeline.MediaActionsKt", loader);
            starter = XposedHelpers.findClass("com.android.systemui.plugins.ActivityStarter", loader);
        }

        /** @param open shows where the sound can go, or null */
        Player.Song read(Context context, Object data, Object starts, Runnable open) throws ReflectiveOperationException {
            Player.Song out = new Player.Song();
            out.title = (CharSequence) song.get(data);
            out.artist = (CharSequence) artist.get(data);
            out.explicit = explicit.getBoolean(data);
            out.art = (Icon) artwork.get(data);
            out.token = (MediaSession.Token) token.get(data);
            Double at = (Double) stopped.get(data);
            if (at != null) out.stopped = at.floatValue();
            Object goes = tap.get(data);
            if (goes != null && starts != null) out.open = () -> Entry.guardOnce("opening the player's app", () -> XposedHelpers.callMethod(starts, "postStartActivityDismissingKeyguard", goes));
            Icon sign = (Icon) appIcon.get(data);
            if (sign != null) {
                Drawable drawable = icons.get(sign);
                if (drawable == null) {
                    drawable = (Drawable) XposedHelpers.callMethod(sign, "loadDrawableAsUser", context, user.getInt(data));
                    if (drawable != null) icons.put(sign, drawable = drawable.mutate());
                }
                out.app = drawable;
                out.appPlain = drawable != null && plain(context, drawable);
            }
            if (out.app == null) {
                out.app = com.quinnobc.materialone.draw.Symbol.of(context, "music_note");
                out.appPlain = true;
            }
            Object to = device.get(data);
            // 2 is for a player on another device, which has no speakers to pick here.
            if (open != null && location.getInt(data) != 2) {
                out.output = open;
                out.device = to == null ? null : (CharSequence) deviceName.get(to);
                out.deviceIcon = to == null ? null : (Drawable) deviceIcon.get(to);
                if (TextUtils.isEmpty(out.device)) out.device = here(context.getResources());
            }
            Object buttons = semantic.get(data);
            List<Player.Action> more = new ArrayList<>();
            if (buttons != null) {
                out.play = action(play.get(buttons));
                out.back = action(back.get(buttons));
                out.forward = action(next.get(buttons));
                for (Field each : new Field[]{first, second}) {
                    Player.Action extra = action(each.get(buttons));
                    if (extra != null) more.add(extra);
                }
            } else {
                // Players that only have a notification: its buttons, whatever they are.
                Object list = actions.get(data);
                if (list instanceof List && starts != null) {
                    List<?> made = (List<?>) Calls.find(convert, "getNotificationActions", List.class, starter).invoke(null, list, starts);
                    for (Object each : made) {
                        Player.Action extra = action(each);
                        if (extra != null && more.size() < 5) more.add(extra);
                    }
                }
            }
            out.more = more.isEmpty() ? Collections.emptyList() : more;
            return out;
        }

        private Player.Action action(Object from) throws ReflectiveOperationException {
            if (from == null || icon.get(from) == null) return null;
            return new Player.Action((Drawable) icon.get(from), (CharSequence) name.get(from), (Runnable) run.get(from), kind.getLong(from));
        }

        /** "This phone", in the phone's language. */
        private static String here(Resources res) {
            int id = Ids.of(res, "string", "media_transfer_this_device_name", ShadeHooks.SYSTEMUI);
            return id != 0 ? res.getString(id) : "";
        }

        /** Whether an icon has one color, so another one can take its place. */
        private static boolean plain(Context context, Drawable drawable) {
            Class<?> util = XposedHelpers.findClass("com.android.internal.util.ContrastColorUtil", null);
            return (Boolean) XposedHelpers.callMethod(XposedHelpers.callStaticMethod(util, "getInstance", context), "isGrayscaleIcon", drawable);
        }
    }

    // ---- the one among the notifications

    private static void shade(ClassLoader loader, Reader reader) throws NoSuchMethodException {
        Class<?> owner = XposedHelpers.findClass(MEDIA + "SecMediaControlPanel", loader), holder = XposedHelpers.findClass(MEDIA + "SecPlayerViewHolder", loader);
        Field type = XposedHelpers.findField(owner, "mType"), views = XposedHelpers.findField(owner, "mViewHolder"), starts = XposedHelpers.findField(owner, "mActivityStarter"), where = XposedHelpers.findField(owner, "mContext");
        Field body = XposedHelpers.findField(holder, "player"), header = XposedHelpers.findField(holder, "header"), open = XposedHelpers.findField(holder, "mediaOutputIcon");
        Calls.hook(owner, "bind", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("Pixel player in the shade", () -> {
                    Object data = param.args[0], all = views.get(param.thisObject);
                    if (data == null || all == null || !inShade(type.get(param.thisObject))) return;
                    LinearLayout inside = (LinearLayout) body.get(all);
                    if (inside == null) return;
                    Player player = inside.getChildCount() > 0 && inside.getChildAt(0) instanceof Player ? (Player) inside.getChildAt(0) : null;
                    if (player == null) {
                        // First of all in there, and as tall as all of it: the others end up below the card's edge. When One UI hides them for the buttons after a
                        // long press, this goes, too.
                        player = new Player((Context) where.get(param.thisObject));
                        inside.addView(player, 0, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    }
                    LinearLayout.LayoutParams place = (LinearLayout.LayoutParams) player.getLayoutParams();
                    if (place.topMargin != -inside.getPaddingTop()) {
                        place.topMargin = -inside.getPaddingTop();
                        player.setLayoutParams(place);
                    }
                    View top = (View) header.get(all), output = (View) open.get(all);
                    // No size, so no finger ever finds what's in it.
                    if (top != null) top.setScaleX(0);
                    Player.Song song = reader.read(player.getContext(), data, starts.get(param.thisObject), output == null ? null : output::callOnClick);
                    player.show(song);
                    InnerShade.Music.bound(param.thisObject, song);
                    if (!told) Entry.log("Pixel player in the shade");
                    told = true;
                });
            }
        });

        // As tall as Google's.
        Class<?> now = XposedHelpers.findClass("com.android.systemui.statusbar.phone.ongoingactivity.OngoingActivityController", loader);
        Calls.hook(now, "reinflateMediaFrame", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) { bar = true; }

            @Override protected void afterHookedMethod(MethodHookParam param) { bar = false; }
        });
        String sizes = "com.android.systemui.qs.panelresource.SecQSPanelResource";
        for (String picker : new String[]{"NormalPicker", "WalletPicker"}) {
            Calls.hook(XposedHelpers.findClass(sizes + picker, loader), "getMediaPlayerExpandHeight", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (!bar) param.setResult(Math.round(Player.TALL * ((Context) param.args[0]).getResources().getDisplayMetrics().density));
                }
            });
        }
    }

    static boolean inShade(Object type) { return type instanceof Enum && ((Enum<?>) type).name().equals("ENR"); }

    // ---- the one in the full panel

    /** One card in the panel. Its parts are composed one after the other, and the view is only made at the end. */
    private static final class Slot {
        WeakReference<Player> player = new WeakReference<>(null);
        Object data, starts;
        Runnable open;
        boolean asks, editing;
    }

    private static void panel(ClassLoader loader, Reader reader) throws ReflectiveOperationException {
        Class<?> model = XposedHelpers.findClass(QS + "ui.media.QSMediaSeekBarViewModel", loader), composer = XposedHelpers.findClass("androidx.compose.runtime.Composer", loader);
        Class<?> one = XposedHelpers.findClass("kotlin.jvm.functions.Function1", loader), modifier = XposedHelpers.findClass("androidx.compose.ui.Modifier", loader);
        Method host = Calls.find(XposedHelpers.findClass("androidx.compose.ui.viewinterop.AndroidView_androidKt", loader), "AndroidView", one, modifier, one, composer, int.class, int.class);
        Method fill = Calls.find(XposedHelpers.findClass("androidx.compose.foundation.layout.SizeKt", loader), "fillMaxSize$default", modifier, float.class, int.class, Object.class);
        Field plain = XposedHelpers.findField(modifier, "Companion");
        Class<?> scenes = XposedHelpers.findClass(QS + "ui.common.configure.SecQSSceneKeys", loader);
        Map<Object, Slot> slots = new WeakHashMap<>();
        Object[] whole = new Object[1];

        // Looked up before anything is changed: half a player is worse than One UI's. What's behind the hyphen differs per SystemUI.
        Map<String, Class<?>> parts = new java.util.HashMap<>();
        for (String part : new String[]{"MediaArtwork", "OneUI90MediaPlayerHeader", "OneUI90MediaActionButtons", "OneUI90MediaPlayerInfo", "OneUI90MediaSeekBar", "OneUI90MediaPlayerGuts"}) {
            Class<?> owner = XposedHelpers.findClass(PARTS + part + "Kt", loader);
            Calls.coded(owner, part);
            parts.put(part, owner);
        }
        // (what's playing, editing, corner, ..., composer, changed, default)
        Calls.hook(parts.get("MediaArtwork"), Calls.coded(parts.get("MediaArtwork"), "MediaArtwork"), new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("Pixel player in quick settings", () -> {
                    if (param.args[0] == null) return;
                    Slot slot = slots.computeIfAbsent(param.args[0], key -> new Slot());
                    slot.editing = (Boolean) param.args[1];
                    if (whole[0] == null) whole[0] = fill.invoke(null, plain.get(null), 0f, 1, null);
                    Object make = function(loader, one, context -> {
                        Player player = new Player((Context) context);
                        slot.player = new WeakReference<>(player);
                        return player;
                    });
                    // A new one each time, so it runs each time.
                    Object update = function(loader, one, view -> {
                        slot.player = new WeakReference<>((Player) view);
                        Entry.guardOnce("Pixel player in quick settings", () -> fill(slot, reader));
                        return null;
                    });
                    for (int i = 0; i < param.args.length; i++) {
                        if (!composer.isInstance(param.args[i])) continue;
                        host.invoke(null, make, whole[0], update, param.args[i], 0, 0);
                        param.setResult(null);
                        return;
                    }
                });
            }
        });
        // (data, ..., open(what, where), where, ..., callback that knows the model, ...)
        Class<?> two = XposedHelpers.findClass("kotlin.jvm.functions.Function2", loader), scope = XposedHelpers.findClass("kotlinx.coroutines.CoroutineScope", loader), none = XposedHelpers.findClass("kotlin.jvm.functions.Function0", loader);
        Calls.hook(parts.get("OneUI90MediaPlayerHeader"), Calls.coded(parts.get("OneUI90MediaPlayerHeader"), "OneUI90MediaPlayerHeader"), new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("Pixel player's speakers", () -> {
                    Object go = null, in = null, key = null;
                    for (Object each : param.args) {
                        if (go == null && two.isInstance(each)) go = each;
                        else if (in == null && scope.isInstance(each)) in = each;
                        else if (key == null && none.isInstance(each)) key = PanelHooks.field(each, model);
                    }
                    Slot slot = key == null ? null : slots.computeIfAbsent(key, k -> new Slot());
                    if (slot == null) return;
                    Object show = go, there = in;
                    slot.open = show == null ? null : () -> Entry.guardOnce("speakers", () -> XposedHelpers.callMethod(show, "invoke", XposedHelpers.getStaticObjectField(scenes, "SecMediaOutputSceneKey"), there));
                    later(slot, reader);
                    param.setResult(null);
                });
            }
        });
        // (data, earbuds, starter, callback, callback that knows the model, ...)
        Class<?> starter = XposedHelpers.findClass("com.android.systemui.plugins.ActivityStarter", loader);
        Calls.hook(parts.get("OneUI90MediaActionButtons"), Calls.coded(parts.get("OneUI90MediaActionButtons"), "OneUI90MediaActionButtons"), new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("Pixel player's buttons", () -> {
                    Object key = null, starts = null;
                    for (Object each : param.args) {
                        if (key == null && two.isInstance(each)) key = PanelHooks.field(each, model);
                        else if (starts == null && starter.isInstance(each)) starts = each;
                    }
                    if (key == null) return;
                    Slot slot = slots.computeIfAbsent(key, k -> new Slot());
                    slot.data = param.args[0];
                    slot.starts = starts;
                    slot.asks = false;
                    later(slot, reader);
                    param.setResult(null);
                });
            }
        });
        XC_MethodHook gone = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) { param.setResult(null); }
        };
        Calls.hook(parts.get("OneUI90MediaPlayerInfo"), Calls.coded(parts.get("OneUI90MediaPlayerInfo"), "OneUI90MediaPlayerInfo"), gone);
        Calls.hook(parts.get("OneUI90MediaSeekBar"), Calls.coded(parts.get("OneUI90MediaSeekBar"), "OneUI90MediaSeekBar"), gone);
        // After a long press: whether to take the player away.
        Calls.hook(parts.get("OneUI90MediaPlayerGuts"), Calls.coded(parts.get("OneUI90MediaPlayerGuts"), "OneUI90MediaPlayerGuts"), new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("Pixel player after a long press", () -> {
                    for (Object each : param.args) {
                        Object key = none.isInstance(each) ? PanelHooks.field(each, model) : null;
                        Slot slot = key == null ? null : slots.get(key);
                        if (slot == null) continue;
                        slot.asks = true;
                        later(slot, reader);
                    }
                });
            }
        });
    }

    /** The parts come in while Compose is busy. The view gets it all once that's done. */
    private static void later(Slot slot, Reader reader) {
        Player player = slot.player.get();
        if (player != null) player.post(() -> Entry.guardOnce("Pixel player in quick settings", () -> fill(slot, reader)));
    }

    private static void fill(Slot slot, Reader reader) throws ReflectiveOperationException {
        Player player = slot.player.get();
        if (player == null) return;
        player.live(!slot.editing);
        player.aside(slot.asks);
        if (slot.data == null) return;
        player.show(reader.read(player.getContext(), slot.data, slot.starts, slot.open));
        if (!toldPanel) Entry.log("Pixel player in quick settings");
        toldPanel = true;
    }

    private interface Does { Object with(Object thing); }

    private static Object function(ClassLoader loader, Class<?> type, Does does) {
        return Proxy.newProxyInstance(loader, new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "invoke": {
                    Object out = does.with(args[0]);
                    return out != null ? out : unit(loader);
                }
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                default: return "Material One";
            }
        });
    }

    private static Object unit;

    private static Object unit(ClassLoader loader) {
        if (unit == null) unit = XposedHelpers.getStaticObjectField(XposedHelpers.findClass("kotlin.Unit", loader), "INSTANCE");
        return unit;
    }
}
