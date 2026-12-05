package com.ryn.keyflaw.plugins;

/** Headless deterministic regression tests; runs in the GitHub build before D8. */
public final class MatterMotionEngineSelfTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static MatterMotionEngine.Body body(String id, float x, float y, float hw, float hh, int mode) {
        MatterMotionEngine.Body b = new MatterMotionEngine.Body(id, x, y, hw, hh);
        b.mode = mode;
        return b;
    }

    private static float[] replay() {
        MatterMotionEngine.World world = new MatterMotionEngine.World(640, 360)
                .settings(0f, 900f, 1f, .65f, .3f, .5f, .01f);
        MatterMotionEngine.Body ball = body("ball", 320, 70, 18, 18, 0);
        world.addBody(ball);
        for (int i = 0; i < 180; i++) world.stepFrame(1f / 60f);
        return new float[] { ball.x, ball.y, ball.vx, ball.vy };
    }

    public static void main(String[] args) {
        float[] first = replay(), second = replay();
        for (int i = 0; i < first.length; i++)
            check(Math.abs(first[i] - second[i]) < .0001f, "non-deterministic frame replay");
        check(first[1] <= 360f - 18f + .1f, "dynamic body escaped composition bounds");
        check(Math.abs(MatterMotionEngine.centeredPositionToCompositionPixel(0f, 1920f) - 960f) < .001f,
                "Keyflaw centre-origin X=0 did not map to the composition centre");
        check(Math.abs(MatterMotionEngine.centeredPositionToCompositionPixel(-100f, 1920f) - 860f) < .001f,
                "Keyflaw negative X did not map to the correct composition pixel");

        // High-speed, rotated body must hit the actual composition bottom edge,
        // remain entirely inside it, and rebound upward rather than tunnelling out.
        MatterMotionEngine.World floor = new MatterMotionEngine.World(300, 200)
                .settings(0f, 0f, 1f, .85f, .2f, .3f, 0f);
        MatterMotionEngine.Body falling = body("floor-ball", 150f, 170f, 20f, 20f, 0);
        falling.angle = (float)Math.toRadians(45d);
        falling.vy = 6000f;
        floor.addBody(falling);
        floor.stepFrame(1f / 60f);
        float floorExtent = (float)(Math.abs(Math.cos(falling.angle)) * falling.halfWidth
                + Math.abs(Math.sin(falling.angle)) * falling.halfHeight);
        check(falling.y + floorExtent <= 200f + .01f,
                "rotated body crossed the composition floor");
        check(falling.vy < 0f, "body did not rebound upward after hitting the composition floor");


        MatterMotionEngine.World contacts = new MatterMotionEngine.World(400, 240)
                .settings(0f, 0f, 1f, .6f, .3f, .5f, .01f);
        MatterMotionEngine.Body left = body("left", 160, 120, 24, 24, 0);
        MatterMotionEngine.Body right = body("right", 210, 120, 24, 24, 0);
        left.vx = 100f;
        contacts.addBody(left).addBody(right);
        for (int i = 0; i < 30; i++) contacts.stepFrame(1f / 60f);
        check(left.collided || right.collided || Math.abs(left.vx) < 100f, "body contact did not resolve");

        MatterMotionEngine.World joints = new MatterMotionEngine.World(500, 300)
                .settings(0f, 0f, 1f, .4f, .2f, .3f, .01f);
        MatterMotionEngine.Body a = body("a", 180, 100, 10, 10, 0);
        MatterMotionEngine.Body b = body("b", 240, 100, 10, 10, 0);
        b.vy = 160f;
        joints.addBody(a).addBody(b)
                .addConstraint(MatterMotionEngine.Constraint.between("rope-1", a, b, MatterMotionEngine.ConstraintType.ROPE));
        for (int i = 0; i < 120; i++) joints.stepFrame(1f / 60f);
        float distance = (float)Math.sqrt((b.x-a.x)*(b.x-a.x)+(b.y-a.y)*(b.y-a.y));
        check(distance < 62f, "rope constraint failed to cap extension: " + distance);

        MatterMotionEngine.World sensors = new MatterMotionEngine.World(300, 200)
                .settings(0f, 0f, 1f, .4f, .2f, .3f, .01f);
        MatterMotionEngine.Body visitor = body("visitor", 150, 100, 8, 8, 0);
        sensors.addBody(visitor).addSensorZone(new MatterMotionEngine.SensorZone("zone", 150, 100, 80, 60));
        sensors.stepFrame(1f / 60f);
        check(!sensors.sensorEvents().isEmpty(), "sensor enter event was not emitted");
        check(sensors.sensorEvents().get(0).type == MatterMotionEngine.SensorEventType.ENTER,
                "sensor zone should emit ENTER on first overlap");
        sensors.stepFrame(1f / 60f);
        check(sensors.sensorEvents().get(0).type == MatterMotionEngine.SensorEventType.STAY,
                "sensor zone should emit STAY while overlap persists");
        visitor.x = 280f;
        sensors.stepFrame(1f / 60f);
        boolean exit = false;
        for (MatterMotionEngine.SensorEvent event : sensors.sensorEvents())
            if (event.type == MatterMotionEngine.SensorEventType.EXIT) exit = true;
        check(exit, "sensor zone should emit EXIT after leaving");


        MatterMotionEngine.World rotational = new MatterMotionEngine.World(500, 300)
                .settings(0f, 0f, 1f, .6f, .3f, .5f, 0f);
        MatterMotionEngine.Body striker = body("striker", 160, 130, 20, 20, 0);
        MatterMotionEngine.Body target = body("target", 210, 110, 20, 20, 1);
        striker.vx = 160f;
        rotational.addBody(striker).addBody(target);
        for (int i = 0; i < 12; i++) rotational.stepFrame(1f / 60f);
        check(Math.abs(striker.angularVelocity) > .01f, "off-centre contact did not impart angular velocity");

        MatterMotionEngine.World sensorBodies = new MatterMotionEngine.World(320, 220)
                .settings(0f, 0f, 1f, .4f, .2f, .3f, .01f);
        MatterMotionEngine.Body sensor = body("sensor", 100, 100, 24, 24, 1);
        sensor.sensor = true;
        MatterMotionEngine.Body item = body("item", 100, 100, 8, 8, 0);
        sensorBodies.addBody(sensor).addBody(item);
        sensorBodies.stepFrame(1f / 60f);
        check(sensorBodies.sensorEvents().get(0).type == MatterMotionEngine.SensorEventType.ENTER,
                "body sensor should emit ENTER");
        sensorBodies.stepFrame(1f / 60f);
        check(sensorBodies.sensorEvents().get(0).type == MatterMotionEngine.SensorEventType.STAY,
                "body sensor should emit STAY");
        item.x = 280f;
        sensorBodies.stepFrame(1f / 60f);
        boolean bodySensorExit = false;
        for (MatterMotionEngine.SensorEvent event : sensorBodies.sensorEvents())
            if (event.type == MatterMotionEngine.SensorEventType.EXIT) bodySensorExit = true;
        check(bodySensorExit, "body sensor should emit EXIT after separation");

        MatterMotionEngine.World movingSensor = new MatterMotionEngine.World(320, 220)
                .settings(0f, 600f, 1f, .4f, .2f, .3f, .01f);
        MatterMotionEngine.Body trigger = body("trigger", 160, 40, 12, 12, 0);
        trigger.sensor = true;
        movingSensor.addBody(trigger);
        for (int i = 0; i < 30; i++) movingSensor.stepFrame(1f / 60f);
        check(trigger.y > 40f, "sensor bodies should remain dynamic while ignoring collision response");

        MatterMotionEngine.World filtered = new MatterMotionEngine.World(400, 240)
                .settings(0f, 0f, 1f, .6f, .3f, .5f, .01f);
        MatterMotionEngine.Body groupA = body("group-a", 170, 120, 24, 24, 0);
        MatterMotionEngine.Body groupB = body("group-b", 210, 120, 24, 24, 0);
        groupA.group = 1; groupB.group = 2; groupA.vx = 90f;
        filtered.addBody(groupA).addBody(groupB);
        for (int i = 0; i < 30; i++) filtered.stepFrame(1f / 60f);
        check(!groupA.collided && !groupB.collided, "different collision groups should not interact");

        MatterMotionEngine.World kinematic = new MatterMotionEngine.World(300, 200)
                .settings(0f, 100f, 1f, .4f, .2f, .3f, .01f);
        MatterMotionEngine.Body dragged = body("dragged", 80, 80, 8, 8, 3);
        dragged.vx = 90f;
        kinematic.addBody(dragged);
        kinematic.stepFrame(1f / 60f);
        check(dragged.x > 80f && Math.abs(dragged.y - 80f) < .001f, "kinematic body was affected by gravity or did not move");
        dragged.mode = 0;
        float before = dragged.y;
        kinematic.stepFrame(1f / 60f);
        check(dragged.y > before, "released kinematic body did not re-enter dynamic simulation");

        System.out.println("MatterMotionEngineSelfTest: PASS (determinism, bounds, collisions, angular response, joints, body/zone sensors, collision groups, kinematic release)");
    }
}
