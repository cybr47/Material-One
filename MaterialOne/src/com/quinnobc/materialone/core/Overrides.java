package com.quinnobc.materialone.core;

import static com.quinnobc.materialone.core.Role.*;

import android.R;
import android.content.res.Resources;
import android.util.TypedValue;

import java.util.ArrayList;
import java.util.List;

/**
 * Every Samsung resource the module repaints, by name. Names come from the shared One UI widget library,
 * so the same list works in any Samsung app; names an app doesn't have are skipped.
 */
public final class Overrides {
    public static final class Item {
        public final String section;
        public final String type, name;
        /** Day value and, when it differs by theme inside one resource, the dark one. */
        public final int valueType, data, nightData;
        public final boolean hasNight;

        Item(String section, String type, String name, int valueType, int data, boolean hasNight, int nightData) {
            this.section = section;
            this.type = type;
            this.name = name;
            this.valueType = valueType;
            this.data = data;
            this.hasNight = hasNight;
            this.nightData = nightData;
        }
    }

    private final List<Item> out = new ArrayList<>();

    /** How strong the shade's tints are: 1 is normal. Set before the first {@link #build}. */
    public static volatile float shade = 1f;

    private final Resources res;

    /** Whether the shade, its cards, folders and the volume panel get exactly a Pixel's colors. Otherwise there's more of the wallpaper's color in them. */
    public static boolean exact = true;

    /** Whether PanelHooks draws the tiles. Only its icons and labels turn dark on a light tile. */
    public static boolean tiles = true;

    /**
     * Whether the shade is a light sheet in light mode, like the app drawer. Everything on it then has to be dark, and
     * that takes both the shade's and the quick settings' section.
     */
    public static boolean paper = true;

    /** Whether the row above the notifications is a grid of Pixel tiles, which has room for more than six. */
    public static boolean topTiles = true;

    /** Whether this is One UI Home with its own section on, which then has the say over its menus and folders. */
    public static boolean launcher;

    /** Whether this is Settings with its own section on. */
    public static boolean settings;

    /** Whether Settings is pure black behind its cards in dark mode. */
    public static boolean black;

    /** Whether it's the page behind Settings' search bar, which is an app of its own. */
    public static boolean search;

    private Overrides(Resources res) { this.res = res; }

    /** The size and order of the list only change with {@link #settings}, so ids looked up once stay lined up with it. */
    public static List<Item> build(Resources res) {
        Overrides o = new Overrides(res);
        o.colors();
        o.glass();
        o.shade();
        o.panel();
        o.notifications();
        o.status();
        o.volume();
        o.lock();
        o.home();
        o.drawer();
        o.shapes();
        o.controls();
        o.prompt();
        o.shot();
        if (settings) o.settings();
        return o.out;
    }

    // ---- helpers

    private String section;

    private void ref(String name, int id) {
        out.add(new Item(section, "color", name, Table.TYPE_REFERENCE, id, false, 0));
    }

    /** name_light and name_dark. */
    private void pair(String name, Role role) { pair(name, role, role); }

    private void pair(String name, Role light, Role dark) {
        light(name + "_light", light);
        dark(name + "_dark", dark);
    }

    /** name and name_dark. */
    private void base(String name, Role role) {
        light(name, role);
        dark(name + "_dark", role);
    }

    private void light(String name, Role role) { ref(name, Palette.id(role, false)); }

    private void dark(String name, Role role) { ref(name, Palette.id(role, true)); }

    /** One resource used by both themes. */
    private void auto(String name, Role role) {
        out.add(new Item(section, "color", name, Table.TYPE_REFERENCE, Palette.id(role, false), true, Palette.id(role, true)));
    }

    /**
     * A see-through colour over blur. Tables can't fade a palette reference, so this is the colour as it is
     * now; ResourceHooks rebuilds the table when the palette changes.
     */
    private void veil(String name, Role role, boolean night, int alpha) {
        out.add(new Item(section, "color", name, Table.TYPE_INT_COLOR, faded(role, night, alpha), false, 0));
    }

    private void veil(String name, Role day, int dayAlpha, Role night, int nightAlpha) {
        out.add(new Item(section, "color", name, Table.TYPE_INT_COLOR, faded(day, false, dayAlpha), true, faded(night, true, nightAlpha)));
    }

    private int faded(Role role, boolean night, int alpha) {
        return (alpha << 24) | (Palette.color(res, role, night) & 0xFFFFFF);
    }

    private void dp(String name, float value) { dim(name, value, TypedValue.COMPLEX_UNIT_DIP); }

    private void sp(String name, float value) { dim(name, value, TypedValue.COMPLEX_UNIT_SP); }

    private void dim(String name, float value, int unit) {
        out.add(new Item(section, "dimen", name, Table.TYPE_DIMENSION, dimension(value, unit), false, 0));
    }

    /** Android's packed dimension format: whole numbers as they are, fractions with 7 bits of precision. */
    static int dimension(float value, int unit) {
        if (value == (int) value) return ((int) value << 8) | unit;
        return (Math.round(value * 128) << 8) | (TypedValue.COMPLEX_RADIX_16p7 << TypedValue.COMPLEX_RADIX_SHIFT) | unit;
    }

    // ---- the lists

