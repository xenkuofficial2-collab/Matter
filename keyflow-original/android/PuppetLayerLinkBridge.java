package com.ryn.keyflaw.plugins;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Whole-layer Puppet Link storage and composite-source routing.
 * The target layer is rendered in the source layer's existing Puppet mesh so
 * its pins and Sway/bounce affect the combined artwork without changing either
 * layer's independent composition transform.
 */
public final class PuppetLayerLinkBridge {
    private static final String PREFS = "keyflaw_puppet_layer_links";
    private static final String TARGET_PREFIX = "target:";
    private static volatile String activeSourceId;
    private static volatile String activeSourceName;

    private PuppetLayerLinkBridge() { }

    public static void captureTarget(Object layer) {
        String id = PuppetGroupMeshBridge.layerId(layer);
        if (id == null || id.trim().isEmpty()) return;
        activeSourceId = id;
        activeSourceName = PuppetGroupMeshBridge.layerName(layer);
    }

    public static boolean isGroupSource(Object layer) {
        if (layer == null) return false;
        try {
            Object source = field(layer, "JRlVn4f");
            return source != null && "CWUidU".equals(source.getClass().getSimpleName());
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isCompositeSource(Object layer) {
        if (layer == null) return false;
        if (isGroupSource(layer)) return true;
        String sourceId = PuppetGroupMeshBridge.layerId(layer);
        return sourceId != null && !linkedTargetIds(sourceId).isEmpty();
    }

    public static List<String> linkedTargetIds(String sourceId) {
        if (sourceId == null || sourceId.trim().isEmpty()) return Collections.emptyList();
        SharedPreferences prefs = preferences();
        if (prefs == null) return Collections.emptyList();
        Map<String, ?> values = prefs.getAll();
        ArrayList<String> ids = new ArrayList<String>();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            if (!entry.getKey().startsWith(TARGET_PREFIX)) continue;
            if (sourceId.equals(entry.getValue())) {
                String targetId = entry.getKey().substring(TARGET_PREFIX.length());
                if (!targetId.isEmpty()) ids.add(targetId);
            }
        }
        Collections.sort(ids);
        return ids;
    }

    public static String sourceForTarget(String targetId) {
        if (targetId == null || targetId.trim().isEmpty()) return null;
        SharedPreferences prefs = preferences();
        return prefs == null ? null : prefs.getString(TARGET_PREFIX + targetId, null);
    }

    public static boolean linkTarget(String sourceId, String targetId) {
        if (sourceId == null || targetId == null || sourceId.trim().isEmpty()
                || targetId.trim().isEmpty() || sourceId.equals(targetId)) return false;
        if (wouldCreateCycle(sourceId, targetId)) return false;
        SharedPreferences prefs = preferences();
        if (prefs == null) return false;
        return prefs.edit().putString(TARGET_PREFIX + targetId, sourceId).commit();
    }

    public static boolean unlinkTarget(String targetId, String sourceId) {
        if (targetId == null || targetId.trim().isEmpty()) return false;
        SharedPreferences prefs = preferences();
        if (prefs == null) return false;
        String existing = prefs.getString(TARGET_PREFIX + targetId, null);
        if (existing == null || (sourceId != null && !sourceId.equals(existing))) return false;
        return prefs.edit().remove(TARGET_PREFIX + targetId).commit();
    }

    private static boolean wouldCreateCycle(String sourceId, String targetId) {
        Set<String> seen = new HashSet<String>();
        String cursor = sourceId;
        while (cursor != null && seen.add(cursor)) {
            if (targetId.equals(cursor)) return true;
            cursor = sourceForTarget(cursor);
        }
        return false;
    }

    public static void open() {
        try {
            String sourceId = activeSourceId;
            if (sourceId == null || sourceId.isEmpty()) return;
            Context context = context();
            if (context == null) return;
            Intent intent = new Intent(context, PuppetLayerLinkActivity.class);
            intent.putExtra("puppet_source_id", sourceId);
            intent.putExtra("puppet_source_name",
                    activeSourceName == null ? "Puppet source" : activeSourceName);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable error) {
            System.err.println("Puppet Link launch failed: " + error.getClass().getSimpleName());
        }
    }

    static Context context() {
        try {
            Object value = Class.forName("com.ryn.keyflaw.firebase.UserScreenHelper")
                    .getMethod("getContext").invoke(null);
            if (value instanceof Context) return (Context) value;
        } catch (Throwable ignored) { }
        try {
            Object value = Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            return value instanceof Context ? (Context) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static SharedPreferences preferences() {
        Context context = context();
        return context == null ? null : context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Object field(Object target, String name) throws Exception {
        if (target == null) return null;
        try { return target.getClass().getField(name).get(target); }
        catch (NoSuchFieldException missing) {
            for (Class<?> type = target.getClass(); type != null && type != Object.class;
                 type = type.getSuperclass()) {
                try {
                    Field value = type.getDeclaredField(name);
                    value.setAccessible(true);
                    return value.get(target);
                } catch (NoSuchFieldException ignored) { }
            }
            return null;
        }
    }
}
