package com.ryn.keyflaw.plugins;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Narrow bridge from the native Keyflaw editor composition to built-in plugins.
 * References are weak so opening a plugin cannot keep a closed project alive.
 */
public final class MatterMotionBridge {
    private static volatile WeakReference<Object> layerList = new WeakReference<>(null);
    private static volatile WeakReference<Object> transformStore = new WeakReference<>(null);
    private static volatile WeakReference<Object> keyframeStore = new WeakReference<>(null);
    private static volatile WeakReference<Object> selectedIdsState = new WeakReference<>(null);
    private static volatile WeakReference<Object> composition = new WeakReference<>(null);
    private static volatile List<UndoLayer> lastUndo = null;

    private static final class UndoLayer {
        final String id;
        final Object[] properties;
        final List<Object>[] tracks;
        final Object[] transformProperties;
        final float[] transformValues;
        @SuppressWarnings("unchecked")
        UndoLayer(String id, Object[] properties, List<?>[] tracks, Object[] transformProperties, float[] transformValues) {
            this.id=id; this.properties=properties; this.tracks=new List[tracks.length];
            for(int i=0;i<tracks.length;i++) this.tracks[i]=new ArrayList<Object>((List<Object>)tracks[i]);
            this.transformProperties=transformProperties; this.transformValues=transformValues;
        }
    }

    private MatterMotionBridge() {}

    public static void bind(Object layers, Object transforms, Object keyframes, Object selectedIds) {
        if (layers != null) layerList = new WeakReference<>(layers);
        if (transforms != null) transformStore = new WeakReference<>(transforms);
        if (keyframes != null) {
            Object previous = keyframeStore.get();
            if (previous != null && previous != keyframes) lastUndo = null;
            keyframeStore = new WeakReference<>(keyframes);
        }
        if (selectedIds != null) selectedIdsState = new WeakReference<>(selectedIds);
    }

    public static void bindComposition(Object value) {
        if (value != null) composition = new WeakReference<>(value);
    }

    public static int compositionWidth() { return callInt(composition.get(), "JRlVn4f"); }
    public static int compositionHeight() { return callInt(composition.get(), "cXGPd"); }
    public static int compositionFps() { return callInt(composition.get(), "v1mQyGQ4"); }

    public static String compositionSummary() {
        int w = compositionWidth(), h = compositionHeight(), fps = compositionFps();
        return w > 0 && h > 0 ? "Composition: " + w + " × " + h + " · " + fps + " fps" : "Composition details unavailable";
    }

    private static int callInt(Object target, String method) {
        if (target == null) return 0;
        try {
            Object value = target.getClass().getMethod(method).invoke(target);
            return value instanceof Number ? ((Number)value).intValue() : 0;
        } catch (Throwable ignored) { return 0; }
    }

