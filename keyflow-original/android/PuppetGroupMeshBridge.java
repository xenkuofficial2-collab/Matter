package com.ryn.keyflaw.plugins;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.lang.ref.WeakReference;

/** Prepares a native Puppet mesh for Keyflow's already-composited Group render path. */
public final class PuppetGroupMeshBridge {
    private static volatile WeakReference<Object> rendererRef = new WeakReference<Object>(null);
    // Layer/transform collections supplied by the renderer can be short-lived frame
    // objects. Keep a defensive snapshot strongly until the next frame is captured;
    // otherwise GC can clear the only references between preview rendering and a
    // user's Puppet pin gesture.
    private static volatile FrameSnapshot frameSnapshot;
    // The Puppet inspector receives the complete composition list even when the
    // animation renderer is currently evaluating only a filtered subset.
    private static volatile List<?> availableLayers;
    // Final Kotlin layer models cannot always be mutated reflectively on ART.
    // Keep a Puppet state overlay until Keyflow publishes its immutable layer copy.
    private static final Map<String, Object> PUPPET_STATE_OVERRIDES =
            Collections.synchronizedMap(new java.util.HashMap<String, Object>());

    private static volatile boolean warned;
    private static final Map<String, MeshCacheEntry> MESH_CACHE =
            Collections.synchronizedMap(new java.util.HashMap<String, MeshCacheEntry>());
    // Active Group Puppet uses the same union-bounds origin as its off-screen bitmap.
    private static volatile String activePuppetGroupId;
    private static volatile GroupOrigin activePuppetGroupOrigin;
    private static final float MIN_SIZE = 2f;
    private static final float PIN_SPACING = 4f;
    private static final int MAX_GROUP_RENDER_DEPTH = 32;
    private static final ThreadLocal<Set<String>> GROUP_RENDER_STACK =
            new ThreadLocal<Set<String>>() {
                @Override protected Set<String> initialValue() {
                    return new java.util.HashSet<String>();
                }
            };


    private PuppetGroupMeshBridge() {}

    @SuppressWarnings("rawtypes")
    public static void captureFrame(Object renderer, List layers, Map transforms, long timeMs) {
        if (renderer == null || layers == null || transforms == null) return;
        rendererRef = new WeakReference<Object>(renderer);
        FrameSnapshot next = snapshotFrame(layers, transforms);
        if (next != null) {
            frameSnapshot = next;
            // The renderer may receive a filtered draw list. Keep the full composition
            // captured by the Puppet session authoritative for the layer picker.
            if (availableLayers == null) availableLayers = next.layers;
        }
    }

    /** Capture the full editor composition for Puppet Link and Group membership. */
    @SuppressWarnings("rawtypes")
    public static void captureLayers(List layers) {
        if (layers == null) return;
        availableLayers = Collections.unmodifiableList(new ArrayList<Object>(layers));
    }

    /** Use renderer layers only until the Puppet session publishes the full editor list. */
    @SuppressWarnings("rawtypes")
    static void captureFallbackLayers(List layers) {
        if (layers == null || availableLayers != null) return;
        availableLayers = Collections.unmodifiableList(new ArrayList<Object>(layers));
    }

    /** Copy only the collection containers; Keyflow layer and transform values remain shared. */
    static FrameSnapshot snapshotFrame(List<?> layers, Map<?,?> transforms) {
        if (layers == null || transforms == null) return null;
        return new FrameSnapshot(new ArrayList<Object>(layers),
                new java.util.HashMap<Object,Object>(transforms));
    }

    /** Current composition layer snapshot for the native Puppet Link selector. */
    public static List<?> frameLayers() {
        List<?> current = availableLayers;
        if (current != null) return current;
        FrameSnapshot snapshot = frameSnapshot;
        return snapshot == null ? Collections.emptyList() : snapshot.layers;
    }

    /**
     * Puppet treats a Group as one composited layer. If Keyflow's active Puppet
     * selection still points at one of that Group's child layers, route the
     * Puppet editor to the containing Group instead. Climb nested Groups so the
     * outer composited layer owns the mesh, pins and keyframes.
     */
    public static Object resolvePuppetTarget(Object layer, List<?> layers) {
        if (layer == null || layers == null || layers.isEmpty()) return layer;
        // A deliberately selected Group remains the target. For a child selection,
        // resolve only the nearest containing Group so nested Group selection stays
        // predictable and does not silently jump to an unrelated outer container.
        if (PuppetLayerLinkBridge.isGroupSource(layer)) return layer;
        String selectedId = layerId(layer);
        if (selectedId == null) return layer;
        Object parent = containingGroup(selectedId, layers);
        return parent == null ? layer : parent;
    }

    /** Resolve the persistence key to the same Group used by the Puppet editor. */
    public static String resolvePuppetTargetId(String selectedId, List<?> layers) {
        if (selectedId == null || selectedId.trim().isEmpty() || layers == null)
            return selectedId;
        for (Object layer : layers) {
            if (selectedId.equals(layerId(layer))) {
                Object target = resolvePuppetTarget(layer, layers);
                String targetId = layerId(target);
                return targetId == null ? selectedId : targetId;
            }
        }
        return selectedId;
    }

