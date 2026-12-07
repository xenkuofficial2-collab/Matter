package com.ryn.keyflaw.plugins;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Adds a parent's evaluated Puppet mesh displacement to child render transforms. */
public final class PuppetParentFollowBridge {
    private static final String TRANSFORM_CLASS = "tHyXZiAF";
    private static final float EPSILON = 0.00001f;
    private static volatile boolean warned;

    private PuppetParentFollowBridge() {}

    /** Render-only pass: returns a copy and never changes layer models or keyframes. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Map apply(Object renderer, List layers, Map transforms, long timeMs) {
        if (renderer == null || layers == null || layers.isEmpty()
                || transforms == null || transforms.isEmpty()) return transforms;
        try {
            Map<String,Object> models = new HashMap<>();
            Map<String,String> parents = new HashMap<>();
            for (Object layer : layers) {
                if (layer == null) continue;
                String id = stringField(layer, "fzZ6OQ2f");
                if (id == null || id.isEmpty()) continue;
                models.put(id, layer);
                String parentId = parentIdForLayer(layer);
                if (parentId != null && !parentId.isEmpty() && !id.equals(parentId)) {
                    parents.put(id, parentId);
                }
            }
            if (parents.isEmpty()) return transforms;

            Map<String,Object> adjusted = new HashMap<>(transforms);
            Map<String,Mesh> meshCache = new HashMap<>();
            Set<String> visiting = new HashSet<>();
            Set<String> visited = new HashSet<>();
            Set<String> changed = new HashSet<>();

            // Parent transforms must be adjusted before descendants. This is important
            // for nested rigs such as head -> eye group -> eye highlights.
            for (String childId : parents.keySet()) {
                if (!hasParentCycle(childId, parents)) {
                    applyParentFirst(childId, renderer, models, parents, adjusted,
                            meshCache, visiting, visited, changed, timeMs);
                }
            }
            return changed.isEmpty() ? transforms : adjusted;
        } catch (Throwable error) {
            if (!warned) {
                warned = true;
                System.err.println("Puppet parent-follow skipped: " + error.getClass().getSimpleName());
            }
            return transforms;
        }
    }

    /** Keyflow's layer model maps VcEHm to parentId and SxeTCYIx to groupId. */
    static String parentIdForLayer(Object layer) throws Exception {
        String value = stringField(layer, "VcEHm");
        return value == null || value.isEmpty() ? null : value;
    }

    private static void applyParentFirst(String childId, Object renderer,
                                         Map<String,Object> models,
                                         Map<String,String> parents,
                                         Map<String,Object> adjusted,
                                         Map<String,Mesh> meshCache,
                                         Set<String> visiting,
                                         Set<String> visited,
                                         Set<String> changed,
                                         long timeMs) throws Exception {
        if (visited.contains(childId) || !visiting.add(childId)) return;

        String parentId = parents.get(childId);
        if (parentId != null && models.containsKey(parentId)
                && !hasParentCycle(childId, parents)) {
            applyParentFirst(parentId, renderer, models, parents, adjusted,
                    meshCache, visiting, visited, changed, timeMs);

            Object parent = models.get(parentId);
            Object childTransform = adjusted.get(childId);
            Object parentTransform = adjusted.get(parentId);
            if (parent != null && childTransform != null && parentTransform != null) {
                Mesh mesh = meshCache.get(parentId);
                if (mesh == null && !meshCache.containsKey(parentId)) {
                    mesh = evaluateMesh(renderer, parent, timeMs);
                    meshCache.put(parentId, mesh);
                }
                if (mesh != null) {
                    float childX = floatField(childTransform, "fzZ6OQ2f");
                    float childY = floatField(childTransform, "v1mQyGQ4");
                    float anchorX = clamp(floatField(parentTransform, "URJ8dKDdJ"), 0f, 1f);
                    float anchorY = clamp(floatField(parentTransform, "CndAFIXdM"), 0f, 1f);

                    // Child positions are local to the parent's anchor. The Puppet
                    // mesh and the child transform are both in the parent's local space.
                    float px = mesh.minX + anchorX * (mesh.maxX - mesh.minX) + childX;
                    float py = mesh.minY + anchorY * (mesh.maxY - mesh.minY) + childY;
                    float[] delta = sampleDisplacement(mesh.rest, mesh.deformed, mesh.triangles,
                            px, py, mesh.minX, mesh.minY, mesh.maxX, mesh.maxY);
                    if (delta != null && Float.isFinite(delta[0]) && Float.isFinite(delta[1])
                            && (Math.abs(delta[0]) >= 0.01f || Math.abs(delta[1]) >= 0.01f)) {
                        Object next = withPosition(childTransform, childX + delta[0], childY + delta[1]);
                        if (next != null) {
                            adjusted.put(childId, next);
                            changed.add(childId);
                        }
                    }
                }
            }
        }
        visiting.remove(childId);
        visited.add(childId);
    }

