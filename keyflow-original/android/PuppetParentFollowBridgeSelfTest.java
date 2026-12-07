package com.ryn.keyflaw.plugins;

/** JVM regression tests for Puppet mesh displacement interpolation and parent-chain guards. */
public final class PuppetParentFollowBridgeSelfTest {
    private static void near(String name,float expected,float actual) {
        if(Math.abs(expected-actual)>0.0005f) throw new AssertionError(name+": expected "+expected+", got "+actual);
        System.out.println("PASS "+name+" = "+actual);
    }
    private static void check(String name,boolean value) {
        if(!value) throw new AssertionError(name);
        System.out.println("PASS "+name);
    }
    private static final class LayerFixture {
        public final String VcEHm;
        public final String SxeTCYIx;
        LayerFixture(String parentId,String otherId) { VcEHm=parentId; SxeTCYIx=otherId; }
    }
    public static final class ParentTransformFixture {
        public final float URJ8dKDdJ;
        public final float CndAFIXdM;
        ParentTransformFixture(float anchorX,float anchorY) {
            this.URJ8dKDdJ=anchorX;
            this.CndAFIXdM=anchorY;
        }
    }
    public static final class BoundsFixture {
        // Mirrors the real xF8XICOE accessor behavior decoded from Keyflow.
        public float fzZ6OQ2f() { return 135f; }
        public float v1mQyGQ4() { return 240f; }
    }
    public static final class LayerBoundsFixture {
        public BoundsFixture fzZ6OQ2f() { return new BoundsFixture(); }
    }
    public static void main(String[] args) throws Exception {
        PuppetParentFollowBridge.loadParentLinks(null);
        check("legacy MainActivity Puppet startup entry exists and is safe", true);
        check("actual Keyflow parentId is read from VcEHm", "head".equals(
                PuppetParentFollowBridge.parentIdForLayer(new LayerFixture("head","other-value"))));
        check("empty parentId stays unparented even if another string field is set",
                PuppetParentFollowBridge.parentIdForLayer(new LayerFixture(null,"group-like-value")) == null);
        float[] dimensions=PuppetParentFollowBridge.sourceDimensions(new LayerBoundsFixture(), java.util.Collections.emptyList(), 0L);
        near("native source width accessor",240f,dimensions[0]);
        near("native source height accessor",135f,dimensions[1]);
        float[] decodedAnchors=PuppetParentFollowBridge.parentAnchorCoordinates(
                new ParentTransformFixture(.25f,.75f));
        near("native ANCHOR_X field order",.25f,decodedAnchors[0]);
        near("native ANCHOR_Y field order",.75f,decodedAnchors[1]);
        float[] nativeAnchorPoint=PuppetParentFollowBridge.attachmentPointInParentMeshLocal(
                100f,80f,decodedAnchors[0],decodedAnchors[1],10f,-5f);
        near("native parent anchor X uses ANCHOR_X",35f,nativeAnchorPoint[0]);
        near("native parent anchor Y uses ANCHOR_Y",55f,nativeAnchorPoint[1]);
        float[] centred=PuppetParentFollowBridge.attachmentPointInParentMeshLocal(
                100f,80f,.5f,.5f,10f,-5f);
        near("parent-centred child anchor X",60f,centred[0]);
        near("parent-centred child anchor Y",35f,centred[1]);
        float[] externalAnchor=PuppetParentFollowBridge.attachmentPointInParentMeshLocal(
                100f,80f,1.25f,-.25f,0f,0f);
        near("unclamped external parent anchor X",125f,externalAnchor[0]);
        near("unclamped external parent anchor Y",-20f,externalAnchor[1]);
        float[] rotatedParentPoint=PuppetParentFollowBridge.parentLocalPointToMesh(
                80f,220f,100f,200f,2f,1f,90f,100f,80f,.5f,.5f);
        near("child world position is inverse-rotated into parent mesh X",60f,rotatedParentPoint[0]);
        near("child world position is inverse-rotated into parent mesh Y",60f,rotatedParentPoint[1]);
        float[] scaledParentPoint=PuppetParentFollowBridge.parentLocalPointToMesh(
                120f,260f,100f,200f,2f,3f,0f,100f,80f,.5f,.5f);
        near("child world position is inverse-scaled into parent mesh X",60f,scaledParentPoint[0]);
        near("child world position is inverse-scaled into parent mesh Y",60f,scaledParentPoint[1]);
        check("zero-scale parent cannot produce a mesh attachment",
                PuppetParentFollowBridge.parentLocalPointToMesh(
                        1f,1f,0f,0f,0f,1f,0f,100f,80f,.5f,.5f)==null);
        PuppetParentFollowBridge.Deformation localStretch =
                new PuppetParentFollowBridge.Deformation(3f,4f,1.1f,0f,0f,1.2f);
        PuppetParentFollowBridge.Deformation worldStretch =
                PuppetParentFollowBridge.toWorldDeformation(2f,1f,90f,localStretch);
        near("parent transform rotates local displacement X",-4f,worldStretch.dx);
        near("parent transform scales local displacement Y",6f,worldStretch.dy);
        near("rotated parent conjugates local X stretch into world Y",1.1f,worldStretch.j11);
        near("rotated parent conjugates local Y stretch into world X",1.2f,worldStretch.j00);
        near("rotated parent keeps world cross-axis stretch zero",0f,worldStretch.j01);
        java.util.List<PuppetGroupMeshBridge.RectLayer> groupRects=new java.util.ArrayList<>();
        groupRects.add(new PuppetGroupMeshBridge.RectLayer(100f,100f,40f,20f,1f,1f,0f,.5f,.5f));
        float[] groupBounds=PuppetGroupMeshBridge.computeBounds(groupRects);
        near("Group single-child width",40f,groupBounds[2]-groupBounds[0]);
        near("Group single-child height",20f,groupBounds[3]-groupBounds[1]);
        near("Group centred X origin",80f,groupBounds[0]);
        near("Group centred Y origin",90f,groupBounds[1]);
        groupRects.add(new PuppetGroupMeshBridge.RectLayer(170f,100f,20f,20f,2f,1f,90f,.5f,.5f));
        groupBounds=PuppetGroupMeshBridge.computeBounds(groupRects);
        near("Group union max X includes rotation and scale",180f,groupBounds[2]);
        near("Group union max Y includes rotation and scale",120f,groupBounds[3]);
        check("empty Group has no generated bounds",
                PuppetGroupMeshBridge.computeBounds(new java.util.ArrayList<PuppetGroupMeshBridge.RectLayer>())==null);
        float[] rest={0,0,100,0,100,100,0,100};
        float[] deformed={0,0,110,0,110,120,0,120};
        int[] triangles={0,1,2,0,2,3};
        float[] inside=PuppetParentFollowBridge.sampleDisplacement(rest,deformed,triangles,25,50,0,0,100,100);
        near("inside interpolated X",2.5f,inside[0]); near("inside interpolated Y",10f,inside[1]);
        float[] edge=PuppetParentFollowBridge.sampleDisplacement(rest,deformed,triangles,120,50,0,0,100,100);
        near("nearest edge X",10f,edge[0]); near("nearest edge Y",10f,edge[1]);
        PuppetParentFollowBridge.Deformation sampledScale =
                PuppetParentFollowBridge.sampleDeformation(rest,deformed,triangles,25f,25f,0f,0f,100f,100f);
        near("mesh sampler X Jacobian",1.1f,sampledScale.j00);
        near("mesh sampler Y Jacobian",1.2f,sampledScale.j11);
        near("mesh sampler zero cross-axis",0f,sampledScale.j01);
        float[] rotatedMesh={0,0,0,100,-100,100,-100,0};
        PuppetParentFollowBridge.Deformation sampledRotation =
                PuppetParentFollowBridge.sampleDeformation(rest,rotatedMesh,triangles,25f,25f,0f,0f,100f,100f);
        near("mesh sampler rotated X axis",0f,sampledRotation.j00);
        near("mesh sampler rotated cross-axis",1f,sampledRotation.j10);
        near("mesh sampler rotated Y axis",-1f,sampledRotation.j01);
        PuppetParentFollowBridge.Deformation scaleMap =
                new PuppetParentFollowBridge.Deformation(3f,4f,1.1f,0f,0f,1.2f);
        float[] scaled=PuppetParentFollowBridge.mapOrientationAndScale(1f,1f,0f,scaleMap);
        near("Puppet X stretch scales child width",1.1f,scaled[0]);
        near("Puppet Y stretch scales child height",1.2f,scaled[1]);
        near("axis-aligned Puppet stretch preserves rotation",0f,scaled[2]);
        PuppetParentFollowBridge.Deformation rotateMap =
                new PuppetParentFollowBridge.Deformation(0f,0f,0f,-1f,1f,0f);
        float[] rotated=PuppetParentFollowBridge.mapOrientationAndScale(1f,1f,0f,rotateMap);
        near("Puppet rotation rotates child layer",90f,rotated[2]);
        float[] unchanged=PuppetParentFollowBridge.sampleDisplacement(rest,rest,triangles,50,50,0,0,100,100);
        near("unchanged X",0f,unchanged[0]); near("unchanged Y",0f,unchanged[1]);

        float[] ringRest={0,0,40,0,40,100,0,100,60,0,100,0,100,100,60,100};
        float[] ringDeformed={0,0,48,0,48,100,0,100,68,0,100,0,100,100,68,100};
        int[] ringTriangles={0,1,2,0,2,3,4,5,6,4,6,7};
        check("transparent hole does not inherit nearest-edge deformation",
                PuppetParentFollowBridge.sampleDisplacement(ringRest,ringDeformed,ringTriangles,
                        50f,50f,0f,0f,100f,100f)==null);
        float[] outsideHoleMesh=PuppetParentFollowBridge.sampleDisplacement(
                ringRest,ringDeformed,ringTriangles,120f,50f,0f,0f,100f,100f);
        check("nearby point outside Group mesh retains edge extrapolation",outsideHoleMesh!=null);
        check("invalid triangles rejected",PuppetParentFollowBridge.sampleDisplacement(rest,deformed,new int[]{0,1},25,50,0,0,100,100)==null);
        check("far-away child rejected",PuppetParentFollowBridge.sampleDisplacement(rest,deformed,triangles,10000,10000,0,0,100,100)==null);
        java.util.Map<String,String> valid=new java.util.HashMap<>();
        valid.put("eyes","head"); valid.put("mouth","head");
        check("valid eye/mouth parent links",!PuppetParentFollowBridge.hasParentCycle("eyes",valid));
        java.util.Map<String,String> cyclic=new java.util.HashMap<>();
        cyclic.put("a","b"); cyclic.put("b","a");
        check("cyclic parent chain rejected",PuppetParentFollowBridge.hasParentCycle("a",cyclic));
    }
}