    private void colors() {
        section = Prefs.COLORS;

        // Raw greys and blues, so anything drawn straight from them picks up the palette too.
        int[][] neutral = {{1, R.color.system_neutral1_10}, {5, R.color.system_neutral1_50}, {10, R.color.system_neutral1_100},
                {15, R.color.system_neutral1_100}, {20, R.color.system_neutral1_200}, {30, R.color.system_neutral1_300},
                {40, R.color.system_neutral1_400}, {50, R.color.system_neutral1_500}, {60, R.color.system_neutral1_600},
                {70, R.color.system_neutral1_700}, {80, R.color.system_neutral1_800}, {90, R.color.system_neutral1_900}};
        for (int[] n : neutral) ref(step("basic_token_gray_", n[0]), n[1]);
        int[][] accent = {{1, R.color.system_accent1_10}, {5, R.color.system_accent1_50}, {10, R.color.system_accent1_100},
                {15, R.color.system_accent1_200}, {20, R.color.system_accent1_200}, {30, R.color.system_accent1_300},
                {40, R.color.system_accent1_400}, {50, R.color.system_accent1_600}, {60, R.color.system_accent1_600},
                {70, R.color.system_accent1_700}, {80, R.color.system_accent1_800}, {90, R.color.system_accent1_900},
                {95, R.color.system_accent1_900}, {100, R.color.system_accent1_1000}};
        for (int[] a : accent) ref(step("basic_token_primary_", a[0]), a[1]);

        // One UI 9's own token layer, mapped onto Material roles.
        pair("basic_token_sys_background", CONTAINER);
        pair("basic_token_sys_background_variant", SURFACE);
        pair("basic_token_sys_surface", SURFACE_BRIGHT);
        pair("basic_token_sys_surface_variant", CONTAINER_HIGH);
        pair("basic_token_sys_surface_bright", CONTAINER_HIGH);
        pair("basic_token_sys_surface_brightest", SURFACE_BRIGHT, CONTAINER_HIGHEST);
        pair("basic_token_sys_surface_container_lowest", CONTAINER_LOWEST);
        pair("basic_token_sys_surface_container_low", CONTAINER_LOW);
        pair("basic_token_sys_surface_container", CONTAINER_HIGHEST);
        pair("basic_token_sys_surface_container_high", OUTLINE_VARIANT);
        pair("basic_token_sys_surface_container_higher", OUTLINE);
        pair("basic_token_sys_surface_container_highest", OUTLINE);
        pair("basic_token_sys_on_surface_container_highest", ON_SURFACE);
        pair("basic_token_sys_on_surface_container_high", ON_SURFACE);
        pair("basic_token_sys_on_surface_container", ON_SURFACE_VARIANT);
        pair("basic_token_sys_on_surface_container_low", ON_SURFACE_VARIANT);
        pair("basic_token_sys_on_surface_container_lowest", OUTLINE);
        pair("basic_token_sys_outline", OUTLINE_VARIANT);
        pair("basic_token_sys_outline_low", OUTLINE_VARIANT);
        pair("basic_token_sys_outline_high", OUTLINE);
        pair("basic_token_sys_outline_highest", ON_SURFACE_VARIANT);
        pair("basic_token_sys_primary", PRIMARY);
        pair("basic_token_sys_primary_bright", PRIMARY);
        pair("basic_token_sys_primary_high", PRIMARY);
        pair("basic_token_sys_red", ERROR);
        pair("basic_token_sys_red_bright", ERROR);

        // Widget library colours that skip the token layer or need a different role.
        pair("sesl_round_and_bgcolor", CONTAINER);
        pair("sesl_background_color", SURFACE_BRIGHT);
        pair("sesl_blue_color", PRIMARY);
        pair("sesl_blue_dark_color", PRIMARY);
        pair("sesl_primary_color", PRIMARY);
        pair("sesl_primary_dark_color", PRIMARY);
        auto("sesl_control_activated_color", PRIMARY);
        pair("sesl_dialog_window_background_color_material", CONTAINER_HIGH);
        pair("sesl_dialog_title_text_color", ON_SURFACE);
        pair("sesl_dialog_body_text_color", ON_SURFACE_VARIANT);
        pair("sesl_dialog_button_text_color", PRIMARY);
        base("sesl_menu_popup_background_color", CONTAINER_HIGH);
        pair("sesl_text2", ON_SURFACE);
        pair("sesl_text3", ON_SURFACE_VARIANT);
        pair("sesl_text4", ON_SURFACE_VARIANT);
        pair("sesl_edit_text_tint_color", PRIMARY);
        pair("sesl_edit_text_tint_color_unfocused", OUTLINE);
        pair("sesl_edit_text_hint_color", ON_SURFACE_VARIANT);
        pair("sesl_btn_background_color", SECONDARY_CONTAINER);
        pair("sesl_btn_default_text_color", ON_SECONDARY_CONTAINER);
        base("sesl_button_background", SECONDARY_CONTAINER);

        // Back to the top of a long list: a small tonal button. One UI's is white with a grey bar over the arrow.
        for (String version : new String[]{"", "_v26"}) {
            light("sesl_list_go_to_top_inner_round_light" + version, PRIMARY_CONTAINER);
            dark("sesl_list_go_to_top_inner_round_dark" + version, PRIMARY_CONTAINER);
        }
        for (String part : new String[]{"bottom", "top"}) {
            for (String version : new String[]{"", "_v26", "_v35"}) {
                light("sesl_list_go_to_top_arrow_" + part + "_light" + version, ON_PRIMARY_CONTAINER);
                dark("sesl_list_go_to_top_arrow_" + part + "_dark" + version, ON_PRIMARY_CONTAINER);
            }
        }

        // Tabs and bottom bars.
        pair("sesl_tablayout_main_tab_selected_background_color", SECONDARY_CONTAINER);
        base("sesl_tablayout_main_tab_indicator_color", PRIMARY);
        base("sesl_tablayout_subtab_indicator_background", SECONDARY_CONTAINER);
        base("sesl_tablayout_subtab_text_color_selected", ON_SECONDARY_CONTAINER);
        base("sesl_tablayout_text_color_selected", ON_SECONDARY_CONTAINER);
        base("sesl_tablayout_subtab_sub_text_color_selected", ON_SECONDARY_CONTAINER);

        // Tracks under sliders and progress bars.
        base("sesl_seekbar_control_color_default", SECONDARY_CONTAINER);
        auto("sesl_seekbar_control_color_activated", PRIMARY);
        auto("sesl_seekbar_control_color_secondary", OUTLINE_VARIANT);
        pair("sesl_progress_control_color_activated", PRIMARY);
        pair("sesl_progress_control_color_background", SECONDARY_CONTAINER);
        pair("sesl_progress_control_color_normal", SECONDARY_CONTAINER);

        // Big on/off bar at the top of a settings page.
        pair("sesl_switchbar_on_background_color", PRIMARY_CONTAINER);
        pair("sesl_switchbar_off_background_color", CONTAINER_HIGHEST);

        // Settings' older app-level names.
        auto("sec_widget_round_and_bgcolor", CONTAINER);
    }

