package com.ryn.keyflaw.plugins;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Path;
import android.graphics.Bitmap;
import android.os.SystemClock;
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
    private static volatile WeakReference<View> editorMoreEntry = new WeakReference<>(null);
    private static volatile List<UndoLayer> lastUndo = null;

    private static volatile PreviewRequest nativePreviewRequest;
    private static volatile long lastNativePreviewCaptureUptime;

    private static final class PreviewRequest {
        final int frameIndex;
        final String[] ids;
        final float[] x;
        final float[] y;
        PreviewRequest(int frameIndex,String[] ids,float[] x,float[] y) {
            this.frameIndex=Math.max(1,frameIndex);
            this.ids=ids==null?new String[0]:ids.clone();
            this.x=x==null?new float[0]:x.clone();
            this.y=y==null?new float[0]:y.clone();
        }
    }

    private static final class PreviewLayerBackup {
        final String id;
        final List<?> xTrack,yTrack;
        final float x,y;
        PreviewLayerBackup(String id,List<?> xTrack,List<?> yTrack,float x,float y) {
            this.id=id;this.xTrack=xTrack;this.yTrack=yTrack;this.x=x;this.y=y;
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
            // Ask Keyflaw for the native intrinsic bounds first. This covers image,
            // video, parametric/vector shapes, solids and text without guessing each
            // content class's private width/height field layout.
            try {
                Object bounds=model.getClass().getMethod("fzZ6OQ2f").invoke(model);
                width=boundsValue(bounds,"fzZ6OQ2f",0f);
                height=boundsValue(bounds,"v1mQyGQ4",0f);
            } catch(Throwable ignored) {}

            if(source!=null&&("lnLSu".equals(sourceClass)||"icoUM".equals(sourceClass))) {
                // Both still and video models store the URI/path in v1mQyGQ4.
                path=fieldString(source,"v1mQyGQ4");
                if(width<=0f)width=fieldFloat(source,"cXGPd",0f);
                if(height<=0f)height=fieldFloat(source,"JRlVn4f",0f);
            } else if(source!=null&&"DuKQPd".equals(sourceClass)) {
                // DuKQPd is the native Text model. GSwVX is Camera, not Text.
                text=fieldString(source,"fzZ6OQ2f");
                if(width<=0f)width=fieldFloat(source,"CndAFIXdM",0f);
                if(height<=0f)height=fieldFloat(source,"KUafst",0f);
            }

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
     * The host exposes composition FPS but not a verified project-duration field.
     * Estimate the range from native layer out-points and align it to a composition frame.
     */
    public static double compositionDurationSeconds() {
        long maxEndMs=0L;
        for(ProjectLayer layer:projectLayers()) {
            if(layer!=null && layer.outPointMs>maxEndMs) maxEndMs=layer.outPointMs;
        }
        if(maxEndMs<=0L) return 5.0;
        int fps=Math.max(1,compositionFps());
        long frames=(long)Math.ceil(maxEndMs*fps/1000.0);
        return Math.max(1L,frames)/(double)fps;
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
     * Supplies one immutable physics-preview pose to the Keyflaw GL render thread.
     * Positions are native layer-origin coordinates, not canvas-centre coordinates.
     */
    public static void requestNativePreviewFrame(int frameIndex,String[] ids,float[] x,float[] y) {
        if(ids==null||x==null||y==null||ids.length!=x.length||ids.length!=y.length) {
            nativePreviewRequest=null;
            return;
        }
        nativePreviewRequest=new PreviewRequest(frameIndex,ids,x,y);
    }

    public static void clearNativePreviewRequest() {
        nativePreviewRequest=null;
    }

    /**
     * Invoked from sDnRi.onDrawFrame while Keyflaw's EGL context is current.
     * Applying temporary X/Y values here lets the actual Keyflaw compositor render
     * the physics pose with its own masks, effects, blend modes, text and media.
     */
    public static void onNativeRendererFrame(Object renderer,int hostFrame) {
        PreviewRequest request=nativePreviewRequest;
        if(renderer==null||request==null)return;
        long now=SystemClock.uptimeMillis();
        if(now-lastNativePreviewCaptureUptime<66L)return;
        lastNativePreviewCaptureUptime=now;
        Bitmap frame=null;
        try {
            frame=captureNativePreview(renderer,request);
        } catch(Throwable ignored) {
            // Keep the existing workspace fallback visible if this Keyflaw version
            // does not expose the expected renderer or transform-store methods.
        }
        if(frame!=null)PluginsActivity.acceptNativePreview(frame);
    }

    private static Bitmap captureNativePreview(Object renderer,PreviewRequest request) throws Exception {
        Object keys=keyframeStore.get(),transforms=transformStore.get();
        if(keys==null||transforms==null)return null;
        Class<?> keyPropClass=Class.forName("rCEYVi");
        Class<?> transformPropClass=Class.forName("oFFN83ek");
        Object keyX=keyPropClass.getField("S0kCW1EOq").get(null);
        Object keyY=keyPropClass.getField("uRBL19FxQ").get(null);
        Object propX=transformPropClass.getField("POSITION_X").get(null);
        Object propY=transformPropClass.getField("POSITION_Y").get(null);
        Method getTrack=keys.getClass().getMethod("CndAFIXdM",String.class,keyPropClass);
        Method setTrack=keys.getClass().getMethod("l5z18uwsb",String.class,keyPropClass,List.class);
        Method getTransform=transforms.getClass().getMethod("fzZ6OQ2f",String.class,transformPropClass);
        Method setTransform=transforms.getClass().getMethod("URJ8dKDdJ",String.class,transformPropClass,float.class);
        List<PreviewLayerBackup> backups=new ArrayList<>();
        try {
            for(int i=0;i<request.ids.length;i++) {
                String id=request.ids[i];
                if(id==null||id.isEmpty())continue;
                Object originalX=getTrack.invoke(keys,id,keyX);
                Object originalY=getTrack.invoke(keys,id,keyY);
                Object originalPosX=getTransform.invoke(transforms,id,propX);
                Object originalPosY=getTransform.invoke(transforms,id,propY);
                if(!(originalPosX instanceof Number)||!(originalPosY instanceof Number))
                    throw new IllegalStateException("Native layer position unavailable");
                List<?> xTrack=originalX instanceof List?new ArrayList<>((List<?>)originalX):Collections.emptyList();
                List<?> yTrack=originalY instanceof List?new ArrayList<>((List<?>)originalY):Collections.emptyList();
                PreviewLayerBackup backup=new PreviewLayerBackup(id,xTrack,yTrack,
                        ((Number)originalPosX).floatValue(),((Number)originalPosY).floatValue());
                backups.add(backup);
                setTrack.invoke(keys,id,keyX,Collections.emptyList());
                setTrack.invoke(keys,id,keyY,Collections.emptyList());
                setTransform.invoke(transforms,id,propX,request.x[i]);
                setTransform.invoke(transforms,id,propY,request.y[i]);
            }
            Method capture=renderer.getClass().getMethod("HmBcV8tc",int.class,int.class);
            Object result=capture.invoke(renderer,request.frameIndex,1280);
            return result instanceof Bitmap?(Bitmap)result:null;
        } finally {
            for(int i=backups.size()-1;i>=0;i--) {
                PreviewLayerBackup b=backups.get(i);
                try { setTrack.invoke(keys,b.id,keyX,b.xTrack); } catch(Throwable ignored) {}
                try { setTrack.invoke(keys,b.id,keyY,b.yTrack); } catch(Throwable ignored) {}
                try { setTransform.invoke(transforms,b.id,propX,b.x); } catch(Throwable ignored) {}
                try { setTransform.invoke(transforms,b.id,propY,b.y); } catch(Throwable ignored) {}
            }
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

    /**
     * Bake translation onto the selected original layers only. No Scene/GROUP is
     * manufactured. Existing X/Y keys outside each layer's in/out span are retained.
     */
    public static synchronized int bakeNative(String[] layerIds, long[] times,
            float[][] xPixels, float[][] yPixels, long[] inPoints, long[] outPoints) throws Exception {
        Object keys=keyframeStore.get(), transforms=transformStore.get();
        if(keys==null||transforms==null) throw new IllegalStateException("The Keyflaw editor is no longer connected");
        if(layerIds==null||times==null||xPixels==null||yPixels==null||inPoints==null||outPoints==null||times.length==0)
            throw new IllegalArgumentException("Missing bake tracks or layer timing");
        if(xPixels.length<layerIds.length||yPixels.length<layerIds.length
                ||inPoints.length<layerIds.length||outPoints.length<layerIds.length)
            throw new IllegalArgumentException("Not enough per-layer bake data");
        for(int f=1;f<times.length;f++) if(times[f]<=times[f-1])
            throw new IllegalArgumentException("Bake sample times must be strictly increasing");

        Class<?> keyClass=keys.getClass(), transformClass=transforms.getClass();
        Class<?> keyPropClass=Class.forName("rCEYVi"), transformPropClass=Class.forName("oFFN83ek");
        // Class.forName uses the binary name without the leading/trailing DEX L/;.
        Class<?> keyframeClass=Class.forName("C9ptsmgBM");
        Class<?> timeCurveClass=Class.forName("vTq2mn");
        Class<?> controlClass=Class.forName("gvH0zs4");
        Class<?> interpolationClass=Class.forName("EOvXX");
        java.lang.reflect.Constructor<?> keyframeCtor=keyframeClass.getConstructor(
                String.class,long.class,float.class,timeCurveClass,controlClass,controlClass,
                int.class,interpolationClass,List.class,Float.class,Float.class,int.class);
        java.lang.reflect.Field keyTimeField=keyframeClass.getField("VcEHm");
        java.lang.reflect.Method getTrack=keyClass.getMethod("CndAFIXdM",String.class,keyPropClass);
        java.lang.reflect.Method setTrack=keyClass.getMethod("l5z18uwsb",String.class,keyPropClass,List.class);
        java.lang.reflect.Method getTransform=transformClass.getMethod("fzZ6OQ2f",String.class,transformPropClass);
        java.lang.reflect.Method setTransform=transformClass.getMethod("URJ8dKDdJ",String.class,transformPropClass,float.class);
        Object keyX=keyPropClass.getField("S0kCW1EOq").get(null);
        Object keyY=keyPropClass.getField("uRBL19FxQ").get(null);
        Object propX=transformPropClass.getField("POSITION_X").get(null);
        Object propY=transformPropClass.getField("POSITION_Y").get(null);
        Object[] keyProps={keyX,keyY}, transformProps={propX,propY};

        List<UndoLayer> backup=new ArrayList<>();
        for(int i=0;i<layerIds.length;i++) {
            if(layerIds[i]==null||layerIds[i].length()==0||xPixels[i]==null||yPixels[i]==null
                    ||xPixels[i].length!=times.length||yPixels[i].length!=times.length)
                throw new IllegalArgumentException("Invalid target layer or frame count");
            long start=Math.max(0L,inPoints[i]);
            long end=outPoints[i]>0L?outPoints[i]:times[times.length-1];
            boolean hasSample=false;
            for(long t:times) if(t>=start&&t<=end){hasSample=true;break;}
            if(!hasSample) throw new IllegalArgumentException("No samples fall inside layer timing for "+layerIds[i]);
            List<?>[] tracks=new List<?>[2];
            for(int p=0;p<2;p++) {
                Object value=getTrack.invoke(keys,layerIds[i],keyProps[p]);
                tracks[p]=value instanceof List?new ArrayList<>((List<?>)value):new ArrayList<>();
            }
            float[] values=new float[2];
            for(int p=0;p<2;p++) {
                Object value=getTransform.invoke(transforms,layerIds[i],transformProps[p]);
                if(!(value instanceof Number)) throw new IllegalStateException("Native position unavailable for "+layerIds[i]);
                values[p]=((Number)value).floatValue();
            }
            backup.add(new UndoLayer(layerIds[i],keyProps,tracks,transformProps,values));
        }

        try {
            for(int i=0;i<layerIds.length;i++) {
                long start=Math.max(0L,inPoints[i]);
                long end=outPoints[i]>0L?outPoints[i]:times[times.length-1];
                List<Object> newX=new ArrayList<>(),newY=new ArrayList<>();
                float lastX=0f,lastY=0f;
                long firstBaked=Long.MAX_VALUE,lastBaked=Long.MIN_VALUE;
                for(int f=0;f<times.length;f++) {
                    if(times[f]<start||times[f]>end) continue;
                    newX.add(keyframeCtor.newInstance(null,times[f],xPixels[i][f],null,null,null,0,null,null,null,null,0x7f9));
                    newY.add(keyframeCtor.newInstance(null,times[f],yPixels[i][f],null,null,null,0,null,null,null,null,0x7f9));
                    lastX=xPixels[i][f];lastY=yPixels[i][f];
                    firstBaked=Math.min(firstBaked,times[f]);lastBaked=Math.max(lastBaked,times[f]);
                }
                List<Object> xTrack=mergeOutsideBakedRange(backup.get(i).tracks[0],newX,keyTimeField,firstBaked,lastBaked);
                List<Object> yTrack=mergeOutsideBakedRange(backup.get(i).tracks[1],newY,keyTimeField,firstBaked,lastBaked);
                setTrack.invoke(keys,layerIds[i],keyX,xTrack);
                setTrack.invoke(keys,layerIds[i],keyY,yTrack);
                setTransform.invoke(transforms,layerIds[i],propX,lastX);
                setTransform.invoke(transforms,layerIds[i],propY,lastY);
            }
            notifyHostProjectEdited();
            lastUndo=backup;
            return layerIds.length;
        } catch(Throwable failure) {
            try {
                restoreNative(backup,keys,transforms,setTrack,setTransform);
                notifyHostProjectEdited();
            } catch(Throwable rollbackFailure) { failure.addSuppressed(rollbackFailure); }
            lastUndo=null;
            if(failure instanceof java.lang.reflect.InvocationTargetException
                    &&((java.lang.reflect.InvocationTargetException)failure).getCause()!=null)
                failure=((java.lang.reflect.InvocationTargetException)failure).getCause();
            if(failure instanceof Exception) throw (Exception)failure;
            throw new Exception("Native Keyflaw translation bake failed",failure);
        }
    }

    private static List<Object> mergeOutsideBakedRange(List<?> original,List<?> baked,
            Field keyTimeField,long firstBaked,long lastBaked) throws Exception {
        if(baked==null||baked.isEmpty()||firstBaked==Long.MAX_VALUE||lastBaked==Long.MIN_VALUE)
            throw new IllegalArgumentException("The layer produced no motion keys");
        List<Object> merged=new ArrayList<>((original==null?0:original.size())+baked.size());
        if(original!=null) for(Object key:original) {
            if(key==null) continue;
            long keyTime=keyTimeField.getLong(key);
            if(keyTime<firstBaked||keyTime>lastBaked) merged.add(key);
        }
        merged.addAll(baked);
        Collections.sort(merged,(a,b)->{
            try { return Long.compare(keyTimeField.getLong(a),keyTimeField.getLong(b)); }
            catch(IllegalAccessException e) { throw new IllegalStateException("Cannot order native Keyflaw keyframes",e); }
        });
        return merged;
    }

    public static synchronized int undoLastNativeBake() throws Exception {
        List<UndoLayer> backup=lastUndo;
        if(backup==null||backup.isEmpty()) return 0;
        Object keys=keyframeStore.get(), transforms=transformStore.get();
        if(keys==null||transforms==null) throw new IllegalStateException("The Keyflaw editor is no longer connected");
        Class<?> keyClass=keys.getClass(), transformClass=transforms.getClass();
        restoreNative(backup,keys,transforms,
                keyClass.getMethod("l5z18uwsb",String.class,Class.forName("rCEYVi"),List.class),
                transformClass.getMethod("URJ8dKDdJ",String.class,Class.forName("oFFN83ek"),float.class));
        notifyHostProjectEdited();
        lastUndo=null;
        return backup.size();
    }

    private static void notifyHostProjectEdited() {
        try {
            Class<?> cache=Class.forName("com.ryn.keyflaw.playback.PreRenderCacheManager");
            cache.getMethod("onLiveProjectEdited").invoke(null);
        } catch(Throwable ignored) {
            // This hook only refreshes the host renderer; the keyframe write remains valid
            // when a different Keyflaw version does not expose it.
        }
    }

    private static void restoreNative(List<UndoLayer> backup,Object keys,Object transforms,
            java.lang.reflect.Method setTrack,java.lang.reflect.Method setTransform) throws Exception {
        for(UndoLayer item:backup) {
            for(int p=0;p<item.properties.length;p++) setTrack.invoke(keys,item.id,item.properties[p],item.tracks[p]);
            for(int p=0;p<item.transformProperties.length;p++) setTransform.invoke(transforms,item.id,item.transformProperties[p],item.transformValues[p]);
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
