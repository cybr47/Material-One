package com.quinnobc.materialone.draw;

import android.annotation.SuppressLint;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;

import org.xmlpull.v1.XmlPullParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The shapes in a vector drawable. Android paints one of those into a bitmap first, and that bitmap gets blurry as soon as it isn't
 * shown on whole pixels at its own size. Shapes drawn straight to the screen stay sharp at any size.
 */
final class Outline {
    private static final String NS = "http://schemas.android.com/apk/res/android";
    /** Android turns lines into shapes with an error made for pixels, and these units are bigger than that. */
    private static final float FINE = 32;
    private static final Map<Integer, Outline> READ = new ConcurrentHashMap<>();
    private static final Outline NONE = new Outline();

    final List<Path> paths = new ArrayList<>();
    /** How solid each one is, out of 255. */
    final List<Integer> alphas = new ArrayList<>();
    float width, height;

    private Outline() {}

    /** Null for anything but a plain, black vector. */
    static Outline of(Resources res, int id) {
        Outline found = READ.computeIfAbsent(id, i -> {
            try {
                return read(res, i);
            } catch (Exception e) {
                return NONE;
            }
        });
        return found == NONE ? null : found;
    }

    @SuppressLint("ResourceType")
    private static Outline read(Resources res, int id) throws Exception {
        Outline out = new Outline();
        try (XmlResourceParser xml = res.getXml(id)) {
            List<Path> clips = new ArrayList<>();
            // A clip holds until its group ends.
            List<Integer> groups = new ArrayList<>();
            for (int event = xml.next(); event != XmlPullParser.END_DOCUMENT; event = xml.next()) {
                if (event == XmlPullParser.END_TAG && "group".equals(xml.getName())) {
                    int keep = groups.remove(groups.size() - 1);
                    while (clips.size() > keep) clips.remove(clips.size() - 1);
                }
                if (event != XmlPullParser.START_TAG) continue;
                switch (xml.getName()) {
                    case "vector":
                        out.width = xml.getAttributeFloatValue(NS, "viewportWidth", 0);
                        out.height = xml.getAttributeFloatValue(NS, "viewportHeight", 0);
                        if (out.width <= 0 || out.height <= 0 || xml.getAttributeValue(NS, "tint") != null) return NONE;
                        break;
                    case "group":
                        if (xml.getAttributeCount() > (xml.getAttributeValue(NS, "name") == null ? 0 : 1)) return NONE;
                        groups.add(clips.size());
                        break;
                    case "clip-path":
                        clips.add(data(xml));
                        break;
                    case "path":
                        out.add(xml, clips);
                        break;
                    default:
                        return NONE;
                }
            }
        }
        return out.paths.isEmpty() ? NONE : out;
    }

    private void add(XmlResourceParser xml, List<Path> clips) {
        for (String odd : new String[]{"trimPathStart", "trimPathEnd", "trimPathOffset"}) if (xml.getAttributeValue(NS, odd) != null) throw new IllegalArgumentException(odd);
        Path path = data(xml);
        path.setFillType(xml.getAttributeIntValue(NS, "fillType", 0) == 1 ? Path.FillType.EVEN_ODD : Path.FillType.WINDING);
        float width = xml.getAttributeFloatValue(NS, "strokeWidth", 0);
        int fill = solid(xml, "fillColor", "fillAlpha"), stroke = width > 0 ? solid(xml, "strokeColor", "strokeAlpha") : 0;
        if (fill > 0) put(path, fill, clips);
        if (stroke == 0) return;
        Paint pen = new Paint();
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(width * FINE);
        pen.setStrokeCap(Paint.Cap.values()[xml.getAttributeIntValue(NS, "strokeLineCap", 0)]);
        pen.setStrokeJoin(Paint.Join.values()[xml.getAttributeIntValue(NS, "strokeLineJoin", 0)]);
        pen.setStrokeMiter(xml.getAttributeFloatValue(NS, "strokeMiterLimit", 4));
        Path line = new Path(path), traced = new Path();
        line.transform(scale(FINE));
        pen.getFillPath(line, traced);
        traced.transform(scale(1 / FINE));
        put(traced, stroke, clips);
    }

    private void put(Path path, int alpha, List<Path> clips) {
        Path shown = new Path(path);
        for (Path clip : clips) if (!shown.op(clip, Path.Op.INTERSECT)) throw new IllegalArgumentException("clip");
        paths.add(shown);
        alphas.add(alpha);
    }

    private static Matrix scale(float by) {
        Matrix m = new Matrix();
        m.setScale(by, by);
        return m;
    }

    private static Path data(XmlResourceParser xml) {
        String data = xml.getAttributeValue(NS, "pathData");
        if (data == null || data.startsWith("@")) throw new IllegalArgumentException("path");
        return StatusIcons.parse(data);
    }

    /** Only how solid it is counts, since icons are tinted. No color means not drawn. */
    private static int solid(XmlResourceParser xml, String color, String alpha) {
        if (xml.getAttributeValue(NS, color) == null) return 0;
        // Anything that isn't a plain color is a reference, which here is a solid one.
        int argb = xml.getAttributeUnsignedIntValue(NS, color, 0xFF000000);
        return Math.round((argb >>> 24) * xml.getAttributeFloatValue(NS, alpha, 1));
    }
}