    /** Samsung blurs these itself and paints a neutral veil on top. Same strength, palette colour. */
    private void glass() {
        section = Prefs.GLASS;
        veil("basic_token_effect_blur_surface_light", CONTAINER, false, 0xcc);
        veil("basic_token_effect_blur_surface_dark", CONTAINER_HIGH, true, 0xcc);
        veil("basic_token_effect_blur_chip_light", SECONDARY_CONTAINER, false, 0xb2);
        veil("basic_token_effect_blur_chip_dark", CONTAINER_LOWEST, true, 0x80);

        // Dark menus, floating bars and toolbars: a thin light veil.
        veil("sesl_popup_menu_blur_background_dark", PRIMARY, true, 0x24);
        veil("sesl_floating_toolbar_background_blur_dark", PRIMARY, true, 0x24);
        veil("sesl_bottom_navigation_background_blur_dark", PRIMARY, true, 0x24);
        veil("sesl_figma_floating_component_blur_background_dark", PRIMARY, true, 0x24);
        // Light ones have no veil at all on One UI.
        veil("sesl_floating_toolbar_background_blur_light", PRIMARY_CONTAINER, false, 0x33);
        veil("sesl_bottom_navigation_background_blur_light", PRIMARY_CONTAINER, false, 0x33);

        // One UI Home: long-press menu, folders, widget and app pickers, previews.
        if (!launcher) {
            veil("quick_option_bg_color_blur", CONTAINER, 0xb3, CONTAINER_HIGH, 0xd9);
            veil("popup_folder_background_color_realtime_blur", CONTAINER, 0x99, CONTAINER_LOWEST, 0x99);
            veil("add_widget_blur_color", CONTAINER, 0xd9, CONTAINER, 0xd9);
        }
        veil("app_picker_window_blur_bg_color", CONTAINER, 0x4d, CONTAINER, 0x4d);
        veil("preview_window_blur_bg_color", CONTAINER, 0xbf, CONTAINER, 0xd9);
    }

    /** Notification cards and tiles, each with a light and a dark look. The panel behind them is in ShadeHooks. */
    private void shade() {
        section = Prefs.SHADE;
        // Plain surface colours are close to white, and over the purple-grey blur they come out grey.
        both("notification_material_background_color", light(res, 0xf7), dark(res, 0xb8));
        // Pop-ups float over apps, so they're close to solid.
        if (exact) auto("heads_up_notification_background_color", CONTAINER);
        else both("heads_up_notification_background_color", card(res, false, 0.98f), card(res, true, 0.95f));
        if (tiles) {
            both("qs_tile_round_background_off", light(res, 0xe6), dark(res, 0x9e));
            auto("qs_tile_round_background_on", PRIMARY);
            auto("qs_tile_icon_on_dim_tint_color", ON_PRIMARY);
            // One UI draws the icon of a wide tile that's off at half strength.
            auto("qs_tile_icon_off_tint_color", ON_SURFACE);
            // Brightness and volume bars, and the icon that sits on their fill.
            auto("tw_progress_color_control_activated", PRIMARY);
            both("tw_progress_color_control_normal", light(res, 0xe6), dark(res, 0x9e));
            auto("animated_brightness_sun_icon_color", ON_PRIMARY);
        } else {
            // One UI's own tiles have white icons and labels in light mode too, so they stay dark in both.
            int off = faded(PRIMARY, true, strength(0x2e));
            both("qs_tile_round_background_off", off, dark(res, 0x9e));
            dark("qs_tile_round_background_on", PRIMARY);
            dark("qs_tile_icon_on_dim_tint_color", ON_PRIMARY);
            dark("tw_progress_color_control_activated", PRIMARY);
            both("tw_progress_color_control_normal", faded(PRIMARY, true, 0x2e), dark(res, 0x9e));
            dark("animated_brightness_sun_icon_color", ON_PRIMARY);
        }
        // "Notification settings" and "Clear": cards scroll underneath.
        int button = exact ? dark(res, 0xff) : Palette.blend(Palette.color(res, CONTAINER_HIGH, true), Palette.color(res, PRIMARY_CONTAINER, true), 0.4f);
        both("notification_shelf_button_background_fill_color", paper ? 0xFF000000 | light(res, 0xff) : button, button);
        if (paper) onPaper();
    }

