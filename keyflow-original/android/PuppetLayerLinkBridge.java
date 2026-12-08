package com.ryn.keyflaw.plugins;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Whole-layer Puppet Link storage and composite-source routing.
 * Android services are accessed reflectively so the same class can be used by
 * host-side JVM regression tests without loading the Android framework.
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
        try {
            Object prefs = preferences();
            if (prefs == null) return Collections.emptyList();
            Object raw = prefs.getClass().getMethod("getAll").invoke(prefs);
            if (!(raw instanceof Map)) return Collections.emptyList();
            ArrayList<String> ids = new ArrayList<String>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) raw).entrySet()) {
                if (!(entry.getKey() instanceof String)
                        || !((String) entry.getKey()).startsWith(TARGET_PREFIX)) continue;
                if (sourceId.equals(entry.getValue())) {
                    String targetId = ((String) entry.getKey()).substring(TARGET_PREFIX.length());
                    if (!targetId.isEmpty()) ids.add(targetId);
                }
            }
            Collections.sort(ids);
            return ids;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    /**
     * Resolve a target's whole-layer link to the terminal source layer in the
     * composition. The renderer uses this to obtain the source's real Puppet
     * state (mesh, pins and Sway tracks), not merely to draw the source as a child.
     */
    public static Object sharedSourceLayer(Object targetLayer) {
        if (targetLayer == null) return null;
        String targetId = PuppetGroupMeshBridge.layerId(targetLayer);
        if (targetId == null || targetId.trim().isEmpty()) return null;
        try {
            Object prefs = preferences();
            if (prefs == null) return null;
            Object raw = prefs.getClass().getMethod("getAll").invoke(prefs);
            if (!(raw instanceof Map)) return null;
            Map<String, String> mappings = new java.util.HashMap<String, String>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) raw).entrySet()) {
                if (!(entry.getKey() instanceof String)
                        || !((String) entry.getKey()).startsWith(TARGET_PREFIX)
                        || !(entry.getValue() instanceof String)) continue;
                String id = ((String) entry.getKey()).substring(TARGET_PREFIX.length());
                if (!id.isEmpty()) mappings.put(id, (String) entry.getValue());
            }
            String sourceId = resolveSourceId(targetId, mappings);
            if (sourceId == null) return null;
            for (Object candidate : PuppetGroupMeshBridge.frameLayers()) {
                if (sourceId.equals(PuppetGroupMeshBridge.layerId(candidate))) return candidate;
            }
        } catch (Throwable ignored) { }
        return null;
    }

    /** Pure chain resolver, also used by the JVM regression tests. */
    static String resolveSourceId(String targetId, Map<String, String> mappings) {
        if (targetId == null || mappings == null) return null;
        Set<String> seen = new HashSet<String>();
        String cursor = targetId;
        String source = null;
        while (cursor != null) {
            if (!seen.add(cursor)) return null;
            String next = mappings.get(cursor);
            if (next == null || next.trim().isEmpty()) return source;
            source = next;
            cursor = next;
        }
        return source;
    }

    public static String sourceForTarget(String targetId) {
        if (targetId == null || targetId.trim().isEmpty()) return null;
        try {
            Object prefs = preferences();
            if (prefs == null) return null;
            return (String) prefs.getClass().getMethod("getString", String.class, String.class)
                    .invoke(prefs, TARGET_PREFIX + targetId, null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean linkTarget(String sourceId, String targetId) {
        if (sourceId == null || targetId == null || sourceId.trim().isEmpty()
                || targetId.trim().isEmpty() || sourceId.equals(targetId)) return false;
        if (wouldCreateCycle(sourceId, targetId)) return false;
        try {
            Object prefs = preferences();
            if (prefs == null) return false;
            Object editor = prefs.getClass().getMethod("edit").invoke(prefs);
            editor.getClass().getMethod("putString", String.class, String.class)
                    .invoke(editor, TARGET_PREFIX + targetId, sourceId);
            return ((Boolean) editor.getClass().getMethod("commit").invoke(editor)).booleanValue();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean unlinkTarget(String targetId, String sourceId) {
        if (targetId == null || targetId.trim().isEmpty()) return false;
        try {
            Object prefs = preferences();
            if (prefs == null) return false;
            String existing = sourceForTarget(targetId);
            if (existing == null || (sourceId != null && !sourceId.equals(existing))) return false;
            Object editor = prefs.getClass().getMethod("edit").invoke(prefs);
            editor.getClass().getMethod("remove", String.class).invoke(editor, TARGET_PREFIX + targetId);
            return ((Boolean) editor.getClass().getMethod("commit").invoke(editor)).booleanValue();
        } catch (Throwable ignored) {
            return false;
        }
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

    /** Launch the selector for the exact Puppet model that owns the Sway panel. */
    public static void openFor(String sourceId) {
        if (sourceId == null || sourceId.trim().isEmpty()) return;
        activeSourceId = sourceId;
        activeSourceName = sourceId;
        try {
            for (Object layer : PuppetGroupMeshBridge.frameLayers()) {
                if (sourceId.equals(PuppetGroupMeshBridge.layerId(layer))) {
                    activeSourceName = PuppetGroupMeshBridge.layerName(layer);
                    break;
                }
            }
        } catch (Throwable ignored) { }
        open();
    }

    public static void open() {
        try {
            String sourceId = activeSourceId;
            if (sourceId == null || sourceId.isEmpty()) return;
            Object context = context();
            if (context == null) return;
            Class<?> contextType = Class.forName("android.content.Context");
            Class<?> intentType = Class.forName("android.content.Intent");
            Class<?> activityType = Class.forName("com.ryn.keyflaw.plugins.PuppetLayerLinkActivity");
            Constructor<?> constructor = intentType.getConstructor(contextType, Class.class);
            Object intent = constructor.newInstance(context, activityType);
            intentType.getMethod("putExtra", String.class, String.class)
                    .invoke(intent, "puppet_source_id", sourceId);
            intentType.getMethod("putExtra", String.class, String.class)
                    .invoke(intent, "puppet_source_name",
                            activeSourceName == null ? "Puppet source" : activeSourceName);
            intentType.getMethod("addFlags", Integer.TYPE).invoke(intent, Integer.valueOf(0x10000000));
            contextType.getMethod("startActivity", intentType).invoke(context, intent);
        } catch (Throwable error) {
            System.err.println("Puppet Link launch failed: " + error.getClass().getSimpleName());
        }
    }

    private static Object context() {
        try {
            Object value = Class.forName("com.ryn.keyflaw.firebase.UserScreenHelper")
                    .getMethod("getContext").invoke(null);
            if (value != null) return value;
        } catch (Throwable ignored) { }
        try {
            return Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object preferences() throws Exception {
        Object context = context();
        if (context == null) return null;
        Class<?> contextType = Class.forName("android.content.Context");
        return contextType.getMethod("getSharedPreferences", String.class, Integer.TYPE)
                .invoke(context, PREFS, Integer.valueOf(0));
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
