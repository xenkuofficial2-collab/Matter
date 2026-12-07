package com.ryn.keyflaw.plugins;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Supplies native Group dimensions to Keyflow's existing Puppet alpha-mask renderer.
 * The actual alpha mask is rendered by Keyflow, so transparent gaps, child opacity,
 * masks, shape paths and stacking continue to come from its own compositor.
 */
public final class PuppetGroupMeshBridge {
    private static final String GROUP_SOURCE = "CWUidU";
    private static final float MIN_SIZE = 1.0f;
    private static final int MAX_DEPTH = 12;

    private PuppetGroupMeshBridge() {}

    /** Called by the Puppet inspector gate; empty groups remain ineligible. */
    public static boolean isEligible(Object layer) {
        try {
            return groupSize(layer, liveRootLayers(), 0L) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Group renderers use this overload to obtain bounds at their composition timestamp. */
    public static Object groupSize(Object layer, long timeMs) {
        return groupSize(layer, liveRootLayers(), timeMs);
    }

    @SuppressWarnings("unchecked")
    private static List<?> liveRootLayers() {
        try {
            Class<?> bridge = Class.forName("com.ryn.keyflaw.plugins.MatterMotionBridge");
            Method method = bridge.getDeclaredMethod("rootListSnapshot");
            method.setAccessible(true);
            Object value = method.invoke(null);
            return value instanceof List ? (List<?>)value : java.util.Collections.emptyList();
        } catch (Throwable ignored) {
            return java.util.Collections.emptyList();
        }
    }

    /**
     * Returns Keyflow's native Xf8XICOE size object for a Group at composition time.
     * The live layer snapshot carries evaluated animation, exact source bounds and
     * normalized anchor values; root layers are used to resolve nested Group IDs.
     */
    public static Object groupSize(Object layer, List<?> rootLayers, long timeMs) {
        try {
            if (!isGroup(layer)) return null;
            Object source = field(layer, "JRlVn4f");
            Object rawIds = field(source, "fzZ6OQ2f");
            if (!(rawIds instanceof List) || ((List<?>)rawIds).isEmpty()) return null;

            List<?> evaluated = evaluatedLayers(Math.max(0L, timeMs));
            if (evaluated.isEmpty()) return null;

            Map<String,Object> sourceModels = new HashMap<>();
            if (rootLayers == null) rootLayers = liveRootLayers();
            indexModels(rootLayers, sourceModels);
            indexEvaluatedModels(evaluated, sourceModels);

            Set<String> descendants = new HashSet<>();
            collectDescendants(layer, sourceModels, descendants,
                    new IdentityHashMap<Object,Boolean>(), 0);
            if (descendants.isEmpty()) return null;

            List<RectLayer> rects = new ArrayList<>();
            for (Object item : evaluated) {
                String id = string(item, "id");
                if (!descendants.contains(id)) continue;
                float width = number(item, "width", 0f);
                float height = number(item, "height", 0f);
                if (!(width > 0f) || !(height > 0f)) continue;
                rects.add(new RectLayer(
                        number(item, "x", 0f), number(item, "y", 0f),
                        width, height,
                        number(item, "scaleX", 1f), number(item, "scaleY", 1f),
                        number(item, "rotation", 0f),
                        number(item, "anchorX", 0.5f), number(item, "anchorY", 0.5f)));
            }
            float[] bounds = computeBounds(rects);
            if (bounds == null) return null;
            float width = bounds[2] - bounds[0];
            float height = bounds[3] - bounds[1];
            if (!Float.isFinite(width) || !Float.isFinite(height)
                    || width < MIN_SIZE || height < MIN_SIZE) return null;

            Class<?> sizeClass = Class.forName("xF8XICOE");
            Constructor<?> constructor = sizeClass.getConstructor(Float.TYPE, Float.TYPE);
            return constructor.newInstance(Float.valueOf(width), Float.valueOf(height));
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Pure geometry used by regression tests; returns [minX,minY,maxX,maxY]. */
    static float[] computeBounds(List<RectLayer> layers) {
        if (layers == null || layers.isEmpty()) return null;
        float minX=Float.POSITIVE_INFINITY, minY=Float.POSITIVE_INFINITY;
        float maxX=Float.NEGATIVE_INFINITY, maxY=Float.NEGATIVE_INFINITY;
        boolean found=false;
        for (RectLayer layer : layers) {
            if (layer == null || !(layer.width > 0f) || !(layer.height > 0f)
                    || !finite(layer.x,layer.y,layer.width,layer.height,layer.scaleX,
                    layer.scaleY,layer.rotation,layer.anchorX,layer.anchorY)) continue;
            double radians=Math.toRadians(layer.rotation);
            float c=(float)Math.cos(radians), s=(float)Math.sin(radians);
            float left=-layer.anchorX*layer.width;
            float top=-layer.anchorY*layer.height;
            float right=left+layer.width, bottom=top+layer.height;
            float[] xs={left,right,right,left};
            float[] ys={top,top,bottom,bottom};
            for (int i=0;i<4;i++) {
                float lx=xs[i]*layer.scaleX;
                float ly=ys[i]*layer.scaleY;
                float x=layer.x+lx*c-ly*s;
                float y=layer.y+lx*s+ly*c;
                if (!Float.isFinite(x)||!Float.isFinite(y)) continue;
                minX=Math.min(minX,x); minY=Math.min(minY,y);
                maxX=Math.max(maxX,x); maxY=Math.max(maxY,y);
                found=true;
            }
        }
        return found && maxX>minX && maxY>minY
                ? new float[]{minX,minY,maxX,maxY} : null;
    }

    private static boolean finite(float... values) {
        for(float v:values) if(!Float.isFinite(v)) return false;
        return true;
    }

    private static List<?> evaluatedLayers(long timeMs) throws Exception {
        Class<?> bridge=Class.forName("com.ryn.keyflaw.plugins.MatterMotionBridge");
        Method method=bridge.getMethod("projectLayers",Long.TYPE);
        Object value=method.invoke(null,Long.valueOf(timeMs));
        return value instanceof List ? (List<?>)value : java.util.Collections.emptyList();
    }

    private static boolean isGroup(Object layer) throws Exception {
        Object source=field(layer,"JRlVn4f");
        return source!=null && GROUP_SOURCE.equals(source.getClass().getSimpleName());
    }

    private static void indexModels(List<?> items,Map<String,Object> result) throws Exception {
        if(items==null) return;
        for(Object item:items) {
            if(item==null) continue;
            String id=stringField(item,"fzZ6OQ2f");
            if(id!=null&&!id.isEmpty()) result.put(id,item);
        }
    }

    private static void indexEvaluatedModels(List<?> evaluated,Map<String,Object> result) throws Exception {
        for(Object item:evaluated) {
            if(item==null) continue;
            String id=string(item,"id");
            Object model=field(item,"model");
            if(id!=null&&!id.isEmpty()&&model!=null) result.put(id,model);
        }
    }

    private static void collectDescendants(Object group,Map<String,Object> models,
                                           Set<String> ids,IdentityHashMap<Object,Boolean> seen,
                                           int depth) throws Exception {
        if(group==null||depth>MAX_DEPTH||seen.put(group,Boolean.TRUE)!=null)return;
        Object source=field(group,"JRlVn4f");
        if(source==null||!GROUP_SOURCE.equals(source.getClass().getSimpleName()))return;
        Object refs=field(source,"fzZ6OQ2f");
        if(!(refs instanceof Iterable))return;
        for(Object ref:(Iterable<?>)refs) {
            String childId=ref instanceof String?(String)ref:stringField(ref,"fzZ6OQ2f");
            if(childId==null||childId.isEmpty()||!ids.add(childId))continue;
            Object child=ref instanceof String?models.get(childId):ref;
            if(child!=null&&isGroup(child))collectDescendants(child,models,ids,seen,depth+1);
        }
    }

    private static Object field(Object target,String name) throws Exception {
        if(target==null)return null;
        for(Class<?> c=target.getClass();c!=null&&c!=Object.class;c=c.getSuperclass()) {
            try {
                Field f=c.getDeclaredField(name); f.setAccessible(true); return f.get(target);
            } catch(NoSuchFieldException ignored) {}
        }
        return null;
    }
    private static String stringField(Object target,String name) throws Exception {
        Object v=field(target,name); return v instanceof String?(String)v:null;
    }
    private static String string(Object target,String name) throws Exception {
        Object v=field(target,name); return v instanceof String?(String)v:null;
    }
    private static float number(Object target,String name,float fallback) throws Exception {
        Object v=field(target,name); return v instanceof Number?((Number)v).floatValue():fallback;
    }

    static final class RectLayer {
        final float x,y,width,height,scaleX,scaleY,rotation,anchorX,anchorY;
        RectLayer(float x,float y,float width,float height,float scaleX,float scaleY,
                  float rotation,float anchorX,float anchorY) {
            this.x=x;this.y=y;this.width=width;this.height=height;this.scaleX=scaleX;
            this.scaleY=scaleY;this.rotation=rotation;this.anchorX=anchorX;this.anchorY=anchorY;
        }
    }
}