    /**
     * What's written straight on the panel. One UI has one colour for both modes there, always a white. On the light
     * sheet it's dark, and in dark mode it stays what it was.
     */
    private void onPaper() {
        // The shade: header, headings, footer.
        ink("qs_status_bar_clock_color", 0xffffffff);
        ink("sec_qs_header_tint_color", 0xffffffff);
        soft("sec_no_notification_text_color", 0xb3fafaff);
        soft("sec_pop_over_no_notification_text_color", 0xfffcfcff);
        soft("notification_section_header_text_color", 0xfffafafa);
        ink("notification_shelf_button_text_color", 0xffffffff);
        ink("notification_shelf_setting_tint_color", 0xfffcfcff);
        both("no_notification_text_shadow_color", 0, 0xff000000);
        both("notification_shelf_button_text_shadow_color", 0, 0xd9000000);
        soft("sec_qs_security_footer_tint_color", 0xfffafafa);
        ink("sec_qs_ripple_background", 0x33ffffff);
        ink("sec_scroll_indicator_color", 0x33ffffff);
        soft("qs_grid_dot", 0xfffafaff);
        ink("sec_media_devices_buttons_text_color", 0xfffafafa);
        ink("sec_no_media_player_text_color", 0xfffafaff);
        ink("sec_no_media_player_app_icon_color_tint", 0xfffafaff);
        // Labels outside of tiles. Tiles have their own.
        ink("qs_tile_label", 0xbffffaff);
        soft("qs_tile_sub_label", 0x8cfafaff);
        ink("qs_tile_label_popover", 0xbffffaff);
        soft("qs_tile_sub_label_popover", 0x8cfafaff);
        // The bar for two SIMs.
        ink("qs_multisim_carrier_name_color", 0xffffffff);
        ink("qs_multisim_sim_category_color", 0xffffffff);
        ink("qs_multisim_sim_name_color", 0xfffafaff);
        ink("qs_multisim_divider_color", 0x29ffffff);
        // Editing.
        ink("qs_edit_content_text_color", 0xfffafaff);
        soft("qs_edit_content_sub_text_color", 0xb2fafaff);
        ink("qs_edit_top_button_text_color", 0xfffcfcff);
        both("qs_edit_popup_background_color", 0xFF000000 | light(res, 0xff), 0xff2f2f2f);
        ink("qs_edit_panel_summary_color", 0xffffffff);
        ink("qs_edit_tile_available_label_color", 0xfffafaff);
        ink("qs_edit_tile_icon_available", 0xffffffff);
        both("qs_edit_tile_round_background_available", light(res, 0xe6), 0x40000000);
        soft("qs_edit_panel_type_unselected_text_color", 0x7fffffff);
        ink("qs_edit_available_page_indicator_tint_color_selected", 0xffffffff);
        ink("qs_edit_available_page_indicator_tint_color_unselected", 0x66ffffff);
        // The page behind a tile.
        ink("sec_qs_detail_action_button", 0xfffafaff);
        ink("sec_qs_detail_description_text_color", 0xfffafaff);
        ink("sec_qs_detail_header_on_text_color", 0xfffafaff);
        ink("sec_qs_detail_header_text_color", 0xfffafaff);
        ink("sec_qs_detail_item_text_color", 0xfffcfcff);
        ink("sec_qs_detail_primary_text_color", 0xfffafafa);
        soft("sec_qs_detail_secondary_text_color", 0xfffafaff);
        soft("sec_qs_detail_header_off_text_color", 0x66fafaff);
        both("sec_qs_detailed_container_background", light(res, 0xb3), 0x4d000000);
        ink("qs_detail_icon_tint_color", 0xfffafaff);
        soft("qs_detail_item_summary_active_text_color", 0xa5fafaff);
        soft("qs_detail_item_summary_text_color", 0xaffafaff);
        ink("qs_detail_button_white", 0xb3ffffff);
        for (String name : new String[]{"dnd_detail_check_text_color", "mic_mode_detail_check_text_color"}) ink(name, 0xfffcfcff);
        for (String name : new String[]{"dnd_detail_selected_text_color", "dnd_detail_unselected_text_color", "mic_mode_detail_selected_text_color", "mic_mode_detail_unselected_text_color"}) ink(name, 0xfffafaff);
        for (String name : new String[]{"dnd_detail_divider_color", "mic_mode_detail_divider_color"}) both(name, faded(ON_SURFACE, false, 0x29), 0x40e4e4e7);
        soft("dnd_detail_unselected_text_summary_color", 0xffb7b7bb);
        ink("qs_flashlight_seekbar_progress_color", 0x26fcfcff);
        ink("qs_flashlight_seekbar_tickmark_color", 0x80fcfcff);
        soft("sec_qs_radio_off_color", 0x80fcfcff);
        both("sec_qs_radio_on_color", Palette.color(res, PRIMARY, false), 0xfffcfcff);
        soft("sec_qs_settings_description_text_color", 0xffe9e9ec);
        ink("sec_qs_switch_off_background_color", 0x33ffffff);
        both("sec_qs_switch_on_background_color", Palette.color(res, PRIMARY, false), 0xff598fff);
        ink("soundcraft_unselected_stroke_color", 0x33ffffff);
        ink("qspanel_layout_brightness_detail_divider_background_color", 0x28ffffff);
        soft("Hotspot_live_disable_title_color", 0xffc9c9c9);
        soft("Hotspot_live_disable_summary_color", 0xffdbdbdb);
    }

    /** Dark on the light sheet. A thin white becomes an equally thin black, a solid one stays solid. */
    private void ink(String name, int night) {
        int alpha = night >>> 24;
        both(name, Palette.color(res, ON_SURFACE, false) & 0xFFFFFF | (alpha > 0xa0 ? 0xFF : alpha) << 24, night);
    }

    /** For second lines. */
    private void soft(String name, int night) { both(name, quiet(res, false), night); }

    /** Text that should stand back a little. In light mode what's behind it is see-through, so it can't be as pale as usual. */
    public static int quiet(Resources res, boolean night) {
        int soft = Palette.color(res, ON_SURFACE_VARIANT, night);
        return night ? soft : Palette.blend(Palette.color(res, ON_SURFACE, false), soft, 0.5f);
    }

    private void both(String name, int day, int night) {
        out.add(new Item(section, "color", name, Table.TYPE_INT_COLOR, day, true, night));
    }

    /** Cards and tiles in light mode. They have dark text, so they never get too faint to read over a dark app. */
    public static int light(Resources res, int alpha) {
        if (exact && paper) return layer(res, alpha, false);
        // Paler than the sheet they're on, but not white. On One UI's dark panel they're the sheet's colour instead.
        int color = paper ? Palette.blend(Palette.color(res, SURFACE_BRIGHT, false), Palette.color(res, PRIMARY_CONTAINER, false), PAPER) : card(res, false, 1);
        return (Math.max(0xb3, strength(alpha)) << 24) | (color & 0xFFFFFF);
    }

    /** How much of the wallpaper's colour is in a card. */
    private static final float PAPER = 0.4f;

    /** Google's dark tiles are darker than the panel behind them, not lighter. */
    public static int dark(Resources res, int alpha) {
        if (exact) return layer(res, alpha, true);
        int color = Palette.blend(Palette.color(res, CONTAINER_LOWEST, true), Palette.color(res, PRIMARY_CONTAINER, true), 0.28f);
        return (strength(alpha) << 24) | (color & 0xFFFFFF);
    }

    /** A Pixel's cards and tiles all have one strength. A solid one is what theirs comes to on the sheet. */
    private static int layer(Resources res, int alpha, boolean night) {
        int layer = Palette.mix(res, Palette.LAYER, night);
        if (alpha == 0xff) return Palette.over(layer, 0xFF000000 | Palette.mix(res, Palette.PANEL, night));
        return strength(layer >>> 24) << 24 | layer & 0xFFFFFF;
    }

    private static int strength(int alpha) { return Math.min(255, Math.round(alpha * shade)); }

