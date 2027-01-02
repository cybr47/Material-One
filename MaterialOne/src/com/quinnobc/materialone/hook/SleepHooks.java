package com.quinnobc.materialone.hook;

import android.content.Context;
import android.opengl.GLES20;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Status;
import com.quinnobc.materialone.core.Version;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedHelpers;

/**
 * Turning the screen off: the dark comes down from the top and the last light goes out at the bottom, the way it comes on.
 *
 * This isn't SystemUI but Android's own process. It takes a picture of the screen, shows that on top of everything and makes
 * it darker with a small program for the graphics chip, 320 ms long. Only that program is replaced. The picture, the timing
 * and when the screen really goes off are One UI's. If ours doesn't fit or doesn't compile, One UI's own runs.
 */
final class SleepHooks {
    private static final String FADE = "com.android.server.display.ColorFade";
    /** Samsung's own way of fading. The others are for proximity, folding and the like. */
    private static final int SAMSUNG = 3;
    private static final long SETTLED = 3000;

    /**
     * The shape is the one of LiftReveal, which SystemUI uses when the screen comes on: a light below the screen that gets lower
     * and narrower. "opacity" runs from 1 to 0 on One UI's curve. The first formula gives it a Pixel's timing, measured from a 120 fps
     * recording: a little later than One UI at first, and then quicker. The other two turn that into the light's
     * height, up to the point where the last bit of the screen is dark. They're within 4% of the real thing. At 1 nothing is changed at
     * all, because the picture is on screen for a few frames before it starts to move.
     */
    private static final String PROGRAM = "#extension GL_OES_EGL_image_external : require\n"
            + "precision highp float;\n"
            + "uniform samplerExternalOES texUnit;\n"
            + "uniform float opacity;\n"
            + "varying vec2 UV;\n"
            + "void main() {\n"
            + "    float q = clamp(1.0 - opacity, 0.0, 1.0);\n"
            + "    q = clamp(q * (0.572 + q * (-1.252 + q * (3.434 - 1.754 * q))), 0.0, 1.0);\n"
            + "    float o = 1.0 - q, s = sqrt(o);\n"
            + "    float light = 0.024 + s * (0.133 + s * (2.422 + s * (-6.367 + s * (9.197 - 4.409 * s))));\n"
            + "    float start = o < 1.0 ? min(1.0, 4.5 * pow(1.0 - o, 0.75)) : 0.0;\n"
            + "    float wide = 0.5 + 2.0 * max(0.0, (light - 0.35) / 0.65), high = 0.1 + 2.0 * light;\n"
            + "    vec2 at = @;\n"
            + "    float dark = start * min(1.0, length(vec2((at.x - 0.5) / wide, (at.y - 1.15) / high)));\n"
            + "    gl_FragColor = vec4(texture2D(texUnit, UV).rgb * (1.0 - dark) * min(1.0, o * 400.0), 1.0);\n"
            + "}\n";
    /** The picture is as the screen was built. This is where a point of it is for someone who has turned the phone. */
    private static final String[] TURNED = {"UV", "vec2(UV.y, 1.0 - UV.x)", "1.0 - UV", "vec2(1.0 - UV.y, UV.x)"};

    private static XSharedPreferences prefs;
    private static final SleepGuard guard = new SleepGuard(new File("/data/system", "materialone_screen_off"));
    /** Set while One UI builds the program for its own fade. */
    private static String next;
    private static Boolean fits;
    private static int state = -1;
    private static boolean told;

    static void hook(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> fade = XposedHelpers.findClass(FADE, loader);
        Field mode = XposedHelpers.findField(fade, "mMode"), id = XposedHelpers.findField(fade, "mDisplayId"), displays = XposedHelpers.findField(fade, "mDisplayManagerInternal");
        Method info = displays.getType().getMethod("getDisplayInfo", int.class);
        info.setAccessible(true);
        Field rotation = XposedHelpers.findField(info.getReturnType(), "rotation");
        prefs = new XSharedPreferences(Entry.PACKAGE, Prefs.FILE);
        Calls.hook(fade, "initGLShaders", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                next = null;
                Entry.guardOnce("turning the screen off", () -> {
                    if (mode.getInt(param.thisObject) != SAMSUNG || !wanted()) return;
                    // One UI has just asked the same, on this thread.
                    Object now = info.invoke(displays.get(param.thisObject), id.getInt(param.thisObject));
                    next = program(now == null ? 0 : rotation.getInt(now));
                });
            }
        });
        // (context, which file, what kind); gives back its number
        Calls.hook(fade, "loadShader", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (next == null || (Integer) param.args[2] != GLES20.GL_FRAGMENT_SHADER) return;
                String ours = next;
                next = null;
                Entry.guardOnce("turning the screen off", () -> {
                    if (!fits((Context) param.args[0], (Integer) param.args[1])) return;
                    guard.begin();
                    int made = build(ours);
                    after();
                    if (made == 0) return;
                    param.setResult(made);
                    if (told) return;
                    told = true;
                    Entry.log("the screen goes dark from the top down");
                });
            }
        });
        Entry.guard("screen-off state", () -> {
            guard.read(stamp());
            say(guard.tripped() ? Status.PAUSED : Status.ON);
        });
        Entry.log("waiting in Android itself for the screen to turn off" + (guard.tripped() ? ", but it went wrong twice, so One UI's own fade stays" : ""));
    }

    static String program(int turned) { return PROGRAM.replace("@", TURNED[turned & 3]); }

    /** Looked up every time, so the switch in the app works right away. */
    private static boolean wanted() {
        if (prefs.hasFileChanged()) prefs.reload();
        guard.read(stamp());
        say(guard.tripped() ? Status.PAUSED : Status.ON);
        return !guard.tripped() && prefs.getBoolean(Prefs.MASTER, true) && prefs.getBoolean(Prefs.SLEEP, true);
    }

    private static String stamp() { return Version.CODE + ":" + prefs.getInt(Prefs.RETRY, 0) + ":" + Integer.toHexString(String.valueOf(Build.FINGERPRINT).hashCode()); }

    /** An update of One UI may hand over its numbers under other names. */
    private static boolean fits(Context context, int file) throws Exception {
        if (fits == null) {
            try (InputStream in = context.getResources().openRawResource(file)) {
                String stock = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                fits = stock.contains("uniform samplerExternalOES texUnit;") && stock.contains("uniform float opacity;") && stock.contains("varying vec2 UV;");
            }
            if (!fits) Entry.log("One UI fades the screen in a new way, so that's left alone");
        }
        return fits;
    }

    private static int build(String program) {
        int shader = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER);
        if (shader == 0) return 0;
        GLES20.glShaderSource(shader, program);
        GLES20.glCompileShader(shader);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] != 0) return shader;
        Entry.log("the graphics chip doesn't take our fade: " + GLES20.glGetShaderInfoLog(shader));
        GLES20.glDeleteShader(shader);
        fits = false;
        return 0;
    }

    private static void after() {
        Looper here = Looper.myLooper();
        new Handler(here == null ? Looper.getMainLooper() : here).postDelayed(guard::fine, SETTLED);
    }

    /** For the app, which can't ask this process anything. It's gone after a restart. */
    private static void say(int now) {
        if (now == state) return;
        state = now;
        Entry.guardOnce("screen-off state", () -> XposedHelpers.callStaticMethod(Class.forName("android.os.SystemProperties"), "set", Status.SYSTEM, Version.CODE + ":" + Version.NAME + ":" + now));
    }

    private SleepHooks() {}
}
