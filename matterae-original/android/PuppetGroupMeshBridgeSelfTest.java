package com.ryn.keyflaw.plugins;

/** JVM tests for Group Puppet mesh generation and validation. */
public final class PuppetGroupMeshBridgeSelfTest {
    private static void check(String name, boolean value) {
        if (!value) throw new AssertionError(name);
        System.out.println("PASS " + name);
    }
    private static void near(String name, float expected, float actual) {
        if (Math.abs(expected - actual) > 0.0005f) {
            throw new AssertionError(name + ": expected " + expected + ", got " + actual);
        }
        System.out.println("PASS " + name + " = " + actual);
    }
    public static void main(String[] args) {
        PuppetGroupMeshBridge.Grid grid = PuppetGroupMeshBridge.buildGrid(200f, 100f, 2, 1);
        check("rectangular grid vertex count", grid.vertices.length / 2 == 6);
        check("rectangular grid face count", grid.triangles.length / 3 == 4);
        check("face group entry per triangle", grid.faceGroups.length == 4);
        near("top-left X", 0f, grid.vertices[0]);
        near("top-left Y", 0f, grid.vertices[1]);
        near("top-right X", 200f, grid.vertices[4]);
        near("bottom-right Y", 100f, grid.vertices[11]);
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
        check("grid triangles cover full composite bounds", Math.abs(area - 20000d) < 0.01d);
        PuppetGroupMeshBridge.Grid large = PuppetGroupMeshBridge.gridForBounds(2400f, 120f);
        check("grid resolution remains bounded", large.columns <= 24 && large.rows <= 24);
        check("wide groups get more columns than rows", large.columns > large.rows);
        float[] meta = PuppetGroupMeshBridge.nativeMetadata(grid);
        near("native mesh origin X", 0f, meta[0]);
        near("native mesh origin Y", 0f, meta[1]);
        near("native mesh width metadata", 200f, meta[2]);
        near("native mesh height metadata", 100f, meta[3]);
        near("native mesh pin spacing", 4f, meta[4]);
        check("face groups use native group zero", allZero(grid.faceGroups));
        check("degenerate mesh rejected", !PuppetGroupMeshBridge.validGrid(
                new float[]{0,0,1,0,2,0}, new int[]{0,1,2}, new int[]{0}));
        check("bad triangle index rejected", !PuppetGroupMeshBridge.validGrid(
                new float[]{0,0,1,0,0,1}, new int[]{0,1,9}, new int[]{0}));
        check("bad face metadata rejected", !PuppetGroupMeshBridge.validGrid(
                new float[]{0,0,1,0,0,1}, new int[]{0,1,2}, new int[]{0,0}));
        boolean rejected = false;
        try { PuppetGroupMeshBridge.buildGrid(Float.NaN, 100f, 2, 2); }
        catch (IllegalArgumentException expected) { rejected = true; }
        check("non-finite dimensions rejected", rejected);
    }
    private static boolean allZero(int[] values) {
        for (int value : values) if (value != 0) return false;
        return true;
    }
}
