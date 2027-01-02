package com.quinnobc.materialone.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Writes a tiny resources.arsc that replaces chosen resources of one package. Android's ResourcesLoader
 * puts it on top of the app's own table, so layouts, styles and code all see the new values.
 */
public final class Table {
    public static final int TYPE_REFERENCE = 0x01;
    public static final int TYPE_DIMENSION = 0x05;
    public static final int TYPE_NUMBER = 0x10;
    public static final int TYPE_INT_COLOR = 0x1c;

    private static final int NIGHT = 0x20;
    private static final int CONFIG_UI_MODE = 0x0200;
    private static final int CONFIG_SIZE = 64;
    /**
     * Smallest widths in dp. "sw1dp" is true on every screen, and it outranks the width, height, landscape and night
     * variants Samsung ships for some of these names, which would otherwise win over a plain value. A few sizes have a
     * "sw412dp-land" variant too, which a tablet or an unfolded phone picks, so sizes are in here a second time.
     */
    private static final int ANY = 1, LARGE = 413;

    private static final class Value {
        final int type, data;
        Value(int type, int data) { this.type = type; this.data = data; }
    }

    /** type id -> entry index -> value; one map per configuration. */
    private final TreeMap<Integer, TreeMap<Integer, Value>> day = new TreeMap<>();
    private final TreeMap<Integer, TreeMap<Integer, Value>> night = new TreeMap<>();
    private int packageId = -1;
    private int count;

    public int size() { return count; }

    public void put(int resId, int type, int data) { put(day, resId, type, data); }

    /** Only used in dark mode; needs a matching {@link #put}. */
    public void putNight(int resId, int type, int data) { put(night, resId, type, data); }

    private void put(TreeMap<Integer, TreeMap<Integer, Value>> map, int resId, int type, int data) {
        int pkg = resId >>> 24;
        if (packageId == -1) packageId = pkg;
        if (packageId != pkg) throw new IllegalArgumentException("mixed packages");
        map.computeIfAbsent((resId >> 16) & 0xff, k -> new TreeMap<>()).put(resId & 0xffff, new Value(type, data));
        count++;
    }

    public byte[] build(String packageName) {
        byte[] values = pool(new ArrayList<>());
        List<String> typeNames = new ArrayList<>();
        int lastType = day.lastKey();
        for (int i = 1; i <= lastType; i++) typeNames.add("t" + i);
        byte[] types = pool(typeNames);
        List<String> keyNames = new ArrayList<>();
        keyNames.add("k");
        byte[] keys = pool(keyNames);

        List<byte[]> chunks = new ArrayList<>();
        int body = 0;
        for (Map.Entry<Integer, TreeMap<Integer, Value>> t : day.entrySet()) {
            TreeMap<Integer, Value> nightValues = night.get(t.getKey());
            int entries = t.getValue().lastKey() + 1;
            chunks.add(spec(t.getKey(), entries, nightValues));
            chunks.add(type(t.getKey(), entries, t.getValue(), 0, ANY));
            if (nightValues != null) chunks.add(type(t.getKey(), entries, nightValues, NIGHT, ANY));
            if (sizes(t.getValue())) chunks.add(type(t.getKey(), entries, t.getValue(), 0, LARGE));
        }
        for (byte[] c : chunks) body += c.length;

        int header = 288;
        int packageSize = header + types.length + keys.length + body;
        int total = 12 + values.length + packageSize;
        ByteBuffer b = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
        b.putShort((short) 0x0002).putShort((short) 12).putInt(total).putInt(1);
        b.put(values);
        int start = b.position();
        b.putShort((short) 0x0200).putShort((short) header).putInt(packageSize).putInt(packageId);
        for (int i = 0; i < 128; i++) b.putChar(i < Math.min(127, packageName.length()) ? packageName.charAt(i) : 0);
        b.putInt(header).putInt(typeNames.size()).putInt(header + types.length).putInt(keyNames.size()).putInt(0);
        if (b.position() - start != header) throw new IllegalStateException("bad header");
        b.put(types).put(keys);
        for (byte[] c : chunks) b.put(c);
        return b.array();
    }

    private static boolean sizes(TreeMap<Integer, Value> values) {
        for (Value v : values.values()) if (v.type == TYPE_DIMENSION) return true;
        return false;
    }

    private static byte[] spec(int typeId, int entries, TreeMap<Integer, Value> nightValues) {
        ByteBuffer b = ByteBuffer.allocate(16 + entries * 4).order(ByteOrder.LITTLE_ENDIAN);
        b.putShort((short) 0x0202).putShort((short) 16).putInt(b.capacity());
        b.put((byte) typeId).put((byte) 0).putShort((short) 0).putInt(entries);
        for (int i = 0; i < entries; i++) b.putInt(nightValues != null && nightValues.containsKey(i) ? CONFIG_UI_MODE : 0);
        return b.array();
    }

    private static byte[] type(int typeId, int entries, TreeMap<Integer, Value> values, int uiMode, int width) {
        int header = 20 + CONFIG_SIZE;
        int start = header + entries * 4;
        ByteBuffer b = ByteBuffer.allocate(start + values.size() * 16).order(ByteOrder.LITTLE_ENDIAN);
        b.putShort((short) 0x0201).putShort((short) header).putInt(b.capacity());
        b.put((byte) typeId).put((byte) 0).putShort((short) 0).putInt(entries).putInt(start);
        byte[] config = new byte[CONFIG_SIZE];
        config[0] = CONFIG_SIZE;
        config[29] = (byte) uiMode;
        config[30] = (byte) width;
        config[31] = (byte) (width >> 8);
        b.put(config);
        int offset = 0;
        for (int i = 0; i < entries; i++) {
            if (values.containsKey(i)) {
                b.putInt(offset);
                offset += 16;
            } else {
                b.putInt(0xffffffff);
            }
        }
        for (Value v : values.values()) {
            b.putShort((short) 8).putShort((short) 0).putInt(0);
            b.putShort((short) 8).put((byte) 0).put((byte) v.type).putInt(v.data);
        }
        return b.array();
    }

    /** UTF-8 string pool. */
    private static byte[] pool(List<String> strings) {
        List<byte[]> encoded = new ArrayList<>();
        int data = 0;
        for (String s : strings) {
            byte[] raw = s.getBytes(StandardCharsets.UTF_8);
            byte[] e = new byte[raw.length + 3];
            e[0] = (byte) s.length();
            e[1] = (byte) raw.length;
            System.arraycopy(raw, 0, e, 2, raw.length);
            encoded.add(e);
            data += e.length;
        }
        int padded = (data + 3) & ~3;
        int start = 28 + strings.size() * 4;
        ByteBuffer b = ByteBuffer.allocate(start + padded).order(ByteOrder.LITTLE_ENDIAN);
        b.putShort((short) 0x0001).putShort((short) 28).putInt(b.capacity());
        b.putInt(strings.size()).putInt(0).putInt(1 << 8).putInt(strings.isEmpty() ? 0 : start).putInt(0);
        int offset = 0;
        for (byte[] e : encoded) {
            b.putInt(offset);
            offset += e.length;
        }
        for (byte[] e : encoded) b.put(e);
        return b.array();
    }
}
