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
    private static volatile WeakReference<Object> rootLayers = new WeakReference<>(null);
    private static volatile GroupUndo lastGroupUndo = null;
    private static volatile WeakReference<View> editorMoreEntry = new WeakReference<>(null);
    private static volatile List<UndoLayer> lastUndo = null;

    private static final class GroupUndo {
        final Object list, group;
        final List<Object> children;
        final List<Integer> indexes;
        GroupUndo(Object list,Object group,List<Object> children,List<Integer> indexes){
            this.list=list;this.group=group;this.children=children;this.indexes=indexes;
        }
    }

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

    /** The same mutable root-layer collection that backs Keyflaw's timeline. */
    public static void bindRootLayers(Object value) {
        if (value instanceof List) rootLayers = new WeakReference<>(value);
    }

    public static int compositionWidth() { return callInt(composition.get(), "JRlVn4f"); }
    public static int compositionHeight() { return callInt(composition.get(), "cXGPd"); }
    public static int compositionFps() { return callInt(composition.get(), "v1mQyGQ4"); }

    public static String compositionSummary() {
        int w = compositionWidth(), h = compositionHeight(), fps = compositionFps();
        return w > 0 && h > 0 ? "Composition: " + w + " × " + h + " · " + fps + " fps" : "Composition details unavailable";
    }

    /** Snapshot of a native Keyflaw layer, retaining its model for native group nesting. */
    public static final class ProjectLayer {
        public final String id,name,sourcePath,sourceType,textContent;
        public final float x,y,rotation,scaleX,scaleY,width,height;
        public final long inPointMs,outPointMs;
        public final Object model;
        ProjectLayer(Object model,String id,String name,String sourcePath,String sourceType,String textContent,
                     float x,float y,float rotation,float scaleX,float scaleY,float width,float height,
                     long inPointMs,long outPointMs) {
            this.model=model;this.id=id;this.name=name;this.sourcePath=sourcePath;this.sourceType=sourceType;this.textContent=textContent;
            this.x=x;this.y=y;this.rotation=rotation;this.scaleX=scaleX;this.scaleY=scaleY;
            this.width=width;this.height=height;this.inPointMs=inPointMs;this.outPointMs=outPointMs;
        }
    }

    private static Object field(Object target,String name) {
        if(target==null)return null;
        try { Field f=target.getClass().getField(name);return f.get(target); }
        catch(Throwable ignored) {
            try { Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target); }
            catch(Throwable ignoredAgain){return null;}
        }
    }
    private static String fieldString(Object target,String name) {
        Object value=field(target,name);return value==null?"":String.valueOf(value);
    }
    private static float fieldFloat(Object target,String name,float fallback) {
        Object value=field(target,name);return value instanceof Number?((Number)value).floatValue():fallback;
    }
    private static long fieldLong(Object target,String name,long fallback) {
        Object value=field(target,name);return value instanceof Number?((Number)value).longValue():fallback;
    }
    private static float boundsValue(Object bounds,String method,float fallback) {
        if(bounds==null)return fallback;
        try {Object value=bounds.getClass().getMethod(method).invoke(bounds);return value instanceof Number?((Number)value).floatValue():fallback;}
        catch(Throwable ignored){return fallback;}
    }

    /** Real project layers come from Keyflaw's current layer model list, not guessed demo data. */
    public static List<ProjectLayer> projectLayers() {
        try {
            Class<?> helper=Class.forName("com.ryn.keyflaw.clipboard.KeyflawPresetEffectsHelper");
            Object result=helper.getMethod("getSelectableProjectLayers").invoke(null);
            if(!(result instanceof List))return Collections.emptyList();
            List<ProjectLayer> out=new ArrayList<>();
            for(Object model:(List<?>)result) {
                if(model==null)continue;
                String id=fieldString(model,"fzZ6OQ2f");
                if(id.length()==0)continue;
                String name=fieldString(model,"v1mQyGQ4");
                if(name.length()==0)name="Layer";
                Object transform=field(model,"l5z18uwsb");
                float x=fieldFloat(transform,"fzZ6OQ2f",Float.NaN);
                float y=fieldFloat(transform,"v1mQyGQ4",Float.NaN);
                float sx=fieldFloat(transform,"cXGPd",1f);
                float sy=fieldFloat(transform,"JRlVn4f",1f);
                float rotation=fieldFloat(transform,"l5z18uwsb",0f);
                if(Float.isNaN(x))x=readTransform(id,"POSITION_X",0f);
                if(Float.isNaN(y))y=readTransform(id,"POSITION_Y",0f);
                rotation=readTransform(id,"ROTATION",rotation);

                Object source=field(model,"JRlVn4f");
                String sourceType=source==null?"unknown":source.getClass().getSimpleName();
                String path="",text="";
                float width=0f,height=0f;
                if(source!=null&&("lnLSu".equals(sourceType)||"icoUM".equals(sourceType))) {
                    path=fieldString(source,"v1mQyGQ4");
                    width=fieldFloat(source,"cXGPd",0f);
                    height=fieldFloat(source,"JRlVn4f",0f);
                } else if(source!=null&&"GSwVX".equals(sourceType)) {
                    text=fieldString(source,"v1mQyGQ4");
                    float size=fieldFloat(source,"fzZ6OQ2f",28f);
                    width=Math.max(40f,text.length()*size*.55f);
                    height=Math.max(32f,size*1.35f);
                }
                try {
                    Object bounds=model.getClass().getMethod("fzZ6OQ2f").invoke(model);
                    if(width<=0)width=boundsValue(bounds,"v1mQyGQ4",width);
                    if(height<=0)height=boundsValue(bounds,"fzZ6OQ2f",height);
                } catch(Throwable ignored) {}
                long in=fieldLong(model,"CndAFIXdM",0L);
                long outTime=fieldLong(model,"KUafst",0L);
                out.add(new ProjectLayer(model,id,name,path,sourceType,text,x,y,rotation,sx,sy,width,height,in,outTime));
            }
            return out;
        } catch(Throwable ignored) { return Collections.emptyList(); }
    }

    private static float readTransform(String id,String propertyName,float fallback) {
        try {
            Object store=transformStore.get();
            if(store==null)return fallback;
            Class<?> propertyClass=Class.forName("oFFN83ek");
            Object property=propertyClass.getField(propertyName).get(null);
            Object value=store.getClass().getMethod("fzZ6OQ2f",String.class,propertyClass).invoke(store,id,property);
            return value instanceof Number?((Number)value).floatValue():fallback;
        } catch(Throwable ignored) { return fallback; }
    }

    /**
     * Re-parent the original native layer models under Keyflaw's own GROUP model.
     * Child IDs and global keyframe tracks remain unchanged, while the main timeline
     * displays a single collapsed group until the user opens it.
     */
    @SuppressWarnings("unchecked")
    private static synchronized void groupBakedLayers(String[] ids) throws Exception {
        Object listObject=rootLayers.get();
        if(!(listObject instanceof List))throw new IllegalStateException("Keyflaw root layer list is no longer connected");
        List<Object> root=(List<Object>)listObject;
        List<Object> children=new ArrayList<>();
        List<Integer> indexes=new ArrayList<>();
        long start=Long.MAX_VALUE,end=0L;
        for(String id:ids) {
            int found=-1;Object model=null;
            for(int i=0;i<root.size();i++) {
                Object candidate=root.get(i);
                if(id.equals(fieldString(candidate,"fzZ6OQ2f"))){found=i;model=candidate;break;}
            }
            if(found<0)throw new IllegalStateException("Source layer missing from root timeline: "+id);
            children.add(model);indexes.add(found);
            start=Math.min(start,fieldLong(model,"CndAFIXdM",0L));
            end=Math.max(end,fieldLong(model,"KUafst",0L));
        }
        if(children.isEmpty())throw new IllegalStateException("No native layers were selected for grouping");
        int insertAt=Collections.min(indexes);
        String groupId=String.valueOf(Class.forName("cUUiVm66").getMethod("biHeCRgkA").invoke(null));
        Object group=Class.forName("WHNQv")
                .getMethod("yrDXxc",Class.forName("v61bO"),String.class,String.class,List.class,long.class,long.class)
                .invoke(null,listObject,groupId,"Matter Motion",children,start==Long.MAX_VALUE?0L:start,end);
        List<Integer> reverse=new ArrayList<>(indexes);
        Collections.sort(reverse,Collections.reverseOrder());
        try {
            for(Integer index:reverse)root.remove(index.intValue());
            root.add(Math.min(insertAt,root.size()),group);
            lastGroupUndo=new GroupUndo(listObject,group,new ArrayList<>(children),new ArrayList<>(indexes));
        } catch(Throwable failure) {
            // Best-effort restore if the mutable timeline rejects the insertion.
            for(int i=0;i<children.size();i++){
                int at=Math.max(0,Math.min(indexes.get(i),root.size()));
                if(!root.contains(children.get(i)))root.add(at,children.get(i));
            }
            throw failure;
        }
    }

    @SuppressWarnings("unchecked")
    private static synchronized void ungroupLastBake() {
        GroupUndo undo=lastGroupUndo;
        if(undo==null||!(undo.list instanceof List))return;
        List<Object> root=(List<Object>)undo.list;
        for(int i=0;i<root.size();i++)if(root.get(i)==undo.group){root.remove(i);break;}
        List<Integer> order=new ArrayList<>();
        for(int i=0;i<undo.indexes.size();i++)order.add(i);
        Collections.sort(order,(a,b)->Integer.compare(undo.indexes.get(a),undo.indexes.get(b)));
        for(Integer childOrder:order){
            int at=Math.max(0,Math.min(undo.indexes.get(childOrder),root.size()));
            root.add(at,undo.children.get(childOrder));
        }
        lastGroupUndo=null;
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
            try { groupBakedLayers(layerIds); }
            catch(Throwable groupFailure) {
                restoreNative(backup,keys,transforms,setTrack,setTransform);
                lastUndo=null;
                throw new IllegalStateException("Group creation failed; native keyframe changes were rolled back: "+groupFailure.getMessage(),groupFailure);
            }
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
        ungroupLastBake();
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
