package com.ryn.keyflaw.plugins;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;

/** Connects Keyflow's export-quality preference to both H.264/HEVC encoder paths. */
public final class ExportQualityBridge {
    private static final String PREFS = "plugin-registry";
    private static final String PREF_HIGH_QUALITY = "export.high_quality";
    private static final String EXPORT_CACHE = "export-cache";

    private ExportQualityBridge() {}

    /** Legacy encoder hook: preserve compatibility while assuming the common 30 fps path. */
    public static int applyBitrate(int width, int height, int requested) {
        return applyBitrate(width, height, 30, requested);
    }

    /** Called by the current compatibility exporter with its actual output FPS. */
    public static int applyBitrate(int width, int height, int fps, int requested) {
        try {
            Context context = (Context) Class.forName("com.ryn.keyflaw.firebase.UserScreenHelper")
                    .getMethod("getContext").invoke(null);
            if (context == null) return requested;
            boolean enabled = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getBoolean(PREF_HIGH_QUALITY, false);
            return ExportQualityPolicy.apply(width, height, fps, requested, enabled);
        } catch (Throwable ignored) {
            // A failed optional preference lookup must never block the native exporter.
            return requested;
        }
    }

    /** Persist the switch and invalidate only Keyflaw's cached MP4 results on change. */
    public static void setHighQuality(Context context, boolean enabled) {
        if (context == null) return;
        try {
            Context app = context.getApplicationContext();
            if (app != null) context = app;
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            boolean previous = prefs.getBoolean(PREF_HIGH_QUALITY, false);
            if (previous == enabled) return;
            if (!prefs.edit().putBoolean(PREF_HIGH_QUALITY, enabled).commit()) return;
            clearExportResultCache(context);
        } catch (Throwable ignored) {
            // The UI remains responsive; export falls back to Keyflow's requested bitrate.
        }
    }

    /**
     * Remove only cacheDir/export-cache. This never traverses filesDir, projects,
     * original media, pre-render cache, or any user-selected storage URI.
     */
    static void clearExportResultCache(Context context) {
        if (context == null) return;
        try {
            File cacheDir = context.getCacheDir();
            if (cacheDir == null) return;
            File root = new File(cacheDir, EXPORT_CACHE);
            String cachePath = cacheDir.getCanonicalPath();
            String parentPath = root.getCanonicalFile().getParent();
            if (!cachePath.equals(parentPath) || !EXPORT_CACHE.equals(root.getName())) return;
            deleteTree(root);
        } catch (Throwable ignored) {
            // Cache invalidation is best-effort; never delete outside the app cache.
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        // If a file cannot be removed, leave it in place rather than walking elsewhere.
        file.delete();
    }
}