    private static Object containingGroup(String childId, List<?> layers) {
        for (Object candidate : layers) {
            if (candidate == null || !PuppetLayerLinkBridge.isGroupSource(candidate)) continue;
            try {
                Object source = field(candidate, "JRlVn4f");
                Object childRefs = field(source, "fzZ6OQ2f");
                if (!(childRefs instanceof List)) continue;
                for (Object childRef : (List<?>) childRefs) {
                    String id = childRef instanceof String ? (String) childRef
                            : layerId(childRef);
                    if (childId.equals(id)) return candidate;
                }
            } catch (Throwable ignored) { }
        }
        return null;
    }

    public static String layerId(Object layer) {
        try { return stringField(layer, "fzZ6OQ2f"); }
        catch (Throwable ignored) { return null; }
    }

    public static String layerName(Object layer) {
        try {
            String name = stringField(layer, "v1mQyGQ4");
            String id = stringField(layer, "fzZ6OQ2f");
            return name == null || name.trim().isEmpty() ? (id == null ? "Layer" : id) : name;
        } catch (Throwable ignored) { return "Layer"; }
    }

    /**
     * Returns the current Puppet state, including a temporary overlay for Group
     * meshes when ART refuses reflective writes to Keyflow's final model fields.
     */
    public static Object puppetState(Object layer) {
        if (layer == null) return null;
        String id = layerId(layer);
        Object override = id == null ? null : PUPPET_STATE_OVERRIDES.get(id);
        Object current = null;
        try { current = field(layer, "uRBL19FxQ"); } catch (Throwable ignored) { }
        if (override == null) return current;
        if (current != null) {
            try {
                String currentPath = stringField(current, "v1mQyGQ4");
                String overridePath = stringField(override, "v1mQyGQ4");
                if (overridePath != null && overridePath.equals(currentPath)) {
                    PUPPET_STATE_OVERRIDES.remove(id);
                    return current;
                }
            } catch (Throwable ignored) { }
        }
        return override;
    }

    /** Called by Keyflow's Puppet inspector gate; only a valid native mesh is eligible. */
    public static boolean isEligible(Object layer) {
        // Tool visibility must not depend on a render-frame bounds cache. Mesh
        // creation is retried on the first pin gesture and on the Group render path.
        return layer != null && PuppetLayerLinkBridge.isGroupSource(layer);
    }

    /**
     * Select the object whose Puppet editor is currently open. A selected Group is a
     * zero-origin composite bitmap; its mesh needs the Group's composition-space origin
     * added before viewport projection and removed after inverse projection. Child layers
     * remain ordinary image layers when individually selected inside an expanded Group.
     */
    public static void setActivePuppetTarget(Object layer) {
        if (layer == null || !PuppetLayerLinkBridge.isGroupSource(layer)) {
            activePuppetGroupId = null;
            activePuppetGroupOrigin = null;
            return;
        }
        String id = layerId(layer);
        if (id == null || id.trim().isEmpty()) {
            activePuppetGroupId = null;
            activePuppetGroupOrigin = null;
            return;
        }
        GroupOrigin current = activePuppetGroupOrigin;
        if (id.equals(activePuppetGroupId) && current != null && id.equals(current.id)) return;
        activePuppetGroupId = id;
        activePuppetGroupOrigin = null;
        rememberActiveGroupBounds(layer, currentGroupBounds(layer));
    }

    private static void rememberActiveGroupBounds(Object layer, float[] bounds) {
        if (layer == null || bounds == null || bounds.length < 4) return;
        String id = layerId(layer);
        if (id == null || !id.equals(activePuppetGroupId)) return;
        float minX = Math.min(bounds[0], bounds[2]);
        float minY = Math.min(bounds[1], bounds[3]);
        if (!Float.isFinite(minX) || !Float.isFinite(minY)) return;
        activePuppetGroupOrigin = new GroupOrigin(id, minX, minY);
    }

    /** Convert Group-local mesh coordinates to composition coordinates before drawing. */
    public static long toDisplayPoint(long packedPoint) {
        GroupOrigin origin = activePuppetGroupOrigin;
        if (origin == null || !origin.id.equals(activePuppetGroupId)) return packedPoint;
        float x = Float.intBitsToFloat((int)(packedPoint >>> 32)) + origin.minX;
        float y = Float.intBitsToFloat((int)packedPoint) + origin.minY;
        return packPoint(x, y);
    }

    /** Convert composition coordinates from the canvas back to Group-local mesh space. */
    public static long fromDisplayPoint(long packedPoint) {
        GroupOrigin origin = activePuppetGroupOrigin;
        if (origin == null || !origin.id.equals(activePuppetGroupId)) return packedPoint;
        float x = Float.intBitsToFloat((int)(packedPoint >>> 32)) - origin.minX;
        float y = Float.intBitsToFloat((int)packedPoint) - origin.minY;
        return packPoint(x, y);
    }

