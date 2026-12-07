import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import com.ryn.keyflaw.plugins.PuppetParentFollowBridge;

/** End-to-end reflection test using the class/field/method names decoded from Keyflow 1.6.0. */
public final class PuppetParentFollowRuntimeSelfTest {
    private static void near(String label,float expected,float actual) {
        if (Math.abs(expected-actual)>0.001f) throw new AssertionError(label+": expected "+expected+", got "+actual);
        System.out.println("PASS "+label+" = "+actual);
    }
    private static Map<String,Object> applyCase(String label, Map<String,Object> transforms,
                                                tHyXZiAF parentBase, tHyXZiAF eyeBase,
                                                tHyXZiAF mouthBase) {
        KR2XxHdAY parent=new KR2XxHdAY("parent",null,100f,100f,parentBase);
        KR2XxHdAY eye=new KR2XxHdAY("eye","parent",20f,20f,eyeBase);
        KR2XxHdAY mouth=new KR2XxHdAY("mouth","parent",30f,30f,mouthBase);
        // The evaluated mesh is an affine 1.1x / 1.2x stretch plus translation.
        // The eye is inside the mesh; the mouth's local anchor is just below the
        // lower mesh boundary. Both must inherit the full 2-D affine map.
        float[] deformed={9,0,119,0,119,120,9,120};
        Object result=PuppetParentFollowBridge.apply(new FakePuppetRenderer(deformed),
                Arrays.asList(parent,eye,mouth),transforms,1234L);
        if (result==transforms) throw new AssertionError(label+": no child transforms were emitted");
        @SuppressWarnings("unchecked") Map<String,Object> adjusted=(Map<String,Object>)result;
        return adjusted;
    }
    public static void main(String[] args) {
        tHyXZiAF parent=new tHyXZiAF(200f,200f,2f,3f,90f,1f,.5f,.5f,0f,0f,0f);
        tHyXZiAF eye=new tHyXZiAF(10f,0f,1f,1f,0f,1f,.5f,.5f,0f,0f,0f);
        tHyXZiAF mouth=new tHyXZiAF(-20f,70f,1f,1f,0f,1f,.5f,.5f,0f,0f,0f);
        Map<String,Object> explicit=new HashMap<String,Object>();
        explicit.put("parent",parent); explicit.put("eye",eye); explicit.put("mouth",mouth);
        Map<String,Object> explicitResult=applyCase("explicit local transforms",explicit,parent,eye,mouth);
        tHyXZiAF movedEye=(tHyXZiAF)explicitResult.get("eye");
        near("eye local X receives mesh displacement",25f,movedEye.fzZ6OQ2f);
        near("eye local Y receives mesh displacement",10f,movedEye.v1mQyGQ4);
        near("eye width inherits local mesh stretch",1.1f,movedEye.cXGPd);
        near("eye height inherits local mesh stretch",1.2f,movedEye.JRlVn4f);
        tHyXZiAF movedMouth=(tHyXZiAF)explicitResult.get("mouth");
        near("mouth local X samples its own mesh position",-8f,movedMouth.fzZ6OQ2f);
        near("mouth below mesh boundary inherits vertical Puppet bend",94f,movedMouth.v1mQyGQ4);
        near("mouth width inherits local mesh stretch",1.1f,movedMouth.cXGPd);
        near("mouth height inherits local mesh stretch",1.2f,movedMouth.JRlVn4f);

        // Keyflow's renderer uses layer.l5z18uwsb whenever p6 has no entry for an ID.
        // An empty map is therefore valid: both children's saved base transforms must move.
        Map<String,Object> fallback=applyCase("empty p6 map base-transform fallback",
                new HashMap<String,Object>(),parent,eye,mouth);
        tHyXZiAF fallbackEye=(tHyXZiAF)fallback.get("eye");
        near("fallback eye X receives mesh displacement",25f,fallbackEye.fzZ6OQ2f);
        near("fallback eye Y receives mesh displacement",10f,fallbackEye.v1mQyGQ4);
        near("fallback eye width inherits stretch",1.1f,fallbackEye.cXGPd);
        near("fallback eye height inherits stretch",1.2f,fallbackEye.JRlVn4f);
        tHyXZiAF fallbackMouth=(tHyXZiAF)fallback.get("mouth");
        near("fallback mouth X receives mesh displacement",-8f,fallbackMouth.fzZ6OQ2f);
        near("fallback mouth below mesh inherits vertical Puppet bend",94f,fallbackMouth.v1mQyGQ4);
        System.out.println("PASS real apply() reflection path with Keyflow's local transform semantics");
    }
}