    private static Mesh evaluateMesh(Object renderer, Object parent, long timeMs) throws Exception {
        Class<?> layerClass = Class.forName("KR2XxHdAY");
        Method evaluate = renderer.getClass().getMethod("Y83ic7", layerClass, Long.TYPE);
        Object result = evaluate.invoke(renderer, parent, Long.valueOf(timeMs));
        if (result == null) return null;
        // Y83ic7 returns qs(WUcUP6h, ..., LAY8O8).
        Object topology = publicField(result, "VcEHm");
        Object deformedResult = publicField(result, "SxeTCYIx");
        if (topology == null || deformedResult == null) return null;
        Object geometry = publicField(topology, "fzZ6OQ2f");
        if (geometry == null) return null;
        float[] rest = (float[]) publicField(geometry, "fzZ6OQ2f");
        int[] triangles = (int[]) publicField(geometry, "v1mQyGQ4");
        float[] deformed = (float[]) publicField(deformedResult, "fzZ6OQ2f");
        if (rest == null || deformed == null || triangles == null
                || rest.length < 6 || rest.length != deformed.length || triangles.length < 3) return null;
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (int i = 0; i + 1 < rest.length; i += 2) {
            float x = rest[i], y = rest[i + 1];
            if (!Float.isFinite(x) || !Float.isFinite(y)) return null;
            minX = Math.min(minX, x); minY = Math.min(minY, y);
            maxX = Math.max(maxX, x); maxY = Math.max(maxY, y);
        }
        if (!(maxX > minX) || !(maxY > minY)) return null;
        return new Mesh(rest, deformed, triangles, minX, minY, maxX, maxY);
    }

    /** Barycentric interpolation in a triangle; nearest-edge interpolation just outside. */
    static float[] sampleDisplacement(float[] rest, float[] deformed, int[] triangles,
                                      float x, float y, float minX, float minY,
                                      float maxX, float maxY) {
        if (rest == null || deformed == null || triangles == null || rest.length < 6
                || rest.length != deformed.length || triangles.length < 3
                || !Float.isFinite(x) || !Float.isFinite(y)) return null;
        float extent = (float)Math.hypot(maxX - minX, maxY - minY);
        if (!Float.isFinite(extent) || extent <= EPSILON) return null;
        float margin = Math.max(2f, extent * 0.35f);
        if (x < minX-margin || x > maxX+margin || y < minY-margin || y > maxY+margin) return null;

        int count = rest.length / 2;
        float best = Float.POSITIVE_INFINITY, bestX = 0f, bestY = 0f;
        boolean found = false;
        for (int i = 0; i + 2 < triangles.length; i += 3) {
            int a = triangles[i], b = triangles[i+1], c = triangles[i+2];
            if (a < 0 || b < 0 || c < 0 || a >= count || b >= count || c >= count) continue;
            float ax=rest[a*2], ay=rest[a*2+1], bx=rest[b*2], by=rest[b*2+1], cx=rest[c*2], cy=rest[c*2+1];
            float den=(by-cy)*(ax-cx)+(cx-bx)*(ay-cy);
            if (Math.abs(den) < EPSILON) continue;
            float wa=((by-cy)*(x-cx)+(cx-bx)*(y-cy))/den;
            float wb=((cy-ay)*(x-cx)+(ax-cx)*(y-cy))/den;
            float wc=1f-wa-wb;
            if (wa >= -EPSILON && wb >= -EPSILON && wc >= -EPSILON) {
                return weighted(rest,deformed,a,b,c,wa,wb,wc);
            }
            float[] ab=nearest(x,y,ax,ay,bx,by), bc=nearest(x,y,bx,by,cx,cy), ca=nearest(x,y,cx,cy,ax,ay);
            float dab=dist2(x,y,ab[0],ab[1]), dbc=dist2(x,y,bc[0],bc[1]), dca=dist2(x,y,ca[0],ca[1]);
            float d, dx, dy;
            if (dab <= dbc && dab <= dca) {
                d=dab; dx=mix(deformed[a*2]-ax,deformed[b*2]-bx,ab[2]);
                dy=mix(deformed[a*2+1]-ay,deformed[b*2+1]-by,ab[2]);
            } else if (dbc <= dca) {
                d=dbc; dx=mix(deformed[b*2]-bx,deformed[c*2]-cx,bc[2]);
                dy=mix(deformed[b*2+1]-by,deformed[c*2+1]-cy,bc[2]);
            } else {
                d=dca; dx=mix(deformed[c*2]-cx,deformed[a*2]-ax,ca[2]);
                dy=mix(deformed[c*2+1]-cy,deformed[a*2+1]-ay,ca[2]);
            }
            if (d < best) { best=d; bestX=dx; bestY=dy; found=true; }
        }
        return found ? new float[]{bestX,bestY} : null;
    }

