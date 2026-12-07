/** Test-only renderer exposing the exact Y83ic7 reflection signature. */
public final class FakePuppetRenderer {
    private final float[] deformed;
    public long lastTimeMs = Long.MIN_VALUE;
    public FakePuppetRenderer(float[] deformed) { this.deformed=deformed; }
    public qs Y83ic7(KR2XxHdAY parent,long timeMs) {
        lastTimeMs=timeMs;
        float[] rest={0,0,100,0,100,100,0,100};
        int[] triangles={0,1,2,0,2,3};
        return new qs(new WUcUP6h(new lribxuVa(rest,triangles)),new AY8O8(deformed));
    }
}
