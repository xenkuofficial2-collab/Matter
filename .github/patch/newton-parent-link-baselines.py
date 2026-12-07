#!/usr/bin/env python3
"""Persist parent/child reference poses when a Follow Parent relationship is created."""
from pathlib import Path

bridge = Path("matterae-original/android/PuppetParentFollowBridge.java")
s = bridge.read_text(encoding="utf-8")

old_load = """            manualParentLinks = Collections.unmodifiableMap(loaded);
            linkBaselines.clear();
"""
new_load = """            manualParentLinks = Collections.unmodifiableMap(loaded);
            linkBaselines.clear();
            // The reference pose belongs to the saved relationship. Do not infer it
            // from the first frame rendered after reopening or seeking a project.
            for (Map.Entry<String,String> entry : loaded.entrySet()) {
                String child = entry.getKey(), parent = entry.getValue();
                float[] parentPose = readStoredPose(preferences, baselineKey(child, "parent"));
                float[] childPose = readStoredPose(preferences, baselineKey(child, "child"));
                if (validPose(parentPose) && validPose(childPose))
                    linkBaselines.put(child, new LinkBaseline(parent, parentPose, childPose));
            }
"""
if old_load in s:
    s = s.replace(old_load, new_load, 1)
elif "readStoredPose(preferences, baselineKey(child, \"parent\"))" not in s:
    raise SystemExit("Parent-link load block changed; cannot safely restore reference poses")

old_setter = """    /** Persist or remove a link. Cycles are rejected before preferences are changed. */
    public static void setParentLink(Context context, String childId, String parentId) {
        if (context == null || childId == null || childId.trim().isEmpty())
            throw new IllegalArgumentException("A child layer is required");
        childId = childId.trim();
        parentId = parentId == null ? null : parentId.trim();
        if (parentId != null && parentId.isEmpty()) parentId = null;
        if (childId.equals(parentId)) throw new IllegalArgumentException("A layer cannot follow itself");
        synchronized (LINK_LOCK) {
            Map<String,String> next = new HashMap<String,String>(manualParentLinks);
            if (parentId == null) next.remove(childId); else next.put(childId, parentId);
            if (hasParentCycle(childId, next)) throw new IllegalArgumentException("That link would create a parent cycle");
            SharedPreferences preferences = context.getApplicationContext()
                    .getSharedPreferences(LINK_PREFS, Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = preferences.edit();
            String key = LINK_PREFIX + childId;
            if (parentId == null) editor.remove(key); else editor.putString(key, parentId);
            editor.apply();
            manualParentLinks = Collections.unmodifiableMap(next);
            linkBaselines.remove(childId);
        }
    }

"""
new_setter = """    /** Persist/remove a link together with the pose at which the relationship was made. */
    public static void setParentLink(Context context, String childId, String parentId,
                                     float[] parentPose, float[] childPose) {
        if (context == null || childId == null || childId.trim().isEmpty())
            throw new IllegalArgumentException("A child layer is required");
        childId = childId.trim();
        parentId = parentId == null ? null : parentId.trim();
        if (parentId != null && parentId.isEmpty()) parentId = null;
        if (childId.equals(parentId)) throw new IllegalArgumentException("A layer cannot follow itself");
        if (parentId != null && (!validPose(parentPose) || !validPose(childPose)))
            throw new IllegalArgumentException("Could not read both layer reference transforms");
        synchronized (LINK_LOCK) {
            Map<String,String> next = new HashMap<String,String>(manualParentLinks);
            if (parentId == null) next.remove(childId); else next.put(childId, parentId);
            if (hasParentCycle(childId, next)) throw new IllegalArgumentException("That link would create a parent cycle");
            SharedPreferences preferences = context.getApplicationContext()
                    .getSharedPreferences(LINK_PREFS, Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = preferences.edit();
            String key = LINK_PREFIX + childId;
            if (parentId == null) {
                editor.remove(key);
                removeStoredPose(editor, baselineKey(childId, "parent"));
                removeStoredPose(editor, baselineKey(childId, "child"));
            } else {
                editor.putString(key, parentId);
                writeStoredPose(editor, baselineKey(childId, "parent"), parentPose);
                writeStoredPose(editor, baselineKey(childId, "child"), childPose);
            }
            editor.apply();
            manualParentLinks = Collections.unmodifiableMap(next);
            if (parentId == null) linkBaselines.remove(childId);
            else linkBaselines.put(childId, new LinkBaseline(parentId, parentPose, childPose));
        }
    }

    private static String baselineKey(String childId, String role) {
        return "baseline." + childId + "." + role + ".";
    }

    private static float[] readStoredPose(SharedPreferences preferences, String prefix) {
        String[] names = {"x", "y", "scaleX", "scaleY", "rotation"};
        float[] pose = new float[names.length];
        for (int i=0;i<names.length;i++) {
            String key = prefix + names[i];
            if (!preferences.contains(key)) return null;
            pose[i] = preferences.getFloat(key, Float.NaN);
        }
        return validPose(pose) ? pose : null;
    }

    private static void writeStoredPose(SharedPreferences.Editor editor, String prefix, float[] pose) {
        editor.putFloat(prefix+"x",pose[0]).putFloat(prefix+"y",pose[1])
                .putFloat(prefix+"scaleX",pose[2]).putFloat(prefix+"scaleY",pose[3])
                .putFloat(prefix+"rotation",pose[4]);
    }

    private static void removeStoredPose(SharedPreferences.Editor editor, String prefix) {
        editor.remove(prefix+"x").remove(prefix+"y").remove(prefix+"scaleX")
                .remove(prefix+"scaleY").remove(prefix+"rotation");
    }

"""
if old_setter in s:
    s = s.replace(old_setter, new_setter, 1)
