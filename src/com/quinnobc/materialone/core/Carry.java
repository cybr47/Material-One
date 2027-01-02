package com.quinnobc.materialone.core;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * The app's settings as a few lines of text, one "key=type:value" each. The app hands them to every app it changes, which keeps them in a
 * file of its own. Nothing in them means anything to a shell.
 */
public final class Carry {
    /** In each app's device-protected storage, so it can be read before the first unlock. */
    public static final String FILE = "materialone_settings";

    private Carry() {}

    public static String write(Map<String, ?> all) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, ?> e : new TreeMap<>(all).entrySet()) {
            Object v = e.getValue();
            char type = v instanceof Boolean ? 'b' : v instanceof Integer ? 'i' : v instanceof Long ? 'l' : v instanceof Float ? 'f' : v instanceof String ? 's' : 0;
            if (type == 0 || !e.getKey().matches("[A-Za-z0-9_.]+")) continue;
            out.append(e.getKey()).append('=').append(type).append(':').append(type == 's' ? URLEncoder.encode((String) v, StandardCharsets.UTF_8) : v).append('\n');
        }
        return out.toString();
    }

    /** A line that makes no sense is left out, not the whole file. */
    public static Map<String, Object> read(String text) {
        Map<String, Object> all = new HashMap<>();
        for (String line : text.split("\n")) {
            int at = line.indexOf('=');
            if (at < 1 || line.length() < at + 3 || line.charAt(at + 2) != ':') continue;
            String value = line.substring(at + 3).trim();
            try {
                Object v;
                switch (line.charAt(at + 1)) {
                    case 'b': v = Boolean.valueOf(value); break;
                    case 'i': v = Integer.valueOf(value); break;
                    case 'l': v = Long.valueOf(value); break;
                    case 'f': v = Float.valueOf(value); break;
                    case 's': v = URLDecoder.decode(value, StandardCharsets.UTF_8); break;
                    default: continue;
                }
                all.put(line.substring(0, at), v);
            } catch (IllegalArgumentException ignored) {
                // Then it starts the way it would without that setting.
            }
        }
        return all;
    }

    public static long revision(Map<String, ?> all) {
        Object when = all.get(Prefs.REVISION);
        return when instanceof Long ? (Long) when : 0;
    }
}