    private static String step(String prefix, int n) { return prefix + (n < 10 ? "0" + n : n); }

    /** Sizes for quick settings. The shapes are in PanelHooks. */
    private void panel() {
        section = Prefs.PANEL;
        // One UI's faint rim around every tile.
        ref("qs_tile_round_background_on_stroke", android.R.color.transparent);
        ref("qs_tile_round_background_off_stroke", android.R.color.transparent);
        ref("qs_tile_container_bg_border_color", android.R.color.transparent);
        // SystemUI makes this many of the tiles above the notifications.
        if (topTiles) out.add(new Item(section, "integer", "sec_quick_qs_panel_max_columns", Table.TYPE_NUMBER, TopPlan.MOST, false, 0));
        // Pixel's 40dp header buttons.
        dp("sec_qs_button_width", 40);
        dp("sec_qs_button_height", 40);
        dp("sec_qs_button_container_size", 40);
        dp("sec_qs_buttons_container_height", 40);
        // Cover screen, then inner screen and landscape.
        // 14sp grown by 2.57, and 14.
        dp("qs_header_clock_text_size_wallet", 36);
        dp("qs_header_date_text_size_wallet", 14);
        dp("clock_text_size", 28);
    }

    /** Google's clock is a little smaller. Margins and the carrier's name are in StatusBarHooks, and the icons in ResourceHooks. */
    private void status() {
        section = Prefs.STATUS;
        dp("status_bar_clock_size", 14);
    }

    /** Which cards belong together is worked out in NotificationHooks. */
    private void notifications() {
        section = Prefs.NOTIFICATIONS;
        dp("notification_corner_radius", 28);
        // Live cards and the music player lie on a card of their own and cut themselves to this. At One UI's 36dp the card showed at their corners.
        dp("ongoing_activity_card_bg_radius", 28);
        dp("notification_divider_height", 2);
        // Inside an open group.
        dp("notification_children_container_divider_height", 2);
        // The edge of a second card under a closed group. The count on the card already says there are more.
        dp("notification_children_overlapped_size", 0);
        // "Clear all" and the symbols next to it, see CardHooks.
        dp("sec_notification_shelf_text_area_height", 40);
        dp("sec_notification_shelf_padding_horizontal", 0);
        // What opens when a card is held. Its shape and motion are in HoldHooks.
        int day = 0xFF000000 | light(res, 0xff), night = 0xFF000000 | dark(res, 0xff);
        both("sec_notification_guts_header_bg_color", day, night);
        both("sec_notification_guts_content_bg_color", day, night);
        auto("notification_guts_common_text_color", ON_SURFACE);
        both("notification_guts_guide_text_color", quiet(res, false), quiet(res, true));
        both("notification_guts_toggle_button_icon_bg_color", faded(PRIMARY, false, 0x24), faded(PRIMARY, true, 0x24));
        both("notification_guts_content_icon_name_container_bg_color", faded(PRIMARY, false, 0x1a), faded(PRIMARY, true, 0x1a));
        both("notification_guts_toggle_off_bg_color", faded(ERROR, false, 0x24), faded(ERROR, true, 0x24));
        auto("notification_guts_toggle_off_stroke_color", ERROR);
        auto("notification_guts_turn_off_text_color", ERROR);
        auto("notification_guts_button_divider_color", OUTLINE_VARIANT);
        // Live ones. Their buttons are in LiveHooks. As much room under them as at their sides.
        dp("oa_expanded_view_bottom_button_bottom_margin", 16);
        auto("ongoing_activity_action_style_icon_button_color", PRIMARY);
        both("ongoing_activity_expand_progress_gray_bg_color", faded(PRIMARY, false, 0x29), faded(PRIMARY, true, 0x29));
    }

    /** The slider itself and the small panel's card are in VolumeHooks. */
    private void volume() {
        section = Prefs.VOLUME;
        for (String name : new String[]{"volume_expand_panel_bg_color", "volume_expand_panel_bg_color_blur", "volume_expand_panel_bg_color_reduce_transparency"})
            both(name, sound(res, false), sound(res, true));
        // One UI's thin black film, which turns a light card grey.
        ref("volume_panel_fg_color", android.R.color.transparent);
        ref("volume_expand_panel_bg_stroke_color", android.R.color.transparent);
        ref("volume_expand_panel_bg_stroke_color_blur", android.R.color.transparent);
        dp("volume_panel_expand_view_radius", 28);
        auto("volume_panel_title_color", ON_SURFACE);
        auto("volume_icon_caption_color", ON_SURFACE_VARIANT);
        auto("volume_icon_setting_color", ON_SURFACE_VARIANT);
        auto("volume_panel_status_message_color", ON_SURFACE_VARIANT);
        auto("volume_panel_bluetooth_device_icon_color", ON_SURFACE_VARIANT);
        auto("volume_detail_icon_color", PRIMARY);
        // VolumeHooks changes the icon's color while it's on the empty part.
        auto("volume_seekbar_progress_color", PRIMARY);
        auto("volume_icon_color", ON_PRIMARY);
    }

    /** Keys are painted in LockHooks. */
    private void lock() {
        section = Prefs.LOCK;
        dp("kg_pin_num_pad_font_size", 32);
        dp("kg_pin_klondike_font_size", 10);
        // The pill with fingerprint and face messages.
        card("biometric_toast_bg_color", 1);
        auto("biometric_toast_text_color", ON_SURFACE);
    }

    /** The default closed folder. Lighter than a card in dark mode, since it sits right on the wallpaper. */
    public static int folder(Resources res, boolean night) {
        if (exact) return Palette.mix(res, Palette.PREVIEW, night);
        return night ? Palette.blend(Palette.color(res, CONTAINER, true), Palette.color(res, PRIMARY_CONTAINER, true), 0.5f) : card(res, false, 1);
    }

    private void clear(String name) { ref(name, android.R.color.transparent); }

