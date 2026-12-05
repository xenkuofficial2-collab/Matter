package com.ryn.keyflaw.plugins;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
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
    private static volatile WeakReference<View> editorMoreEntry = new WeakReference<>(null);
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

    /**
     * Adds an editor-only entry point in the unused strip below the project toolbar.
     * The More popup is intentionally a small extensible menu; Plugins is its first item.
     */
    public static void installEditorMoreEntry(Object rawContext) {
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
            View previous = editorMoreEntry.get();
            if (previous != null) {
                if (previous.getParent() == content && previous.getContext() == activity) return;
                if (previous.getParent() instanceof ViewGroup) {
                    ((ViewGroup) previous.getParent()).removeView(previous);
                }
            }

            TextView more = new TextView(activity);
            more.setText("More");
            more.setTextColor(0xfff3f6fb);
            more.setTextSize(12);
            more.setGravity(Gravity.CENTER);
            int horizontal = dp(activity, 12);
            more.setPadding(horizontal, 0, horizontal, 0);
            GradientDrawable background = new GradientDrawable();
            background.setColor(0xff202b3a);
            background.setCornerRadius(dp(activity, 9));
            background.setStroke(dp(activity, 1), 0xff43546b);
            more.setBackground(background);
            more.setElevation(dp(activity, 4));
            more.setContentDescription("More editor features");

            final Activity host = activity;
            more.setOnClickListener(anchor -> {
                PopupMenu popup = new PopupMenu(host, anchor);
                popup.getMenu().add("Plugins").setOnMenuItemClickListener(item -> {
                    if (!host.isFinishing()) PluginsActivity.launch(host);
                    return true;
                });
                popup.show();
            });

            // android.R.id.content begins below the status bar. Keep the pill in the
            // empty horizontal strip under the editor toolbar so it never covers Export,
            // Settings, the project title, or the bottom tool tray.
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    dp(activity, 58), dp(activity, 34), Gravity.TOP | Gravity.RIGHT);
            params.topMargin = dp(activity, 58);
            params.rightMargin = dp(activity, 12);
            content.addView(more, params);
            editorMoreEntry = new WeakReference<>(more);
        } catch (Throwable ignored) {
            // The editor must remain usable if an optional plugin entry cannot attach.
        }
    }

    private static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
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

    /** A lightweight snapshot of a real layer in the currently open Keyflaw project. */
    public static final class ProjectLayer {
        public final String id;
        public final String name;
        public final float x;
        public final float y;
        public final float rotation;

        ProjectLayer(String id, String name, float x, float y, float rotation) {
            this.id=id; this.name=name; this.x=x; this.y=y; this.rotation=rotation;
        }
    }

    /**
     * Returns the real, selectable layers from the open composition. It deliberately
     * does not create demo bodies when the editor has no connected project.
     */
    public static List<ProjectLayer> projectLayers() {
        try {
            Class<?> helper = Class.forName("com.ryn.keyflaw.clipboard.KeyflawPresetEffectsHelper");
            Object result = helper.getMethod("getSelectableProjectLayers").invoke(null);
            if (!(result instanceof List) || ((List<?>) result).isEmpty()) {
                result = helper.getMethod("getSelectedSheetLayers").invoke(null);
            }
            if (!(result instanceof List)) return Collections.emptyList();
            List<ProjectLayer> layers = new ArrayList<>();
            for (Object layer : (List<?>) result) {
                if (layer == null) continue;
                String id = callString(layer, "URJ8dKDdJ");
                if (id.length() == 0) continue;
                String name = callString(layer, "CndAFIXdM");
                if (name.length() == 0) name = "Layer";
                float x = readTransform(id, "POSITION_X");
                float y = readTransform(id, "POSITION_Y");
                float rotation = readTransform(id, "ROTATION");
                layers.add(new ProjectLayer(id, name, x, y, rotation));
            }
            return layers;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private static float readTransform(String id, String propertyName) {
        try {
            Object store = transformStore.get();
            if (store == null) return 0f;
            Class<?> propertyClass = Class.forName("oFFN83ek");
            Object property = propertyClass.getField(propertyName).get(null);
            Object value = store.getClass()
                    .getMethod("fzZ6OQ2f", String.class, propertyClass)
                    .invoke(store, id, property);
            return value instanceof Number ? ((Number) value).floatValue() : 0f;
        } catch (Throwable ignored) {
            return 0f;
        }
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
        Class<?> keyClass=keys.getClass(), transformClass=transforms.getClass();
        Class<?> keyPropClass=Class.forName("rCEYVi"), transformPropClass=Class.forName("oFFN83ek");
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
        Class<?> keyClass=keys.getClass(),transformClass=transforms.getClass();
        restoreNative(backup,keys,transforms,keyClass.getMethod("l5z18uwsb",String.class,Class.forName("rCEYVi"),List.class),transformClass.getMethod("URJ8dKDdJ",String.class,Class.forName("oFFN83ek"),float.class));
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
