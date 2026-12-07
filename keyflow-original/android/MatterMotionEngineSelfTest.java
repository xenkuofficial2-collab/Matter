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


    private static boolean contains(float[] polygon,float x,float y) {
        boolean inside=false;
        int count=polygon.length/2;
        for(int i=0,j=count-1;i<count;j=i++) {
            float xi=polygon[i*2],yi=polygon[i*2+1],xj=polygon[j*2],yj=polygon[j*2+1];
            if((yi>y)!=(yj>y)&&x<(xj-xi)*(y-yi)/(yj-yi+1e-7f)+xi)inside=!inside;
        }
        return inside;
    }
    private static double polygonArea(float[] polygon) {
        double area=0d;
        for(int i=0,count=polygon.length/2;i<count;i++) {
            int j=(i+1)%count;
            area+=(double)polygon[i*2]*polygon[j*2+1]-(double)polygon[j*2]*polygon[i*2+1];
        }
        return area*.5d;
    }

    public static void main(String[] args) {
        float[] first = replay(), second = replay();
        for (int i = 0; i < first.length; i++)
            check(Math.abs(first[i] - second[i]) < .0001f, "non-deterministic frame replay");
        check(first[1] <= 360f - 18f + .1f, "dynamic body escaped composition bounds");
        check(MatterMotionEngine.effectiveLayerMode(false,0)==1,
                "a deselected Dynamic layer did not become a static blocker");
        check(MatterMotionEngine.effectiveLayerMode(false,2)==1,
                "a deselected Sleeping layer did not remain a static blocker");
        check(MatterMotionEngine.effectiveLayerMode(false,4)==4,
                "an explicitly Inactive layer was incorrectly made solid");
        check(MatterMotionEngine.effectiveLayerMode(true,0)==0,
                "a selected Dynamic layer lost its dynamic role");
        check(MatterMotionEngine.effectiveLayerMode(true,3)==3,
                "a selected Kinematic layer lost its kinematic role");

        // A single selected dynamic body must collide against an unselected,
        // static project-layer collider. The obstacle is never made dynamic.
        MatterMotionEngine.World blockers=new MatterMotionEngine.World(500f,220f)
                .settings(0f,0f,1f,.1f,.35f,.55f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body unselectedWall=body("unselected-wall",250f,110f,9f,70f,1);
        MatterMotionEngine.Body selectedBall=body("selected-ball",100f,110f,12f,12f,0);
        selectedBall.vx=520f;
        blockers.addBody(selectedBall).addBody(unselectedWall);
        boolean observedBlockerContact=false;
        for(int i=0;i<36;i++){
            blockers.stepFrame(1f/60f);
            observedBlockerContact|=selectedBall.collided;
        }
        check(observedBlockerContact,"selected body did not register contact with the unselected static blocker");
        check(selectedBall.x < unselectedWall.x-unselectedWall.halfWidth+selectedBall.halfWidth+2f,
                "selected body passed through an unselected static blocker");

        float[] triangle = new float[]{-20f,-20f,20f,-20f,8f,20f};
        float[] triangleCentroid = MatterMotionEngine.compoundCentroid(triangle,new float[][]{triangle});
        check(Math.abs(triangleCentroid[0] - 8f/3f) < .001f
                && Math.abs(triangleCentroid[1] + 20f/3f) < .001f,
                "asymmetric polygon centre of mass was not calculated correctly");

        // A transparent ring with a detached island must preserve the hole and island.
        int maskW=9,maskH=9;
        boolean[] alphaMask=new boolean[maskW*maskH];
        for(int y=1;y<=5;y++)for(int x=1;x<=5;x++)alphaMask[y*maskW+x]=true;
        for(int y=2;y<=4;y++)for(int x=2;x<=4;x++)alphaMask[y*maskW+x]=false;
        alphaMask[7*maskW+7]=true;
        float[][] alphaParts=MatterMotionEngine.decomposeAlphaMask(alphaMask,maskW,maskH,90f,90f,64);
        check(alphaParts.length>1 && alphaParts.length<=64,
                "alpha silhouette was not decomposed into a bounded compound collider");
        double alphaArea=0d;
        boolean holeCovered=false,islandCovered=false;
        for(float[] part:alphaParts) {
            alphaArea+=Math.abs(polygonArea(part));
            if(contains(part,0f,0f))holeCovered=true;
            if(contains(part,30f,30f))islandCovered=true;
        }
        check(Math.abs(alphaArea-1700d)<.01d,"alpha collider filled a transparent hole or lost opaque pixels: "+alphaArea);
        check(!holeCovered,"transparent hole was incorrectly treated as solid");
        check(islandCovered,"disconnected opaque island was lost");
        // The imported contour must drive the solver. A body inside the transparent
        // hole must not collide; a body touching opaque pixels must collide.
        boolean[] ringMask=new boolean[maskW*maskH];
        for(int y=1;y<=7;y++)for(int x=1;x<=7;x++)ringMask[y*maskW+x]=true;
        for(int y=3;y<=5;y++)for(int x=3;x<=5;x++)ringMask[y*maskW+x]=false;
        float[][] ringParts=MatterMotionEngine.decomposeAlphaMask(ringMask,maskW,maskH,90f,90f,128);
        float[] ringHull={-45f,-45f,45f,-45f,45f,45f,-45f,45f};
        MatterMotionEngine.World throughHole=new MatterMotionEngine.World(240f,200f)
                .settings(0f,0f,1f,0f,0f,0f,0f).bounds(false,false,false,false);
        MatterMotionEngine.Body ring=body("ring-wall",120f,100f,45f,45f,1);
        ring.newtonType=MatterMotionEngine.NEWTON_STATIC;
        ring.setPolygon(ringHull,ringParts);
        MatterMotionEngine.Body holeBody=body("hole-body",120f,100f,4f,4f,0);
        throughHole.addBody(ring).addBody(holeBody);
        throughHole.stepFrame(1f/60f);
        check(!holeBody.collided && Math.abs(holeBody.x-120f)<.01f && Math.abs(holeBody.y-100f)<.01f,
                "compound collider filled a transparent hole during collision solving");

        MatterMotionEngine.World ontoSilhouette=new MatterMotionEngine.World(240f,200f)
                .settings(0f,0f,1f,0f,0f,0f,0f).bounds(false,false,false,false);
        MatterMotionEngine.Body secondRing=body("ring-wall-contact",120f,100f,45f,45f,1);
        secondRing.newtonType=MatterMotionEngine.NEWTON_STATIC;
        secondRing.setPolygon(ringHull,ringParts);
        MatterMotionEngine.Body silhouetteBody=body("silhouette-body",150f,100f,4f,4f,0);
        ontoSilhouette.addBody(secondRing).addBody(silhouetteBody);
        ontoSilhouette.stepFrame(1f/60f);
        check(silhouetteBody.collided,
                "compound collider did not detect contact with an opaque silhouette region");

        // Shape SAT must reject a body that is inside a triangle's bounding box but
        // outside the triangle itself. This catches accidental rectangular hitboxes.
        MatterMotionEngine.World arbitraryShape=new MatterMotionEngine.World(240f,200f)
                .settings(0f,0f,1f,0f,0f,0f,0f).bounds(false,false,false,false);
        float[] actualTriangle={-30f,-30f,30f,-30f,0f,30f};
        MatterMotionEngine.Body triangleWall=body("triangle-wall",120f,100f,30f,30f,1);
        triangleWall.newtonType=MatterMotionEngine.NEWTON_STATIC;
        triangleWall.setPolygon(actualTriangle,new float[][]{actualTriangle});
        MatterMotionEngine.Body outsideTriangle=body("outside-triangle",95f,125f,3f,3f,0);
        arbitraryShape.addBody(triangleWall).addBody(outsideTriangle);
        arbitraryShape.stepFrame(1f/60f);
        check(!outsideTriangle.collided,
                "triangle collision was replaced by its rectangular bounding box");

        boolean[] onePixel=new boolean[25];onePixel[12]=true;
        boolean[] expanded=MatterMotionEngine.padAlphaMask(onePixel,5,5,1,1);
        check(expanded[12]&&expanded[11]&&expanded[13]&&expanded[7]&&expanded[17],
                "positive collider padding did not expand opaque pixels");
        check(!expanded[6],"round padding should not fill the diagonal outside its circular kernel");
        boolean[] solidMask=new boolean[25];java.util.Arrays.fill(solidMask,true);
        boolean[] contracted=MatterMotionEngine.padAlphaMask(solidMask,5,5,-1,-1);
        check(contracted[12]&&!contracted[0]&&!contracted[2],
                "negative collider padding did not erode the outside boundary");

        float[] rounded=MatterMotionEngine.roundedRectangle(100f,60f,15f,4);
        check(rounded.length==40,"rounded rectangle did not emit four sampled corners");
        boolean hasSharpTopRight=false;
        for(int i=0;i<rounded.length;i+=2)
            if(Math.abs(rounded[i]-50f)<.001f&&Math.abs(rounded[i+1]+30f)<.001f)hasSharpTopRight=true;
        check(!hasSharpTopRight,"corner rounding retained a sharp outer corner");


        // An asymmetric triangle's centre of mass is not its visual bounding-box centre.
        // Re-centering the collider makes an off-centre floor hit create angular motion.
        float[] centeredTriangle=triangle.clone();
        for(int i=0;i<centeredTriangle.length;i+=2){centeredTriangle[i]-=triangleCentroid[0];centeredTriangle[i+1]-=triangleCentroid[1];}
        MatterMotionEngine.World tipping=new MatterMotionEngine.World(300f,200f)
                .settings(0f,0f,1f,.2f,.25f,.45f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body wedge=body("wedge",150f,160f,20f,20f,0);
        wedge.vy=500f;
        wedge.setPolygon(centeredTriangle,new float[][]{centeredTriangle});
        tipping.addBody(wedge);
        for(int i=0;i<8;i++)tipping.stepFrame(1f/60f);
        check(Math.abs(wedge.angularVelocity)>.01f,
                "off-centre polygon floor impact did not produce rotational response");

        check(Math.abs(MatterMotionEngine.centeredPositionToCompositionPixel(0f, 1920f) - 960f) < .001f,
                "Keyflaw centre-origin X=0 did not map to the composition centre");
        check(Math.abs(MatterMotionEngine.centeredPositionToCompositionPixel(-100f, 1920f) - 860f) < .001f,
                "Keyflaw negative X did not map to the correct composition pixel");

        // A four-point star arrives slightly off-axis at the composition floor.
        // The real outline support point is off-centre, so the wall impulse must
        // create angular velocity instead of merely clamping the bounding box.
        MatterMotionEngine.World floor = new MatterMotionEngine.World(300, 200)
                .settings(0f, 0f, 1f, .85f, .45f, .65f, 0f);
        MatterMotionEngine.Body falling = body("floor-star", 150f, 165f, 28f, 28f, 0);
        float[] star = new float[16];
        for (int i = 0; i < 8; i++) {
            double angle = -Math.PI * .5d + .08d + i * Math.PI / 4d;
            float radius = (i & 1) == 0 ? 28f : 11f;
            star[i * 2] = (float)Math.cos(angle) * radius;
            star[i * 2 + 1] = (float)Math.sin(angle) * radius;
        }
        falling.setPolygon(star, null);
        falling.vy = 2600f;
        floor.addBody(falling);
        floor.stepFrame(1f / 60f);
        float maxY = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < star.length; i += 2) {
            float x = star[i], y = star[i + 1];
            float c = (float)Math.cos(falling.angle), sn = (float)Math.sin(falling.angle);
            maxY = Math.max(maxY, falling.y + x * sn + y * c);
        }
        check(maxY <= 200f + .05f, "star outline crossed the composition floor");
        check(falling.vy < 0f, "star did not rebound upward after hitting the composition floor");
        check(Math.abs(falling.angularVelocity) > .01f,
                "off-centre star floor impact did not create angular response");
        // A real-world floor has microscopic unevenness. Even a perfectly aligned,
        // symmetric point-balanced star must tip deterministically instead of
        // remaining in an impossible frictionless mathematical equilibrium.
        MatterMotionEngine.World roughFloor=new MatterMotionEngine.World(300f,200f)
                .settings(0f,0f,1f,.85f,.45f,.65f,0f).sleepThreshold(0f)
                .boundaryRoughness(.0025f);
        MatterMotionEngine.Body uprightStar=body("upright-star",150f,165f,28f,28f,0);
        float[] symmetricStar=new float[16];
        for(int i=0;i<8;i++){
            double a=-Math.PI*.5d+i*Math.PI/4d;
            float radius=(i&1)==0?28f:11f;
            symmetricStar[i*2]=(float)Math.cos(a)*radius;
            symmetricStar[i*2+1]=(float)Math.sin(a)*radius;
        }
        uprightStar.setPolygon(symmetricStar,null);
        uprightStar.vy=2600f;
        roughFloor.addBody(uprightStar);
        for(int i=0;i<5;i++)roughFloor.stepFrame(1f/60f);
        check(Math.abs(uprightStar.angularVelocity)>.01f,
                "symmetric point-balanced star did not tip on the rough floor");
        check(Math.abs(uprightStar.vx)>.01f,
                "symmetric point-balanced star did not receive a small tangential response");


        // Disabling only the bottom edge must allow a dynamic body to leave through
        // the composition floor while the other three edges remain solid.
        MatterMotionEngine.World openBottom = new MatterMotionEngine.World(300, 200)
                .settings(0f, 0f, 1f, .6f, .3f, .5f, 0f)
                .bounds(true, true, true, false);
        MatterMotionEngine.Body escaping = body("open-bottom", 150f, 170f, 10f, 10f, 0);
        escaping.vy = 600f;
        openBottom.addBody(escaping);
        for (int i = 0; i < 3; i++) openBottom.stepFrame(1f / 60f);
        check(escaping.y + escaping.halfHeight > 200f,
                "disabled composition bottom wall still clamped the dynamic body");



        MatterMotionEngine.World contacts = new MatterMotionEngine.World(400, 240)
                .settings(0f, 0f, 1f, .6f, .3f, .5f, .01f);
        MatterMotionEngine.Body left = body("left", 160, 120, 24, 24, 0);
        MatterMotionEngine.Body right = body("right", 210, 120, 24, 24, 0);
        left.vx = 100f;
        contacts.addBody(left).addBody(right);
        for (int i = 0; i < 30; i++) contacts.stepFrame(1f / 60f);
        check(left.collided || right.collided || Math.abs(left.vx) < 100f, "body contact did not resolve");

        // A sharp star resting on another pointed body must not remain
        // in an exactly symmetric, mathematically impossible balance.
        MatterMotionEngine.World pointStack=new MatterMotionEngine.World(300f,260f)
                .settings(0f,900f,1f,.35f,.45f,.65f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body pointSupport=body("point-support",150f,165f,30f,15f,1);
        float[] supportTriangle=new float[]{-30f,15f,30f,15f,0f,-15f};
        pointSupport.setPolygon(supportTriangle,new float[][]{supportTriangle});
        MatterMotionEngine.Body pointStar=body("point-star",150f,122f,28f,28f,0);
        float[] pointStarShape=new float[16];
        for(int i=0;i<8;i++){
            double angle=-Math.PI*.5d+i*Math.PI/4d;
            float radius=(i&1)==0?28f:11f;
            pointStarShape[i*2]=(float)Math.cos(angle)*radius;
            pointStarShape[i*2+1]=(float)Math.sin(angle)*radius;
        }
        pointStar.setPolygon(pointStarShape,null);
        pointStack.addBody(pointSupport).addBody(pointStar);
        for(int i=0;i<120;i++)pointStack.stepFrame(1f/60f);
        check(Math.abs(pointStar.angularVelocity)>.005f,
                "star balanced on a pointed body instead of tipping under gravity");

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

        MatterMotionEngine.World sameGroup = new MatterMotionEngine.World(400, 240)
                .settings(0f, 0f, 1f, .6f, .3f, .5f, .01f);
        MatterMotionEngine.Body sameA = body("same-a", 170, 120, 24, 24, 0);
        MatterMotionEngine.Body sameB = body("same-b", 210, 120, 24, 24, 0);
        sameA.group = 3; sameB.group = 3; sameA.vx = 90f;
        sameGroup.addBody(sameA).addBody(sameB);
        for (int i = 0; i < 30; i++) sameGroup.stepFrame(1f / 60f);
        check(!sameA.collided && !sameB.collided,
                "objects in the same non-zero collision group should pass through each other");

        MatterMotionEngine.World differentGroups = new MatterMotionEngine.World(400, 240)
                .settings(0f, 0f, 1f, .6f, .3f, .5f, .01f);
        MatterMotionEngine.Body differentA = body("different-a", 170, 120, 24, 24, 0);
        MatterMotionEngine.Body differentB = body("different-b", 210, 120, 24, 24, 0);
        differentA.group = 1; differentB.group = 2; differentA.vx = 90f;
        differentGroups.addBody(differentA).addBody(differentB);
        boolean differentContact = false;
        for (int i = 0; i < 30; i++) {
            differentGroups.stepFrame(1f / 60f);
            differentContact |= differentA.collided || differentB.collided;
        }
        check(differentContact, "different collision groups should still collide");

        MatterMotionEngine.World noGroup = new MatterMotionEngine.World(400, 240)
                .settings(0f, 0f, 1f, .6f, .3f, .5f, .01f);
        MatterMotionEngine.Body ungrouped = body("ungrouped", 170, 120, 24, 24, 0);
        MatterMotionEngine.Body assigned = body("assigned", 210, 120, 24, 24, 0);
        ungrouped.group = 0; assigned.group = 8; ungrouped.vx = 90f;
        noGroup.addBody(ungrouped).addBody(assigned);
        boolean ungroupedContact = false;
        for (int i = 0; i < 30; i++) {
            noGroup.stepFrame(1f / 60f);
            ungroupedContact |= ungrouped.collided || assigned.collided;
        }
        check(ungroupedContact, "ungrouped objects should collide with assigned collision groups");

        // Compound collider inertia must include every disjoint outline piece.
        MatterMotionEngine.Body filled = body("filled", 100f, 80f, 15f, 5f, 0);
        MatterMotionEngine.Body separated = body("separated", 100f, 80f, 15f, 5f, 0);
        float[] leftPart = {-15f,-5f,-5f,-5f,-5f,5f,-15f,5f};
        float[] rightPart = {5f,-5f,15f,-5f,15f,5f,5f,5f};
        float[] compoundBounds = {-15f,-5f,15f,-5f,15f,5f,-15f,5f};
        separated.setPolygon(compoundBounds,new float[][]{leftPart,rightPart});
        check(Math.abs(filled.inverseInertia()-separated.inverseInertia())>.0001f,
                "compound collider inertia ignored its separated collision pieces");

        // A still dynamic body automatically sleeps after the user threshold,
        // then wakes and receives an impulse when another dynamic body hits it.
        MatterMotionEngine.World sleepWorld = new MatterMotionEngine.World(320, 200)
                .settings(0f, 0f, 1f, .6f, .3f, .5f, .01f).sleepThreshold(.12f);
        MatterMotionEngine.Body sleeper = body("sleeper", 150f, 100f, 10f, 10f, 0);
        sleepWorld.addBody(sleeper);
        for (int i = 0; i < 12; i++) sleepWorld.stepFrame(1f / 60f);
        check(sleeper.sleeping, "dynamic body did not sleep after the configured rest threshold");
        MatterMotionEngine.Body pusher = body("pusher", 100f, 100f, 10f, 10f, 0);
        pusher.vx = 600f;
        sleepWorld.addBody(pusher);
        for (int i = 0; i < 8; i++) sleepWorld.stepFrame(1f / 60f);
        check(!sleeper.sleeping && sleeper.x > 150f,
                "collision did not wake and move an automatically sleeping body");

        // A sensor-zone ENTER wakes a sleeping object but contributes no collision impulse.
        MatterMotionEngine.World sensorWake = new MatterMotionEngine.World(240, 160)
                .settings(0f, 0f, 1f, .6f, .3f, .5f, .01f);
        MatterMotionEngine.Body sensorSleeper = body("sensor-sleeper", 120f, 80f, 10f, 10f, 2);
        sensorSleeper.sleeping = true;
        sensorWake.addBody(sensorSleeper)
                .addSensorZone(new MatterMotionEngine.SensorZone("wake-zone", 120f, 80f, 50f, 50f));
        sensorWake.stepFrame(1f / 60f);
        check(!sensorSleeper.sleeping, "sensor ENTER did not wake sleeping body");

        // A source-animated Kinematic body has infinite mass while it follows
        // its track, but still transfers contact impulses into Dynamic bodies.
        MatterMotionEngine.World kinematicPush = new MatterMotionEngine.World(400, 200)
                .settings(0f, 0f, 1f, .35f, .1f, .2f, 0f);
        MatterMotionEngine.Body authoredMover = body("authored-mover", 50f, 100f, 10f, 10f, 3);
        MatterMotionEngine.Body movable = body("movable", 85f, 100f, 10f, 10f, 0);
        authoredMover.vx = 300f;
        kinematicPush.addBody(authoredMover).addBody(movable);
        for (int i = 0; i < 10; i++) kinematicPush.stepFrame(1f / 60f);
        check(authoredMover.x > 90f, "kinematic authored body did not advance along its track velocity");
        check(movable.x > 85f && movable.vx > 0f,
                "kinematic body did not push a dynamic object through real contact response");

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

        // Newton-specific body modes: dormant bodies ignore gravity until contact,
        // AEmatic bodies converge toward authored motion, and dead bodies don't
        // participate in collision response.
        MatterMotionEngine.World dormantWorld=new MatterMotionEngine.World(300f,220f)
                .settings(0f,500f,1f,.3f,.2f,.3f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body dormant=new MatterMotionEngine.Body("dormant",100f,60f,10f,10f);
        dormant.newtonType=MatterMotionEngine.NEWTON_DORMANT;
        MatterMotionEngine.Body dormantPusher=new MatterMotionEngine.Body("dormant-pusher",75f,60f,10f,10f);
        dormantPusher.newtonType=MatterMotionEngine.NEWTON_DYNAMIC;dormantPusher.vx=400f;
        dormantWorld.addBody(dormant).addBody(dormantPusher);
        for(int i=0;i<5;i++)dormantWorld.stepFrame(1f/60f);
        check(dormant.dormantAwake,"dormant body did not activate on physical collision");
        check(dormant.y>60f,"activated dormant body did not begin responding to gravity");

        MatterMotionEngine.World aematicWorld=new MatterMotionEngine.World(400f,240f)
                .settings(0f,0f,1f,.3f,.2f,.3f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body aematic=new MatterMotionEngine.Body("aematic",50f,100f,8f,8f);
        aematic.newtonType=MatterMotionEngine.NEWTON_AEMATIC;
        aematic.aematicTargetX=180f;aematic.aematicTargetY=100f;aematic.hasAematicTarget=true;
        aematic.aematicTension=.8f;aematic.aematicDamping=.8f;
        aematicWorld.addBody(aematic);
        for(int i=0;i<120;i++)aematicWorld.stepFrame(1f/60f);
        check(aematic.x>100f,"AEmatic body did not follow its authored target");
        check(Math.abs(aematic.x-180f)<35f,"AEmatic spring did not converge toward its target");

        MatterMotionEngine.World deadWorld=new MatterMotionEngine.World(300f,200f)
                .settings(0f,0f,1f,.3f,.2f,.3f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body dead=new MatterMotionEngine.Body("dead",100f,100f,12f,12f);
        dead.newtonType=MatterMotionEngine.NEWTON_DEAD;dead.vx=80f;
        MatterMotionEngine.Body hitter=new MatterMotionEngine.Body("hitter",55f,100f,10f,10f);
        hitter.vx=300f;
        deadWorld.addBody(dead).addBody(hitter);
        for(int i=0;i<12;i++)deadWorld.stepFrame(1f/60f);
        check(dead.x>100f,"dead body should retain authored velocity");
        check(Math.abs(dead.vx-80f)<.01f,"dead body received collision response");

        MatterMotionEngine.World triggerWorld=new MatterMotionEngine.World(300f,200f)
                .settings(0f,0f,1f,.3f,.2f,.3f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body tripwireBody=new MatterMotionEngine.Body("tripwire",100f,100f,30f,30f);
        tripwireBody.sensor=true;
        MatterMotionEngine.Body triggered=new MatterMotionEngine.Body("triggered",100f,100f,8f,8f);
        triggered.newtonType=MatterMotionEngine.NEWTON_TRIGGERMATIC;
        triggered.triggerSensorId="tripwire";
        triggered.vx=20f;
        triggerWorld.addBody(tripwireBody).addBody(triggered);
        triggerWorld.stepFrame(1f/60f);
        check(triggered.triggerActive,"triggermatic body did not activate from its designated sensor");
        triggered.triggerActive=false;triggered.vx=0f;
        triggerWorld.stepFrame(1f/60f);
        check(!triggered.triggerActive,"continuous sensor contact reactivated a completed triggermatic body");
        triggered.x=250f;
        triggerWorld.stepFrame(1f/60f);
        triggered.x=100f;
        triggerWorld.stepFrame(1f/60f);
        check(triggered.triggerActive,"sensor re-entry did not reactivate the triggermatic body");

        MatterMotionEngine.World triggerMotionWorld=new MatterMotionEngine.World(300f,200f)
                .settings(0f,0f,1f,.3f,.2f,.3f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body triggeredMover=new MatterMotionEngine.Body("triggered-mover",40f,100f,8f,8f);
        triggeredMover.newtonType=MatterMotionEngine.NEWTON_TRIGGERMATIC;
        triggeredMover.triggerActive=true;triggeredMover.hasAematicTarget=true;
        triggeredMover.aematicTargetX=160f;triggeredMover.aematicTargetY=100f;
        triggeredMover.aematicTension=.8f;triggeredMover.aematicDamping=.8f;
        triggerMotionWorld.addBody(triggeredMover);
        for(int i=0;i<90;i++)triggerMotionWorld.stepFrame(1f/60f);
        check(triggeredMover.x>100f,"active triggermatic body did not follow its AE animation target");

        MatterMotionEngine.World solverWorld=new MatterMotionEngine.World(320f,220f)
                .settings(0f,500f,1f,.4f,.2f,.3f,0f)
                .solverControls(4,2f,75f);
        check(solverWorld.solverSubsteps()==4&&Math.abs(solverWorld.timeDivider()-2f)<.001f
                &&Math.abs(solverWorld.collisionTolerance()-75f)<.001f,
                "Newton solver controls did not retain requested settings");

        MatterMotionEngine.World portalWorld=new MatterMotionEngine.World(100f,80f)
                .settings(0f,0f,1f,.3f,.2f,.3f,0f)
                .bounds(true,true,true,true).teleportationPortals(true);
        MatterMotionEngine.Body traveller=new MatterMotionEngine.Body("portal-traveller",-12f,40f,4f,4f);
        traveller.teleportable=true;
        portalWorld.addBody(traveller);
        portalWorld.stepFrame(1f/60f);
        check(portalWorld.teleportationPortalsEnabled()&&traveller.teleportable
                        &&traveller.x>=90f&&traveller.x<=100f,
                "teleportable body did not wrap: x="+traveller.x
                        +" portal="+portalWorld.teleportationPortalsEnabled()
                        +" type="+traveller.physicsType()+" enabled="+traveller.enabled
                        +" mode="+traveller.mode+" sleeping="+traveller.sleeping);
        MatterMotionEngine.Body solidTraveller=new MatterMotionEngine.Body("solid-traveller",-12f,20f,4f,4f);
        portalWorld.addBody(solidTraveller);
        portalWorld.stepFrame(1f/60f);
        check(solidTraveller.x>=4f,
                "body without teleportable enabled incorrectly passed through the wall");

        MatterMotionEngine.World grenadeWorld=new MatterMotionEngine.World(300f,200f)
                .settings(0f,0f,1f,.3f,.2f,.3f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body grenade=new MatterMotionEngine.Body("grenade",50f,100f,6f,6f);
        grenade.grenadeEnabled=true;grenade.grenadeFuseSeconds=0f;grenade.grenadeRadius=180f;
        grenade.grenadeIntensity=800f;grenade.grenadeRays=32;
        MatterMotionEngine.Body blastWall=new MatterMotionEngine.Body("blast-wall",100f,100f,5f,40f);
        blastWall.mode=MatterMotionEngine.NEWTON_STATIC;
        MatterMotionEngine.Body hiddenTarget=new MatterMotionEngine.Body("hidden-target",150f,100f,10f,10f);
        grenadeWorld.addBody(grenade).addBody(blastWall).addBody(hiddenTarget);
        grenadeWorld.stepFrame(1f/60f);
        check(Math.abs(hiddenTarget.vx)<.001f&&Math.abs(hiddenTarget.vy)<.001f,
                "grenade raycast applied blast through an opaque body");

        MatterMotionEngine.World openBlastWorld=new MatterMotionEngine.World(300f,200f)
                .settings(0f,0f,1f,.3f,.2f,.3f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body openGrenade=new MatterMotionEngine.Body("open-grenade",50f,100f,6f,6f);
        openGrenade.grenadeEnabled=true;openGrenade.grenadeFuseSeconds=0f;openGrenade.grenadeRadius=180f;
        openGrenade.grenadeIntensity=800f;openGrenade.grenadeRays=32;
        MatterMotionEngine.Body exposedTarget=new MatterMotionEngine.Body("exposed-target",150f,100f,10f,10f);
        openBlastWorld.addBody(openGrenade).addBody(exposedTarget);
        openBlastWorld.stepFrame(1f/60f);
        check(exposedTarget.vx>0f,"unblocked grenade ray did not apply an outward impulse");

        MatterMotionEngine.World waterWorld=new MatterMotionEngine.World(240f,200f)
                .settings(0f,300f,1f,.3f,.2f,.3f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body water=new MatterMotionEngine.Body("water",120f,110f,70f,30f);
        water.mode=MatterMotionEngine.NEWTON_STATIC;water.waterlike=true;water.waterDensity=5f;
        MatterMotionEngine.Body floatingBody=new MatterMotionEngine.Body("floating-body",120f,45f,10f,10f);
        floatingBody.mass=.05f;floatingBody.vy=100f;
        waterWorld.addBody(water).addBody(floatingBody);
        for(int i=0;i<60;i++)waterWorld.stepFrame(1f/60f);
        check(floatingBody.y<95f,"high-density waterlike body failed to support a lighter body");

        MatterMotionEngine.World lowDensityWaterWorld=new MatterMotionEngine.World(240f,200f)
                .settings(0f,300f,1f,.3f,.2f,.3f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body thinWater=new MatterMotionEngine.Body("thin-water",120f,110f,70f,30f);
        thinWater.mode=MatterMotionEngine.NEWTON_STATIC;thinWater.waterlike=true;thinWater.waterDensity=.1f;
        MatterMotionEngine.Body sinkingBody=new MatterMotionEngine.Body("sinking-body",120f,45f,10f,10f);
        sinkingBody.mass=2f;sinkingBody.vy=100f;
        lowDensityWaterWorld.addBody(thinWater).addBody(sinkingBody);
        for(int i=0;i<60;i++)lowDensityWaterWorld.stepFrame(1f/60f);
        check(sinkingBody.y>95f,"low-density water prevented a dense body from passing through");

        MatterMotionEngine.World pistonWorld=new MatterMotionEngine.World(400f,240f)
                .settings(0f,0f,1f,.3f,.2f,.3f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body pistonA=new MatterMotionEngine.Body("piston-a",100f,100f,10f,10f);
        MatterMotionEngine.Body pistonB=new MatterMotionEngine.Body("piston-b",160f,100f,10f,10f);
        pistonB.vy=120f;pistonB.vx=40f;
        MatterMotionEngine.Constraint piston=MatterMotionEngine.Constraint.between(
                "piston-joint",pistonA,pistonB,MatterMotionEngine.ConstraintType.PISTON);
        pistonWorld.addBody(pistonA).addBody(pistonB).addConstraint(piston);
        for(int i=0;i<90;i++)pistonWorld.stepFrame(1f/60f);
        check(Math.abs(pistonB.y-pistonA.y)<5f,"piston joint failed to constrain perpendicular movement");

        MatterMotionEngine.World pivotWorld=new MatterMotionEngine.World(320f,220f)
                .settings(0f,0f,1f,.3f,.2f,.3f,0f).sleepThreshold(0f);
        MatterMotionEngine.Body pivotA=new MatterMotionEngine.Body("pivot-a",100f,100f,12f,12f);
        MatterMotionEngine.Body pivotB=new MatterMotionEngine.Body("pivot-b",150f,100f,12f,12f);
        MatterMotionEngine.Constraint pivotJoint=MatterMotionEngine.Constraint.between(
                "pivot",pivotA,pivotB,MatterMotionEngine.ConstraintType.PIVOT);
        pivotWorld.addBody(pivotA).addBody(pivotB).addConstraint(pivotJoint);
        for(int i=0;i<60;i++)pivotWorld.stepFrame(1f/60f);
        float pivotAx=pivotA.x+pivotJoint.ax*(float)Math.cos(pivotA.angle)-pivotJoint.ay*(float)Math.sin(pivotA.angle);
        float pivotAy=pivotA.y+pivotJoint.ax*(float)Math.sin(pivotA.angle)+pivotJoint.ay*(float)Math.cos(pivotA.angle);
        float pivotBx=pivotB.x+pivotJoint.bx*(float)Math.cos(pivotB.angle)-pivotJoint.by*(float)Math.sin(pivotB.angle);
        float pivotBy=pivotB.y+pivotJoint.bx*(float)Math.sin(pivotB.angle)+pivotJoint.by*(float)Math.cos(pivotB.angle);
        check(Math.hypot(pivotAx-pivotBx,pivotAy-pivotBy)<2f,
                "pivot anchors did not remain coincident");

        System.out.println("MatterMotionEngineSelfTest: PASS (Newton bodies, arbitrary polygon SAT, transparent-hole and opaque-silhouette collision, body types, joints, portals, contacts, forces, sensors and bounds)");
    }


}