    public static List<String> selectedLayerLabels() {
        try {
            Class<?> helper = Class.forName("com.ryn.keyflaw.clipboard.KeyflawPresetEffectsHelper");
            Method get = helper.getMethod("getSelectedSheetLayers");
            Object result = get.invoke(null);
            if (!(result instanceof List)) return Collections.emptyList();
            List<String> labels = new ArrayList<>();
            for (Object layer : (List<?>) result) {
                if (layer == null) continue;
                String id = callString(layer, "URJ8dKDdJ");
                String name = callString(layer, "CndAFIXdM");
                if (name.length() == 0) name = id;
                if (name.length() == 0) name = "Layer";
                labels.add(name + (id.length() == 0 ? "" : "  ·  " + id));
            }
            return labels;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    public static List<String> selectedLayerIds() {
        try {
            Class<?> helper = Class.forName("com.ryn.keyflaw.clipboard.KeyflawPresetEffectsHelper");
            Object result = helper.getMethod("getSelectedSheetLayers").invoke(null);
            if (!(result instanceof List)) return Collections.emptyList();
            List<String> ids = new ArrayList<>();
            for (Object layer : (List<?>) result) {
                String id = layer == null ? "" : callString(layer, "URJ8dKDdJ");
                if (id.length() > 0) ids.add(id);
            }
            return ids;
        } catch (Throwable ignored) { return Collections.emptyList(); }
    }

    public static boolean hasNativeUndo() { return lastUndo != null && !lastUndo.isEmpty(); }

    public static synchronized int bakeNative(String[] layerIds, long[] times, float[][] xPixels, float[][] yPixels) throws Exception {
        Object keys=keyframeStore.get(), transforms=transformStore.get();
        if(keys==null||transforms==null)throw new IllegalStateException("The Keyflaw editor is no longer connected");
        if(layerIds==null||times==null||xPixels==null||yPixels==null)throw new IllegalArgumentException("Missing bake tracks");
        if(xPixels.length<layerIds.length||yPixels.length<layerIds.length)throw new IllegalArgumentException("Not enough body tracks");
        Class<?> keyClass=Class.forName("LVUGjXn"), transformClass=Class.forName("LoCgoyQK");
        Class<?> keyPropClass=Class.forName("rCEYVi"), transformPropClass=Class.forName("LoFFN83ek");
        Class<?> frameClass=Class.forName("fzZL6");
        java.lang.reflect.Constructor<?> frameCtor=frameClass.getConstructor(long.class,float.class,float.class,float.class,float.class,float.class,float.class);
        java.lang.reflect.Method getTrack=keyClass.getMethod("CndAFIXdM",String.class,keyPropClass);
        java.lang.reflect.Method setTrack=keyClass.getMethod("l5z18uwsb",String.class,keyPropClass,List.class);
        java.lang.reflect.Method getTransform=transformClass.getMethod("fzZ6OQ2f",String.class,transformPropClass);
        java.lang.reflect.Method setTransform=transformClass.getMethod("URJ8dKDdJ",String.class,transformPropClass,float.class);
        java.lang.reflect.Method importTracks=Class.forName("WHNQv").getMethod("c03f0n",keyClass,transformClass,String.class,List.class);

        String[] keyNames={"S0kCW1EOq","uRBL19FxQ","HIaYuaO","K1GLKUE","KY6znr","SZCC6Zxc"};
        String[] transformNames={"POSITION_X","POSITION_Y","POSITION_Z","ROTATION_X","ROTATION_Y","ROTATION"};
        Object[] keyProps=new Object[keyNames.length], transformProps=new Object[transformNames.length];
        for(int i=0;i<keyNames.length;i++)keyProps[i]=keyPropClass.getField(keyNames[i]).get(null);
        for(int i=0;i<transformNames.length;i++)transformProps[i]=transformPropClass.getField(transformNames[i]).get(null);

        List<UndoLayer> backup=new ArrayList<>();
        for(int i=0;i<layerIds.length;i++){
            if(layerIds[i]==null||layerIds[i].length()==0||xPixels[i].length!=times.length||yPixels[i].length!=times.length)throw new IllegalArgumentException("Invalid target layer or frame count");
            List<?>[] tracks=new List<?>[keyProps.length];
            for(int p=0;p<keyProps.length;p++){
                Object value=getTrack.invoke(keys,layerIds[i],keyProps[p]);
                tracks[p]=value instanceof List?new ArrayList<>((List<?>)value):new ArrayList<>();
            }
            float[] values=new float[transformProps.length];
            for(int p=0;p<transformProps.length;p++)values[p]=((Number)getTransform.invoke(transforms,layerIds[i],transformProps[p])).floatValue();
            backup.add(new UndoLayer(layerIds[i],keyProps,tracks,transformProps,values));
        }

        try {
            for(int i=0;i<layerIds.length;i++){
                float z=((Number)getTransform.invoke(transforms,layerIds[i],transformProps[2])).floatValue();
                float rx=((Number)getTransform.invoke(transforms,layerIds[i],transformProps[3])).floatValue();
                float ry=((Number)getTransform.invoke(transforms,layerIds[i],transformProps[4])).floatValue();
                float rot=((Number)getTransform.invoke(transforms,layerIds[i],transformProps[5])).floatValue();
                List<Object> frames=new ArrayList<>(times.length);
                for(int f=0;f<times.length;f++)frames.add(frameCtor.newInstance(times[f],xPixels[i][f],yPixels[i][f],z,rx,ry,rot));
                importTracks.invoke(null,keys,transforms,layerIds[i],frames);
            }
            lastUndo=backup;
            return layerIds.length;
        } catch(Throwable failure) {
            restoreNative(backup,keys,transforms,setTrack,setTransform);
            if(failure instanceof java.lang.reflect.InvocationTargetException && ((java.lang.reflect.InvocationTargetException)failure).getCause()!=null)failure=((java.lang.reflect.InvocationTargetException)failure).getCause();
            if(failure instanceof Exception)throw (Exception)failure;
            throw new Exception("Native Keyflaw bake failed",failure);
        }
    }

    public static synchronized int undoLastNativeBake() throws Exception {
        List<UndoLayer> backup=lastUndo;
        if(backup==null||backup.isEmpty())return 0;
        Object keys=keyframeStore.get(),transforms=transformStore.get();
        if(keys==null||transforms==null)throw new IllegalStateException("The Keyflaw editor is no longer connected");
        Class<?> keyClass=Class.forName("LVUGjXn"),transformClass=Class.forName("LoCgoyQK");
        restoreNative(backup,keys,transforms,keyClass.getMethod("l5z18uwsb",String.class,Class.forName("rCEYVi"),List.class),transformClass.getMethod("URJ8dKDdJ",String.class,Class.forName("LoFFN83ek"),float.class));
        lastUndo=null;
        return backup.size();
    }

    private static void restoreNative(List<UndoLayer> backup,Object keys,Object transforms,java.lang.reflect.Method setTrack,java.lang.reflect.Method setTransform)throws Exception{
        for(UndoLayer item:backup){
            for(int p=0;p<item.properties.length;p++)setTrack.invoke(keys,item.id,item.properties[p],item.tracks[p]);
            for(int p=0;p<item.transformProperties.length;p++)setTransform.invoke(transforms,item.id,item.transformProperties[p],item.transformValues[p]);
        }
    }

    public static int selectedLayerCount() {
        return selectedLayerLabels().size();
    }

    public static boolean isEditorBound() {
        return layerList.get() != null && transformStore.get() != null && keyframeStore.get() != null;
    }

    public static String selectionSummary() {
        if (!isEditorBound()) return "Open a project in Keyflaw first to expose its live layer context.";
        List<String> labels = selectedLayerLabels();
        if (labels.isEmpty()) return "Editor connected · no layers selected.";
        StringBuilder b = new StringBuilder("Selected in Keyflaw: ");
        for (int i = 0; i < labels.size(); i++) {
            if (i > 0) b.append(", ");
            b.append(labels.get(i));
        }
        return b.toString();
    }

    private static String callString(Object target, String method) {
        try {
            Object value = target.getClass().getMethod(method).invoke(target);
            return value == null ? "" : String.valueOf(value);
        } catch (Throwable ignored) {
            return "";
        }
    }
}
