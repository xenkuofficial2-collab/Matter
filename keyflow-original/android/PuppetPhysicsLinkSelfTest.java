package com.ryn.keyflaw.plugins;

/** Regression test for the rigid physics relationship used by saved Follow Parent links. */
public final class PuppetPhysicsLinkSelfTest {
    private static void check(String name, boolean value) {
        if (!value) throw new AssertionError(name);
        System.out.println("PASS " + name);
    }
    private static void near(String name, float expected, float actual, float tolerance) {
        if (!Float.isFinite(actual) || Math.abs(expected-actual)>tolerance)
            throw new AssertionError(name+": expected "+expected+", got "+actual);
        System.out.println("PASS "+name+" = "+actual);
    }
    public static void main(String[] args) {
        MatterMotionEngine.World world = new MatterMotionEngine.World(1200, 900)
                .settings(0f, 0f, 1f, 0f, 0.2f, 0.2f, 0f)
                .solverIterations(16).solverControls(4, 1f, 10f);
        MatterMotionEngine.Body body = new MatterMotionEngine.Body("body", 200f, 200f, 30f, 30f);
        MatterMotionEngine.Body mouth = new MatterMotionEngine.Body("mouth", 245f, 200f, 8f, 5f);
        body.vx = 80f;
        body.angularVelocity = 0.45f;
        world.addBody(body).addBody(mouth);
        world.addConstraint(MatterMotionEngine.Constraint.between(
                "parent-follow-mouth", body, mouth, MatterMotionEngine.ConstraintType.WELD));
        for (int i=0;i<120;i++) world.stepFrame(1f/60f);
        float dx=mouth.x-body.x, dy=mouth.y-body.y;
        near("linked mouth preserves parent-relative distance",45f,(float)Math.hypot(dx,dy),0.15f);
        near("linked mouth preserves parent-relative angle",0f,mouth.angle-body.angle,0.005f);
        // Distance + relative angle alone still allows a child to orbit around its
        // parent. Compare the post-simulation offset in the parent's local frame.
        float c=(float)Math.cos(body.angle),sn=(float)Math.sin(body.angle);
        float localX=dx*c+dy*sn,localY=-dx*sn+dy*c;
        near("linked mouth preserves parent-local horizontal offset",45f,localX,0.2f);
        near("linked mouth preserves parent-local vertical offset",0f,localY,0.2f);
        check("linked mouth inherits parent translation",mouth.x>245f);
        check("linked mouth inherits parent rotation",Math.abs(body.angle)>0.1f);
    }
}