    private static float[] weighted(float[] r,float[] d,int a,int b,int c,float wa,float wb,float wc) {
        return new float[]{
            wa*(d[a*2]-r[a*2])+wb*(d[b*2]-r[b*2])+wc*(d[c*2]-r[c*2]),
            wa*(d[a*2+1]-r[a*2+1])+wb*(d[b*2+1]-r[b*2+1])+wc*(d[c*2+1]-r[c*2+1])
        };
    }
    private static float[] nearest(float px,float py,float ax,float ay,float bx,float by) {
        float dx=bx-ax,dy=by-ay,len=dx*dx+dy*dy;
        float t=len<=EPSILON?0f:((px-ax)*dx+(py-ay)*dy)/len;
        t=clamp(t,0f,1f);
        return new float[]{ax+t*dx,ay+t*dy,t};
    }
    private static float dist2(float ax,float ay,float bx,float by) { float x=ax-bx,y=ay-by; return x*x+y*y; }
    private static float mix(float a,float b,float t) { return a+(b-a)*t; }
    private static float clamp(float v,float lo,float hi) { return Math.max(lo,Math.min(hi,v)); }

    static boolean hasParentCycle(String start, Map<String,String> parents) {
        Set<String> seen=new HashSet<>();
        String current=start;
        for(int depth=0;current!=null && depth<32;depth++) {
            if(!seen.add(current)) return true;
            current=parents.get(current);
        }
        return current!=null;
    }

    private static Object withPosition(Object t,float x,float y) throws Exception {
        Class<?> type=Class.forName(TRANSFORM_CLASS);
        Constructor<?> c=type.getConstructor(float.class,float.class,float.class,float.class,float.class,
                float.class,float.class,float.class,float.class,float.class,float.class);
        return c.newInstance(x,y,floatField(t,"cXGPd"),floatField(t,"JRlVn4f"),floatField(t,"l5z18uwsb"),
                floatField(t,"vrK4gU"),floatField(t,"URJ8dKDdJ"),floatField(t,"CndAFIXdM"),
                floatField(t,"KUafst"),floatField(t,"VcEHm"),floatField(t,"SxeTCYIx"));
    }
    private static Object publicField(Object o,String n) throws Exception { return o==null?null:o.getClass().getField(n).get(o); }
    private static String stringField(Object o,String n) throws Exception { Object v=publicField(o,n); return v instanceof String?(String)v:null; }
    private static float floatField(Object o,String n) throws Exception { Object v=publicField(o,n); return v instanceof Number?((Number)v).floatValue():0f; }

    private static final class Mesh {
        final float[] rest,deformed; final int[] triangles; final float minX,minY,maxX,maxY;
        Mesh(float[] r,float[] d,int[] t,float x0,float y0,float x1,float y1) {
            rest=r;deformed=d;triangles=t;minX=x0;minY=y0;maxX=x1;maxY=y1;
        }
    }
}
