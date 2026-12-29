package com.quinnobc.materialone.hook;

import android.app.Dialog;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/** Centres alert dialogs and lines the buttons up at the end, Material style. */
final class DialogHooks {
    private DialogHooks() {}

    static void hook() {
        XposedHelpers.findAndHookMethod(Dialog.class, "show", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Dialog dialog = (Dialog) param.thisObject;
                Window window = dialog.getWindow();
                if (window == null || !isAlert(dialog)) return;
                Entry.guard("dialog", () -> {
                    WindowManager.LayoutParams lp = window.getAttributes();
                    if ((lp.gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM) {
                        lp.gravity = Gravity.CENTER;
                        lp.y = 0;
                        window.setAttributes(lp);
                    }
                    restyle(window.getDecorView());
                });
            }
        });
    }

    static boolean isAlert(Dialog dialog) {
        for (Class<?> c = dialog.getClass(); c != null && c != Dialog.class; c = c.getSuperclass()) {
            String name = c.getName();
            if (name.equals("androidx.appcompat.app.AlertDialog") || name.equals("android.app.AlertDialog")) return true;
        }
        return false;
    }

    static void restyle(View root) {
        View ok = root.findViewById(android.R.id.button1);
        if (ok != null && ok.getParent() instanceof LinearLayout) {
            LinearLayout bar = (LinearLayout) ok.getParent();
            if (bar.getOrientation() == LinearLayout.HORIZONTAL) {
                bar.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                int gap = Math.round(12 * root.getResources().getDisplayMetrics().density);
                for (int i = 0; i < bar.getChildCount(); i++) {
                    View child = bar.getChildAt(i);
                    if (!(child.getLayoutParams() instanceof LinearLayout.LayoutParams)) continue;
                    if (child instanceof TextView) {
                        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) child.getLayoutParams();
                        p.weight = 0;
                        p.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                        p.setMarginStart(gap);
                        child.setLayoutParams(p);
                    } else if ("isDivider".equals(child.getTag())) {
                        child.getLayoutParams().width = 0;
                        child.setAlpha(0);
                    }
                }
            }
        }
        // Material titles are big and regular weight.
        int id = root.getResources().getIdentifier("alertTitle", "id", root.getContext().getPackageName());
        View title = id == 0 ? null : root.findViewById(id);
        if (title instanceof TextView) {
            ((TextView) title).setTypeface(Typeface.create(((TextView) title).getTypeface(), 400, false));
        }
    }
}
