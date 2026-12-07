package com.ryn.keyflaw.plugins;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Adds the native Plugins entry to the editor chrome. */
public final class PluginEntryBridge {
    private static volatile View entry;

    private PluginEntryBridge() {}

    public static void install(Object rawContext) {
        try {
            if (!(rawContext instanceof Context)) return;
            Context context = (Context) rawContext;
            Activity activity = null;
            for (int i = 0; i < 12 && context != null; i++) {
                if (context instanceof Activity) {
                    activity = (Activity) context;
                    break;
                }
                if (!(context instanceof ContextWrapper)) break;
                Context next = ((ContextWrapper) context).getBaseContext();
                if (next == context) break;
                context = next;
            }
            if (activity == null || activity.isFinishing()) return;
            ViewGroup content = activity.findViewById(android.R.id.content);
            if (content == null) return;
            View old = entry;
            if (old != null) {
                if (old.getParent() == content && old.getContext() == activity) return;
                if (old.getParent() instanceof ViewGroup) ((ViewGroup) old.getParent()).removeView(old);
            }

            TextView button = new TextView(activity);
            button.setText("▦\nPlugins");
            button.setTextColor(0xfff2f4f7);
            button.setTextSize(11);
            button.setGravity(Gravity.CENTER);
            button.setLineSpacing(dp(activity, 1), 1.0f);
            button.setContentDescription("Open plugins");
            button.setBackground(background(activity, 0xff202b39, 0xff60748a));
            button.setElevation(dp(activity, 5));
            button.setOnClickListener(v -> {
                if (!activity.isFinishing()) PluginsActivity.launch(activity);
            });

            // Align the entry with the editor's lower tool tray, above system navigation.
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    dp(activity, 64), dp(activity, 58), Gravity.BOTTOM | Gravity.END);
            params.bottomMargin = dp(activity, 104);
            params.rightMargin = dp(activity, 12);
            content.addView(button, params);
            entry = button;
        } catch (Throwable ignored) {
            // Editor operation must never depend on the optional plugin entry.
        }
    }

    private static GradientDrawable background(Context c, int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(c, 12));
        d.setStroke(dp(c, 1), stroke);
        return d;
    }

    private static int dp(Context c, float value) {
        return (int) (value * c.getResources().getDisplayMetrics().density + 0.5f);
    }
}