    /** Only for One UI Home, and only when {@link #launcher}: other apps use some of these names for other things. */
    private void home() {
        section = Prefs.HOME;
        // Closed folders. The shape is in HomeHooks.
        both("close_folder_color1", folder(res, false), folder(res, true));
        both("folder_icon_default_background_color", folder(res, false), folder(res, true));
        // An open folder is a card. The full-screen kind has white labels, so it only gets a tint.
        for (String name : new String[]{"popup_folder_background_color", "popup_folder_background_color_realtime_blur", "popup_folder_dim_only_background_color"}) {
            if (exact) both(name, Palette.mix(res, Palette.FOLDER, false), Palette.mix(res, Palette.FOLDER, true));
            else card(name, name.endsWith("realtime_blur") ? 0.94f : 1);
        }
        clear("popup_folder_background_stroke_color");
        clear("folder_background_stroke_color");
        both("folder_background_color", faded(PRIMARY_CONTAINER, false, 0x4d), faded(PRIMARY_CONTAINER, true, 0x59));
        dp("folder_bg_radius_popup", 28);
        dp("folder_bg_stroke_radius_popup", 28);
        dp("folder_bg_radius", 36);
        auto("popup_folder_title_color", ON_SURFACE);
        auto("popup_folder_title_hint_color", ON_SURFACE_VARIANT);
        // Behind the app drawer and open folders: One UI's black, warmed up with the palette.
        int dusk = Palette.blend(0xFF000000, Palette.color(res, ON_PRIMARY_CONTAINER, false), 0.6f) & 0xFFFFFF;
        for (String name : new String[]{"apps_dim_color", "folder_dim_color", "widgetList_dim_color"}) {
            out.add(new Item(section, "color", name, Table.TYPE_INT_COLOR, 0xA6000000 | dusk, false, 0));
        }

        // Long-press menu.
        card("quick_option_bg_color", 1);
        card("quick_option_bg_color_blur", 0.94f);
        for (String name : new String[]{"quick_option_child_bg_color", "quick_option_child_no_blur_bg_color"}) {
            both(name, faded(SURFACE_BRIGHT, false, 0x8c), faded(PRIMARY_CONTAINER, true, 0x4d));
        }
        dp("quick_option_round_corner_radius", 26);
        dp("quick_option_global_option_ripple_radius", 18);
        auto("quick_option_popup_title_text_color", ON_SURFACE);
        auto("quick_option_popup_title_folder_hint_color", ON_SURFACE_VARIANT);
        auto("quick_option_global_option_fg_color", ON_SURFACE);
        auto("window_options_icon_tint", ON_SURFACE);
        auto("window_options_text_color", ON_SURFACE);

        // Search in the app drawer, and the search screen.
        card("apps_search_bar_blur_foreground_color", 0.94f);
        card("apps_search_bar_default_background_color", 0.94f);
        card("apps_search_bar_dim_only_color", 1);
        clear("apps_search_stroke_color");
        auto("apps_search_titlebar_default_color", ON_SURFACE_VARIANT);
        auto("apps_search_titlebar_color", ON_SURFACE_VARIANT);
        auto("apps_search_icon_color", ON_SURFACE_VARIANT);
        auto("apps_search_voice_button_color", ON_SURFACE_VARIANT);
        card("finder_search_bar_background_color", 0.94f);
        card("finder_search_bar_background_color_no_theme", 1);
        clear("finder_search_bar_background_border_color");
        for (String kind : new String[]{"", "_no_theme"}) {
            auto("finder_search_bar_text_color" + kind, ON_SURFACE);
            auto("finder_search_bar_hint_text_color" + kind, ON_SURFACE_VARIANT);
            auto("finder_search_bar_icon_tint_color" + kind, ON_SURFACE_VARIANT);
        }
        card("overlay_apps_sip_search_bar_background_color", 1);
        clear("overlay_apps_sip_search_bar_stroke_color");

        // Recents.
        for (String kind : new String[]{"", "_vertical", "_reduce_transparency", "_extra_build_in_display"}) {
            auto("clear_all_button_bg" + kind, PRIMARY_CONTAINER);
            clear("clear_all_button_bg_stroke" + kind);
        }
        auto("clear_all_button_text", ON_PRIMARY_CONTAINER);
        auto("clear_all_button_text_reduce_transparency", ON_PRIMARY_CONTAINER);
        dp("task_scene_corner_radius", 24);
        dp("task_scene_corner_radius_tilt_stack", 28);
        dp("task_scene_mw_corner_radius", 16);

        // A long press on the wallpaper: pages turn into cards. The buttons are in EditHooks.
        for (String name : new String[]{"workspace_rounded_page_bg_color", "rounded_page_bg_color", "rounded_page_bg_color_captured_blur"}) {
            both(name, faded(PRIMARY_CONTAINER, false, 0x4d), faded(PRIMARY_CONTAINER, true, 0x59));
        }
        card("rounded_page_bg_color_rt", 1);
        // The list of widgets, and the sheet with one app's widgets.
        both("widget_list_bg_color", page(res, false), page(res, true));
        both("widget_list_bg_color_theme", page(res, false), page(res, true));
        both("widget_list_bg_color_reduce_transparency", page(res, false), page(res, true));
        dp("widget_list_bg_radius", 28);
        both("list_expand_background_color", row(res, false), row(res, true));
        both("list_expand_background_theme_color", row(res, false), row(res, true));
        both("widget_preview_bg_color", faded(SURFACE_BRIGHT, false, 0x99), faded(PRIMARY_CONTAINER, true, 0x4d));
        both("add_widget_blur_color", page(res, false) & 0xF0FFFFFF, page(res, true) & 0xF0FFFFFF);
        both("add_widget_handle_color", faded(ON_SURFACE_VARIANT, false, 0x66), faded(ON_SURFACE_VARIANT, true, 0x66));
        auto("list_header_label_color", ON_SURFACE);
        auto("widget_cell_label_color", ON_SURFACE);
        for (String name : new String[]{"list_header_label_sub_color", "list_header_count_color", "widget_cell_span_color", "widget_cell_description_color"}) {
            both(name, quiet(res, false), quiet(res, true));
        }

        // Notification counts on icons, and the taskbar.
        auto("badge_bg_color", PRIMARY);
        auto("badge_number_color", ON_PRIMARY);
        card("floating_task_bar_background_color", 0.94f);
        clear("floating_task_bar_stroke_color");
    }

