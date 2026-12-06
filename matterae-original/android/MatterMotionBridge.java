package com.ryn.keyflaw.plugins;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Path;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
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
    private static volatile WeakReference<Object> undoComposition = new WeakReference<>(null);
    private static volatile WeakReference<Object> undoKeyframes = new WeakReference<>(null);
    private static volatile WeakReference<Object> undoTransforms = new WeakReference<>(null);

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
        if (transforms != null) {
            Object previousTransforms=transformStore.get();
            if(previousTransforms!=null&&previousTransforms!=transforms)clearLastUndo();
            transformStore = new WeakReference<>(transforms);
        }
        if (keyframes != null) {
            Object previous = keyframeStore.get();
            if (previous != null && previous != keyframes) clearLastUndo();
            keyframeStore = new WeakReference<>(keyframes);
        }
        if (selectedIds != null) selectedIdsState = new WeakReference<>(selectedIds);
    }

    public static void bindComposition(Object value) {
        if (value != null) {
            Object previous=composition.get();
            if(previous!=null&&previous!=value)clearLastUndo();
            composition = new WeakReference<>(value);
        }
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

    /**
     * Build a composition snapshot at a specific composition time. The plugin opens
     * at frame zero, so the no-argument entry point intentionally samples 0 ms.
     */
    public static List<ProjectLayer> projectLayers() {
        return projectLayers(0L);
    }

    public static List<ProjectLayer> projectLayers(long timeMs) {
        List<?> source=selectableLayerSnapshot();
        if(source.isEmpty())return Collections.emptyList();
        List<ProjectLayer> out=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        appendNativeLayers(source,out,seen,0,Math.max(0L,timeMs));
        return out;
    }

    private static void appendNativeLayers(List<?> models,List<ProjectLayer> out,Set<String> seen,int depth,long timeMs) {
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
                        if(childModel!=null)appendNativeLayers(Collections.singletonList(childModel),out,seen,depth+1,timeMs);
                    }
                }
                continue;
            }

            String id=fieldString(model,"fzZ6OQ2f");
            if(id.length()==0||!seen.add(id))continue;
            String name=fieldString(model,"v1mQyGQ4");
            if(name.length()==0)name=layerType.length()==0?"Layer":layerType;

            Object transform=field(model,"l5z18uwsb");
            float baseX=readTransform(id,"POSITION_X",fieldFloat(transform,"fzZ6OQ2f",0f));
            float baseY=readTransform(id,"POSITION_Y",fieldFloat(transform,"v1mQyGQ4",0f));
            // Match Keyflaw's renderer: evaluate animation tracks at the requested
            // composition time instead of reading only the static base transform.
            float x=readAnimatedTransform(id,"S0kCW1EOq",timeMs,baseX);
            float y=readAnimatedTransform(id,"uRBL19FxQ",timeMs,baseY);

            // Keyflaw stores scale and anchor tracks as percentages (100 = 1x / 1.0).
            float sxBase=readTransform(id,"SCALE_X",fieldFloat(transform,"cXGPd",1f)*100f);
            float syBase=readTransform(id,"SCALE_Y",fieldFloat(transform,"JRlVn4f",1f)*100f);
            float sxPercent=readAnimatedTransform(id,"MT6KOG0",timeMs,sxBase);
            float syPercent=readAnimatedTransform(id,"rdC00KvZj",timeMs,syBase);
            float sx=sxPercent/100f,sy=syPercent/100f;
            float rotationBase=readTransform(id,"ROTATION",fieldFloat(transform,"l5z18uwsb",0f));
            float rotation=readAnimatedTransform(id,"SZCC6Zxc",timeMs,rotationBase);
            float fallbackAnchorX=fieldFloat(transform,"URJ8dKDdJ",.5f);
            float fallbackAnchorY=fieldFloat(transform,"CndAFIXdM",.5f);
            if(Math.abs(fallbackAnchorX)>1.5f)fallbackAnchorX/=100f;
            if(Math.abs(fallbackAnchorY)>1.5f)fallbackAnchorY/=100f;
            float anchorXBase=readTransform(id,"ANCHOR_X",fallbackAnchorX*100f);
            float anchorYBase=readTransform(id,"ANCHOR_Y",fallbackAnchorY*100f);
            float anchorX=readAnimatedTransform(id,"iGD7XdLA2",timeMs,anchorXBase)/100f;
            float anchorY=readAnimatedTransform(id,"dZoFh",timeMs,anchorYBase)/100f;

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
            // Text layers are bodies too: use the actual glyph outlines instead of the
            // text layer's rectangular intrinsic bounds. This also preserves counters
            // (for example the holes in O, B, 8 and many other glyphs).
            if(shapePath==null&&!text.trim().isEmpty())
                shapePath=buildNativeTextPath(text,width,height,source);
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
                if(paths instanceof List&&fillRule!=null)
                    wrapper=util.getMethod("HIaYuaO",List.class,fillRule.getClass()).invoke(null,paths,fillRule);
            } else if("U1bO46f".equals(sourceClass)) {
                wrapper=Class.forName("RWPvQzx")
                        .getMethod("vrK4gU",Class.forName("U1bO46f"),float.class,float.class)
                        .invoke(null,source,width,height);
            }
            Object nativePath=field(wrapper,"fzZ6OQ2f");
            if(nativePath instanceof Path) {
                Path copy=new Path();copy.set((Path)nativePath);return copy;
            }
            Path wrapped=findEmbeddedPath(wrapper,0,new IdentityHashMap<Object,Boolean>());
            if(wrapped!=null)return wrapped;
        } catch(Throwable ignored) {}
        // Keyflaw's internal source classes can differ between shape tools and app
        // versions. Inspect the actual source object graph for Path objects and
        // path-producing accessors instead of silently treating unknown vectors as
        // their rectangular layer bounds.
        return findEmbeddedPath(source,0,new IdentityHashMap<Object,Boolean>());
    }

    private static Path findEmbeddedPath(Object value,int depth,IdentityHashMap<Object,Boolean> visited) {
        if(value==null||depth>5)return null;
        if(value instanceof Path) {
            Path copy=new Path();copy.set((Path)value);return copy;
        }
        Class<?> type=value.getClass();
        if(type.isPrimitive()||type.isEnum()||value instanceof Number||value instanceof CharSequence
                ||value instanceof Boolean||value instanceof Character||value instanceof Class
                ||value instanceof android.graphics.Bitmap
                ||type.getName().startsWith("android.content.")
                ||type.getName().startsWith("android.view."))return null;
        if(visited.put(value,Boolean.TRUE)!=null)return null;

        if(value instanceof Iterable) {
            Path combined=null;int count=0;
            for(Object item:(Iterable<?>)value) {
                if(count++>=128)break;
                Path found=findEmbeddedPath(item,depth+1,visited);
                if(found!=null){if(combined==null)combined=new Path();combined.addPath(found);}
            }
            if(combined!=null)return combined;
        }
        if(type.isArray()&&!type.getComponentType().isPrimitive()) {
            Path combined=null;int count=Math.min(128,Array.getLength(value));
            for(int i=0;i<count;i++) {
                Path found=findEmbeddedPath(Array.get(value,i),depth+1,visited);
                if(found!=null){if(combined==null)combined=new Path();combined.addPath(found);}
            }
            if(combined!=null)return combined;
        }

        String[] pathMethods={"getPath","getShapePath","getOutline","getNativePath","toPath","path"};
        for(String methodName:pathMethods) {
            try {
                Method method=type.getMethod(methodName);
                if(method.getParameterTypes().length!=0||Modifier.isStatic(method.getModifiers()))continue;
                Object nested=method.invoke(value);
                Path found=findEmbeddedPath(nested,depth+1,visited);
                if(found!=null)return found;
            } catch(Throwable ignored) {}
        }

        int inspected=0;
        for(Class<?> cls=type;cls!=null&&cls!=Object.class&&inspected<64;cls=cls.getSuperclass()) {
            Field[] fields;
            try{fields=cls.getDeclaredFields();}catch(Throwable ignored){continue;}
            for(Field field:fields) {
                if(inspected++>=64)break;
                if(Modifier.isStatic(field.getModifiers())||field.getType().isPrimitive())continue;
                String fieldName=field.getName().toLowerCase(java.util.Locale.US);
                if(fieldName.contains("context")||fieldName.contains("listener")||fieldName.contains("callback")
                        ||fieldName.contains("bitmap")||fieldName.contains("drawable"))continue;
                try {
                    field.setAccessible(true);
                    Object nested=field.get(value);
                    Path found=findEmbeddedPath(nested,depth+1,visited);
                    if(found!=null)return found;
                } catch(Throwable ignored) {}
            }
        }
        return null;
    }

    private static Typeface findNativeTextTypeface(Object source) {
        if(source==null)return Typeface.create("sans-serif",Typeface.NORMAL);
        IdentityHashMap<Object,Boolean> seen=new IdentityHashMap<>();
        List<Object> pending=new ArrayList<>();pending.add(source);
        int visited=0;
        while(!pending.isEmpty()&&visited++<96) {
            Object current=pending.remove(pending.size()-1);
            if(current==null||seen.put(current,Boolean.TRUE)!=null)continue;
            if(current instanceof Typeface)return (Typeface)current;
            Class<?> cls=current.getClass();
            if(cls==String.class) {
                String name=(String)current;
                if(name.toLowerCase(java.util.Locale.US).contains("font"))
                    return Typeface.create(name,Typeface.NORMAL);
                continue;
            }
            if(cls.isPrimitive()||current instanceof Number||current instanceof Boolean
                    ||current instanceof CharSequence||cls.isEnum()||cls.getName().startsWith("android."))continue;
            for(Class<?> c=cls;c!=null&&c!=Object.class;c=c.getSuperclass()) {
                Field[] fields;
                try{fields=c.getDeclaredFields();}catch(Throwable ignored){continue;}
                for(Field field:fields) {
                    if(Modifier.isStatic(field.getModifiers())||field.getType().isPrimitive())continue;
                    String n=field.getName().toLowerCase(java.util.Locale.US);
                    if(!n.contains("font")&&!n.contains("typeface")&&!n.contains("textstyle"))continue;
                    try {
                        field.setAccessible(true);
                        Object candidate=field.get(current);
                        if(candidate instanceof Typeface)return (Typeface)candidate;
                        if(candidate instanceof String&&!((String)candidate).trim().isEmpty())
                            return Typeface.create((String)candidate,Typeface.NORMAL);
                        if(candidate!=null)pending.add(candidate);
                    } catch(Throwable ignored) {}
                }
            }
        }
        return Typeface.create("sans-serif",Typeface.NORMAL);
    }

    private static Path buildNativeTextPath(String text,float targetWidth,float targetHeight,Object source) {
        if(text==null||text.trim().isEmpty()||targetWidth<=1f||targetHeight<=1f)return null;
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(findNativeTextTypeface(source));
        paint.setTextSize(1000f);
        Paint.FontMetrics metrics=paint.getFontMetrics();
        String normalized=text.replace("\r\n","\n").replace('\r','\n');
        String[] lines=normalized.split("\n",-1);
        float lineAdvance=Math.max(1f,(metrics.descent-metrics.ascent+metrics.leading)*1.12f);
        Path outline=new Path();
        float baseline=-metrics.ascent;
        for(String line:lines) {
            if(!line.isEmpty())paint.getTextPath(line,0,line.length,0f,baseline,outline);
            baseline+=lineAdvance;
        }
        RectF bounds=new RectF();outline.computeBounds(bounds,true);
        if(bounds.width()<.01f||bounds.height()<.01f)return null;
        Matrix fit=new Matrix();
        fit.setRectToRect(bounds,new RectF(0f,0f,targetWidth,targetHeight),Matrix.ScaleToFit.CENTER);
        outline.transform(fit);
        outline.setFillType(Path.FillType.WINDING);
        return outline;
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
     * Sample a Keyflaw animation track with the same evaluator used by its
     * composition renderer (GH54Yq.Gy1Mj).
     */
    private static float readAnimatedTransform(String id,String keyPropertyName,long timeMs,float fallback) {
        try {
            Object store=keyframeStore.get();
            if(store==null)return fallback;
            Class<?> propertyClass=Class.forName("rCEYVi");
            Object property=propertyClass.getField(keyPropertyName).get(null);
            Object track=store.getClass().getMethod("CndAFIXdM",String.class,propertyClass).invoke(store,id,property);
            if(!(track instanceof List)||((List<?>)track).isEmpty())return fallback;
            Class<?> evaluator=Class.forName("GH54Yq");
            Object value=evaluator.getMethod("Gy1Mj",List.class,long.class,float.class)
                    .invoke(null,(List<?>)track,timeMs,fallback);
            return value instanceof Number?((Number)value).floatValue():fallback;
        } catch(Throwable ignored) {
            // A missing property/track must retain its static transform.
            return fallback;
        }
    }


    /** Sample a native Keyflaw transform keyframe track at composition time in milliseconds. */
    public static float sampleAnimatedTransform(String layerId,String keyPropertyName,long timeMs,float fallback) {
        if(layerId==null||layerId.isEmpty()||keyPropertyName==null||keyPropertyName.isEmpty())return fallback;
        return readAnimatedTransform(layerId,keyPropertyName,Math.max(0L,timeMs),fallback);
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

    private static void clearLastUndo(){
        lastUndo=null;undoComposition=new WeakReference<>(null);undoKeyframes=new WeakReference<>(null);undoTransforms=new WeakReference<>(null);
    }

    private static void rememberUndoOwner(){
        undoComposition=new WeakReference<>(composition.get());
        undoKeyframes=new WeakReference<>(keyframeStore.get());
        undoTransforms=new WeakReference<>(transformStore.get());
    }

    private static boolean undoOwnerMatches(){
        return undoKeyframes.get()==keyframeStore.get()
                &&undoTransforms.get()==transformStore.get()
                &&undoComposition.get()==composition.get();
    }

    public static boolean hasNativeUndo() {
        return lastUndo != null && !lastUndo.isEmpty() && undoOwnerMatches();
    }

    /**
     * Bake plugin-computed X/Y/rotation onto original layers. Existing keys outside
     * the baked time range are preserved; no Keyflaw compositor or playback solver is used.
     */
    public static synchronized int bakeNative(String[] layerIds, long[] times,
            float[][] xPixels, float[][] yPixels, float[][] rotations,
            long[] inPoints, long[] outPoints) throws Exception {
        Object keys=keyframeStore.get(), transforms=transformStore.get();
        if(keys==null||transforms==null) throw new IllegalStateException("The Keyflaw editor is no longer connected");
        if(layerIds==null||times==null||xPixels==null||yPixels==null||rotations==null||inPoints==null||outPoints==null||times.length==0)
            throw new IllegalArgumentException("Missing bake tracks or layer timing");
        if(xPixels.length<layerIds.length||yPixels.length<layerIds.length||rotations.length<layerIds.length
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
        Object keyRotation=keyPropClass.getField("SZCC6Zxc").get(null);
        Object propX=transformPropClass.getField("POSITION_X").get(null);
        Object propY=transformPropClass.getField("POSITION_Y").get(null);
        Object propRotation=transformPropClass.getField("ROTATION").get(null);
        Object[] keyProps={keyX,keyY,keyRotation}, transformProps={propX,propY,propRotation};

        List<UndoLayer> backup=new ArrayList<>();
        for(int i=0;i<layerIds.length;i++) {
            if(layerIds[i]==null||layerIds[i].length()==0||xPixels[i]==null||yPixels[i]==null||rotations[i]==null
                    ||xPixels[i].length!=times.length||yPixels[i].length!=times.length||rotations[i].length!=times.length)
                throw new IllegalArgumentException("Invalid target layer or frame count");
            long start=Math.max(0L,inPoints[i]);
            long end=outPoints[i]>0L?outPoints[i]:times[times.length-1];
            boolean hasSample=false;
            for(long t:times) if(t>=start&&t<=end){hasSample=true;break;}
            if(!hasSample) throw new IllegalArgumentException("No samples fall inside layer timing for "+layerIds[i]);
            List<?>[] tracks=new List<?>[3];
            for(int p=0;p<3;p++) {
                Object value=getTrack.invoke(keys,layerIds[i],keyProps[p]);
                tracks[p]=value instanceof List?new ArrayList<>((List<?>)value):new ArrayList<>();
            }
            float[] values=new float[3];
            for(int p=0;p<3;p++) {
                Object value=getTransform.invoke(transforms,layerIds[i],transformProps[p]);
                if(!(value instanceof Number)) throw new IllegalStateException("Native position unavailable for "+layerIds[i]);
                values[p]=((Number)value).floatValue();
            }
            backup.add(new UndoLayer(layerIds[i],keyProps,tracks,transformProps,values));
        }

        // Keep the prior successful bake's undo boundary until this transaction
        // commits. A failed replacement is rolled back and must not destroy it.
        List<UndoLayer> previousUndo=lastUndo;
        WeakReference<Object> previousUndoComposition=undoComposition;
        WeakReference<Object> previousUndoKeyframes=undoKeyframes;
        WeakReference<Object> previousUndoTransforms=undoTransforms;
        try {
            for(int i=0;i<layerIds.length;i++) {
                long start=Math.max(0L,inPoints[i]);
                long end=outPoints[i]>0L?outPoints[i]:times[times.length-1];
                List<Object> newX=new ArrayList<>(),newY=new ArrayList<>(),newRotation=new ArrayList<>();
                float lastX=0f,lastY=0f,lastRotation=0f;
                long firstBaked=Long.MAX_VALUE,lastBaked=Long.MIN_VALUE;
                for(int f=0;f<times.length;f++) {
                    if(times[f]<start||times[f]>end) continue;
                    newX.add(keyframeCtor.newInstance(null,times[f],xPixels[i][f],null,null,null,0,null,null,null,null,0x7f9));
                    newY.add(keyframeCtor.newInstance(null,times[f],yPixels[i][f],null,null,null,0,null,null,null,null,0x7f9));
                    newRotation.add(keyframeCtor.newInstance(null,times[f],rotations[i][f],null,null,null,0,null,null,null,null,0x7f9));
                    lastX=xPixels[i][f];lastY=yPixels[i][f];lastRotation=rotations[i][f];
                    firstBaked=Math.min(firstBaked,times[f]);lastBaked=Math.max(lastBaked,times[f]);
                }
                List<Object> xTrack=mergeOutsideBakedRange(backup.get(i).tracks[0],newX,keyTimeField,firstBaked,lastBaked);
                List<Object> yTrack=mergeOutsideBakedRange(backup.get(i).tracks[1],newY,keyTimeField,firstBaked,lastBaked);
                List<Object> rotationTrack=mergeOutsideBakedRange(backup.get(i).tracks[2],newRotation,keyTimeField,firstBaked,lastBaked);
                setTrack.invoke(keys,layerIds[i],keyX,xTrack);
                setTrack.invoke(keys,layerIds[i],keyY,yTrack);
                setTrack.invoke(keys,layerIds[i],keyRotation,rotationTrack);
                setTransform.invoke(transforms,layerIds[i],propX,lastX);
                setTransform.invoke(transforms,layerIds[i],propY,lastY);
                setTransform.invoke(transforms,layerIds[i],propRotation,lastRotation);
            }
            notifyHostProjectEdited();
            lastUndo=backup;
            rememberUndoOwner();
            return layerIds.length;
        } catch(Throwable failure) {
            boolean rollbackSucceeded=false;
            try {
                restoreNative(backup,keys,transforms,setTrack,setTransform);
                notifyHostProjectEdited();
                rollbackSucceeded=true;
            } catch(Throwable rollbackFailure) { failure.addSuppressed(rollbackFailure); }
            // Retain the previous one-step Undo only if rollback restored the same
            // live project stores. Otherwise discard it rather than applying it to
            // a different or partially restored project later.
            if(rollbackSucceeded && previousUndo!=null && !previousUndo.isEmpty()
                    &&previousUndoComposition.get()==composition.get()
                    &&previousUndoKeyframes.get()==keyframeStore.get()
                    &&previousUndoTransforms.get()==transformStore.get()) {
                lastUndo=previousUndo;
                undoComposition=previousUndoComposition;
                undoKeyframes=previousUndoKeyframes;
                undoTransforms=previousUndoTransforms;
            } else {
                clearLastUndo();
            }
            if(failure instanceof java.lang.reflect.InvocationTargetException
                    &&((java.lang.reflect.InvocationTargetException)failure).getCause()!=null)
                failure=((java.lang.reflect.InvocationTargetException)failure).getCause();
            if(failure instanceof Exception) throw (Exception)failure;
            throw new Exception("Native Keyflaw physics bake failed",failure);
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
        if(!undoOwnerMatches()){
            clearLastUndo();
            throw new IllegalStateException("The active Keyflaw project changed. The old bake undo was discarded to protect this project.");
        }
        Object keys=keyframeStore.get(), transforms=transformStore.get();
        if(keys==null||transforms==null) throw new IllegalStateException("The Keyflaw editor is no longer connected");
        Class<?> keyClass=keys.getClass(), transformClass=transforms.getClass();
        Class<?> keyPropClass=Class.forName("rCEYVi"), transformPropClass=Class.forName("oFFN83ek");
        java.lang.reflect.Method getTrack=keyClass.getMethod("CndAFIXdM",String.class,keyPropClass);
        java.lang.reflect.Method getTransform=transformClass.getMethod("fzZ6OQ2f",String.class,transformPropClass);
        java.lang.reflect.Method setTrack=keyClass.getMethod("l5z18uwsb",String.class,keyPropClass,List.class);
        java.lang.reflect.Method setTransform=transformClass.getMethod("URJ8dKDdJ",String.class,transformPropClass,float.class);
        List<UndoLayer> current=snapshotNative(backup,keys,transforms,getTrack,getTransform);
        try {
            restoreNative(backup,keys,transforms,setTrack,setTransform);
            notifyHostProjectEdited();
            clearLastUndo();
            return backup.size();
        } catch(Throwable failure) {
            try { restoreNative(current,keys,transforms,setTrack,setTransform); notifyHostProjectEdited(); }
            catch(Throwable rollbackFailure){failure.addSuppressed(rollbackFailure);}
            if(failure instanceof java.lang.reflect.InvocationTargetException
                    &&((java.lang.reflect.InvocationTargetException)failure).getCause()!=null)
                failure=((java.lang.reflect.InvocationTargetException)failure).getCause();
            if(failure instanceof Exception)throw (Exception)failure;
            throw new Exception("Native Keyflaw bake undo failed; the previous live state was restored where possible",failure);
        }
    }

    private static List<UndoLayer> snapshotNative(List<UndoLayer> basis,Object keys,Object transforms,
            Method getTrack,Method getTransform) throws Exception {
        List<UndoLayer> current=new ArrayList<>();
        for(UndoLayer item:basis){
            List<?>[] tracks=new List<?>[item.properties.length];
            float[] values=new float[item.transformProperties.length];
            for(int i=0;i<tracks.length;i++){
                Object value=getTrack.invoke(keys,item.id,item.properties[i]);
                tracks[i]=value instanceof List?new ArrayList<>((List<?>)value):Collections.emptyList();
            }
            for(int i=0;i<values.length;i++){
                Object value=getTransform.invoke(transforms,item.id,item.transformProperties[i]);
                if(!(value instanceof Number))throw new IllegalStateException("Current native position unavailable for "+item.id);
                values[i]=((Number)value).floatValue();
            }
            current.add(new UndoLayer(item.id,item.properties,tracks,item.transformProperties,values));
        }
        return current;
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