elif "public static void setParentLink(Context context, String childId, String parentId," not in s:
    raise SystemExit("Parent-link setter changed; cannot safely persist its reference poses")

old_baseline = """        LinkBaseline(String parentId,float[] parentPose,float[] childPose) {
            this.parentId=parentId;this.parentPose=parentPose;this.childPose=childPose;
        }
"""
new_baseline = """        LinkBaseline(String parentId,float[] parentPose,float[] childPose) {
            this.parentId=parentId;
            this.parentPose=parentPose==null?null:parentPose.clone();
            this.childPose=childPose==null?null:childPose.clone();
        }
"""
if old_baseline in s:
    s = s.replace(old_baseline, new_baseline, 1)
elif "this.parentPose=parentPose==null?null:parentPose.clone();" not in s:
    raise SystemExit("LinkBaseline constructor changed")

bridge.write_text(s, encoding="utf-8")

ui = Path("matterae-original/android/PluginsActivity.java")
u = ui.read_text(encoding="utf-8")
old_call = "                    PuppetParentFollowBridge.setParentLink(PluginsActivity.this,body.targetLayerId,parentId);"
new_call = """                    MatterMotionBridge.ProjectLayer childLayer=projectLayer(body.targetLayerId);
                    MatterMotionBridge.ProjectLayer parentLayer=parentId==null?null:projectLayer(parentId);
                    PuppetParentFollowBridge.setParentLink(PluginsActivity.this,body.targetLayerId,
                            parentId,layerPose(parentLayer),layerPose(childLayer));"""
if old_call in u:
    u = u.replace(old_call, new_call, 1)
elif "parentId,layerPose(parentLayer),layerPose(childLayer)" not in u:
    raise SystemExit("Follow Parent UI callback changed; cannot pass reference poses")

layer_name = """    private String layerName(String id) {
"""
helpers = """    private MatterMotionBridge.ProjectLayer projectLayer(String id) {
        if(id==null)return null;
        for(MatterMotionBridge.ProjectLayer layer:projectLayers)
            if(layer!=null&&id.equals(layer.id))return layer;
        return null;
    }

    private float[] layerPose(MatterMotionBridge.ProjectLayer layer) {
        if(layer==null)return null;
        return new float[]{layer.x,layer.y,layer.scaleX,layer.scaleY,layer.rotation};
    }

"""
if layer_name in u and "private MatterMotionBridge.ProjectLayer projectLayer(String id)" not in u:
    u = u.replace(layer_name, helpers + layer_name, 1)
elif "private MatterMotionBridge.ProjectLayer projectLayer(String id)" not in u:
    raise SystemExit("Follow Parent UI helper insertion point changed")

ui.write_text(u, encoding="utf-8")
print("Parent link reference-pose persistence patch: PASS")
