package com.ryn.keyflaw.plugins;

import android.content.Context;
import android.content.SharedPreferences;

/** Applies an opt-in bitrate floor to Keyflaw's existing H.264 export pipeline. */
public final class ExportQualityBridge {
    private ExportQualityBridge() {}

    public static int applyBitrate(int width, int height, int requested) {
        try {
            Context context = (Context) Class.forName("com.ryn.keyflaw.firebase.UserScreenHelper").getMethod("getContext").invoke(null);
            if (context == null) return requested;
            SharedPreferences prefs = context.getSharedPreferences("plugin-registry", Context.MODE_PRIVATE);
            if (!prefs.getBoolean("export.high_quality", false)) return requested;
            long pixels = Math.max(1L, (long) width * (long) height);
            long resolutionFloor = pixels * 8L;
            long boosted = Math.max((long) Math.max(1, requested) * 3L / 2L, resolutionFloor);
            return (int) Math.min(45_000_000L, Math.max((long) Math.max(1, requested), boosted));
        } catch (Throwable ignored) {
            return requested;
        }
    }
}
