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

        check("empty Group has no generated bounds",
                PuppetGroupMeshBridge.computeBounds(new java.util.ArrayList<PuppetGroupMeshBridge.RectLayer>())==null);
        check("null child collection has no bounds",PuppetGroupMeshBridge.computeBounds(null)==null);
    }
}