    /** The scroller at the drawer's edge was white and Samsung's blue. Everything else about the drawer is in Drawer. */
    private void drawer() {
        section = Prefs.DRAWER;
        both("fast_scroller_background_color", faded(PRIMARY, false, 0x1f), faded(PRIMARY, true, 0x26));
        auto("fast_scroller_dot_color", ON_SURFACE_VARIANT);
        both("fast_scroller_popup_background_color", Palette.color(res, PRIMARY, false), Palette.color(res, PRIMARY_CONTAINER, true));
        auto("scrollbar_background_color", PRIMARY);
    }

    private void card(String name, float strength) {
        out.add(new Item(section, "color", name, Table.TYPE_INT_COLOR, card(res, false, strength), true, card(res, true, strength)));
    }

    /** The volume panel: solid, near black in dark mode like a Pixel's, a notification card's color in light mode. */
    public static int sound(Resources res, boolean night) { return exact ? Palette.color(res, SURFACE, night) : night ? Palette.blend(0xFF000000, Palette.neutral900(res), 0.5f) : card(res, false, 1); }

    /** The empty part of its sliders. On a Pixel that's exactly a touch of the accent on the panel. */
    public static int groove(Resources res, boolean night) { return exact ? Palette.color(res, CONTAINER_HIGHEST, night) : Palette.blend(sound(res, night), Palette.color(res, PRIMARY, night), night ? 0.13f : 0.16f); }

    /** Pop-ups, and the solid version of a notification card. */
    public static int card(Resources res, boolean night, float strength) {
        int color = night ? Palette.blend(Palette.color(res, CONTAINER, true), Palette.color(res, PRIMARY_CONTAINER, true), 0.3f)
                : Palette.blend(Palette.color(res, SURFACE_BRIGHT, false), Palette.color(res, PRIMARY_CONTAINER, false), 0.8f);
        return Palette.alpha(0xFF000000 | color, strength);
    }

    /** The sheet behind the shade and the app drawer, solid. How much of it there is comes from {@link #sheetStrength}. */
    public static int sheet(Resources res, boolean night) {
        if (exact) return 0xFF000000 | Palette.mix(res, Palette.PANEL, night);
        // Two dark layers of Google's: accent over near-black.
        return night ? 0xFF000000 | Palette.blend(Palette.blend(0xFF000000, Palette.neutral900(res), 0.4f), Palette.accent800(res), 0.6f) : page(res, false);
    }

    /** How much of the blur the sheet covers. Dark text needs at least some of it, over dark apps too. */
    public static float sheetStrength(Resources res, boolean night) {
        float usual = exact ? (Palette.mix(res, Palette.PANEL, night) >>> 24) / 255f : night ? 0.54f : 0.68f;
        return Math.max(night ? 0 : 0.5f, Math.min(0.95f, usual * shade));
    }

    /** What Settings' cards sit on. The palette's own step is close to grey next to white cards. */
    public static int page(Resources res, boolean night) {
        if (black && night) return 0xFF000000;
        return Palette.blend(Palette.color(res, CONTAINER, night), Palette.color(res, PRIMARY_CONTAINER, night), night ? 0.12f : 0.6f);
    }

    public static int row(Resources res, boolean night) {
        return Palette.blend(Palette.color(res, SURFACE_BRIGHT, night), Palette.color(res, PRIMARY_CONTAINER, night), night ? 0.18f : 0.12f);
    }

    /** Only for Settings, and only when {@link #settings}. Gaps between rows and the main page's icons are in SettingsHooks. */
    private void settings() {
        section = Prefs.SETTINGS;
        for (String name : new String[]{"sesl_round_and_bgcolor", "basic_token_sys_background"}) shades(name, page(res, false), page(res, true));
        both("sec_widget_round_and_bgcolor", page(res, false), page(res, true));
        for (String name : new String[]{"sesl_background_color", "basic_token_sys_surface"}) shades(name, row(res, false), row(res, true));
        if (black) {
            // Pages that don't use the names above. Those of settingslib are Google's own, for the few pages Samsung took over from it.
            for (String name : new String[]{"basic_token_sys_background_variant_dark", "sesl_navigation_bar_background_dark", "sesl_sliding_pane_background_dark", "settingslib_surface_dark"}) both(name, 0xFF000000, 0xFF000000);
            both("settingslib_materialColorBackground", Palette.color(res, SURFACE, false), 0xFF000000);
            both("settingslib_materialColorSurfaceContainer", Palette.color(res, CONTAINER, false), 0xFF000000);
        }
        // Headings.
        base("sesl_list_subheader_text_color", PRIMARY);
        sp("sesl_list_subheader_text_size", 14);
        pair("sesl_secondary_text_color", ON_SURFACE_VARIANT);
        // Google's title and body sizes, margins and row padding.
        sp("sesl_list_primary_text_size", 16);
        sp("sesl_list_secondary_text_size", 14);
        dp("sesl_preference_padding_horizontal", 16);
        dp("sesl_preference_item_padding_vertical", 14);
        // The main page's icons.
        dp("sec_dashboard_tile_image_size", 40);
        dp("sec_dashboard_tile_image_margin_end", 16);
        auto("sesl_preference_dot_badge_background_color", PRIMARY);
        // Search pill.
        pair("sesl_search_view_background_hint_text_color", ON_SURFACE_VARIANT);
        pair("sesl_search_view_background_icon_color", ON_SURFACE_VARIANT);

        if (search) searchPage();

        // These replace what the other sections say about the same names.
        java.util.Set<String> mine = new java.util.HashSet<>();
        for (Item i : out) if (i.section.equals(section)) mine.add(i.type + '/' + i.name);
        out.removeIf(i -> !i.section.equals(section) && mine.contains(i.type + '/' + i.name));
    }

