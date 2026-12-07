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
        public final Object JRlVn4f;
        public final Object uRBL19FxQ;
        LayerFixture(String parentId,String groupId,Object source,Object puppet) {
            VcEHm=parentId; SxeTCYIx=groupId; JRlVn4f=source; uRBL19FxQ=puppet;
        }
    }
    private static final class CWUidU {}
    private static final class PuppetFixture {
        public boolean cXGPd() { return true; }
    }
    public static void main(String[] args) throws Exception {
        check("actual Keyflow parentId is read from VcEHm", "head".equals(
                PuppetParentFollowBridge.parentIdForLayer(new LayerFixture("head","scene-1",null,null))));
        check("groupId is not mistaken for parentId", PuppetParentFollowBridge.parentIdForLayer(
                new LayerFixture(null,"scene-1",null,null)) == null);
        java.util.Map<String,Object> groupModels=new java.util.HashMap<>();
        LayerFixture groupLayer=new LayerFixture(null,null,new CWUidU(),new PuppetFixture());
        groupModels.put("group",groupLayer);
        check("rigged Group can drive its members",
                "group".equals(PuppetParentFollowBridge.effectiveParentIdForLayer(
                        new LayerFixture(null,"group",null,null),groupModels)));
        groupModels.put("plain",new LayerFixture(null,null,new CWUidU(),null));
        check("unrigged Group does not drive its members",
                PuppetParentFollowBridge.effectiveParentIdForLayer(
                        new LayerFixture(null,"plain",null,null),groupModels)==null);
        check("explicit parent takes priority over Group membership",
                "head".equals(PuppetParentFollowBridge.effectiveParentIdForLayer(
                        new LayerFixture("head","group",null,null),groupModels)));
        float[] rest={0,0,100,0,100,100,0,100};
        float[] deformed={0,0,110,0,110,120,0,120};
        int[] triangles={0,1,2,0,2,3};
        float[] inside=PuppetParentFollowBridge.sampleDisplacement(rest,deformed,triangles,25,50,0,0,100,100);
        near("inside interpolated X",2.5f,inside[0]); near("inside interpolated Y",10f,inside[1]);
        float[] edge=PuppetParentFollowBridge.sampleDisplacement(rest,deformed,triangles,120,50,0,0,100,100);
        near("nearest edge X",10f,edge[0]); near("nearest edge Y",10f,edge[1]);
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
