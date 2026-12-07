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

    /**
     * Compatibility entry point for recovered Keyflow builds that may still call
     * this during MainActivity startup. Parent links are stored on Keyflow's
     * layer models (VcEHm) and are read directly by apply(); there is no separate
     * saved-link registry to initialize.
     */
    public static void loadParentLinks(android.content.Context context) {
        // Intentionally empty: native layer parent IDs are already persisted by Keyflow.
    }

    /**
     * Runs after Keyflow's native htdfeW() parent-chain composition. At this point
     * every transform in qs.SxeTCYIx is in composition/world coordinates. Keeping
     * this pass after native composition is essential: doing it on the input keyframe
     * map mixes local and world space, and Auto Sway motion can be lost for children.
     *
     * Keyflow's Y83ic7(layer,timeMs) calls its rdC00KvZj frame evaluator before
     * producing the mesh. In the live editor that evaluator is the Auto Sway physics
     * callback, so this samples the exact mesh state used for the rendered frame.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Object applyToResult(Object renderer, Object renderResult, long timeMs) {
        if (renderer == null || renderResult == null) return renderResult;
        try {
            Object layerValue = publicField(renderResult, "VcEHm");
            Object transformValue = publicField(renderResult, "SxeTCYIx");
            if (!(layerValue instanceof List) || !(transformValue instanceof Map)) return renderResult;
            List layers = (List) layerValue;
            Map transforms = (Map) transformValue;
            Map adjusted = applyComposed(renderer, layers, transforms, timeMs);
            if (adjusted != transforms) {
                // htdfeW returns a mutable HashMap inside qs. Update only transformed
                // child entries, retaining the exact qs and layer-list instances.
                for (Object key : adjusted.keySet()) {
                    Object value = adjusted.get(key);
                    if (value != transforms.get(key)) transforms.put(key, value);
                }
            }
        } catch (Throwable error) {
            if (!warned) {
                warned = true;
                System.err.println("Puppet post-compose follow skipped: "
                        + error.getClass().getSimpleName());
            }
        }
        return renderResult;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Map applyComposed(Object renderer, List layers, Map transforms, long timeMs) {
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

            // These are already-composed output transforms from native htdfeW(),
            // not the input per-layer/local transform map.
            Map<String,Object> adjusted = new HashMap<>(transforms);
            Map<String,Mesh> meshCache = new HashMap<>();
            Set<String> visiting = new HashSet<>();
            Set<String> visited = new HashSet<>();
            Set<String> changed = new HashSet<>();
            for (String childId : parents.keySet()) {
                if (!hasParentCycle(childId, parents)) {
                    applyParentFirstComposed(childId, renderer, layers, models, parents,
                            adjusted, meshCache, visiting, visited, changed, timeMs);
                }
            }
            return changed.isEmpty() ? transforms : adjusted;
        } catch (Throwable error) {
            if (!warned) {
                warned = true;
                System.err.println("Puppet post-compose map skipped: "
                        + error.getClass().getSimpleName());
            }
            return transforms;
        }
    }

    /** Keyflow stores the native linked-parent layer ID in VcEHm. */
    static String parentIdForLayer(Object layer) throws Exception {
        String value = stringField(layer, "VcEHm");
        return value == null || value.isEmpty() ? null : value;
    }

    private static void applyParentFirstComposed(String childId, Object renderer,
                                                  List<?> allLayers,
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
            applyParentFirstComposed(parentId, renderer, allLayers, models, parents,
                    adjusted, meshCache, visiting, visited, changed, timeMs);

            Object parent = models.get(parentId);
            Object child = models.get(childId);
            Object childTransform = adjusted.get(childId);
            Object parentTransform = adjusted.get(parentId);
            // htdfeW omits a transform when Keyflow has no valid native entry.
            // Never invent a fallback transform that diverges from the renderer.
            if (parent != null && child != null
                    && childTransform != null && parentTransform != null) {
                Mesh mesh = meshCache.get(parentId);
                if (mesh == null && !meshCache.containsKey(parentId)) {
                    mesh = evaluateMesh(renderer, parent, timeMs);
                    meshCache.put(parentId, mesh);
                }
                if (mesh != null) {
                    float[] sourceSize = sourceDimensions(parent, allLayers, timeMs);
                    if (sourceSize != null) {
                        float[] parentAnchor = parentAnchorCoordinates(parentTransform);
                        float[] attachment = worldPointToParentMesh(
                                floatField(childTransform, "fzZ6OQ2f"),
                                floatField(childTransform, "v1mQyGQ4"),
                                floatField(parentTransform, "fzZ6OQ2f"),
                                floatField(parentTransform, "v1mQyGQ4"),
                                floatField(parentTransform, "cXGPd"),
                                floatField(parentTransform, "JRlVn4f"),
                                floatField(parentTransform, "l5z18uwsb"),
                                sourceSize[0], sourceSize[1],
                                parentAnchor[0], parentAnchor[1]);
                        if (attachment != null) {
                            Deformation local = sampleDeformation(mesh.rest, mesh.deformed,
                                    mesh.triangles, attachment[0], attachment[1],
                                    mesh.minX, mesh.minY, mesh.maxX, mesh.maxY);
                            if (local != null && local.isFinite()
                                    && (Math.abs(local.dx) >= 0.01f || Math.abs(local.dy) >= 0.01f
                                    || !local.isIdentity(0.001f))) {
                                Object next = withParentWorldDeformation(
                                        childTransform, parentTransform, local);
                                if (next != null) {
                                    adjusted.put(childId, next);
                                    changed.add(childId);
                                }
                            }
                        }
                    }
                }
            }
        }
        visiting.remove(childId);
        visited.add(childId);
    }

    /** Reads intrinsic source dimensions through the same accessor as Keyflow's renderer. */
    /** Reads native bounds, or the computed composite bounds for a Group parent. */
    static float[] sourceDimensions(Object layer,List<?> allLayers,long timeMs) throws Exception {
        if (layer == null) return null;
        Object source = fieldValue(layer,"JRlVn4f");
        Object size;
        if (source != null && "CWUidU".equals(source.getClass().getSimpleName())) {
            size = PuppetGroupMeshBridge.groupSize(layer, allLayers, timeMs);
        } else {
            size = layer.getClass().getMethod("fzZ6OQ2f").invoke(layer);
        }
        if (size == null) return null;
        // Keyflow's xF8XICOE accessors are crossed relative to field names:
        // v1mQyGQ4() returns the first constructor argument (width),
        // and fzZ6OQ2f() returns the second argument (height).
        float width = numberResult(size.getClass().getMethod("v1mQyGQ4").invoke(size));
        float height = numberResult(size.getClass().getMethod("fzZ6OQ2f").invoke(size));
        if (!Float.isFinite(width) || !Float.isFinite(height) || width <= 0f || height <= 0f) return null;
        return new float[]{width,height};
    }

    private static Object fieldValue(Object target,String name) throws Exception {
        if(target==null)return null;
        for(Class<?> c=target.getClass();c!=null&&c!=Object.class;c=c.getSuperclass()) {
            try {
                Field f=c.getDeclaredField(name);f.setAccessible(true);return f.get(target);
            } catch(NoSuchFieldException ignored) {}
        }
        return null;
    }

    private static float numberResult(Object value) {
        return value instanceof Number ? ((Number)value).floatValue() : Float.NaN;
    }

    /**
     * tHyXZiAF stores ANCHOR_X in URJ8dKDdJ and ANCHOR_Y in CndAFIXdM.
     * Return the pair in X/Y order; the obfuscated fields are not ordered by axis.
     */
    static float[] parentAnchorCoordinates(Object transform) throws Exception {
        return new float[]{
                floatField(transform, "URJ8dKDdJ"),
                floatField(transform, "CndAFIXdM")
        };
    }

    /**
     * Converts a child pivot from the composed composition/world transform back to
     * the parent's undeformed mesh-local coordinates. Call only after native htdfeW().
     */
    static float[] worldPointToParentMesh(float childWorldX, float childWorldY,
                                          float parentWorldX, float parentWorldY,
                                          float parentScaleX, float parentScaleY,
                                          float parentRotationDegrees,
                                          float parentWidth, float parentHeight,
                                          float anchorX, float anchorY) {
        if (!Float.isFinite(childWorldX) || !Float.isFinite(childWorldY)
                || !Float.isFinite(parentWorldX) || !Float.isFinite(parentWorldY)
                || !Float.isFinite(parentScaleX) || !Float.isFinite(parentScaleY)
                || !Float.isFinite(parentRotationDegrees) || !Float.isFinite(parentWidth)
                || !Float.isFinite(parentHeight) || !Float.isFinite(anchorX)
                || !Float.isFinite(anchorY) || parentWidth <= 0f || parentHeight <= 0f
                || Math.abs(parentScaleX) < EPSILON || Math.abs(parentScaleY) < EPSILON) return null;
        double r = Math.toRadians(parentRotationDegrees);
        float c = (float)Math.cos(r), sn = (float)Math.sin(r);
        float dx = childWorldX - parentWorldX, dy = childWorldY - parentWorldY;
        float localX = (c * dx + sn * dy) / parentScaleX;
        float localY = (-sn * dx + c * dy) / parentScaleY;
        return new float[]{anchorX * parentWidth + localX, anchorY * parentHeight + localY};
    }

    /** Converts a Puppet mesh deformation Jacobian into composition/world space. */
    static Deformation toWorldDeformation(float scaleX, float scaleY,
                                          float rotationDegrees, Deformation local) {
        if (local == null || !local.isFinite() || !Float.isFinite(scaleX)
                || !Float.isFinite(scaleY) || !Float.isFinite(rotationDegrees)
                || Math.abs(scaleX) < EPSILON || Math.abs(scaleY) < EPSILON) return null;
        double r = Math.toRadians(rotationDegrees);
        float c = (float)Math.cos(r), sn = (float)Math.sin(r);
        float a00 = c * scaleX, a01 = -sn * scaleY;
        float a10 = sn * scaleX, a11 = c * scaleY;
        float det = a00*a11 - a01*a10;
        if (!Float.isFinite(det) || Math.abs(det) < EPSILON) return null;
        float i00 = a11/det, i01 = -a01/det;
        float i10 = -a10/det, i11 = a00/det;
        float b00 = local.j00*i00 + local.j01*i10;
        float b01 = local.j00*i01 + local.j01*i11;
        float b10 = local.j10*i00 + local.j11*i10;
        float b11 = local.j10*i01 + local.j11*i11;
        float j00 = a00*b00 + a01*b10;
        float j01 = a00*b01 + a01*b11;
        float j10 = a10*b00 + a11*b10;
        float j11 = a10*b01 + a11*b11;
        float dx = a00*local.dx + a01*local.dy;
        float dy = a10*local.dx + a11*local.dy;
        Deformation result = new Deformation(dx,dy,j00,j01,j10,j11);
        return result.isFinite() ? result : null;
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

    /** Compatibility helper retained for existing tests and callers. */
    static float[] sampleDisplacement(float[] rest, float[] deformed, int[] triangles,
                                      float x, float y, float minX, float minY,
                                      float maxX, float maxY) {
        Deformation value = sampleDeformation(rest, deformed, triangles,
                x, y, minX, minY, maxX, maxY);
        return value == null ? null : new float[]{value.dx, value.dy};
    }

    /**
     * Samples the actual piecewise-affine mesh map. Besides translation, the returned
     * Jacobian lets child layers inherit local rotation and scale as the Puppet mesh bends.
     */
    static Deformation sampleDeformation(float[] rest, float[] deformed, int[] triangles,
                                         float x, float y, float minX, float minY,
                                         float maxX, float maxY) {
        if (rest == null || deformed == null || triangles == null || rest.length < 6
                || rest.length != deformed.length || triangles.length < 3
                || !Float.isFinite(x) || !Float.isFinite(y)) return null;
        float extent = (float)Math.hypot(maxX - minX, maxY - minY);
        if (!Float.isFinite(extent) || extent <= EPSILON) return null;
        // Only extrapolate close to the actual mesh boundary. This also rejects
        // stale/off-comp children instead of attaching them to unrelated geometry.
        float margin = Math.max(2f, extent * 0.35f);
        if (x < minX-margin || x > maxX+margin || y < minY-margin || y > maxY+margin) return null;

        int count = rest.length / 2;
        float bestDistance = Float.POSITIVE_INFINITY;
        int bestA = -1, bestB = -1, bestC = -1;
        for (int i = 0; i + 2 < triangles.length; i += 3) {
            int a = triangles[i], b = triangles[i+1], c = triangles[i+2];
            if (a < 0 || b < 0 || c < 0 || a >= count || b >= count || c >= count) continue;
            float ax=rest[a*2], ay=rest[a*2+1];
            float bx=rest[b*2], by=rest[b*2+1];
            float cx=rest[c*2], cy=rest[c*2+1];
            float den=(by-cy)*(ax-cx)+(cx-bx)*(ay-cy);
            if (Math.abs(den) < EPSILON) continue;
            float wa=((by-cy)*(x-cx)+(cx-bx)*(y-cy))/den;
            float wb=((cy-ay)*(x-cx)+(ax-cx)*(y-cy))/den;
            float wc=1f-wa-wb;
            if (wa >= -EPSILON && wb >= -EPSILON && wc >= -EPSILON) {
                float dx=wa*(deformed[a*2]-ax)+wb*(deformed[b*2]-bx)+wc*(deformed[c*2]-cx);
                float dy=wa*(deformed[a*2+1]-ay)+wb*(deformed[b*2+1]-by)+wc*(deformed[c*2+1]-cy);
                float[] j=triangleJacobian(rest,deformed,a,b,c);
                if (j == null) continue;
                return new Deformation(dx,dy,j[0],j[1],j[2],j[3]);
            }

            // Outside a triangle, retain the closest triangle, not just its closest
            // edge tangent. The full 2-D affine map is needed for points just below
            // a face mesh: a tangent-only edge Jacobian drops the normal/Y bend, so
            // a mouth attached at the lower boundary can stay screen-fixed vertically.
            float[] ab=nearest(x,y,ax,ay,bx,by);
            float[] bc=nearest(x,y,bx,by,cx,cy);
            float[] ca=nearest(x,y,cx,cy,ax,ay);
            float distance=Math.min(dist2(x,y,ab[0],ab[1]),
                    Math.min(dist2(x,y,bc[0],bc[1]),dist2(x,y,ca[0],ca[1])));
            if (distance < bestDistance) {
                bestDistance=distance;
                bestA=a; bestB=b; bestC=c;
            }
        }

        // A point inside the source mesh bounds but outside all triangles may be
        // inside a transparent hole/concave cutout. Never bridge across such holes.
        if (x >= minX-EPSILON && x <= maxX+EPSILON
                && y >= minY-EPSILON && y <= maxY+EPSILON) return null;
        if (bestA < 0 || bestDistance > margin*margin) return null;

        // Extrapolate the nearest triangle's complete affine transform at the
        // original point. Barycentric weights are intentionally not clamped here.
        int a=bestA, b=bestB, c=bestC;
        float ax=rest[a*2], ay=rest[a*2+1];
        float bx=rest[b*2], by=rest[b*2+1];
        float cx=rest[c*2], cy=rest[c*2+1];
        float den=(by-cy)*(ax-cx)+(cx-bx)*(ay-cy);
        if (Math.abs(den) < EPSILON) return null;
        float wa=((by-cy)*(x-cx)+(cx-bx)*(y-cy))/den;
        float wb=((cy-ay)*(x-cx)+(ax-cx)*(y-cy))/den;
        float wc=1f-wa-wb;
        float dx=wa*(deformed[a*2]-ax)+wb*(deformed[b*2]-bx)+wc*(deformed[c*2]-cx);
        float dy=wa*(deformed[a*2+1]-ay)+wb*(deformed[b*2+1]-by)+wc*(deformed[c*2+1]-cy);
        float[] j=triangleJacobian(rest,deformed,a,b,c);
        if (j == null) return null;
        Deformation extrapolated=new Deformation(dx,dy,j[0],j[1],j[2],j[3]);
        return extrapolated.isFinite() ? extrapolated : null;
    }

    private static float[] triangleJacobian(float[] rest,float[] deformed,int a,int b,int c) {
        float ax=rest[a*2], ay=rest[a*2+1];
        float r1x=rest[b*2]-ax, r1y=rest[b*2+1]-ay;
        float r2x=rest[c*2]-ax, r2y=rest[c*2+1]-ay;
        float d1x=deformed[b*2]-deformed[a*2], d1y=deformed[b*2+1]-deformed[a*2+1];
        float d2x=deformed[c*2]-deformed[a*2], d2y=deformed[c*2+1]-deformed[a*2+1];
        float det=r1x*r2y-r2x*r1y;
        if (Math.abs(det)<EPSILON) return null;
        float inv=1f/det;
        return new float[]{
                (d1x*r2y-d2x*r1y)*inv,
                (-d1x*r2x+d2x*r1x)*inv,
                (d1y*r2y-d2y*r1y)*inv,
                (-d1y*r2x+d2y*r1x)*inv
        };
    }

    private static float[] nearest(float px,float py,float ax,float ay,float bx,float by) {
        float dx=bx-ax,dy=by-ay,len=dx*dx+dy*dy;
        float t=len<=EPSILON?0f:((px-ax)*dx+(py-ay)*dy)/len;
        t=clamp(t,0f,1f);
        return new float[]{ax+t*dx,ay+t*dy,t};
    }
    private static float dist2(float ax,float ay,float bx,float by) {
        float x=ax-bx,y=ay-by; return x*x+y*y;
    }
    private static float mix(float a,float b,float t) { return a+(b-a)*t; }
    private static float clamp(float value,float minimum,float maximum) {
        return Math.max(minimum,Math.min(maximum,value));
    }

    static float[] mapOrientationAndScale(float scaleX,float scaleY,float rotationDegrees,
                                          Deformation deformation) {
        double radians=Math.toRadians(rotationDegrees);
        float c=(float)Math.cos(radians), s=(float)Math.sin(radians);
        float xAxisX=deformation.j00*c+deformation.j01*s;
        float xAxisY=deformation.j10*c+deformation.j11*s;
        float yAxisX=deformation.j00*(-s)+deformation.j01*c;
        float yAxisY=deformation.j10*(-s)+deformation.j11*c;
        float mappedScaleX=scaleX*(float)Math.hypot(xAxisX,xAxisY);
        float mappedScaleY=scaleY*(float)Math.hypot(yAxisX,yAxisY);
        float mappedRotation=(float)Math.toDegrees(Math.atan2(xAxisY,xAxisX));
        return new float[]{mappedScaleX,mappedScaleY,mappedRotation};
    }

    private static Object withParentWorldDeformation(Object childTransform,
                                                       Object parentTransform,
                                                       Deformation localDeformation) throws Exception {
        Deformation world = toWorldDeformation(
                floatField(parentTransform,"cXGPd"),
                floatField(parentTransform,"JRlVn4f"),
                floatField(parentTransform,"l5z18uwsb"), localDeformation);
        if (world == null) return null;
        Class<?> type=Class.forName(TRANSFORM_CLASS);
        Constructor<?> constructor=type.getConstructor(float.class,float.class,float.class,float.class,float.class,
                float.class,float.class,float.class,float.class,float.class,float.class);
        float x=floatField(childTransform,"fzZ6OQ2f")+world.dx;
        float y=floatField(childTransform,"v1mQyGQ4")+world.dy;
        float scaleX=floatField(childTransform,"cXGPd");
        float scaleY=floatField(childTransform,"JRlVn4f");
        float rotation=floatField(childTransform,"l5z18uwsb");
        float[] mapped=mapOrientationAndScale(scaleX,scaleY,rotation,world);
        return constructor.newInstance(x,y,mapped[0],mapped[1],mapped[2],
                floatField(childTransform,"vrK4gU"),floatField(childTransform,"URJ8dKDdJ"),
                floatField(childTransform,"CndAFIXdM"),floatField(childTransform,"KUafst"),
                floatField(childTransform,"VcEHm"),floatField(childTransform,"SxeTCYIx"));
    }

    static final class Deformation {
        final float dx,dy,j00,j01,j10,j11;
        Deformation(float dx,float dy,float j00,float j01,float j10,float j11) {
            this.dx=dx;this.dy=dy;this.j00=j00;this.j01=j01;this.j10=j10;this.j11=j11;
        }
        boolean isFinite() {
            return Float.isFinite(dx)&&Float.isFinite(dy)&&Float.isFinite(j00)&&Float.isFinite(j01)
                    &&Float.isFinite(j10)&&Float.isFinite(j11);
        }
        boolean isIdentity(float epsilon) {
            return Math.abs(j00-1f)<epsilon&&Math.abs(j01)<epsilon
                    &&Math.abs(j10)<epsilon&&Math.abs(j11-1f)<epsilon;
        }
    }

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
