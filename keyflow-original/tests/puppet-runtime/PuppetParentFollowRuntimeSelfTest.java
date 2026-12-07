import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.ryn.keyflaw.plugins.PuppetParentFollowBridge;

/**
 * Exercises the exact post-htdfeW() entry point. Transforms supplied to this test
 * are already composition/world transforms, matching Keyflow's rendered qs result.
 */
public final class PuppetParentFollowRuntimeSelfTest {
    private static void near(String label,float expected,float actual) {
        if (Math.abs(expected-actual)>0.001f) {
            throw new AssertionError(label+": expected "+expected+", got "+actual);
        }
        System.out.println("PASS "+label+" = "+actual);
    }
    public static void main(String[] args) {
        tHyXZiAF parentWorld=new tHyXZiAF(
                200f,200f,2f,3f,90f,1f,.5f,.5f,0f,0f,0f);
        // Eye attachment (70,50) is inside the mesh; mouth attachment (60,120)
        // is just below it. These are their already-composed world pivots.
        tHyXZiAF eyeWorld=new tHyXZiAF(
                200f,240f,1f,1f,0f,1f,.5f,.5f,0f,0f,0f);
        tHyXZiAF mouthWorld=new tHyXZiAF(
                -10f,220f,1f,1f,0f,1f,.5f,.5f,0f,0f,0f);
        KR2XxHdAY parent=new KR2XxHdAY("parent",null,100f,100f,parentWorld);
        KR2XxHdAY eye=new KR2XxHdAY("eye","parent",20f,20f,eyeWorld);
        KR2XxHdAY mouth=new KR2XxHdAY("mouth","parent",30f,30f,mouthWorld);
        List<KR2XxHdAY> layers=Arrays.asList(parent,eye,mouth);
        Map<String,Object> composed=new HashMap<String,Object>();
        composed.put("parent",parentWorld);
        composed.put("eye",eyeWorld);
        composed.put("mouth",mouthWorld);
        qs frameResult=new qs(layers,composed);

        // This affine evaluated mesh stands in for the result of Auto Sway at t=1234.
        // Production calls Y83ic7(layer,timeMs), which invokes Keyflow's configured
        // frame callback (ckHPgOa.D3U1I physics) before returning the mesh.
        FakePuppetRenderer renderer=new FakePuppetRenderer(
                new float[]{9,0,119,0,119,120,9,120});
        PuppetParentFollowBridge.applyToResult(renderer,frameResult,1234L);
        if (renderer.lastTimeMs!=1234L) {
            throw new AssertionError("post-compose bridge did not evaluate the requested frame time");
        }

        tHyXZiAF movedEye=(tHyXZiAF)composed.get("eye");
        near("post-compose eye inherits parent mesh world X",170f,movedEye.fzZ6OQ2f);
        near("post-compose eye inherits parent mesh world Y",272f,movedEye.v1mQyGQ4);
        near("eye world X stretch includes rotated parent scale",1.2f,movedEye.cXGPd);
        near("eye world Y stretch includes rotated parent scale",1.1f,movedEye.JRlVn4f);

        tHyXZiAF movedMouth=(tHyXZiAF)composed.get("mouth");
        near("Auto Sway mouth follows parent mesh horizontally",-82f,movedMouth.fzZ6OQ2f);
        near("Auto Sway mouth follows parent mesh vertically",250f,movedMouth.v1mQyGQ4);
        near("mouth world X stretch includes rotated parent scale",1.2f,movedMouth.cXGPd);
        near("mouth world Y stretch includes rotated parent scale",1.1f,movedMouth.JRlVn4f);
        System.out.println("PASS post-htdfeW parent-follow path with evaluated Puppet/Auto Sway mesh");
    }
}
