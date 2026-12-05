package com.ryn.keyflaw.plugins;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Path;
import android.graphics.RectF;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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

    private static final class LayerLocation {
        final List<Object> container;
        final int index;
        final Object model;
        LayerLocation(List<Object> container,int index,Object model){this.container=container;this.index=index;this.model=model;}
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
        if (layers != null) {
            // This argument is Keyflaw's layer-selection sheet (sSheetLayers1Ref),
            // not the active composition model list. The real root list is bound
            // separately from bindSheetMtLayers() in the editor Compose method.
            layerList = new WeakReference<>(layers);
        }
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

    /** Snapshot of a real top-level Keyflaw layer. Coordinates are native layer-origin values. */
    public static final class ProjectLayer {
        public final String id,name,sourcePath,sourceType,layerType,textContent;
        public final float x,y,rotation,scaleX,scaleY,anchorX,anchorY,width,height;
        public final long inPointMs,outPointMs;
        public final Object model;
        public final Path shapePath;
        public final int fillColor;
        public final boolean previewSupported;
        ProjectLayer(Object model,String id,String name,String sourcePath,String sourceType,String layerType,String textContent,
                     float x,float y,float rotation,float scaleX,float scaleY,float anchorX,float anchorY,
                     float width,float height,long inPointMs,long outPointMs,Path shapePath,int fillColor,boolean previewSupported) {
            this.model=model;this.id=id;this.name=name;this.sourcePath=sourcePath;this.sourceType=sourceType;this.layerType=layerType;this.textContent=textContent;
            this.x=x;this.y=y;this.rotation=rotation;this.scaleX=scaleX;this.scaleY=scaleY;this.anchorX=anchorX;this.anchorY=anchorY;
            this.width=width;this.height=height;this.inPointMs=inPointMs;this.outPointMs=outPointMs;
            this.shapePath=shapePath;this.fillColor=fillColor;this.previewSupported=previewSupported;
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

    /**
     * Read the exact mutable root list used by Keyflaw's timeline. The clipboard helper
     * keeps separate weak references for its own sheet; using that sheet reference here
     * was the reason some editor projects returned stale/empty layer previews.
     */
    private static List<Object> rootListSnapshot() {
        Object root=rootLayers.get();
        if(!(root instanceof List))return Collections.emptyList();
        @SuppressWarnings("unchecked") List<Object> list=(List<Object>)root;
        return list;
    }

    @SuppressWarnings("unchecked")
    private static List<?> selectableLayerSnapshot() {
        List<Object> root=rootListSnapshot();
        if(!root.isEmpty())return root;
        try {
            Class<?> helper=Class.forName("com.ryn.keyflaw.clipboard.KeyflawPresetEffectsHelper");
            Object result=helper.getMethod("getSelectableProjectLayers").invoke(null);
            if(result instanceof List)return (List<?>)result;
        } catch(Throwable ignored) {}
        return Collections.emptyList();
    }

    public static String layerConnectionSummary() {
        Object raw=rootLayers.get();
        String rootType=raw==null?"not bound":raw.getClass().getName();
        int rootCount=raw instanceof List?((List<?>)raw).size():-1;
        List<?> selectable=selectableLayerSnapshot();
        return "Keyflaw timeline: "+(rootCount>=0?rootCount+" source rows":rootType)
                +" · "+selectable.size()+" selectable layers";
    }

    public static List<ProjectLayer> projectLayers() {
        List<?> source=selectableLayerSnapshot();
        if(source.isEmpty())return Collections.emptyList();
        List<ProjectLayer> out=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        appendNativeLayers(source,out,seen,0);
        return out;
    }

    private static void appendNativeLayers(List<?> models,List<ProjectLayer> out,Set<String> seen,int depth) {
        if(models==null||depth>8)return;
        for(Object model:models) {
            if(model==null)continue;
            Object source=field(model,"JRlVn4f");
            String sourceClass=source==null?"unknown":source.getClass().getSimpleName();
            String layerType=fieldString(model,"cXGPd");
            if("AUDIO".equalsIgnoreCase(layerType))continue;

            // Keyflaw's own group factory creates a GROUP model whose visible label
            // defaults to "Scene N". Its children are the actual layers we preview.
            if("GROUP".equalsIgnoreCase(layerType)||"CWUidU".equals(sourceClass)) {
                // Keyflaw stores group children as layer-ID strings in CWUidU.fzZ6OQ2f,
                // not as nested model objects. Resolve those IDs against the live list.
                Object nested=field(source,"fzZ6OQ2f");
                if(nested instanceof List) {
                    for(Object childRef:(List<?>)nested) {
                        Object childModel=childRef;
                        if(childRef instanceof String) {
                            LayerLocation found=findLayerInTree((List<Object>)models,(String)childRef,depth+1);
                            if(found==null)found=findLayerInTree(rootListSnapshot(),(String)childRef,depth+1);
                            childModel=found==null?null:found.model;
                        }
                        if(childModel!=null)appendNativeLayers(Collections.singletonList(childModel),out,seen,depth+1);
                    }
                }
                continue;
            }

            String id=fieldString(model,"fzZ6OQ2f");
            if(id.length()==0||!seen.add(id))continue;
            String name=fieldString(model,"v1mQyGQ4");
            if(name.length()==0)name=layerType.length()==0?"Layer":layerType;

            Object transform=field(model,"l5z18uwsb");
            float baseX=fieldFloat(transform,"fzZ6OQ2f",0f);
            float baseY=fieldFloat(transform,"v1mQyGQ4",0f);
            float x=readTransform(id,"POSITION_X",baseX);
            float y=readTransform(id,"POSITION_Y",baseY);

            // Keyflaw transform-store scale values are percentages (100 = 1x).
            // The layer model's transform snapshot stores the same values as fractions.
            float sxPercent=readTransform(id,"SCALE_X",fieldFloat(transform,"cXGPd",1f)*100f);
            float syPercent=readTransform(id,"SCALE_Y",fieldFloat(transform,"JRlVn4f",1f)*100f);
            float sx=sxPercent/100f,sy=syPercent/100f;
            float rotation=readTransform(id,"ROTATION",fieldFloat(transform,"l5z18uwsb",0f));
            float fallbackAnchorX=fieldFloat(transform,"URJ8dKDdJ",.5f);
            float fallbackAnchorY=fieldFloat(transform,"CndAFIXdM",.5f);
            if(Math.abs(fallbackAnchorX)>1.5f)fallbackAnchorX/=100f;
            if(Math.abs(fallbackAnchorY)>1.5f)fallbackAnchorY/=100f;
            float anchorX=readTransform(id,"ANCHOR_X",fallbackAnchorX*100f)/100f;
            float anchorY=readTransform(id,"ANCHOR_Y",fallbackAnchorY*100f)/100f;

            String path="",text="";
            float width=0f,height=0f;
            if(source!=null&&("lnLSu".equals(sourceClass)||"icoUM".equals(sourceClass))) {
                // Both still and video models store the URI/path in v1mQyGQ4.
                path=fieldString(source,"v1mQyGQ4");
                width=fieldFloat(source,"cXGPd",0f);
                height=fieldFloat(source,"JRlVn4f",0f);
            } else if(source!=null&&"GSwVX".equals(sourceClass)) {
                text=fieldString(source,"v1mQyGQ4");
                float size=fieldFloat(source,"fzZ6OQ2f",28f);
                width=Math.max(40f,text.length()*size*.55f);
                height=Math.max(32f,size*1.35f);
            } else if(source!=null&&"U1bO46f".equals(sourceClass)) {
                // Parametric shapes (Circle, Rectangle, etc.) store their exact
                // authored bounds in width=l5z18uwsb and height=vrK4gU.
                width=fieldFloat(source,"l5z18uwsb",0f);
                height=fieldFloat(source,"vrK4gU",0f);
            } else if(source!=null&&"sqNQyj4".equals(sourceClass)) {
                // Custom vector paths store native canvas dimensions in v1mQyGQ4/cXGPd.
                width=fieldFloat(source,"v1mQyGQ4",0f);
                height=fieldFloat(source,"cXGPd",0f);
            } else if(source!=null&&"iiIXfGJZC".equals(sourceClass)) {
                // SOLID source uses width=v1mQyGQ4 and height=cXGPd.
                width=fieldFloat(source,"v1mQyGQ4",0f);
                height=fieldFloat(source,"cXGPd",0f);
            }

            try {
                Object bounds=model.getClass().getMethod("fzZ6OQ2f").invoke(model);
                if(width<=0)width=boundsValue(bounds,"fzZ6OQ2f",width);
                if(height<=0)height=boundsValue(bounds,"v1mQyGQ4",height);
            } catch(Throwable ignored) {}

            Path shapePath=buildNativeShapePath(source,sourceClass,width,height);
            if(shapePath!=null) {
                RectF pathBounds=new RectF();
                shapePath.computeBounds(pathBounds,true);
                if(width<=0)width=pathBounds.width();
                if(height<=0)height=pathBounds.height();
            }
            int fillColor=readNativeFillColor(source);
            boolean supported=!path.isEmpty()||!text.isEmpty()||shapePath!=null
                    ||"SOLID".equalsIgnoreCase(layerType)||"IMAGE".equalsIgnoreCase(layerType)
                    ||"VIDEO".equalsIgnoreCase(layerType);
            long in=fieldLong(model,"CndAFIXdM",0L);
            long outTime=fieldLong(model,"KUafst",0L);
            out.add(new ProjectLayer(model,id,name,path,sourceClass,layerType,text,x,y,rotation,sx,sy,
                    anchorX,anchorY,width,height,in,outTime,shapePath,fillColor,supported));
        }
    }

    private static LayerLocation findLayerInTree(List<Object> container,String id,int depth) {
        if(container==null||depth>8)return null;
        for(int i=0;i<container.size();i++) {
            Object model=container.get(i);
            if(model==null)continue;
            if(id.equals(fieldString(model,"fzZ6OQ2f")))return new LayerLocation(container,i,model);
            Object source=field(model,"JRlVn4f");
            if("CWUidU".equals(source==null?"":source.getClass().getSimpleName())) {
                Object nested=field(source,"fzZ6OQ2f");
                if(nested instanceof List) {
                    @SuppressWarnings("unchecked") List<Object> childList=(List<Object>)nested;
                    LayerLocation found=findLayerInTree(childList,id,depth+1);
                    if(found!=null)return found;
                }
            }
        }
        return null;
    }

    private static Object renameNativeGroup(Object group,String name) throws Exception {
        if(group==null)throw new IllegalArgumentException("Missing native group model");
        for(Method method:group.getClass().getDeclaredMethods()) {
            if(!"v1mQyGQ4".equals(method.getName())
                    ||!java.lang.reflect.Modifier.isStatic(method.getModifiers())
                    ||method.getParameterTypes().length!=19
                    ||method.getReturnType()!=group.getClass())continue;
            method.setAccessible(true);
            Object renamed=method.invoke(null,group,null,name,null,null,null,null,0L,0L,null,null,
                    false,false,false,null,null,false,null,-3);
            if(renamed!=null&&name.equals(fieldString(renamed,"v1mQyGQ4")))return renamed;
        }
        // Fallback for a Keyflaw build where the obfuscated copy helper changed.
        Field nameField=group.getClass().getDeclaredField("v1mQyGQ4");
        nameField.setAccessible(true);
        nameField.set(group,name);
        if(!name.equals(fieldString(group,"v1mQyGQ4")))
            throw new IllegalStateException("Could not rename the native group to "+name);
        return group;
    }

    private static Path buildNativeShapePath(Object source,String sourceClass,float width,float height) {
        if(source==null)return null;
        try {
            Object wrapper=null;
            if("sqNQyj4".equals(sourceClass)) {
                Class<?> util=Class.forName("IX6a3BN");
                Class<?> sourceClassType=Class.forName("sqNQyj4");
                Object paths=util.getMethod("vrK4gU",sourceClassType).invoke(null,source);
                Object fillRule=field(source,"vrK4gU");
                if(paths instanceof List&&fillRule!=null) {
                    wrapper=util.getMethod("HIaYuaO",List.class,fillRule.getClass()).invoke(null,paths,fillRule);
                }
            } else if("U1bO46f".equals(sourceClass)) {
                wrapper=Class.forName("RWPvQzx")
                        .getMethod("vrK4gU",Class.forName("U1bO46f"),float.class,float.class)
                        .invoke(null,source,width,height);
            }
            Object nativePath=field(wrapper,"fzZ6OQ2f");
            if(nativePath instanceof Path) {
                Path copy=new Path();
                copy.set((Path)nativePath);
                return copy;
            }
        } catch(Throwable ignored) {}
        return null;
    }

    private static int readNativeFillColor(Object source) {
        try {
            if(source==null)return 0xffa46bca;
            Object style=Class.forName("YLwnP")
                    .getMethod("fzZ6OQ2f",Class.forName("LYyDSzU9d"))
                    .invoke(null,source);
            Object packed=field(style,"cXGPd");
            if(packed instanceof Number) {
                long argbPacked=((Number)packed).longValue();
                Object converted=Class.forName("cUUiVm66")
                        .getMethod("htdfeW",long.class).invoke(null,argbPacked);
                if(converted instanceof Number)return ((Number)converted).intValue();
            }
        } catch(Throwable ignored) {}
        // A neutral bright fill keeps a native path visible when its optional fill
        // style is disabled. The collider is still the real Keyflaw-generated path.
        return 0xffe7d7ce;
    }

    /**
     * Keyflaw's editor hook exposes composition size/FPS but not its project-duration
     * field. Layer out-points are the reliable live bound; round up to the next second
     * so a last visible frame at 4.667s is shown/baked through the editor's 5.00s mark.
     */
    public static double compositionDurationSeconds() {
        long maxEnd=0L;
        for(ProjectLayer layer:projectLayers()) if(layer!=null && layer.outPointMs>maxEnd) maxEnd=layer.outPointMs;
        return maxEnd>0L?Math.ceil(maxEnd/1000.0):5.0;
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
        Object rootObject=rootLayers.get();
        if(!(rootObject instanceof List))throw new IllegalStateException("Keyflaw's live timeline list is not connected");
        if(ids==null||ids.length==0)throw new IllegalArgumentException("Select at least one layer to pre-compose");

        List<Object> parent=null;
        List<Object> originals=new ArrayList<>();
        List<Integer> originalIndexes=new ArrayList<>();
        List<String> childIds=new ArrayList<>();
        String parentGroupId=null;
        long start=Long.MAX_VALUE,end=0L;
        boolean hasOpenEndedLayer=false;

        // Resolve every ID against the actual native timeline and keep its original
        // model and exact index so Undo can restore the project without reconstructing it.
        for(String id:ids) {
            LayerLocation location=findLayerInTree((List<Object>)rootObject,id,0);
            if(location==null)throw new IllegalStateException("Layer is no longer in the timeline: "+id);
            if(parent==null)parent=location.container;
            else if(parent!=location.container)throw new IllegalStateException("Select layers from the same timeline group for one pre-compose");

            Object model=location.model;
            String modelParent=fieldString(model,"VcEHm");
            if(originals.isEmpty())parentGroupId=modelParent;
            else if(!java.util.Objects.equals(parentGroupId,modelParent)) {
                throw new IllegalStateException("All selected layers must belong to the same parent group");
            }

            originals.add(model);
            originalIndexes.add(location.index);
            childIds.add(fieldString(model,"fzZ6OQ2f"));
            start=Math.min(start,fieldLong(model,"CndAFIXdM",0L));
            long out=fieldLong(model,"KUafst",0L);
            if(out==0L)hasOpenEndedLayer=true;
            else end=Math.max(end,out);
        }
        if(parent==null||originals.isEmpty())throw new IllegalStateException("No native layers were selected");
        if(!Class.forName("v61bO").isInstance(parent)) {
            throw new IllegalStateException("This Keyflaw timeline collection cannot be pre-composed");
        }
        if(hasOpenEndedLayer)end=0L;

        // Match Keyflaw's own groupIntoScene() implementation exactly. It generates
        // a scene_ ID, clones each child with VcEHm set to that ID, and stores child IDs
        // in the native CWUidU source. The visible Scene label is renamed afterward.
        String groupId="scene_"+System.currentTimeMillis();
        List<Object> groupedChildren=new ArrayList<>();
        Method copyLayer=null;
        for(Method method:Class.forName("KR2XxHdAY").getDeclaredMethods()) {
            if("v1mQyGQ4".equals(method.getName())
                    && java.lang.reflect.Modifier.isStatic(method.getModifiers())
                    && method.getParameterTypes().length==19
                    && method.getReturnType()==Class.forName("KR2XxHdAY")) {
                method.setAccessible(true);copyLayer=method;break;
            }
        }
        if(copyLayer==null)throw new IllegalStateException("Keyflaw's native layer-copy operation is unavailable");

        // Preserve timeline order even if the plugin layer list was selected in another order.
        List<Integer> order=new ArrayList<>();
        for(int i=0;i<originals.size();i++)order.add(i);
        Collections.sort(order,(a,b)->Integer.compare(originalIndexes.get(a),originalIndexes.get(b)));
        List<Object> orderedOriginals=new ArrayList<>();
        List<Integer> orderedIndexes=new ArrayList<>();
        List<String> orderedIds=new ArrayList<>();
        for(Integer i:order) {
            orderedOriginals.add(originals.get(i));
            orderedIndexes.add(originalIndexes.get(i));
            orderedIds.add(childIds.get(i));
        }
        originals.clear();originals.addAll(orderedOriginals);
        originalIndexes.clear();originalIndexes.addAll(orderedIndexes);
        childIds.clear();childIds.addAll(orderedIds);

        for(Object model:originals) {
            Object clone=copyLayer.invoke(null,model,null,null,null,null,null,null,0L,0L,
                    groupId,null,false,false,false,null,null,false,null,0x3fdff);
            if(clone==null)throw new IllegalStateException("Keyflaw could not tag a child layer for the new group");
            if(!groupId.equals(fieldString(clone,"VcEHm"))) {
                throw new IllegalStateException("Keyflaw rejected the group link for "+fieldString(model,"v1mQyGQ4"));
            }
            groupedChildren.add(clone);
        }

        int insertAt=Collections.min(originalIndexes);
        String factoryName="WHNQv";
        Method factory=Class.forName(factoryName).getMethod("yrDXxc",
                Class.forName("v61bO"),String.class,String.class,List.class,long.class,long.class);
        Object group=factory.invoke(null,parent,groupId,parentGroupId,new ArrayList<String>(childIds),
                start==Long.MAX_VALUE?0L:start,end);
        if(group==null)throw new IllegalStateException("Keyflaw's native pre-compose operation returned no group");

        boolean mutated=false;
        try {
            // Remove the selected originals only after every child copy and the group
            // model have been successfully constructed.
            List<Integer> descending=new ArrayList<>(originalIndexes);
            Collections.sort(descending,Collections.reverseOrder());
            for(Integer index:descending)parent.remove(index.intValue());
            parent.add(Math.min(insertAt,parent.size()),group);
            parent.addAll(Math.min(insertAt+1,parent.size()),groupedChildren);
            mutated=true;

            // This native Keyflaw helper resolves VcEHm links and writes the actual
            // child ID list into CWUidU. Without this call a group row is empty and
            // its original shapes vanish from the composition.
            Class.forName("WHNQv").getMethod("UcgVtsq",Class.forName("v61bO"),String.class)
                    .invoke(null,parent,groupId);

            int groupIndex=-1;
            for(int i=0;i<parent.size();i++) {
                if(groupId.equals(fieldString(parent.get(i),"fzZ6OQ2f"))) {groupIndex=i;group=parent.get(i);break;}
            }
            if(groupIndex<0)throw new IllegalStateException("Keyflaw did not retain the new pre-compose group");
            Object renamed=renameNativeGroup(group,"Matter Motion");
            if(!"Matter Motion".equals(fieldString(renamed,"v1mQyGQ4"))) {
                throw new IllegalStateException("Keyflaw created the group but refused its display name");
            }
            parent.set(groupIndex,renamed);
            group=renamed;

            lastGroupUndo=new GroupUndo(parent,group,new ArrayList<>(originals),new ArrayList<>(originalIndexes));
        } catch(Throwable failure) {
            // Roll back partial tree mutations if the native helper rejects this group.
            if(mutated) {
                for(int i=parent.size()-1;i>=0;i--) {
                    Object value=parent.get(i);
                    String id=fieldString(value,"fzZ6OQ2f");
                    String parentId=fieldString(value,"VcEHm");
                    if(groupId.equals(id)||groupId.equals(parentId))parent.remove(i);
                }
                for(int i=0;i<originals.size();i++) {
                    int at=Math.max(0,Math.min(originalIndexes.get(i),parent.size()));
                    parent.add(at,originals.get(i));
                }
            }
            if(failure instanceof java.lang.reflect.InvocationTargetException
                    &&((java.lang.reflect.InvocationTargetException)failure).getCause()!=null)
                failure=((java.lang.reflect.InvocationTargetException)failure).getCause();
            if(failure instanceof Exception)throw (Exception)failure;
            throw new Exception("Native pre-compose failed",failure);
        }
    }

    @SuppressWarnings("unchecked")
    private static synchronized void ungroupLastBake() {
        GroupUndo undo=lastGroupUndo;
        if(undo==null||!(undo.list instanceof List))return;
        List<Object> parent=(List<Object>)undo.list;
        String groupId=fieldString(undo.group,"fzZ6OQ2f");
        // Remove the group and all copies tagged as its children.
        for(int i=parent.size()-1;i>=0;i--) {
            Object item=parent.get(i);
            if(groupId.equals(fieldString(item,"fzZ6OQ2f"))
                    ||groupId.equals(fieldString(item,"VcEHm")))parent.remove(i);
        }
        // Restore the exact original models and their prior timeline order.
        List<Integer> order=new ArrayList<>();
        for(int i=0;i<undo.children.size();i++)order.add(i);
        Collections.sort(order,(a,b)->Integer.compare(undo.indexes.get(a),undo.indexes.get(b)));
        for(Integer i:order) {
            int at=Math.max(0,Math.min(undo.indexes.get(i),parent.size()));
            parent.add(at,undo.children.get(i));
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