    static long shiftPackedPoint(long packedPoint, float originX, float originY, boolean toDisplay) {
        float x = Float.intBitsToFloat((int)(packedPoint >>> 32));
        float y = Float.intBitsToFloat((int)packedPoint);
        return packPoint(toDisplay ? x + originX : x - originX,
                toDisplay ? y + originY : y - originY);
    }

    static long packPoint(float x, float y) {
        return ((long)Float.floatToRawIntBits(x) << 32)
                | (Float.floatToRawIntBits(y) & 0xffffffffL);
    }

    /** Group-size overload used by the native GL renderer. */
    public static Object groupSize(Object layer, long timeMs) {
        FrameSnapshot snapshot = frameSnapshot;
        return groupSize(layer, snapshot == null ? null : snapshot.layers, timeMs);
    }

    /** Group-size overload used by Keyflow's rasterized Puppet mesh source path. */
    public static Object groupSize(Object layer, List<?> rootLayers, long timeMs) {
        if (layer == null) return null;
        // This overload is called by the native Group renderer with the live root
        // layer collection. Keep it as the complete membership source for the mesh.
        captureFallbackLayers(rootLayers);
        synchronized (layer) {
            try {
                // Recheck once per render using the live composition bounds. The mesh is
                // regenerated only when these dimensions change; saved pins are remapped safely.
                float[] bounds = currentGroupBounds(layer);
                if (bounds == null || bounds.length < 4) return null;
                rememberActiveGroupBounds(layer, bounds);
                if (!ensureGroupMesh(layer, bounds)) return null;
                float width = Math.abs(bounds[2] - bounds[0]);
                float height = Math.abs(bounds[3] - bounds[1]);
                if (!Float.isFinite(width) || !Float.isFinite(height)
                        || width < MIN_SIZE || height < MIN_SIZE) return null;
                Class<?> sizeType = Class.forName("xF8XICOE");
                Constructor<?> constructor = sizeType.getConstructor(Float.TYPE, Float.TYPE);
                return constructor.newInstance(Float.valueOf(width), Float.valueOf(height));
            } catch (Throwable ignored) {
                return null;
            }
        }
    }


