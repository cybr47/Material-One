package com.quinnobc.materialone.core;

import android.R;

/**
 * Material colour roles. Each one points at the live system palette twice: the ready-made role colour
 * (Android 14+) and, in case Samsung's palette doesn't refresh those, the closest raw palette step.
 */
public enum Role {
    PRIMARY(R.color.system_primary_light, R.color.system_primary_dark, R.color.system_accent1_600, R.color.system_accent1_200),
    ON_PRIMARY(R.color.system_on_primary_light, R.color.system_on_primary_dark, R.color.system_accent1_0, R.color.system_accent1_800),
    PRIMARY_CONTAINER(R.color.system_primary_container_light, R.color.system_primary_container_dark, R.color.system_accent1_100, R.color.system_accent1_700),
    ON_PRIMARY_CONTAINER(R.color.system_on_primary_container_light, R.color.system_on_primary_container_dark, R.color.system_accent1_900, R.color.system_accent1_100),
    SECONDARY_CONTAINER(R.color.system_secondary_container_light, R.color.system_secondary_container_dark, R.color.system_accent2_100, R.color.system_accent2_700),
    ON_SECONDARY_CONTAINER(R.color.system_on_secondary_container_light, R.color.system_on_secondary_container_dark, R.color.system_accent2_900, R.color.system_accent2_100),
    SURFACE(R.color.system_surface_light, R.color.system_surface_dark, R.color.system_neutral1_10, R.color.system_neutral1_900),
    SURFACE_BRIGHT(R.color.system_surface_bright_light, R.color.system_surface_bright_dark, R.color.system_neutral1_10, R.color.system_neutral1_800),
    SURFACE_DIM(R.color.system_surface_dim_light, R.color.system_surface_dim_dark, R.color.system_neutral1_200, R.color.system_neutral1_900),
    CONTAINER_LOWEST(R.color.system_surface_container_lowest_light, R.color.system_surface_container_lowest_dark, R.color.system_neutral1_0, R.color.system_neutral1_1000),
    CONTAINER_LOW(R.color.system_surface_container_low_light, R.color.system_surface_container_low_dark, R.color.system_neutral1_50, R.color.system_neutral1_900),
    CONTAINER(R.color.system_surface_container_light, R.color.system_surface_container_dark, R.color.system_neutral1_50, R.color.system_neutral1_900),
    CONTAINER_HIGH(R.color.system_surface_container_high_light, R.color.system_surface_container_high_dark, R.color.system_neutral1_100, R.color.system_neutral1_800),
    CONTAINER_HIGHEST(R.color.system_surface_container_highest_light, R.color.system_surface_container_highest_dark, R.color.system_neutral1_100, R.color.system_neutral1_700),
    ON_SURFACE(R.color.system_on_surface_light, R.color.system_on_surface_dark, R.color.system_neutral1_900, R.color.system_neutral1_100),
    ON_SURFACE_VARIANT(R.color.system_on_surface_variant_light, R.color.system_on_surface_variant_dark, R.color.system_neutral2_700, R.color.system_neutral2_200),
    OUTLINE(R.color.system_outline_light, R.color.system_outline_dark, R.color.system_neutral2_500, R.color.system_neutral2_400),
    OUTLINE_VARIANT(R.color.system_outline_variant_light, R.color.system_outline_variant_dark, R.color.system_neutral2_200, R.color.system_neutral2_700),
    ERROR(R.color.system_error_light, R.color.system_error_dark, R.color.system_error_light, R.color.system_error_dark);

    private final int light, dark, lightTone, darkTone;

    Role(int light, int dark, int lightTone, int darkTone) {
        this.light = light;
        this.dark = dark;
        this.lightTone = lightTone;
        this.darkTone = darkTone;
    }

    public int id(boolean night, boolean tones) {
        return night ? (tones ? darkTone : dark) : (tones ? lightTone : light);
    }
}