    /** Only for {@link #search}. The rest of it is in FinderHooks. */
    private void searchPage() {
        // The search bar, without One UI's colorful hint.
        for (String name : new String[]{"sec_iaa_search_view_background", "sec_search_view_background"}) auto(name, CONTAINER_HIGHEST);
        for (int i = 1; i <= 4; i++) auto("sec_searchbar_gradient_color_" + i, ON_SURFACE_VARIANT);
        auto("sec_semantic_search_view_text_color", ON_SURFACE);
        auto("sec_voice_input_icon_color", ON_SURFACE_VARIANT);
        // Recent searches and suggestions, as chips.
        dp("sec_search_recommended_common_chip_radius", 8);
        for (String name : new String[]{"sec_search_recommended_query_chip_background_color", "sec_search_recommended_tag_chip_background_color"}) both(name, row(res, false), row(res, true));
        auto("sec_search_recommended_query_chip_text_color", ON_SURFACE);
        auto("sec_search_recommended_query_chip_tag_icon_text_color", ON_SURFACE_VARIANT);
        auto("sec_search_recommended_tag_chip_border_color", OUTLINE_VARIANT);
        auto("sec_search_inline_suggestion_item_background_color", SECONDARY_CONTAINER);
        auto("sec_search_inline_suggestion_item_text_color", ON_SECONDARY_CONTAINER);
        for (String name : new String[]{"sec_search_recommended_tag_chip_text_color", "sec_search_recommended_tag_chip_icon_color", "sec_clear_search_history",
                // Headings, and what matches the search.
                "sec_group_header_title_text_color", "sec_search_result_sub_header_text_color", "sec_search_contrast_text", "sec_search_correction_text_color"}) auto(name, PRIMARY);
        auto("sec_search_result_header_text_color", ON_SURFACE);
        auto("sec_no_result_found_color", ON_SURFACE_VARIANT);
    }

    /** name_light and name_dark, as plain colors. */
    private void shades(String name, int day, int night) {
        out.add(new Item(section, "color", name + "_light", Table.TYPE_INT_COLOR, day, false, 0));
        out.add(new Item(section, "color", name + "_dark", Table.TYPE_INT_COLOR, night, false, 0));
    }

    /** The fingerprint and PIN prompt. Its shapes and icon are in PromptHooks. */
    private void prompt() {
        section = Prefs.PROMPT;
        for (String name : new String[]{"biometric_prompt_dialog_color", "auth_credential_background_color"}) both(name, page(res, false), page(res, true));
        for (String name : new String[]{"biometric_prompt_title_text_color", "auth_credential_title_text_color", "biometric_prompt_description_text_color", "auth_credential_body_text_color",
                "auth_credential_input_text_color", "biometric_prompt_password_color"}) auto(name, ON_SURFACE);
        for (String name : new String[]{"biometric_prompt_logo_text_color", "biometric_prompt_subtitle_text_color", "auth_credential_subtitle_text_color", "biometric_prompt_list_box_item_color",
                "biometric_prompt_description_icon_color"}) both(name, quiet(res, false), quiet(res, true));
        both("biometric_prompt_divider_color", faded(ON_SURFACE_VARIANT, false, 0x33), faded(ON_SURFACE_VARIANT, true, 0x33));
        for (String name : new String[]{"biometric_prompt_negative_text_color", "biometric_prompt_more_option_button_color", "auth_credential_password_cursor_color", "auth_credential_password_line_color",
                "auth_credential_pattern_draw_regular_color", "biometric_prompt_credential_pattern_color", "biometric_prompt_positive_button_color"}) auto(name, PRIMARY);
        auto("biometric_prompt_positive_text_color", ON_PRIMARY);
        auto("auth_credential_pattern_draw_error_color", ERROR);
        // Fingerprint or face, where both are set up.
        auto("biometric_prompt_switch_track", PRIMARY_CONTAINER);
        auto("biometric_prompt_switch_thumb", PRIMARY);
        auto("biometric_prompt_switch_thumb_text", ON_PRIMARY);
        auto("biometric_prompt_switch_track_text", ON_PRIMARY_CONTAINER);
    }

    /** The bar after a screenshot. Its buttons are in ShotHooks. */
    private void shot() {
        section = Prefs.SHOT;
        // The picture starts 6dp into a view that starts here, and has a frame of 4dp: that's Android's 12dp from the edge.
        dp("capture_main_ui_thumbnail_margin_start", 10);
        dp("stand_alone_capture_thumb_start_margin", 6);
        // Down to the bar, which is 12dp higher now: 6 + 18 - 12 leaves the frame and Android's 8dp.
        dp("thumbnail_padding_from_toolbar_for_anim", 18);
        dp("stand_alone_thumbnail_toolbar_margin", 59);
        dp("stand_alone_thumbnail_width", 80);
        dp("screen_capture_thumbnail_background_radius", 12);
        dp("screen_capture_thumbnail_radius", 8);
        dp("screenshot_vision_text_layout_container_size", 48);
        dp("screenshot_vision_text_layout_size", 48);
        dp("screenshot_vision_text_icon_size", 24);
        dp("vision_text_button_radius", 24);
        dp("screenshot_vision_text_layout_margin_end", 0);
    }

    private void shapes() {
        section = Prefs.SHAPES;
        dp("sesl_rounded_corner_radius", 20);
        dp("sesl_hover_popup_corner_radius", 16);
        dp("sesl_button_corner_radius", 28);
        dp("sesl_button_small_corner_radius", 28);
        dp("sesl_control_corner", 28);
        dp("sesl_search_plate_radius_size", 28);
        dp("sesl_design_snackbar_suggest_background_radius", 8);
        dp("sesl_drawer_view_floating_corner_radius", 28);
    }

    private void controls() {
        section = Prefs.SWITCHES;
        dp("sesl_switch_width", 52);

        section = Prefs.SLIDERS;
        dp("sesl_progress_bar_min_height", 44);

        section = Prefs.DIALOGS;
        dp("sesl_dialog_background_corner_radius", 28);
        sp("sesl_dialog_title_text_size", 24);
        dp("sesl_dialog_title_padding_bottom", 16);
        sp("sesl_dialog_button_text_size", 14);
        sp("sesl_dialog_button_text_size_with_three_button", 14);

        section = Prefs.MENUS;
        dp("sesl_menu_popup_corner_radius", 16);
        dp("sesl_popup_menu_item_min_height", 48);
        sp("sesl_popup_menu_item_text_size", 14);
        dp("sesl_popup_menu_item_start_padding", 16);
        dp("sesl_popup_menu_item_end_padding", 16);
    }
}