    /**
     * Resolves the Group's ordered child IDs against the live composition snapshot.
     * The returned layer objects are passed back through Keyflow's own GL layer
     * renderer so every child is rasterized into the caller's active off-screen target.
     */
    public static List<?> groupChildren(Object group) {
        if (group == null) return Collections.emptyList();
        List<?> allLayers = frameLayers();
        if (allLayers == null || allLayers.isEmpty()) return Collections.emptyList();
        try {
            // Keep actual layer objects intact. The old code converted every child
            // object to its ID and then looked it up only in the renderer's filtered
            // frame list, which silently dropped valid Group children.
            List<Object> refs = new ArrayList<Object>();
            if (PuppetLayerLinkBridge.isGroupSource(group)) {
                Object source = field(group, "JRlVn4f");
                Object childRefs = field(source, "fzZ6OQ2f");
                if (childRefs instanceof List) refs.addAll((List<?>) childRefs);
                // Keyflow's native Group compositor treats VcEHm (the child's
                // parent ID) as authoritative. Supplement the serialized child ID
                // list so Group mesh bounds match the actual editor hierarchy.
                refs.addAll(includeParentChildren(layerId(group), allLayers));
                refs.addAll(PuppetLayerLinkBridge.linkedTargetIds(layerId(group)));
            } else if (PuppetLayerLinkBridge.isCompositeSource(group)) {
                String sourceId = stringField(group, "fzZ6OQ2f");
                if (sourceId != null && !sourceId.isEmpty()) refs.add(sourceId);
                refs.addAll(PuppetLayerLinkBridge.linkedTargetIds(sourceId));
            } else {
                return Collections.emptyList();
            }
            return resolveGroupChildren(refs, allLayers);
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    /** Finds children using Keyflow's authoritative layer-parent relationship. */
    static List<Object> includeParentChildren(String groupId, List<?> layers) {
        List<Object> result = new ArrayList<Object>();
        if (groupId == null || groupId.trim().isEmpty() || layers == null) return result;
        for (Object layer : layers) {
            if (layer == null) continue;
            try {
                if (groupId.equals(stringField(layer, "VcEHm"))) result.add(layer);
            } catch (Throwable ignored) { }
        }
        return result;
    }

    /** Adds whole-layer Puppet Link targets after the Group's declared children. */
    static List<Object> includeLinkedTargets(List<?> childRefs, List<?> linkedTargetIds) {
        List<Object> combined = new ArrayList<Object>();
        if (childRefs != null) combined.addAll(childRefs);
        if (linkedTargetIds != null) combined.addAll(linkedTargetIds);
        return combined;
    }

    /** Ordered, de-duplicated Group membership resolver; package-visible for tests. */
    static List<Object> resolveGroupChildren(List<?> childRefs, List<?> layers) {
        if (childRefs == null || layers == null || childRefs.isEmpty() || layers.isEmpty())
            return Collections.emptyList();
        Map<String,Object> byId = new java.util.HashMap<String,Object>();
        for (Object layer : layers) {
            if (layer == null) continue;
            try {
                String id = stringField(layer, "fzZ6OQ2f");
                if (id != null && !id.isEmpty()) byId.put(id, layer);
            } catch (Throwable ignored) { }
        }
        List<Object> ordered = new ArrayList<Object>();
        Set<String> seen = new java.util.HashSet<String>();
        for (Object ref : childRefs) {
            if (ref == null) continue;
            try {
                String id = ref instanceof String ? (String) ref : stringField(ref, "fzZ6OQ2f");
                if (id == null || id.isEmpty() || !seen.add(id)) continue;
                Object child = ref instanceof String ? byId.get(id) : ref;
                if (child != null) ordered.add(child);
            } catch (Throwable ignored) { }
        }
        return ordered;
    }

    /** Prevents malformed cyclic Group membership from recursively rendering forever. */
    public static boolean beginGroupRender(Object group) {
        if (group == null) return false;
        try {
            String id = stringField(group, "fzZ6OQ2f");
            if (id == null || id.isEmpty()) return false;
            Set<String> stack = GROUP_RENDER_STACK.get();
            if (stack.size() >= MAX_GROUP_RENDER_DEPTH || stack.contains(id)) return false;
            return stack.add(id);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void endGroupRender(Object group) {
        if (group == null) return;
        try {
            String id = stringField(group, "fzZ6OQ2f");
            Set<String> stack = GROUP_RENDER_STACK.get();
            if (id != null) stack.remove(id);
            if (stack.isEmpty()) GROUP_RENDER_STACK.remove();
        } catch (Throwable ignored) { }
    }

    /** Returns true only when the Group has a native-readable Puppet mesh attached. */
    public static boolean ensureGroupMesh(Object group) {
        if (group == null) return false;
        synchronized (group) {
            float[] bounds = currentGroupBounds(group);
            rememberActiveGroupBounds(group, bounds);
            return ensureGroupMesh(group, bounds);
        }
    }

    private static boolean ensureGroupMesh(Object group, float[] bounds) {
        File target = null;
        File filesDir = null;
        String oldPath = null;
        try {
            Object source = field(group, "JRlVn4f");
            boolean groupSource = source != null
                    && "CWUidU".equals(source.getClass().getSimpleName());
            if (!groupSource && !PuppetLayerLinkBridge.isCompositeSource(group)) return false;
            String id = stringField(group, "fzZ6OQ2f");
            if (id == null || id.trim().isEmpty()) return false;

            Object state = puppetState(group);
            // Fresh Keyflow Groups default to a null Puppet state. Use Keyflow's own
            // default state object as the template, then attach it only after a valid
            // native mesh has been generated and parsed successfully.
            if (state == null) {
                state = Class.forName("Xe0mZuJH").getConstructor().newInstance();
            }
            oldPath = stringField(state, "v1mQyGQ4");

            // Bounds are captured from Keyflow's live Group compositor at this composition time.
            if (bounds == null || bounds.length < 4) return false;
            rememberActiveGroupBounds(group, bounds);
            float width = Math.abs(bounds[2] - bounds[0]);
            float height = Math.abs(bounds[3] - bounds[1]);
            if (!Float.isFinite(width) || !Float.isFinite(height)
                    || width < MIN_SIZE || height < MIN_SIZE) return false;

            String generatedPrefix = (groupSource ? "puppetmesh_group_" : "puppetmesh_link_")
                    + stableId(id) + "_";
            File privateFilesDir = appFilesDir();
            File oldFile = oldPath == null ? null : new File(oldPath);
            // A filename prefix alone is not proof of ownership. Only files directly
            // under this app's private files directory are bridge-managed artifacts.
            boolean oldGenerated = oldFile != null && privateFilesDir != null
                    && oldFile.getName().startsWith(generatedPrefix)
                    && oldFile.getName().endsWith(".bin")
                    && directChild(privateFilesDir, oldFile);

            // The Group size callback runs during rendering. Cache the native parser
            // result so unchanged meshes are not reparsed on every frame.
            if (oldGenerated && cachedMeshMatches(id, oldPath, width, height)) return true;
            if (nativeMeshMatchesBounds(oldPath, width, height)) {
                if (oldGenerated) rememberGeneratedMesh(id, oldPath, width, height);
                return true;
            }

            // A linked source can already have a user-created Puppet mesh. Keep that
            // original file intact, but permit a composite grid when the source mesh is
            // valid so its saved pins can be remapped into the combined layer bounds.
            if (oldPath != null && !oldPath.trim().isEmpty() && !oldGenerated
                    && !nativeMeshValid(oldPath)) return false;

            // Puppet pins store their attachment positions in mesh-local pixel coordinates.
            // When a generated rectangular mesh changes bounds, scale those coordinates
            // proportionally. Do not silently discard or reuse unremappable pins.
            List<?> oldPins = listField(state, "CndAFIXdM");
            List<?> nextPins = oldPins;
            if (!oldPins.isEmpty()) {
                float[] oldDimensions = nativeMeshDimensions(oldPath);
                if (oldDimensions == null) return false;
                nextPins = remapPins(oldPins, oldDimensions[0], oldDimensions[1], width, height);
                if (nextPins == null) return false;
            }

            Grid grid = gridForBounds(width, height);
            byte[] bytes = serializeNativeMesh(grid);
            if (bytes == null || bytes.length < 48) return false;

            filesDir = appFilesDir();
            if (filesDir == null || !filesDir.isDirectory()) return false;
            target = new File(filesDir, generatedPrefix
                    + Integer.toHexString(Float.floatToIntBits(width)) + "_"
                    + Integer.toHexString(Float.floatToIntBits(height)) + "_"
                    + Long.toHexString(System.nanoTime()) + ".bin");
            writeAtomically(filesDir, target, bytes);
            String path = target.getAbsolutePath();
            if (!nativeMeshMatchesBounds(path, width, height)) {
                safeDelete(filesDir, target);
                return false;
            }

            Object next = makePuppetState(state, path, nextPins);
            if (next == null) {
                safeDelete(filesDir, target);
                return false;
            }
            boolean attached = false;
            try { attached = setField(group, "uRBL19FxQ", next); }
            catch (Throwable ignored) { attached = false; }
            if (attached) {
                PUPPET_STATE_OVERRIDES.remove(id);
            } else {
                // Keep a readable mesh state even if the final Kotlin model refuses
                // reflection writes. QjdSO9 and the GL mesh loader read through puppetState().
                PUPPET_STATE_OVERRIDES.put(id, next);
            }

            // Replace only our own old generated file and only after the model references the new one.
            if (oldGenerated && oldPath != null && !oldPath.equals(path)) {
                safeDelete(filesDir, new File(oldPath));
            }
            rememberGeneratedMesh(id, path, width, height);
            return true;
        } catch (Throwable error) {
            if (target != null && filesDir != null) safeDelete(filesDir, target);
            if (!warned) {
                warned = true;
                System.err.println("Group Puppet setup skipped: " + error.getClass().getSimpleName());
            }
            return false;
        }
    }

    private static boolean cachedMeshMatches(String id, String path, float width, float height) {
        if (id == null || path == null) return false;
        MeshCacheEntry entry = MESH_CACHE.get(id);
        if (entry == null || !path.equals(entry.path)
                || Math.abs(entry.width - width) > 0.01f
                || Math.abs(entry.height - height) > 0.01f) return false;
        File file = new File(path);
        return file.isFile() && file.length() == entry.length
                && file.lastModified() == entry.modified;
    }

    private static void rememberGeneratedMesh(String id, String path, float width, float height) {
        if (id == null || path == null) return;
        File file = new File(path);
        if (file.isFile()) {
            MESH_CACHE.put(id, new MeshCacheEntry(path, width, height,
                    file.length(), file.lastModified()));
        }
    }

    /** Calls the exact Group-bounds routine already used by Keyflow's group renderer. */
    private static float[] currentGroupBounds(Object group) {
        Object renderer = rendererRef.get();
        FrameSnapshot snapshot = frameSnapshot;
        List<?> all = frameLayers();
        Map<?,?> transforms = snapshot == null ? null : snapshot.transforms;
        if (renderer == null || all == null || all.isEmpty() || transforms == null) return null;
        try {
            List<?> children = groupChildren(group);
            if (children == null || children.isEmpty()) return null;
            Class<?> rendererType = Class.forName("sDnRi");
            Method boundsMethod = rendererType.getMethod("eUCyQ", rendererType,
                    List.class, Map.class, List.class, Map.class);
            Object nativeEmptyMap = Class.forName("LlvmIZX").getField("KUafst").get(null);
            Object result = boundsMethod.invoke(null, renderer, children, transforms, all, nativeEmptyMap);
            return result instanceof float[] && ((float[]) result).length >= 4
                    ? (float[]) result : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Calculates the bitmap translation needed to rasterize composition-space Group
     * children into a local off-screen bitmap whose origin is the combined bounds.
     * Keyflow's GL transform scales from composition origin, so padding alone is not
     * enough when the Group children are offset from (0, 0).
     */
    static float[] calculateDrawOffsets(float minX, float minY,
                                        float scaleX, float scaleY, int padding) {
        if (!Float.isFinite(minX) || !Float.isFinite(minY)
                || !Float.isFinite(scaleX) || !Float.isFinite(scaleY)) {
            return new float[]{padding, padding};
        }
        return new float[]{
                padding - minX * scaleX,
                padding - minY * scaleY
        };
    }

    /** Offset for Keyflow's Group Puppet off-screen compositor. */
    public static float[] groupDrawOffsets(Object group, float scaleX,
                                           float scaleY, int padding) {
        if (group == null || !PuppetLayerLinkBridge.isCompositeSource(group)) {
            return new float[]{padding, padding};
        }
        float[] bounds = currentGroupBounds(group);
        if (bounds == null || bounds.length < 4) return new float[]{padding, padding};
        return calculateDrawOffsets(bounds[0], bounds[1], scaleX, scaleY, padding);
    }

    static Grid gridForBounds(float width, float height) {
        int columns = clamp((int)Math.ceil(width / 80f), 8, 24);
        int rows = clamp((int)Math.ceil(height / 80f), 8, 24);
        return buildGrid(width, height, columns, rows);
    }

    static Grid buildGrid(float width, float height, int columns, int rows) {
        if (!Float.isFinite(width) || !Float.isFinite(height) || width < MIN_SIZE || height < MIN_SIZE
                || columns < 1 || rows < 1 || columns > 64 || rows > 64) {
            throw new IllegalArgumentException("Invalid Group Puppet grid");
        }
        int vertexColumns = columns + 1;
        float[] vertices = new float[vertexColumns * (rows + 1) * 2];
        for (int y = 0; y <= rows; y++) {
            for (int x = 0; x <= columns; x++) {
                int at = (y * vertexColumns + x) * 2;
                vertices[at] = width * x / columns;
                vertices[at + 1] = height * y / rows;
            }
        }
        int faces = columns * rows * 2;
        int[] triangles = new int[faces * 3];
        int[] faceGroups = new int[faces];
        int at = 0;
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < columns; x++) {
                int tl = y * vertexColumns + x;
                int tr = tl + 1;
                int bl = tl + vertexColumns;
                int br = bl + 1;
                triangles[at++] = tl; triangles[at++] = tr; triangles[at++] = br;
                triangles[at++] = tl; triangles[at++] = br; triangles[at++] = bl;
            }
        }
        if (!validGrid(vertices, triangles, faceGroups)) {
            throw new IllegalStateException("Invalid generated Group Puppet topology");
        }
        return new Grid(width, height, columns, rows, vertices, triangles, faceGroups);
    }

    static boolean validGrid(float[] vertices, int[] triangles, int[] groups) {
        if (vertices == null || vertices.length < 8 || (vertices.length & 1) != 0
                || triangles == null || triangles.length < 6 || triangles.length % 3 != 0
                || groups == null || groups.length != triangles.length / 3) return false;
        int count = vertices.length / 2;
        for (float value : vertices) if (!Float.isFinite(value)) return false;
        for (int i = 0; i < triangles.length; i += 3) {
            int a = triangles[i], b = triangles[i + 1], c = triangles[i + 2];
            if (a < 0 || b < 0 || c < 0 || a >= count || b >= count || c >= count
                    || a == b || b == c || c == a) return false;
        }
        for (int value : groups) if (value != 0) return false;
        return true;
    }

    static float[] nativeMetadata(Grid grid) {
        if (grid == null) throw new IllegalArgumentException("Missing Group grid");
        return new float[]{0f, 0f, grid.width, grid.height, PIN_SPACING};
    }

    private static byte[] serializeNativeMesh(Grid grid) throws Exception {
        Class<?> meshType = Class.forName("lribxuVa");
        Constructor<?> constructor = meshType.getConstructor(float[].class, int[].class, int[].class,
                Integer.TYPE, Float.TYPE, Float.TYPE, Float.TYPE, Float.TYPE, Float.TYPE);
        float[] meta = nativeMetadata(grid);
        Object mesh = constructor.newInstance(grid.vertices, grid.triangles, grid.faceGroups,
                1, meta[0], meta[1], meta[2], meta[3], meta[4]);
        Object serialized = Class.forName("xj").getMethod("S0kCW1EOq", meshType).invoke(null, mesh);
        return serialized instanceof byte[] ? (byte[])serialized : null;
    }

    /** Reads dimensions from the parsed native mesh, not from its filename. */
    private static float[] nativeMeshDimensions(String path) {
        if (!nativeMeshValid(path)) return null;
        try {
            Object mesh = Class.forName("lq").getMethod("rmCo4HrX", String.class).invoke(null, path);
            float width = floatField(mesh, "URJ8dKDdJ", Float.NaN);
            float height = floatField(mesh, "CndAFIXdM", Float.NaN);
            if (!Float.isFinite(width) || !Float.isFinite(height) || width <= 0f || height <= 0f)
                return null;
            return new float[]{width, height};
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Scale a saved pin's mesh-local coordinates without changing its other controls. */
    static float[] remapPinCoordinates(float x, float y, float oldWidth, float oldHeight,
                                       float newWidth, float newHeight) {
        if (!finite(x, y, oldWidth, oldHeight, newWidth, newHeight)
                || oldWidth <= 0f || oldHeight <= 0f || newWidth <= 0f || newHeight <= 0f)
            throw new IllegalArgumentException("Invalid Puppet pin remap dimensions");
        return new float[]{x * (newWidth / oldWidth), y * (newHeight / oldHeight)};
    }

    private static List<?> remapPins(List<?> pins, float oldWidth, float oldHeight,
                                     float newWidth, float newHeight) throws Exception {
        if (pins == null || pins.isEmpty()) return pins == null ? Collections.emptyList() : pins;
        List<Object> mapped = new ArrayList<Object>(pins.size());
        for (Object pin : pins) {
            if (pin == null) return null;
            Object kind = field(pin, "cXGPd");
            Object values = field(pin, "KUafst");
            if (!(kind instanceof Enum) || !(values instanceof Map)) return null;
            float restX = floatField(pin, "JRlVn4f", Float.NaN);
            float restY = floatField(pin, "l5z18uwsb", Float.NaN);
            float currentX = floatField(pin, "vrK4gU", Float.NaN);
            float currentY = floatField(pin, "URJ8dKDdJ", Float.NaN);
            float[] restPosition;
            float[] currentPosition;
            try {
                // Keyflow PuppetPin stores both its rest attachment and current/deformed
                // position in mesh-local pixels. Remap both pairs to keep animated pins aligned.
                restPosition = remapPinCoordinates(restX, restY,
                        oldWidth, oldHeight, newWidth, newHeight);
                currentPosition = remapPinCoordinates(currentX, currentY,
                        oldWidth, oldHeight, newWidth, newHeight);
            } catch (IllegalArgumentException invalid) {
                return null;
            }
            Constructor<?> constructor = pin.getClass().getConstructor(
                    String.class, String.class, kind.getClass(),
                    Float.TYPE, Float.TYPE, Float.TYPE, Float.TYPE,
                    Boolean.TYPE, Map.class);
            Object copy = constructor.newInstance(
                    stringField(pin, "fzZ6OQ2f"),
                    stringField(pin, "v1mQyGQ4"),
                    kind,
                    Float.valueOf(restPosition[0]),
                    Float.valueOf(restPosition[1]),
                    Float.valueOf(currentPosition[0]),
                    Float.valueOf(currentPosition[1]),
                    Boolean.valueOf(booleanField(pin, "CndAFIXdM", false)),
                    values);
            mapped.add(copy);
        }
        return mapped;
    }

    private static Object makePuppetState(Object old, String path) throws Exception {
        return makePuppetState(old, path, listField(old, "CndAFIXdM"));
    }

    private static Object makePuppetState(Object old, String path, List<?> pins) throws Exception {
        Class<?> stateType = Class.forName("Xe0mZuJH");
        Constructor<?> constructor = stateType.getConstructor(Boolean.TYPE, String.class, Float.TYPE,
                Integer.TYPE, Long.class, Long.TYPE, Long.TYPE, List.class, List.class);
        boolean active = booleanField(old, "fzZ6OQ2f", true);
        Object markerValue = field(old, "l5z18uwsb");
        Long marker = markerValue instanceof Long ? (Long)markerValue : null;
        long created = longField(old, "vrK4gU", 0L);
        long updated = longField(old, "URJ8dKDdJ", 0L);
        if (pins == null) pins = listField(old, "CndAFIXdM");
        List<?> sways = listField(old, "KUafst");
        return constructor.newInstance(active, path, floatField(old, "cXGPd", 3f),
                (int)longField(old, "JRlVn4f", 1L), marker, created, updated, pins, sways);
    }

    private static boolean nativeMeshMatchesBounds(String path, float width, float height) {
        if (!nativeMeshValid(path)) return false;
        try {
            Object mesh = Class.forName("lq").getMethod("rmCo4HrX", String.class).invoke(null, path);
            float meshWidth = floatField(mesh, "URJ8dKDdJ", Float.NaN);
            float meshHeight = floatField(mesh, "CndAFIXdM", Float.NaN);
            return Float.isFinite(meshWidth) && Float.isFinite(meshHeight)
                    && Math.abs(meshWidth - width) <= 0.5f
                    && Math.abs(meshHeight - height) <= 0.5f;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean nativeMeshValid(String path) {
        if (path == null || path.trim().isEmpty()) return false;
        try {
            File file = new File(path);
            if (!file.isFile() || file.length() < 48) return false;
            Object mesh = Class.forName("lq").getMethod("rmCo4HrX", String.class).invoke(null, path);
            Object vertices = field(mesh, "fzZ6OQ2f");
            Object triangles = field(mesh, "v1mQyGQ4");
            return vertices instanceof float[] && ((float[])vertices).length >= 8
                    && triangles instanceof int[] && ((int[])triangles).length >= 6;
        } catch (Throwable ignored) { return false; }
    }

    private static File appFilesDir() {
        try {
            Object context = Class.forName("com.ryn.keyflaw.firebase.UserScreenHelper")
                    .getMethod("getContext").invoke(null);
            if (context == null) {
                context = Class.forName("android.app.ActivityThread")
                        .getMethod("currentApplication").invoke(null);
            }
            if (context == null) return null;
            Object value = Class.forName("android.content.Context").getMethod("getFilesDir").invoke(context);
            return value instanceof File ? ((File)value).getCanonicalFile() : null;
        } catch (Throwable ignored) { return null; }
    }

    private static void writeAtomically(File root, File target, byte[] bytes) throws Exception {
        File temp = new File(root, target.getName() + ".tmp");
        if (!directChild(root, temp) || !directChild(root, target)) throw new SecurityException("Unsafe Group mesh path");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(bytes);
            out.flush();
            out.getFD().sync();
        }
        if (!temp.renameTo(target)) {
            temp.delete();
            throw new IllegalStateException("Group mesh file commit failed");
        }
    }

    private static void safeDelete(File root, File target) {
        try {
            if (root != null && target != null && target.getName().startsWith("puppetmesh_group_")
                    && directChild(root, target)) target.delete();
        } catch (Throwable ignored) { }
    }

    private static boolean directChild(File root, File file) {
        try { return root.getCanonicalFile().equals(file.getCanonicalFile().getParentFile()); }
        catch (Throwable ignored) { return false; }
    }

    private static String stableId(String value) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes("UTF-8"));
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            out.append(String.format(java.util.Locale.US, "%02x", hash[i] & 255));
        }
        return out.toString();
    }

    private static Object field(Object target, String name) throws Exception {
        if (target == null) return null;
        try { return target.getClass().getField(name).get(target); }
        catch (NoSuchFieldException missing) {
            for (Class<?> type = target.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
                try {
                    Field value = type.getDeclaredField(name);
                    value.setAccessible(true);
                    return value.get(target);
                } catch (NoSuchFieldException ignored) { }
            }
            return null;
        }
    }

    private static boolean setField(Object target, String name, Object value) throws Exception {
        if (target == null) return false;
        Field field;
        try { field = target.getClass().getField(name); }
        catch (NoSuchFieldException missing) { field = target.getClass().getDeclaredField(name); }
        field.setAccessible(true);
        field.set(target, value);
        return field.get(target) == value;
    }

    private static String stringField(Object target, String name) throws Exception {
        Object value = field(target, name);
        return value instanceof String ? (String)value : null;
    }
    private static float floatField(Object target, String name, float fallback) throws Exception {
        Object value = field(target, name);
        return value instanceof Number ? ((Number)value).floatValue() : fallback;
    }
    private static long longField(Object target, String name, long fallback) throws Exception {
        Object value = field(target, name);
        return value instanceof Number ? ((Number)value).longValue() : fallback;
    }
    private static boolean booleanField(Object target, String name, boolean fallback) throws Exception {
        Object value = field(target, name);
        return value instanceof Boolean ? ((Boolean)value).booleanValue() : fallback;
    }
    private static List<?> listField(Object target, String name) throws Exception {
        Object value = field(target, name);
        return value instanceof List ? (List<?>)value : Collections.emptyList();
    }
    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    /** Pure geometry helper used by the parent-follow regression suite. */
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
            float left=-layer.anchorX*layer.width, top=-layer.anchorY*layer.height;
            float right=left+layer.width, bottom=top+layer.height;
            float[] xs={left,right,right,left}, ys={top,top,bottom,bottom};
            for (int i=0;i<4;i++) {
                float lx=xs[i]*layer.scaleX, ly=ys[i]*layer.scaleY;
                float x=layer.x+lx*c-ly*s, y=layer.y+lx*s+ly*c;
                if (!Float.isFinite(x) || !Float.isFinite(y)) continue;
                minX=Math.min(minX,x); minY=Math.min(minY,y);
                maxX=Math.max(maxX,x); maxY=Math.max(maxY,y);
                found=true;
            }
        }
        return found && maxX>minX && maxY>minY
                ? new float[]{minX,minY,maxX,maxY} : null;
    }

    private static boolean finite(float... values) {
        for (float value : values) if (!Float.isFinite(value)) return false;
        return true;
    }

    static final class RectLayer {
        final float x,y,width,height,scaleX,scaleY,rotation,anchorX,anchorY;
        RectLayer(float x,float y,float width,float height,float scaleX,float scaleY,
                  float rotation,float anchorX,float anchorY) {
            this.x=x; this.y=y; this.width=width; this.height=height;
            this.scaleX=scaleX; this.scaleY=scaleY; this.rotation=rotation;
            this.anchorX=anchorX; this.anchorY=anchorY;
        }
    }

    static final class FrameSnapshot {
        final List<?> layers;
        final Map<?,?> transforms;
        FrameSnapshot(List<?> layers, Map<?,?> transforms) {
            this.layers = layers;
            this.transforms = transforms;
        }
    }

    private static final class GroupOrigin {
        final String id;
        final float minX;
        final float minY;
        GroupOrigin(String id, float minX, float minY) {
            this.id = id;
            this.minX = minX;
            this.minY = minY;
        }
    }

    static final class MeshCacheEntry {
        final String path;
        final float width, height;
        final long length, modified;
        MeshCacheEntry(String path, float width, float height, long length, long modified) {
            this.path=path; this.width=width; this.height=height;
            this.length=length; this.modified=modified;
        }
    }

    static final class Grid {
        final float width, height;
        final int columns, rows;
        final float[] vertices;
        final int[] triangles, faceGroups;
        Grid(float width, float height, int columns, int rows,
             float[] vertices, int[] triangles, int[] faceGroups) {
            this.width = width; this.height = height; this.columns = columns; this.rows = rows;
            this.vertices = vertices; this.triangles = triangles; this.faceGroups = faceGroups;
        }
    }
}
