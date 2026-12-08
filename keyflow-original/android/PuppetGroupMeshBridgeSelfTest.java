package com.ryn.keyflaw.plugins;

/** JVM tests for the native Group compositor-bounds calculation. */
public final class PuppetGroupMeshBridgeSelfTest {
    private static void check(String name, boolean value) {
        if (!value) throw new AssertionError(name);
        System.out.println("PASS " + name);
    }
    private static void near(String name,float expected,float actual) {
        if (Math.abs(expected-actual)>0.0005f) {
            throw new AssertionError(name+": expected "+expected+", got "+actual);
        }
        System.out.println("PASS "+name+" = "+actual);
    }
    public static void main(String[] args) {
        java.util.List<PuppetGroupMeshBridge.RectLayer> layers =
                new java.util.ArrayList<PuppetGroupMeshBridge.RectLayer>();
        layers.add(new PuppetGroupMeshBridge.RectLayer(100f,100f,40f,20f,1f,1f,0f,.5f,.5f));
        float[] bounds=PuppetGroupMeshBridge.computeBounds(layers);
        near("single-child minimum X",80f,bounds[0]);
        near("single-child minimum Y",90f,bounds[1]);
        near("single-child maximum X",120f,bounds[2]);
        near("single-child maximum Y",110f,bounds[3]);

        layers.add(new PuppetGroupMeshBridge.RectLayer(170f,100f,20f,20f,2f,1f,90f,.5f,.5f));
        bounds=PuppetGroupMeshBridge.computeBounds(layers);
        near("multi-child union minimum X",80f,bounds[0]);
        near("multi-child union minimum Y",80f,bounds[1]);
        near("rotated and scaled child maximum X",180f,bounds[2]);
        near("rotated and scaled child maximum Y",120f,bounds[3]);

        java.util.List<PuppetGroupMeshBridge.RectLayer> offCenter =
                new java.util.ArrayList<PuppetGroupMeshBridge.RectLayer>();
        offCenter.add(new PuppetGroupMeshBridge.RectLayer(100f,100f,20f,10f,1f,1f,0f,0f,0f));
        float[] off=PuppetGroupMeshBridge.computeBounds(offCenter);
        near("top-left anchor starts at layer position X",100f,off[0]);
        near("top-left anchor starts at layer position Y",100f,off[1]);
        near("top-left anchor right bound",120f,off[2]);
        near("top-left anchor bottom bound",110f,off[3]);

        java.util.List<PuppetGroupMeshBridge.RectLayer> negativeScale =
                new java.util.ArrayList<PuppetGroupMeshBridge.RectLayer>();
        negativeScale.add(new PuppetGroupMeshBridge.RectLayer(50f,50f,20f,10f,-1f,1f,0f,.5f,.5f));
        float[] mirrored=PuppetGroupMeshBridge.computeBounds(negativeScale);
        near("negative X scale minimum X",40f,mirrored[0]);
        near("negative X scale maximum X",60f,mirrored[2]);

        java.util.List<PuppetGroupMeshBridge.RectLayer> withInvalid =
                new java.util.ArrayList<PuppetGroupMeshBridge.RectLayer>();
        withInvalid.add(new PuppetGroupMeshBridge.RectLayer(Float.NaN,0f,20f,20f,1f,1f,0f,.5f,.5f));
        withInvalid.add(null);
        withInvalid.add(new PuppetGroupMeshBridge.RectLayer(15f,25f,10f,10f,1f,1f,0f,.5f,.5f));
        float[] valid=PuppetGroupMeshBridge.computeBounds(withInvalid);
        near("invalid children ignored without losing valid child min X",10f,valid[0]);
        near("invalid children ignored without losing valid child min Y",20f,valid[1]);
        near("valid child maximum X",20f,valid[2]);
        near("valid child maximum Y",30f,valid[3]);

        long localPoint = PuppetGroupMeshBridge.packPoint(40f, 20f);
        long displayPoint = PuppetGroupMeshBridge.shiftPackedPoint(localPoint, 320f, 180f, true);
        near("Group local X moves to composition origin", 360f,
                Float.intBitsToFloat((int)(displayPoint >>> 32)));
        near("Group local Y moves to composition origin", 200f,
                Float.intBitsToFloat((int)displayPoint));
        long restoredPoint = PuppetGroupMeshBridge.shiftPackedPoint(displayPoint, 320f, 180f, false);
        near("composition pointer X returns to Group-local space", 40f,
                Float.intBitsToFloat((int)(restoredPoint >>> 32)));
        near("composition pointer Y returns to Group-local space", 20f,
                Float.intBitsToFloat((int)restoredPoint));

        long negativeOriginPoint = PuppetGroupMeshBridge.shiftPackedPoint(
                PuppetGroupMeshBridge.packPoint(100f, 50f), -200f, -100f, true);
        near("negative Group origin is applied to projected X", -100f,
                Float.intBitsToFloat((int)(negativeOriginPoint >>> 32)));
        near("negative Group origin is applied to projected Y", -50f,
                Float.intBitsToFloat((int)negativeOriginPoint));

        float[] drawOffsets = PuppetGroupMeshBridge.calculateDrawOffsets(120f, 80f, .5f, .25f, 32);
        near("Group FBO X origin includes scaled composite minimum", -28f, drawOffsets[0]);
        near("Group FBO Y origin includes scaled composite minimum", 12f, drawOffsets[1]);
        float[] negativeOriginOffsets = PuppetGroupMeshBridge.calculateDrawOffsets(-40f, -20f, .5f, .5f, 16);
        near("negative Group origin moves content into bitmap X", 36f, negativeOriginOffsets[0]);
        near("negative Group origin moves content into bitmap Y", 26f, negativeOriginOffsets[1]);
        float[] invalidOffsets = PuppetGroupMeshBridge.calculateDrawOffsets(Float.NaN, 0f, 1f, 1f, 8);
        near("invalid Group bounds preserve safe bitmap padding", 8f, invalidOffsets[0]);
        near("invalid Group bounds preserve safe bitmap padding Y", 8f, invalidOffsets[1]);

        check("empty Group has no generated bounds",
                PuppetGroupMeshBridge.computeBounds(new java.util.ArrayList<PuppetGroupMeshBridge.RectLayer>())==null);
        check("null child collection has no bounds",PuppetGroupMeshBridge.computeBounds(null)==null);

        PuppetGroupMeshBridge.Grid grid = PuppetGroupMeshBridge.buildGrid(200f, 100f, 2, 1);
        check("rectangular grid vertex count", grid.vertices.length / 2 == 6);
        check("rectangular grid face count", grid.triangles.length / 3 == 4);
        check("face group entry per triangle", grid.faceGroups.length == 4);
        near("grid top-left X", 0f, grid.vertices[0]);
        near("grid top-left Y", 0f, grid.vertices[1]);
        near("grid top-right X", 200f, grid.vertices[4]);
        near("grid bottom-right Y", 100f, grid.vertices[11]);
        check("all triangle references valid",
                PuppetGroupMeshBridge.validGrid(grid.vertices, grid.triangles, grid.faceGroups));
        double area = 0d;
        for (int i = 0; i < grid.triangles.length; i += 3) {
            int a=grid.triangles[i], b=grid.triangles[i+1], c=grid.triangles[i+2];
            double ax=grid.vertices[a*2], ay=grid.vertices[a*2+1];
            double bx=grid.vertices[b*2], by=grid.vertices[b*2+1];
            double cx=grid.vertices[c*2], cy=grid.vertices[c*2+1];
            area += Math.abs((bx-ax)*(cy-ay)-(by-ay)*(cx-ax))*0.5d;
        }
        check("grid triangles cover the composite rectangle", Math.abs(area - 20000d) < 0.01d);
        PuppetGroupMeshBridge.Grid large = PuppetGroupMeshBridge.gridForBounds(2400f, 120f);
        check("grid resolution remains bounded", large.columns <= 24 && large.rows <= 24);
        check("wide groups receive more horizontal than vertical subdivisions", large.columns > large.rows);
        float[] meta = PuppetGroupMeshBridge.nativeMetadata(grid);
        near("native mesh width metadata", 200f, meta[2]);
        near("native mesh height metadata", 100f, meta[3]);
        near("native mesh pin spacing", 4f, meta[4]);
        check("face groups use native group zero", allZero(grid.faceGroups));
        check("degenerate grid rejected", !PuppetGroupMeshBridge.validGrid(
                new float[]{0,0,1,0,2,0}, new int[]{0,1,2}, new int[]{0}));
        check("bad triangle index rejected", !PuppetGroupMeshBridge.validGrid(
                new float[]{0,0,1,0,0,1}, new int[]{0,1,9}, new int[]{0}));
        check("bad face metadata rejected", !PuppetGroupMeshBridge.validGrid(
                new float[]{0,0,1,0,0,1}, new int[]{0,1,2}, new int[]{0,0}));
        boolean rejected = false;
        try { PuppetGroupMeshBridge.buildGrid(Float.NaN, 100f, 2, 2); }
        catch (IllegalArgumentException expected) { rejected = true; }
        check("non-finite Group dimensions rejected", rejected);

        float[] mappedPin=PuppetGroupMeshBridge.remapPinCoordinates(
                100f,25f,200f,100f,400f,50f);
        near("Group pin X remaps with new width",200f,mappedPin[0]);
        near("Group pin Y remaps with new height",12.5f,mappedPin[1]);
        float[] mappedCurrentPin=PuppetGroupMeshBridge.remapPinCoordinates(
                150f,30f,200f,100f,400f,50f);
        near("animated Puppet pin X remaps with new width",300f,mappedCurrentPin[0]);
        near("animated Puppet pin Y remaps with new height",15f,mappedCurrentPin[1]);
        boolean badPinBounds=false;
        try { PuppetGroupMeshBridge.remapPinCoordinates(10f,10f,0f,100f,200f,100f); }
        catch(IllegalArgumentException expected) { badPinBounds=true; }
        check("invalid old mesh dimensions reject pin remap",badPinBounds);

        java.util.List<GroupLayerStub> groupLayers =
                java.util.Arrays.asList(
                        new GroupLayerStub("photo"),
                        new GroupLayerStub("eye"),
                        new GroupLayerStub("mouth"));
        java.util.List<Object> groupRefs = new java.util.ArrayList<Object>();
        groupRefs.add("eye");
        groupRefs.add("missing");
        groupRefs.add("photo");
        groupRefs.add("eye");
        java.util.List<Object> resolved =
                PuppetGroupMeshBridge.resolveGroupChildren(groupRefs, groupLayers);
        check("group children resolve in Group order", resolved.size() == 2
                && "eye".equals(((GroupLayerStub) resolved.get(0)).fzZ6OQ2f)
                && "photo".equals(((GroupLayerStub) resolved.get(1)).fzZ6OQ2f));
        check("nested Group references remain layer objects",
                PuppetGroupMeshBridge.resolveGroupChildren(
                        java.util.Collections.singletonList(groupLayers.get(2)), groupLayers)
                        .get(0) == groupLayers.get(2));
        check("empty Group has no raster children",
                PuppetGroupMeshBridge.resolveGroupChildren(
                        java.util.Collections.emptyList(), groupLayers).isEmpty());
        GroupLayerStub parentOnlyChild = new GroupLayerStub("parent-only", null, "actual-group");
        java.util.List<GroupLayerStub> parentHierarchy =
                java.util.Arrays.asList(parentOnlyChild, new GroupLayerStub("other"));
        java.util.List<Object> parentResolved =
                PuppetGroupMeshBridge.resolveGroupChildren(
                        PuppetGroupMeshBridge.includeParentChildren("actual-group", parentHierarchy),
                        parentHierarchy);
        check("Group children resolve from Keyflow parent IDs when child ID list is incomplete",
                parentResolved.size() == 1
                        && parentResolved.get(0) == parentOnlyChild);
        GroupLayerStub linkedExtra = new GroupLayerStub("linked-extra");
        java.util.List<GroupLayerStub> groupWithLinkedLayer =
                java.util.Arrays.asList(groupLayers.get(0), groupLayers.get(1), linkedExtra);
        java.util.List<Object> childrenAndLinks =
                PuppetGroupMeshBridge.includeLinkedTargets(
                        java.util.Collections.singletonList("photo"),
                        java.util.Collections.singletonList("linked-extra"));
        java.util.List<Object> compositeChildren =
                PuppetGroupMeshBridge.resolveGroupChildren(childrenAndLinks, groupWithLinkedLayer);
        check("Group Puppet includes any additionally linked layer",
                compositeChildren.size() == 2
                        && "photo".equals(((GroupLayerStub) compositeChildren.get(0)).fzZ6OQ2f)
                        && "linked-extra".equals(((GroupLayerStub) compositeChildren.get(1)).fzZ6OQ2f));

        GroupLayerStub outerGroup =
                new GroupLayerStub("outer-group");
        check("first Group render enters recursion guard",
                PuppetGroupMeshBridge.beginGroupRender(outerGroup));
        check("cyclic Group render is rejected",
                !PuppetGroupMeshBridge.beginGroupRender(outerGroup));
        PuppetGroupMeshBridge.endGroupRender(outerGroup);
        check("Group render guard is released after draw",
                PuppetGroupMeshBridge.beginGroupRender(outerGroup));
        PuppetGroupMeshBridge.endGroupRender(outerGroup);

        GroupLayerStub puppetChild = new GroupLayerStub("puppet-child");
        GroupLayerStub innerPuppetGroup = new GroupLayerStub(
                "inner-puppet-group", java.util.Collections.singletonList("puppet-child"));
        GroupLayerStub outerPuppetGroup = new GroupLayerStub(
                "outer-puppet-group", java.util.Collections.singletonList("inner-puppet-group"));
        java.util.List<GroupLayerStub> puppetTargets = java.util.Arrays.asList(
                puppetChild, innerPuppetGroup, outerPuppetGroup);
        check("Puppet child resolves to its nearest containing Group",
                PuppetGroupMeshBridge.resolvePuppetTarget(puppetChild, puppetTargets) == innerPuppetGroup);
        check("explicitly selected nested Group remains the keyframe target",
                PuppetGroupMeshBridge.resolvePuppetTarget(innerPuppetGroup, puppetTargets) == innerPuppetGroup);
        check("explicitly selected outer Group remains the keyframe target",
                PuppetGroupMeshBridge.resolvePuppetTarget(outerPuppetGroup, puppetTargets) == outerPuppetGroup);
        check("Puppet keyframe persistence key resolves to Group ID",
                "inner-puppet-group".equals(PuppetGroupMeshBridge.resolvePuppetTargetId(
                        "puppet-child", puppetTargets)));
        check("ordinary Puppet layer remains its own target",
                PuppetGroupMeshBridge.resolvePuppetTarget(groupLayers.get(0), groupLayers)
                        == groupLayers.get(0));

        java.util.List<String> capturedLayers = new java.util.ArrayList<String>();
        capturedLayers.add("group-child");
        java.util.Map<String,String> capturedTransforms = new java.util.HashMap<String,String>();
        capturedTransforms.put("group-child", "transform-at-capture");
        PuppetGroupMeshBridge.FrameSnapshot snapshot =
                PuppetGroupMeshBridge.snapshotFrame(capturedLayers, capturedTransforms);
        capturedLayers.clear();
        capturedTransforms.put("group-child", "later-transform");
        check("frame snapshot retains the captured layer collection",
                snapshot != null && snapshot.layers.size() == 1
                        && "group-child".equals(snapshot.layers.get(0)));
        check("frame snapshot retains the captured transform map",
                snapshot != null && "transform-at-capture".equals(
                        snapshot.transforms.get("group-child")));
        java.util.List<GroupLayerStub> pickerLayers = new java.util.ArrayList<GroupLayerStub>();
        pickerLayers.add(new GroupLayerStub("body"));
        pickerLayers.add(new GroupLayerStub("eye"));
        PuppetGroupMeshBridge.captureLayers(pickerLayers);
        check("Puppet Link receives the full composition layer list",
                PuppetGroupMeshBridge.frameLayers().size() == 2);
        PuppetGroupMeshBridge.captureFallbackLayers(
                java.util.Collections.singletonList(new GroupLayerStub("group-render-only")));
        check("Group renderer fallback cannot overwrite the editor composition list",
                PuppetGroupMeshBridge.frameLayers().size() == 2);
        PuppetGroupMeshBridge.captureFrame(new Object(),
                java.util.Collections.singletonList(new GroupLayerStub("render-only")),
                java.util.Collections.<String,String>emptyMap(), 0L);
        check("filtered render frames do not replace the complete layer picker list",
                PuppetGroupMeshBridge.frameLayers().size() == 2
                        && "body".equals(PuppetGroupMeshBridge.layerId(
                                PuppetGroupMeshBridge.frameLayers().get(0))));
        pickerLayers.clear();
        check("Puppet Link layer list is defensively copied",
                PuppetGroupMeshBridge.frameLayers().size() == 2);
        java.util.Map<String, String> linkChain = new java.util.HashMap<String, String>();
        linkChain.put("hand", "body");
        linkChain.put("body", "character");
        check("whole-layer Link resolves through chained source layers",
                "character".equals(PuppetLayerLinkBridge.resolveSourceId("hand", linkChain)));
        linkChain.put("character", "hand");
        check("whole-layer Link rejects cyclic source chains",
                PuppetLayerLinkBridge.resolveSourceId("hand", linkChain) == null);
        check("null frame collections are rejected",
                PuppetGroupMeshBridge.snapshotFrame(null, capturedTransforms) == null);

    }


    public static final class GroupLayerStub {
        public final String fzZ6OQ2f;
        public final String VcEHm;
        public final Object JRlVn4f;
        GroupLayerStub(String id) { this(id, null, null); }
        GroupLayerStub(String id, java.util.List<?> children) { this(id, children, null); }
        GroupLayerStub(String id, java.util.List<?> children, String parentId) {
            this.fzZ6OQ2f = id;
            this.VcEHm = parentId;
            this.JRlVn4f = children == null ? null : new CWUidU(children);
        }
    }

    /** Stub matching Keyflow's Group source class name for reflection-based tests. */
    public static final class CWUidU {
        public final java.util.List<?> fzZ6OQ2f;
        CWUidU(java.util.List<?> children) { this.fzZ6OQ2f = children; }
    }

    private static boolean allZero(int[] values) {
        for (int value : values) if (value != 0) return false;
        return true;
    }
}
