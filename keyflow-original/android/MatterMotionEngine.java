package com.ryn.keyflaw.plugins;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Self-contained deterministic 2D motion core for Matter Motion.
 * It does not call Keyflaw's compositor, playback engine, or transform store.
 * The host bridge is only used to read source-layer metadata and write a bake.
 */
public final class MatterMotionEngine {
    private static final float MAX_STEP = 1f / 120f;
    private static final float EPSILON = 1e-5f;

    private MatterMotionEngine() {}

    /**
     * Keyflaw stores layer POSITION_X/POSITION_Y around the composition origin
     * (0,0 is the composition centre). The Matter Motion viewport uses top-left
     * pixel coordinates, so convert the host value before creating physics bodies.
     */
    public static float centeredPositionToCompositionPixel(float centeredPosition, float compositionExtent) {
        if (!Float.isFinite(compositionExtent) || compositionExtent <= 0f)
            throw new IllegalArgumentException("Composition extent must be positive and finite");
        if (!Float.isFinite(centeredPosition)) centeredPosition = 0f;
        return compositionExtent * 0.5f + centeredPosition;
    }

    /**
     * A layer that is not selected for dynamic simulation remains a solid static
     * collider. Explicit Inactive mode (4) is the only mode that removes it.
     */
    public static int effectiveLayerMode(boolean selectedForSimulation,int configuredMode) {
        int mode=Math.max(0,Math.min(4,configuredMode));
        if(mode==4)return 4;
        return selectedForSimulation?mode:1;
    }

    public static final int NEWTON_DYNAMIC = 0;
    public static final int NEWTON_STATIC = 1;
    public static final int NEWTON_KINEMATIC = 2;
    public static final int NEWTON_DORMANT = 3;
    public static final int NEWTON_AEMATIC = 4;
    public static final int NEWTON_DEAD = 5;
    public static final int NEWTON_TRIGGERMATIC = 6;
    public static final int NEWTON_INACTIVE = 7;

    public static final class Body {
        public final String id;
        public float x, y, vx, vy, angle, angularVelocity;
        public float halfWidth, halfHeight, mass = 1f;
        public float restitution = 1f, friction = 1f, staticFriction = 1f;
        public float airFriction = 0f, gravityScale = 1f;
        public float angularDamping = 0f;
        public float aematicTension = .65f, aematicDamping = .15f;
        public float aematicTargetX, aematicTargetY, aematicTargetAngle;
        public float magnetismIntensity, magnetismDistance;
        public float waterDensity = 1f, waterDrag = 1f, waterLift;
        public float grenadeFuseSeconds = 1f, grenadeRadius = 120f, grenadeIntensity = 800f;
        public int newtonType = -1, magnetismType, triggerLoopType, grenadeRays = 16;
        public String triggerSensorId = "";
        public boolean dormantAwake, dormantStaticBeforeCollision, triggerActive;
        public boolean hasAematicTarget, acceptsMagnetism = true, waterlike;
        public boolean grenadeEnabled, grenadeDetonated, teleportable, exportContacts;
        private float grenadeTimer;
        private float unitInertia;
        public float animatorTime, animatorAmplitude = 1f, animatorFrequency = 1f;
        public float sleepTime;
        public float[] polygon;
        public float[][] convexParts;
        private float[][] worldPartsCache;
        public int mode, group = 0, animatorMask, collisionCategory = 1, collisionMask = -1;
        public boolean enabled = true, sensor, sleeping, flipX, flipY, collided;
        public boolean fixedRotation;

        public Body(String id, float x, float y, float halfWidth, float halfHeight) {
            this.id = id == null ? "" : id;
            this.x = x;
            this.y = y;
            this.halfWidth = Math.max(.5f, halfWidth);
            this.halfHeight = Math.max(.5f, halfHeight);
            this.polygon = rectangle(this.halfWidth, this.halfHeight);
            this.convexParts = new float[][] { this.polygon };
            float area = Math.max(1f, this.halfWidth * this.halfHeight * 4f);
            this.mass = Math.max(.05f, area / 10000f);
            this.unitInertia = (this.halfWidth * this.halfWidth + this.halfHeight * this.halfHeight) / 3f;
        }

        public void setPolygon(float[] vertices, float[][] parts) {
            if (vertices == null || vertices.length < 6) return;
            polygon = vertices.clone();
            if (parts == null || parts.length == 0) {
                convexParts = new float[][] { polygon };
                unitInertia = polygonUnitInertia(polygon);
            } else {
                unitInertia = compoundPolygonUnitInertia(parts, polygon);
                convexParts = new float[parts.length][];
                for (int i = 0; i < parts.length; i++)
                    convexParts[i] = parts[i] == null ? null : parts[i].clone();
            }
            worldPartsCache = null;
        }

        public int physicsType() {
            if (newtonType >= NEWTON_DYNAMIC && newtonType <= NEWTON_TRIGGERMATIC) return newtonType;
            // Backward-compatible interpretation of the original five body modes.
            switch (mode) {
                case 1: return NEWTON_STATIC;
                case 3: return NEWTON_KINEMATIC;
                case 4: return NEWTON_INACTIVE;
                default: return NEWTON_DYNAMIC;
            }
        }

        public boolean isDead() { return physicsType() == NEWTON_DEAD; }
        public boolean isInactive() { return physicsType() == NEWTON_INACTIVE; }

        public boolean isKinematic() { return physicsType() == NEWTON_KINEMATIC; }

        public boolean isDormant() {
            int type = physicsType();
            return type == NEWTON_DORMANT || (type == NEWTON_TRIGGERMATIC && !triggerActive);
        }

        public boolean isDynamicActive() {
            int type = physicsType();
            if (type == NEWTON_DYNAMIC || type == NEWTON_AEMATIC) return true;
            if (type == NEWTON_DORMANT) return dormantAwake;
            if (type == NEWTON_TRIGGERMATIC) return triggerActive;
            return false;
        }

        float inverseMass() {
            int type = physicsType();
            if (!enabled || type == NEWTON_STATIC || type == NEWTON_KINEMATIC
                    || type == NEWTON_DEAD || type == NEWTON_INACTIVE) return 0f;
            if ((type == NEWTON_DORMANT || type == NEWTON_TRIGGERMATIC)
                    && dormantStaticBeforeCollision && !isDynamicActive()) return 0f;
            if (sleeping) return 0f;
            return 1f / Math.max(.001f, mass);
        }

        float inverseInertia() {
            if (fixedRotation) return 0f;
            float inv = inverseMass();
            if (inv == 0f) return 0f;
            float inertia = mass * Math.max(.001f, unitInertia);
            return 1f / Math.max(.001f, inertia);
        }

        void wake() { sleeping = false; sleepTime = 0f; }
    }

    public enum ConstraintType { DISTANCE, SPRING, ROPE, PIN, PIVOT, PISTON, WHEEL, WELD }

    /** Immutable joint definition. Anchors are local to each body's centre. */
    public static final class Constraint {
        public final String id, bodyA, bodyB;
        public final ConstraintType type;
        public final float ax, ay, bx, by, length, stiffness, damping, relativeAngle;
        public final float axisX, axisY, minTranslation, maxTranslation, motorSpeed, maxMotorForce, maxMotorTorque;
        public final float minAngle,maxAngle;
        public final boolean collideConnected, limitEnabled, motorEnabled,angleLimitEnabled;

        public Constraint(String id, String bodyA, String bodyB, ConstraintType type,
                          float ax, float ay, float bx, float by, float length,
                          float stiffness, float damping, float relativeAngle,
                          boolean collideConnected) {
            this(id,bodyA,bodyB,type,ax,ay,bx,by,length,stiffness,damping,relativeAngle,
                    collideConnected,1f,0f,false,0f,0f,false,0f,0f);
        }

        public Constraint(String id, String bodyA, String bodyB, ConstraintType type,
                          float ax, float ay, float bx, float by, float length,
                          float stiffness, float damping, float relativeAngle,
                          boolean collideConnected, float axisX, float axisY,
                          boolean limitEnabled, float minTranslation, float maxTranslation,
                          boolean motorEnabled, float motorSpeed, float maxMotorForce) {
            this(id,bodyA,bodyB,type,ax,ay,bx,by,length,stiffness,damping,relativeAngle,
                    collideConnected,axisX,axisY,limitEnabled,minTranslation,maxTranslation,
                    motorEnabled,motorSpeed,maxMotorForce,maxMotorForce,false,
                    -(float)Math.PI,(float)Math.PI);
        }

        public Constraint(String id, String bodyA, String bodyB, ConstraintType type,
                          float ax, float ay, float bx, float by, float length,
                          float stiffness, float damping, float relativeAngle,
                          boolean collideConnected, float axisX, float axisY,
                          boolean limitEnabled, float minTranslation, float maxTranslation,
                          boolean motorEnabled, float motorSpeed, float maxMotorForce, float maxMotorTorque) {
            this(id,bodyA,bodyB,type,ax,ay,bx,by,length,stiffness,damping,relativeAngle,
                    collideConnected,axisX,axisY,limitEnabled,minTranslation,maxTranslation,
                    motorEnabled,motorSpeed,maxMotorForce,maxMotorTorque,false,
                    -(float)Math.PI,(float)Math.PI);
        }

        public Constraint(String id, String bodyA, String bodyB, ConstraintType type,
                          float ax, float ay, float bx, float by, float length,
                          float stiffness, float damping, float relativeAngle,
                          boolean collideConnected, float axisX, float axisY,
                          boolean limitEnabled, float minTranslation, float maxTranslation,
                          boolean motorEnabled, float motorSpeed, float maxMotorForce, float maxMotorTorque,
                          boolean angleLimitEnabled,float minAngle,float maxAngle) {
            this.id = id == null ? "joint" : id;
            this.bodyA = bodyA == null ? "" : bodyA;
            this.bodyB = bodyB == null ? "" : bodyB;
            this.type = type == null ? ConstraintType.DISTANCE : type;
            this.ax = ax; this.ay = ay; this.bx = bx; this.by = by;
            this.length = Math.max(0f, length);
            this.stiffness = clamp(stiffness, .01f, 1f);
            this.damping = clamp(damping, 0f, 1f);
            this.relativeAngle = relativeAngle;
            this.collideConnected = collideConnected;
            float axisLength=(float)Math.sqrt(axisX*axisX+axisY*axisY);
            this.axisX=axisLength<EPSILON?1f:axisX/axisLength;
            this.axisY=axisLength<EPSILON?0f:axisY/axisLength;
            this.limitEnabled=limitEnabled;
            this.minTranslation=Math.min(minTranslation,maxTranslation);
            this.maxTranslation=Math.max(minTranslation,maxTranslation);
            this.motorEnabled=motorEnabled;
            this.motorSpeed=motorSpeed;
            this.maxMotorForce=Math.max(0f,maxMotorForce);
            this.maxMotorTorque=Math.max(0f,maxMotorTorque);
            this.angleLimitEnabled=angleLimitEnabled;
            this.minAngle=Math.min(minAngle,maxAngle);
            this.maxAngle=Math.max(minAngle,maxAngle);
        }

        public static Constraint between(String id, Body a, Body b, ConstraintType type) {
            float dx = b.x - a.x, dy = b.y - a.y;
            float distance = (float)Math.sqrt(dx * dx + dy * dy);
            float ax=0f,ay=0f,bx=0f,by=0f;
            float axisX=distance<EPSILON?1f:dx/distance;
            float axisY=distance<EPSILON?0f:dy/distance;
            if(type==ConstraintType.PIN||type==ConstraintType.PIVOT||type==ConstraintType.WHEEL){
                float mx=(a.x+b.x)*.5f,my=(a.y+b.y)*.5f;
                float[] localA=rotate(mx-a.x,my-a.y,-a.angle);
                float[] localB=rotate(mx-b.x,my-b.y,-b.angle);
                ax=localA[0];ay=localA[1];bx=localB[0];by=localB[1];
            }
            float restLength=type==ConstraintType.PIN||type==ConstraintType.PIVOT?0f:distance;
            return new Constraint(id,a.id,b.id,type,ax,ay,bx,by,restLength,
                    type==ConstraintType.SPRING||type==ConstraintType.WHEEL?.35f:.85f,
                    type==ConstraintType.SPRING||type==ConstraintType.WHEEL?.18f:.08f,
                    b.angle-a.angle,false,axisX,axisY,false,-Float.MAX_VALUE,Float.MAX_VALUE,
                    false,0f,0f);
        }
    }

    public enum SensorEventType { ENTER, STAY, EXIT }

    public static final class SensorEvent {
        public final SensorEventType type;
        public final String sensorId, bodyId;
        SensorEvent(SensorEventType type, String sensorId, String bodyId) {
            this.type = type; this.sensorId = sensorId; this.bodyId = bodyId;
        }
        @Override public String toString() { return type + ": " + sensorId + " → " + bodyId; }
    }

    public static final class SensorZone {
        public final String id;
        public final float x, y, width, height;
        public SensorZone(String id, float x, float y, float width, float height) {
            this.id = id == null ? "zone" : id;
            this.x = x; this.y = y;
            this.width = Math.max(1f, width); this.height = Math.max(1f, height);
        }
    }

    public static final class World {
        private final List<Body> bodies = new ArrayList<>();
        private final List<Constraint> constraints = new ArrayList<>();
        private final List<SensorZone> zones = new ArrayList<>();
        private final List<SensorEvent> sensorEvents = new ArrayList<>();
        private final Map<String, Body> byId = new HashMap<>();
        private final Set<String> previousZonePairs = new HashSet<>();
        private final Set<String> currentSensorPairs = new HashSet<>();
        private float width, height, gravityX, gravityY;
        private float timeScale = 1f, airFriction = .01f, restitution = .65f;
        private float friction = .30f, staticFriction = .50f;
        private float sleepThreshold = .8f, sleepSpeedThreshold = 5f, sleepAngularThreshold = .08f;
        private float boundaryRoughness = .0025f;
        private boolean wallLeft=true,wallTop=true,wallRight=true,wallBottom=true;
        private boolean teleportationPortals;
        private int solverIterations = 6, solverSubsteps = 2;
        private float timeDivider = 1f, collisionTolerance = 50f;

        public World(float width, float height) {
            this.width = Math.max(1f, width);
            this.height = Math.max(1f, height);
        }

        public World settings(float gravityX, float gravityY, float timeScale,
                              float restitution, float friction, float staticFriction,
                              float airFriction) {
            this.gravityX = gravityX;
            this.gravityY = gravityY;
            this.timeScale = clamp(timeScale, .05f, 3f);
            this.restitution = clamp(restitution, 0f, 1f);
            this.friction = clamp(friction, 0f, 1f);
            this.staticFriction = clamp(staticFriction, 0f, 1f);
            this.airFriction = clamp(airFriction, 0f, .25f);
            return this;
        }

        /** Number of constraint/contact passes per fixed simulation frame. */
        public World solverIterations(int iterations) {
            solverIterations=Math.max(1,Math.min(24,iterations));
            return this;
        }

        /**
         * Newton-style solver controls. Time divider remaps simulation time;
         * substeps improve stability without changing composition-frame cadence.
         */
        public World solverControls(int substeps,float divider,float tolerance) {
            solverSubsteps=Math.max(1,Math.min(16,substeps));
            timeDivider=clamp(divider,.1f,20f);
            collisionTolerance=clamp(tolerance,1f,100f);
            return this;
        }

        public int solverSubsteps(){return solverSubsteps;}
        public float timeDivider(){return timeDivider;}
        public float collisionTolerance(){return collisionTolerance;}

        /**
         * Models microscopic unevenness in a real composition floor. This only
         * nudges an otherwise unstable, centred point contact; it is deterministic
         * (derived from body ID), so preview and bake remain reproducible.
         */
        public World boundaryRoughness(float amount) {
            boundaryRoughness=clamp(amount,0f,.02f);
            return this;
        }

        /** Enable or disable the four solid composition edges independently. */
        public World bounds(boolean left,boolean top,boolean right,boolean bottom) {
            wallLeft=left;wallTop=top;wallRight=right;wallBottom=bottom;
            return this;
        }

        /** Enabled walls become looping portals for bodies marked teleportable. */
        public World teleportationPortals(boolean enabled) {
            teleportationPortals=enabled;
            return this;
        }

        public boolean teleportationPortalsEnabled(){return teleportationPortals;}

        /** Seconds a nearly motionless dynamic body must remain below the sleep speeds. Zero disables automatic sleep. */
        public World sleepThreshold(float seconds) {
            sleepThreshold = clamp(seconds, 0f, 10f);
            return this;
        }

        public World addBody(Body body) {
            if (body != null && body.id.length() > 0) {
                Body old = byId.put(body.id, body);
                if (old != null) bodies.remove(old);
                bodies.add(body);
            }
            return this;
        }
        public World addConstraint(Constraint constraint) {
            if (constraint != null) constraints.add(constraint);
            return this;
        }
        public World addSensorZone(SensorZone zone) {
            if (zone != null) zones.add(zone);
            return this;
        }
        public World seedSensorPairs(Set<String> pairs) {
            previousZonePairs.clear();
            if(pairs!=null){synchronized(pairs){previousZonePairs.addAll(pairs);}}
            return this;
        }
        public Set<String> activeSensorPairs() { return new HashSet<>(previousZonePairs); }
        public List<Body> bodies() { return Collections.unmodifiableList(bodies); }
        public List<SensorEvent> sensorEvents() { return Collections.unmodifiableList(sensorEvents); }

        /**
         * Advance one composition frame. Every frame is subdivided to <= 1/120 s;
         * preview, seek and bake use this same entry point and therefore the same steps.
         */
        public void stepFrame(float frameSeconds) {
            if (!(frameSeconds > 0f) || Float.isNaN(frameSeconds) || Float.isInfinite(frameSeconds)) return;
            sensorEvents.clear();
            currentSensorPairs.clear();
            for (Body body : bodies) body.collided = false;
            float total = frameSeconds * timeScale / timeDivider;
            int baseSteps = Math.max(1, (int)Math.ceil(total / MAX_STEP));
            int steps = Math.max(1, Math.min(256, baseSteps * solverSubsteps));
            float dt = total / steps;
            for (int i = 0; i < steps; i++) stepFixed(dt);
            updateZones();
        }

        private void stepFixed(float dt) {
            float damping = (float)Math.pow(Math.max(.001f, 1f - airFriction), dt * 60f);
            for (Body b : bodies) {
                if (!b.enabled || b.isInactive()) continue;
                int bodyType=b.physicsType();
                boolean dormant=b.isDormant()&&!b.isDynamicActive();
                boolean dynamic=b.isDynamicActive()&&!b.sleeping;
                boolean kinematic=b.isKinematic();
                boolean passiveDeadMotion=b.isDead();
                if (!dynamic && !kinematic && !passiveDeadMotion) continue;
                b.animatorTime += dt;
                if (dynamic) {
                    float amp = b.animatorAmplitude;
                    float freq = Math.max(.05f, b.animatorFrequency);
                    float strength = (float)Math.sqrt(gravityX * gravityX + gravityY * gravityY);
                    if ((b.animatorMask & 1) != 0)
                        b.vy += (float)Math.sin(b.animatorTime * 2.4f * freq) * gravityY * .20f * amp * dt;
                    if ((b.animatorMask & 2) != 0)
                        b.vx += (float)Math.sin(b.animatorTime * 7.5f * freq) * strength * .08f * amp * dt;
                    if ((b.animatorMask & 4) != 0) {
                        float phase = b.animatorTime * 1.6f * freq;
                        b.vx += (float)Math.cos(phase) * strength * .12f * amp * dt;
                        b.vy += (float)Math.sin(phase) * strength * .12f * amp * dt;
                    }
                    if(!dormant) {
                        b.vx += gravityX * b.gravityScale * dt;
                        b.vy += gravityY * b.gravityScale * dt;
                    }
                    if((bodyType==NEWTON_AEMATIC
                            ||(bodyType==NEWTON_TRIGGERMATIC&&b.triggerActive))&&b.hasAematicTarget) {
                        float spring=Math.max(.01f,b.aematicTension)*18f;
                        float dampingFactor=Math.max(0f,b.aematicDamping)*8f;
                        b.vx+=(b.aematicTargetX-b.x)*spring*dt-b.vx*dampingFactor*dt;
                        b.vy+=(b.aematicTargetY-b.y)*spring*dt-b.vy*dampingFactor*dt;
                        if(!b.fixedRotation) {
                            float angleError=wrapAngle(b.aematicTargetAngle-b.angle);
                            b.angularVelocity+=angleError*spring*.35f*dt-b.angularVelocity*dampingFactor*dt;
                        }
                    }
                }
                b.x += b.vx * dt;
                b.y += b.vy * dt;
                if (!b.fixedRotation) b.angle += b.angularVelocity * dt;
                float bodyDamping = damping * (float)Math.pow(Math.max(.001f, 1f - b.airFriction), dt * 60f);
                float angularDamp=(float)Math.pow(Math.max(.001f,1f-clamp(b.angularDamping,0f,.99f)),dt*60f);
                if (dynamic) { b.vx *= bodyDamping; b.vy *= bodyDamping; b.angularVelocity *= bodyDamping*angularDamp; }
            }

            applyMagnetism(dt);
            applyWaterlikeForces(dt);
            updateGrenades(dt);
            for (int iteration = 0; iteration < solverIterations; iteration++) {
                solveConstraints(dt);
                solveContacts(dt);
            }
            solveBounds();
            updateSleeping(dt);
        }

        private void updateSleeping(float dt) {
            if (sleepThreshold <= 0f) return;
            float speedLimit2 = sleepSpeedThreshold * sleepSpeedThreshold;
            for (Body body : bodies) {
                if (!body.enabled || !body.isDynamicActive() || body.physicsType()==NEWTON_AEMATIC) continue;
                if (body.sleeping) continue;
                float speed2 = body.vx * body.vx + body.vy * body.vy;
                if (speed2 <= speedLimit2 && Math.abs(body.angularVelocity) <= sleepAngularThreshold) {
                    body.sleepTime += dt;
                    if (body.sleepTime >= sleepThreshold) {
                        body.sleeping = true;
                        body.vx = 0f; body.vy = 0f; body.angularVelocity = 0f;
                    }
                } else {
                    body.sleepTime = 0f;
                }
            }
        }

        private void applyMagnetism(float dt) {
            for(Body magnet:bodies) {
                if(!magnet.enabled||magnet.magnetismType==0||magnet.magnetismIntensity<=0f||magnet.magnetismDistance<=0f)continue;
                for(Body target:bodies) {
                    if(target==magnet||!target.enabled||!target.acceptsMagnetism||target.isDead())continue;
                    float dx=target.x-magnet.x,dy=target.y-magnet.y;
                    float d2=dx*dx+dy*dy;
                    float range=magnet.magnetismDistance;
                    if(d2<EPSILON||d2>=range*range)continue;
                    float distance=(float)Math.sqrt(d2);
                    float falloff=1f-distance/range;
                    float magnitude=magnet.magnetismIntensity*falloff*falloff;
                    float direction=magnet.magnetismType==2?-1f:1f;
                    float nx=dx/distance,ny=dy/distance;
                    float invTarget=target.inverseMass(),invMagnet=magnet.inverseMass();
                    if(invTarget>0f){target.vx+=direction*nx*magnitude*dt;target.vy+=direction*ny*magnitude*dt;target.wake();}
                    if(invMagnet>0f){magnet.vx-=direction*nx*magnitude*dt;magnet.vy-=direction*ny*magnitude*dt;magnet.wake();}
                }
            }
        }

        private void applyWaterlikeForces(float dt) {
            for(Body water:bodies) {
                if(!water.enabled||!water.waterlike)continue;
                float[] waterExt=rotatedExtents(water);
                float waterDensity=clamp(water.waterDensity,0f,5f);
                for(Body body:bodies) {
                    if(body==water||!body.enabled||!body.isDynamicActive()||body.inverseMass()<=0f||body.sensor||body.isDead())continue;
                    float[] ext=rotatedExtents(body);
                    float overlapX=Math.min(water.x+waterExt[0],body.x+ext[0])-Math.max(water.x-waterExt[0],body.x-ext[0]);
                    float overlapY=Math.min(water.y+waterExt[1],body.y+ext[1])-Math.max(water.y-waterExt[1],body.y-ext[1]);
                    if(overlapX<=0f||overlapY<=0f)continue;
                    float fraction=clamp((overlapX*overlapY)/(Math.max(1f,ext[0]*ext[1]*4f)),0f,1f);
                    float bodyArea=Math.max(1f,body.halfWidth*body.halfHeight*4f);
                    float bodyDensity=Math.max(.01f,body.mass/Math.max(.0001f,bodyArea/10000f));
                    float densityRatio=clamp(waterDensity/bodyDensity,0f,5f);
                    float buoyancy=densityRatio*fraction;
                    body.vx-=gravityX*body.gravityScale*buoyancy*dt;
                    body.vy-=gravityY*body.gravityScale*buoyancy*dt;
                    float drag=clamp(water.waterDrag,0f,10f)*fraction*dt;
                    body.vx*=Math.max(0f,1f-drag);body.vy*=Math.max(0f,1f-drag);
                    float lift=clamp(water.waterLift,0f,10f)*fraction*dt;
                    float oldVx=body.vx,oldVy=body.vy;
                    body.vx-=oldVy*lift;
                    body.vy+=oldVx*lift;

                    // A denser waterlike body has a buoyant surface. Lighter bodies
                    // can pass through lower-density water, as in Newton's guide.
                    float surfaceY=water.y-waterExt[1]-ext[1];
                    if(waterDensity>bodyDensity&&body.vy>0f&&body.y>surfaceY&&body.y<water.y+waterExt[1]) {
                        body.y=surfaceY;
                        float surfaceBounce=clamp((densityRatio-1f)*.30f,.05f,.9f);
                        body.vy=-Math.abs(body.vy)*surfaceBounce;
                        body.wake();
                    }
                }
            }
        }

        private boolean grenadeRayBlocked(Body grenade,Body target,float dirX,float dirY,float targetDistance) {
            for(Body obstacle:bodies) {
                if(obstacle==grenade||obstacle==target||!obstacle.enabled||obstacle.sensor
                        ||obstacle.waterlike||obstacle.isDead()||obstacle.isInactive())continue;
                float[] ext=rotatedExtents(obstacle);
                float dx=obstacle.x-grenade.x,dy=obstacle.y-grenade.y;
                float along=dx*dirX+dy*dirY;
                float perpendicular=Math.abs(dx*dirY-dy*dirX);
                float alongExtent=ext[0]*Math.abs(dirX)+ext[1]*Math.abs(dirY);
                float perpendicularExtent=ext[0]*Math.abs(dirY)+ext[1]*Math.abs(dirX);
                if(along+alongExtent>0f&&along-alongExtent<targetDistance
                        &&perpendicular<=perpendicularExtent)return true;
            }
            return false;
        }

        private void updateGrenades(float dt) {
            for(Body grenade:bodies) {
                if(!grenade.enabled||!grenade.grenadeEnabled||grenade.grenadeDetonated)continue;
                grenade.grenadeTimer+=dt;
                if(grenade.grenadeTimer<Math.max(0f,grenade.grenadeFuseSeconds))continue;
                grenade.grenadeDetonated=true;
                int rays=Math.max(1,Math.min(64,grenade.grenadeRays));
                float rayStep=(float)(Math.PI*2d/rays);
                for(Body target:bodies) {
                    if(target==grenade||!target.enabled||target.inverseMass()<=0f||target.isDead()||target.isInactive())continue;
                    float dx=target.x-grenade.x,dy=target.y-grenade.y;
                    float[] targetExt=rotatedExtents(target);
                    float distance=(float)Math.sqrt(dx*dx+dy*dy);
                    if(distance>=grenade.grenadeRadius||distance<EPSILON)continue;
                    float angle=(float)Math.atan2(dy,dx);
                    // Newton's ray count controls the angular resolution used to
                    // determine whether an obstacle hides a body from the blast.
                    angle=(float)Math.floor(angle/rayStep+.5f)*rayStep;
                    float dirX=(float)Math.cos(angle),dirY=(float)Math.sin(angle);
                    float along=dx*dirX+dy*dirY;
                    float perpendicular=Math.abs(dx*dirY-dy*dirX);
                    float targetRayHalfWidth=targetExt[0]*Math.abs(dirY)+targetExt[1]*Math.abs(dirX);
                    if(along<=0f||along>grenade.grenadeRadius||perpendicular>targetRayHalfWidth)continue;
                    if(grenadeRayBlocked(grenade,target,dirX,dirY,along))continue;
                    float falloff=1f-along/Math.max(1f,grenade.grenadeRadius);
                    float impulse=grenade.grenadeIntensity*falloff/Math.max(.05f,target.mass);
                    target.vx+=dirX*impulse;
                    target.vy+=dirY*impulse;
                    target.wake();
                }
            }
        }

        private void solveConstraints(float dt) {
            for (Constraint c : constraints) {
                Body a = byId.get(c.bodyA), b = byId.get(c.bodyB);
                if (a == null || b == null || !a.enabled || !b.enabled || a.mode == 4 || b.mode == 4) continue;
                float ca=(float)Math.cos(a.angle),sa=(float)Math.sin(a.angle);
                float cb=(float)Math.cos(b.angle),sb=(float)Math.sin(b.angle);
                float rax=c.ax*ca-c.ay*sa,ray=c.ax*sa+c.ay*ca;
                float rbx=c.bx*cb-c.by*sb,rby=c.bx*sb+c.by*cb;
                float ax = a.x + rax, ay = a.y + ray;
                float bx = b.x + rbx, by = b.y + rby;
                float dx = bx - ax, dy = by - ay;
                float distance = (float)Math.sqrt(dx * dx + dy * dy);
                if (distance < EPSILON) distance = EPSILON;
                float nx = dx / distance, ny = dy / distance;
                if(c.type==ConstraintType.PISTON||c.type==ConstraintType.WHEEL){
                    nx=-c.axisY;ny=c.axisX;
                }
                float error;
                if (c.type == ConstraintType.PIN || c.type == ConstraintType.PIVOT) error = distance;
                else if(c.type==ConstraintType.PISTON||c.type==ConstraintType.WHEEL) {
                    float perpendicularX=-c.axisY,perpendicularY=c.axisX;
                    float perpendicular=(bx-ax)*perpendicularX+(by-ay)*perpendicularY;
                    error=perpendicular;
                    float along=(bx-ax)*c.axisX+(by-ay)*c.axisY;
                    if(c.limitEnabled) {
                        float limited=clamp(along,c.minTranslation,c.maxTranslation);
                        if(Math.abs(along-limited)>EPSILON) {
                            float invSum=a.inverseMass()+b.inverseMass();
                            float correctionAlong=(along-limited)*c.stiffness/Math.max(EPSILON,invSum);
                            if(a.inverseMass()>0f){a.x+=c.axisX*correctionAlong*a.inverseMass();a.y+=c.axisY*correctionAlong*a.inverseMass();}
                            if(b.inverseMass()>0f){b.x-=c.axisX*correctionAlong*b.inverseMass();b.y-=c.axisY*correctionAlong*b.inverseMass();}
                        }
                    }
                } else if (c.type == ConstraintType.ROPE) { if (distance <= c.length) continue; error = distance - c.length; }
                else error = distance - c.length;
                float invA = a.inverseMass(), invB = b.inverseMass(), total = invA + invB;
                if (total <= 0f) continue;
                float correction = error * c.stiffness / total;
                if (invA > 0f) { a.x += nx * correction * invA; a.y += ny * correction * invA; }
                if (invB > 0f) { b.x -= nx * correction * invB; b.y -= ny * correction * invB; }
                if (c.type == ConstraintType.WELD || c.type == ConstraintType.PISTON) {
                    float angleError = wrapAngle((b.angle - a.angle) - c.relativeAngle) * c.stiffness;
                    float ia = a.inverseInertia(), ib = b.inverseInertia(), it = ia + ib;
                    if (it > 0f) {
                        if (ia > 0f) a.angle += angleError * ia / it;
                        if (ib > 0f) b.angle -= angleError * ib / it;
                    }
                } else if(c.angleLimitEnabled
                        &&(c.type==ConstraintType.PIVOT||c.type==ConstraintType.WHEEL)) {
                    float relativeAngle=wrapAngle((b.angle-a.angle)-c.relativeAngle);
                    float limitedAngle=clamp(relativeAngle,c.minAngle,c.maxAngle);
                    float angleError=(relativeAngle-limitedAngle)*c.stiffness;
                    float ia=a.inverseInertia(),ib=b.inverseInertia(),it=ia+ib;
                    if(it>EPSILON&&Math.abs(angleError)>EPSILON){
                        if(ia>0f)a.angle+=angleError*ia/it;
                        if(ib>0f)b.angle-=angleError*ib/it;
                    }
                }
                float relative = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny;
                float dampImpulse = relative * c.damping / total;
                if (invA > 0f) { a.vx += nx * dampImpulse * invA; a.vy += ny * dampImpulse * invA; }
                if (invB > 0f) { b.vx -= nx * dampImpulse * invB; b.vy -= ny * dampImpulse * invB; }
                if(c.motorEnabled&&(c.type==ConstraintType.PISTON||c.type==ConstraintType.WHEEL)) {
                    float motorError=c.motorSpeed-((b.vx-a.vx)*c.axisX+(b.vy-a.vy)*c.axisY);
                    float force=clamp(motorError,-c.maxMotorForce*dt,c.maxMotorForce*dt);
                    if(invA>0f){a.vx-=c.axisX*force*invA;a.vy-=c.axisY*force*invA;}
                    if(invB>0f){b.vx+=c.axisX*force*invB;b.vy+=c.axisY*force*invB;}
                }
                if(c.motorEnabled&&(c.type==ConstraintType.PIVOT||c.type==ConstraintType.WHEEL)&&c.maxMotorTorque>0f) {
                    float angularError=c.motorSpeed-(b.angularVelocity-a.angularVelocity);
                    float torque=clamp(angularError,-c.maxMotorTorque*dt,c.maxMotorTorque*dt);
                    float ia=a.inverseInertia(),ib=b.inverseInertia(),it=ia+ib;
                    if(it>EPSILON){if(ia>0f)a.angularVelocity-=torque*ia/it;if(ib>0f)b.angularVelocity+=torque*ib/it;}
                }
            }
        }

        private void solveContacts(float dt) {
            for (int i = 0; i < bodies.size(); i++) {
                Body a = bodies.get(i);
                if (!a.enabled || a.isDead() || a.isInactive()) continue;
                for (int j = i + 1; j < bodies.size(); j++) {
                    Body b = bodies.get(j);
                    if (!b.enabled || b.isDead() || b.isInactive() || !canCollide(a, b) || connectedWithoutCollision(a.id, b.id)) continue;
                    Contact contact = collide(a, b);
                    if (contact == null) continue;
                    a.collided = true; b.collided = true;
                    if (a.sensor || b.sensor || a.waterlike || b.waterlike) {
                        if(a.sensor||b.sensor) {
                            String sensorPair="body:" + (a.sensor ? a.id : b.id) + "\u0000" + (a.sensor ? b.id : a.id);
                            currentSensorPairs.add(sensorPair);
                            if(!previousZonePairs.contains(sensorPair)) {
                                if(a.sensor)activateTriggerTargets(a.id,b);
                                if(b.sensor)activateTriggerTargets(b.id,a);
                            }
                        }
                        // Waterlike bodies use buoyancy and surface response instead
                        // of ordinary solid-body collision impulses.
                        continue;
                    }
                    if(a.physicsType()==NEWTON_DORMANT){a.dormantAwake=true;a.wake();}
                    if(b.physicsType()==NEWTON_DORMANT){b.dormantAwake=true;b.wake();}
                    if (a.sleeping && !b.sleeping && (b.inverseMass() > 0f || Math.abs(b.vx)+Math.abs(b.vy) > .001f)) a.wake();
                    if (b.sleeping && !a.sleeping && (a.inverseMass() > 0f || Math.abs(a.vx)+Math.abs(a.vy) > .001f)) b.wake();
                    resolveContact(a, b, contact);
                }
            }
        }

        private void activateTriggerTargets(String sensorId,Body other) {
            if(other==null||other.physicsType()!=NEWTON_TRIGGERMATIC)return;
            if(other.triggerSensorId==null||other.triggerSensorId.isEmpty()||other.triggerSensorId.equals(sensorId)){
                other.triggerActive=true;
                other.dormantAwake=true;
                other.wake();
            }
        }

        private void canApplyPairForce(Body source,Body target) {
            // Placeholder kept private to make body-pair force predicates explicit.
        }

        private boolean canCollide(Body a, Body b) {
            if (a.group > 0 && b.group > 0 && a.group == b.group) return false;
            int ca = a.collisionCategory;
            int cb = b.collisionCategory;
            return (a.collisionMask & cb) != 0 && (b.collisionMask & ca) != 0;
        }

        private boolean connectedWithoutCollision(String a, String b) {
            for (Constraint c : constraints)
                if (!c.collideConnected && ((c.bodyA.equals(a) && c.bodyB.equals(b)) || (c.bodyA.equals(b) && c.bodyB.equals(a)))) return true;
            return false;
        }

        private void resolveContact(Body a, Body b, Contact c) {
            float invA = a.inverseMass(), invB = b.inverseMass(), total = invA + invB;
            if (total <= 0f) return;
            float slop=.05f-collisionTolerance*.0006f;
            float correctionFactor=clamp(.48f+collisionTolerance*.0048f,.5f,.96f);
            float correction = Math.max(0f, c.depth - slop) * correctionFactor / total;
            if (invA > 0f) { a.x -= c.nx * correction * invA; a.y -= c.ny * correction * invA; }
            if (invB > 0f) { b.x += c.nx * correction * invB; b.y += c.ny * correction * invB; }

            // Evaluate both manifold points from the same pre-impulse velocity state.
            // Splitting the normal/friction impulses prevents a flat face impact from
            // receiving the entire response at one point and gaining false spin.
            int count=Math.max(1,c.pointCount);
            float[] px={c.px,c.px2},py={c.py,c.py2};
            float[] normalImpulses=new float[2],tangentImpulses=new float[2];
            float[] rxA=new float[2],ryA=new float[2],rxB=new float[2],ryB=new float[2];
            float e = clamp(restitution * (float)Math.sqrt(Math.max(0f, a.restitution * b.restitution)), 0f, 1f);
            float sf = (float)Math.sqrt(Math.max(0f, staticFriction * a.staticFriction * b.staticFriction));
            float df = (float)Math.sqrt(Math.max(0f, friction * a.friction * b.friction));
            for(int i=0;i<count;i++) {
                rxA[i]=px[i]-a.x;ryA[i]=py[i]-a.y;
                rxB[i]=px[i]-b.x;ryB[i]=py[i]-b.y;
                float vax=a.vx-a.angularVelocity*ryA[i],vay=a.vy+a.angularVelocity*rxA[i];
                float vbx=b.vx-b.angularVelocity*ryB[i],vby=b.vy+b.angularVelocity*rxB[i];
                float rvx=vbx-vax,rvy=vby-vay;
                float vn=rvx*c.nx+rvy*c.ny;
                if(vn>=0f)continue;
                float ran=cross(rxA[i],ryA[i],c.nx,c.ny),rbn=cross(rxB[i],ryB[i],c.nx,c.ny);
                float denominator=total+ran*ran*a.inverseInertia()+rbn*rbn*b.inverseInertia();
                if(denominator<=EPSILON)continue;
                float impulse=-(1f+e)*vn/denominator/count;
                normalImpulses[i]=impulse;
                float tx=rvx-vn*c.nx,ty=rvy-vn*c.ny;
                float tl=(float)Math.sqrt(tx*tx+ty*ty);
                if(tl<EPSILON){tx=-c.ny;ty=c.nx;}else{tx/=tl;ty/=tl;}
                float rat=cross(rxA[i],ryA[i],tx,ty),rbt=cross(rxB[i],ryB[i],tx,ty);
                float td=total+rat*rat*a.inverseInertia()+rbt*rbt*b.inverseInertia();
                if(td<=EPSILON)continue;
                float jt=-(rvx*tx+rvy*ty)/td/count;
                float maxStatic=impulse*sf;
                if(Math.abs(jt)>maxStatic)jt=clamp(jt,-impulse*df,impulse*df);
                float supportLimitA=Math.max(1.5f,Math.min(a.halfWidth,a.halfHeight)*.06f);
                float supportLimitB=Math.max(1.5f,Math.min(b.halfWidth,b.halfHeight)*.06f);
                boolean pointContact=c.supportSpanA<=supportLimitA||c.supportSpanB<=supportLimitB;
                boolean nearRest=Math.abs(rvx*tx+rvy*ty)<2f
                        &&Math.abs(a.angularVelocity)<.08f&&Math.abs(b.angularVelocity)<.08f;
                if(count==1&&boundaryRoughness>0f&&pointContact&&nearRest) {
                    String pair=a.id.compareTo(b.id)<=0?a.id+"|"+b.id:b.id+"|"+a.id;
                    int direction=(pair.hashCode()&1)==0?1:-1;
                    jt+=impulse*boundaryRoughness*direction;
                }
                tangentImpulses[i]=jt;
            }
            for(int i=0;i<count;i++) {
                float jn=normalImpulses[i],jt=tangentImpulses[i];
                if(jn<=0f&&jt==0f)continue;
                float tx=-c.ny,ty=c.nx;
                applyImpulse(a,-c.nx*jn-tx*jt,-c.ny*jn-ty*jt,rxA[i],ryA[i]);
                applyImpulse(b,c.nx*jn+tx*jt,c.ny*jn+ty*jt,rxB[i],ryB[i]);
            }
        }

        private void applyImpulse(Body body, float ix, float iy, float rx, float ry) {
            float inv = body.inverseMass();
            if (inv <= 0f) return;
            body.vx += ix * inv; body.vy += iy * inv;
            if (!body.fixedRotation) body.angularVelocity += cross(rx, ry, ix, iy) * body.inverseInertia();
        }

        private void solveBounds() {
            for (Body b : bodies) {
                if (!b.enabled || b.physicsType()==NEWTON_STATIC || b.physicsType()==NEWTON_KINEMATIC
                        || b.isDead() || b.isInactive() || b.sleeping) continue;
                if(teleportationPortals&&b.teleportable) {
                    float[] ext=rotatedExtents(b);
                    boolean crossed=false;
                    // Reappear fully inside the opposite edge. Placing the centre
                    // beyond the wall lets the ordinary solid-wall solver push it
                    // back in on the following substep.
                    if(wallLeft&&b.x+ext[0]<0f){b.x=width-ext[0];crossed=true;}
                    else if(wallRight&&b.x-ext[0]>width){b.x=ext[0];crossed=true;}
                    if(wallTop&&b.y+ext[1]<0f){b.y=height-ext[1];crossed=true;}
                    else if(wallBottom&&b.y-ext[1]>height){b.y=ext[1];crossed=true;}
                    if(crossed){b.wake();b.worldPartsCache=null;continue;}
                }
                float[][] parts = worldParts(b);
                if(wallLeft)solveBoundary(b, parts,  1f,  0f, 0f);
                if(wallRight)solveBoundary(b, parts, -1f,  0f, width);
                if(wallTop)solveBoundary(b, parts,  0f,  1f, 0f);
                if(wallBottom)solveBoundary(b, parts,  0f, -1f, height);
            }
        }

        /**
         * A composition edge behaves like a static rigid wall. Resolve at the
         * polygon support feature so an off-centre hit transfers angular momentum.
         */
        private void solveBoundary(Body body, float[][] parts,
                                   float inwardX, float inwardY, float boundaryProjection) {
            float outwardX = -inwardX, outwardY = -inwardY;
            float extreme = Float.NEGATIVE_INFINITY;
            for (float[] part : parts)
                for (int i = 0; i < part.length; i += 2)
                    extreme = Math.max(extreme, part[i] * outwardX + part[i + 1] * outwardY);
            float penetration = extreme - boundaryProjection;
            if (penetration <= 0f) return;

            float supportX = 0f, supportY = 0f;
            float supportMinT=Float.POSITIVE_INFINITY,supportMaxT=Float.NEGATIVE_INFINITY;
            float tangentX=-inwardY,tangentY=inwardX;
            int supportCount = 0;
            for (float[] part : parts) {
                for (int i = 0; i < part.length; i += 2) {
                    float projection = part[i] * outwardX + part[i + 1] * outwardY;
                    if (Math.abs(projection - extreme) <= .05f) {
                        supportX += part[i]; supportY += part[i + 1]; supportCount++;
                        float tangentProjection=part[i]*tangentX+part[i+1]*tangentY;
                        supportMinT=Math.min(supportMinT,tangentProjection);
                        supportMaxT=Math.max(supportMaxT,tangentProjection);
                    }
                }
            }
            if (supportCount == 0) return;

            body.x += inwardX * penetration;
            body.y += inwardY * penetration;
            float px = supportX / supportCount + inwardX * penetration;
            float py = supportY / supportCount + inwardY * penetration;
            float rx = px - body.x, ry = py - body.y;

            float invMass = body.inverseMass();
            if (invMass <= 0f) return;
            float invInertia = body.inverseInertia();
            float contactVx = body.vx - body.angularVelocity * ry;
            float contactVy = body.vy + body.angularVelocity * rx;
            float vn = contactVx * inwardX + contactVy * inwardY;
            if (vn >= 0f) return;

            float rn = cross(rx, ry, inwardX, inwardY);
            float denominator = invMass + rn * rn * invInertia;
            if (denominator <= EPSILON) return;
            float e = clamp(restitution * body.restitution, 0f, 1f);
            if (Math.abs(vn) < 1f) e = 0f;
            float normalImpulse = -(1f + e) * vn / denominator;
            applyImpulse(body, inwardX * normalImpulse, inwardY * normalImpulse, rx, ry);

            contactVx = body.vx - body.angularVelocity * ry;
            contactVy = body.vy + body.angularVelocity * rx;
            float vt = contactVx * tangentX + contactVy * tangentY;
            float rt = cross(rx, ry, tangentX, tangentY);
            float tangentDenominator = invMass + rt * rt * invInertia;
            if (tangentDenominator <= EPSILON) return;
            float jt = -vt / tangentDenominator;
            float supportSpan=supportMaxT-supportMinT;
            boolean unstablePointBalance=supportSpan<=Math.max(1.5f,body.halfWidth*.04f)
                    &&Math.abs(rx)<=Math.max(1f,body.halfWidth*.025f)
                    &&Math.abs(body.angularVelocity)<.025f
                    &&Math.abs(body.vx)<4f;
            if(boundaryRoughness>0f&&unstablePointBalance) {
                int direction=(body.id.hashCode()&1)==0?1:-1;
                jt+=normalImpulse*boundaryRoughness*direction;
            }
            float staticMu = (float)Math.sqrt(Math.max(0f, staticFriction * body.staticFriction));
            float dynamicMu = (float)Math.sqrt(Math.max(0f, friction * body.friction));
            float staticLimit = normalImpulse * staticMu;
            if (Math.abs(jt) > staticLimit)
                jt = clamp(jt, -normalImpulse * dynamicMu, normalImpulse * dynamicMu);
            applyImpulse(body, tangentX * jt, tangentY * jt, rx, ry);
        }

        private void updateZones() {
            Set<String> now = new HashSet<>(currentSensorPairs);
            for (SensorZone zone : zones) {
                float l = zone.x - zone.width * .5f, r = zone.x + zone.width * .5f;
                float t = zone.y - zone.height * .5f, b = zone.y + zone.height * .5f;
                for (Body body : bodies) {
                    if (!body.enabled || body.isDead() || body.isInactive() || body.id.equals(zone.id)) continue;
                    float[] ext = rotatedExtents(body);
                    if (body.x + ext[0] < l || body.x - ext[0] > r || body.y + ext[1] < t || body.y - ext[1] > b) continue;
                    String pair = "zone:" + zone.id + "\u0000" + body.id;
                    now.add(pair);
                }
            }
            for (String pair : now) {
                int split = pair.indexOf('\u0000');
                if (split < 0) continue;
                String sensor = pair.substring(0, split);
                String sensorId = sensor.startsWith("body:") ? sensor.substring(5)
                        : sensor.startsWith("zone:") ? sensor.substring(5) : sensor;
                SensorEventType type = previousZonePairs.contains(pair) ? SensorEventType.STAY : SensorEventType.ENTER;
                String bodyId = pair.substring(split + 1);
                if (type == SensorEventType.ENTER) {
                    Body target = byId.get(bodyId);
                    if (target != null) {
                        // Preserve the original Matter Motion contract: any sensor-zone
                        // ENTER wakes a sleeping body, independently of Newton body type.
                        target.wake();
                        if(target.physicsType()==NEWTON_DORMANT)target.dormantAwake=true;
                        if(target.physicsType()==NEWTON_TRIGGERMATIC
                                &&(target.triggerSensorId==null||target.triggerSensorId.isEmpty()
                                ||target.triggerSensorId.equals(sensorId))) {
                            target.triggerActive=true;target.dormantAwake=true;target.wake();
                        }
                    }
                }
                sensorEvents.add(new SensorEvent(type, sensorId, bodyId));
            }
            for (String pair : previousZonePairs) if (!now.contains(pair)) {
                int split = pair.indexOf('\u0000');
                if (split < 0) continue;
                String sensor = pair.substring(0, split);
                String sensorId = sensor.startsWith("body:") ? sensor.substring(5)
                        : sensor.startsWith("zone:") ? sensor.substring(5) : sensor;
                sensorEvents.add(new SensorEvent(SensorEventType.EXIT, sensorId, pair.substring(split + 1)));
            }
            previousZonePairs.clear(); previousZonePairs.addAll(now);
        }

        private Contact collide(Body a, Body b) {
            float[][] pa = worldParts(a), pb = worldParts(b);
            Contact best = null;
            for (float[] va : pa) for (float[] vb : pb) {
                Contact c = sat(va, vb, a, b);
                if (c != null && (best == null || c.depth < best.depth)) best = c;
            }
            return best;
        }

        /**
         * Return the support feature in [centerX, centerY, span, minT, maxT, normal].
         * Keeping the tangent interval lets SAT build a two-point face manifold
         * instead of collapsing a flat face collision to one arbitrary vertex.
         */
        private float[] supportPoint(float[] vertices, float nx, float ny, boolean maximum) {
            float extreme = maximum ? Float.NEGATIVE_INFINITY : Float.POSITIVE_INFINITY;
            for (int i = 0; i < vertices.length; i += 2) {
                float projection = vertices[i] * nx + vertices[i + 1] * ny;
                extreme = maximum ? Math.max(extreme, projection) : Math.min(extreme, projection);
            }
            float sx = 0f, sy = 0f;
            float tangentX=-ny,tangentY=nx;
            float minT=Float.POSITIVE_INFINITY,maxT=Float.NEGATIVE_INFINITY;
            int count = 0;
            for (int i = 0; i < vertices.length; i += 2) {
                float projection = vertices[i] * nx + vertices[i + 1] * ny;
                if (Math.abs(projection - extreme) <= .05f) {
                    sx += vertices[i]; sy += vertices[i + 1]; count++;
                    float tangentProjection=vertices[i]*tangentX+vertices[i+1]*tangentY;
                    minT=Math.min(minT,tangentProjection);maxT=Math.max(maxT,tangentProjection);
                }
            }
            return count == 0 ? new float[] {0f, 0f, 0f, 0f, 0f, Float.POSITIVE_INFINITY}
                    : new float[] {sx / count, sy / count, Math.max(0f,maxT-minT), minT, maxT, extreme};
        }

        private Contact sat(float[] a, float[] b, Body ba, Body bb) {
            float[] result = {0f, 0f, Float.POSITIVE_INFINITY};
            if (!axes(a, a, b, result) || !axes(b, a, b, result) || !Float.isFinite(result[2])) return null;
            float dx = bb.x - ba.x, dy = bb.y - ba.y;
            if (dx * result[0] + dy * result[1] < 0f) { result[0] = -result[0]; result[1] = -result[1]; }
            float nx=result[0],ny=result[1],tx=-ny,ty=nx;
            float[] onA = supportPoint(a, nx, ny, true);
            float[] onB = supportPoint(b, nx, ny, false);
            if(!Float.isFinite(onA[5])||!Float.isFinite(onB[5]))return null;
            float minT=Math.max(onA[3],onB[3]);
            float maxT=Math.min(onA[4],onB[4]);
            float normalPlane=(onA[5]+onB[5])*.5f;
            if(maxT-minT>.01f) {
                float p1x=nx*normalPlane+tx*minT,p1y=ny*normalPlane+ty*minT;
                float p2x=nx*normalPlane+tx*maxT,p2y=ny*normalPlane+ty*maxT;
                return new Contact(nx,ny,result[2],p1x,p1y,p2x,p2y,2,onA[2],onB[2]);
            }
            float tangent=(minT+maxT)*.5f;
            if(!Float.isFinite(tangent))tangent=(onA[0]*tx+onA[1]*ty+onB[0]*tx+onB[1]*ty)*.25f;
            float px=nx*normalPlane+tx*tangent,py=ny*normalPlane+ty*tangent;
            return new Contact(nx,ny,result[2],px,py,px,py,1,onA[2],onB[2]);
        }

        private boolean axes(float[] source, float[] a, float[] b, float[] best) {
            for (int i = 0; i < source.length; i += 2) {
                int j = (i + 2) % source.length;
                float ex = source[j] - source[i], ey = source[j + 1] - source[i + 1];
                float length = (float)Math.sqrt(ex * ex + ey * ey);
                if (length < EPSILON) continue;
                float nx = -ey / length, ny = ex / length;
                float minA=Float.POSITIVE_INFINITY,maxA=Float.NEGATIVE_INFINITY;
                float minB=Float.POSITIVE_INFINITY,maxB=Float.NEGATIVE_INFINITY;
                for(int k=0;k<a.length;k+=2){float v=a[k]*nx+a[k+1]*ny;minA=Math.min(minA,v);maxA=Math.max(maxA,v);}
                for(int k=0;k<b.length;k+=2){float v=b[k]*nx+b[k+1]*ny;minB=Math.min(minB,v);maxB=Math.max(maxB,v);}
                float overlap = Math.min(maxA, maxB) - Math.max(minA, minB);
                if (overlap <= 0f) return false;
                if (overlap < best[2]) { best[0] = nx; best[1] = ny; best[2] = overlap; }
            }
            return true;
        }

        private float[][] worldParts(Body body) {
            float[][] local = body.convexParts;
            if (local == null || local.length == 0) local = new float[][] { rectangle(body.halfWidth, body.halfHeight) };
            float[][] result=body.worldPartsCache;
            if(result==null||result.length!=local.length)result=body.worldPartsCache=new float[local.length][];
            float c = (float)Math.cos(body.angle), s = (float)Math.sin(body.angle);
            float flipX=body.flipX?-1f:1f,flipY=body.flipY?-1f:1f;
            for (int i = 0; i < local.length; i++) {
                float[] src = local[i];
                if (src == null || src.length < 6) src=rectangle(body.halfWidth,body.halfHeight);
                float[] out=result[i];
                if(out==null||out.length!=src.length)out=result[i]=new float[src.length];
                for (int k = 0; k < src.length; k += 2) {
                    float x = src[k] * flipX;
                    float y = src[k + 1] * flipY;
                    out[k] = body.x + x * c - y * s;
                    out[k + 1] = body.y + x * s + y * c;
                }
            }
            return result;
        }

        private float[] rotatedExtents(Body body) {
            float c = (float)Math.abs(Math.cos(body.angle)), s = (float)Math.abs(Math.sin(body.angle));
            return new float[] { c * body.halfWidth + s * body.halfHeight, s * body.halfWidth + c * body.halfHeight };
        }
    }

    private static final class Contact {
        final float nx, ny, depth, px, py, px2, py2, supportSpanA, supportSpanB;
        final int pointCount;
        Contact(float nx,float ny,float depth,float px,float py,float px2,float py2,
                int pointCount,float supportSpanA,float supportSpanB) {
            this.nx=nx;this.ny=ny;this.depth=depth;this.px=px;this.py=py;
            this.px2=px2;this.py2=py2;this.pointCount=Math.max(1,Math.min(2,pointCount));
            this.supportSpanA=supportSpanA;this.supportSpanB=supportSpanB;
        }
    }


    /**
     * Combine disjoint convex pieces into one polar moment about the body origin.
     * This keeps compound/multi-contour artwork from inheriting the inertia of only
     * its first contour.
     */
    private static float compoundPolygonUnitInertia(float[][] parts,float[] fallback) {
        double totalArea=0d,totalMoment=0d;
        if(parts!=null)for(float[] vertices:parts) {
            if(vertices==null||vertices.length<6)continue;
            double twiceArea=0d,inertiaNumerator=0d;
            int count=vertices.length/2;
            for(int i=0;i<count;i++) {
                int j=(i+1)%count;
                double x0=vertices[i*2],y0=vertices[i*2+1];
                double x1=vertices[j*2],y1=vertices[j*2+1];
                double cross=x0*y1-x1*y0;
                twiceArea+=cross;
                inertiaNumerator+=cross*(x0*x0+x0*x1+x1*x1+y0*y0+y0*y1+y1*y1);
            }
            double area=Math.abs(twiceArea)*.5d;
            if(area<1e-7d)continue;
            totalArea+=area;
            totalMoment+=Math.abs(inertiaNumerator)/12d;
        }
        if(totalArea<1e-7d)return polygonUnitInertia(fallback);
        return (float)Math.max(.001d,totalMoment/totalArea);
    }

    /**
     * Area-weighted centroid of a single polygon or a set of disjoint convex
     * pieces. Coordinates are in the caller's local (bounding-box-centred) space.
     */
    public static float[] compoundCentroid(float[] fallbackPolygon,float[][] pieces) {
        double areaSum=0d,cxSum=0d,cySum=0d;
        if(pieces!=null&&pieces.length>0) {
            for(float[] polygon:pieces) {
                if(polygon==null||polygon.length<6)continue;
                double twiceArea=0d,cxNumerator=0d,cyNumerator=0d;
                int count=polygon.length/2;
                for(int i=0;i<count;i++) {
                    int j=(i+1)%count;
                    double x0=polygon[i*2],y0=polygon[i*2+1];
                    double x1=polygon[j*2],y1=polygon[j*2+1];
                    double cross=x0*y1-x1*y0;
                    twiceArea+=cross;
                    cxNumerator+=(x0+x1)*cross;
                    cyNumerator+=(y0+y1)*cross;
                }
                if(Math.abs(twiceArea)<1e-7d)continue;
                double area=Math.abs(twiceArea)*.5d;
                double cx=cxNumerator/(3d*twiceArea);
                double cy=cyNumerator/(3d*twiceArea);
                areaSum+=area;cxSum+=cx*area;cySum+=cy*area;
            }
        }
        if(areaSum<1e-7d&&fallbackPolygon!=null&&fallbackPolygon.length>=6) {
            return compoundCentroid(fallbackPolygon,null);
        }
        if(areaSum<1e-7d)return new float[]{0f,0f};
        return new float[]{(float)(cxSum/areaSum),(float)(cySum/areaSum)};
    }

    private static final class MaskRect {
        final int x0,y0,x1;
        int y1;
        MaskRect(int x0,int y0,int x1,int y1){this.x0=x0;this.y0=y0;this.x1=x1;this.y1=y1;}
    }

    private static List<MaskRect> greedyMaskRectangles(boolean[] mask,int width,int height) {
        List<MaskRect> result=new ArrayList<>();
        Map<Long,MaskRect> active=new HashMap<>();
        for(int y=0;y<height;y++) {
            Map<Long,MaskRect> next=new HashMap<>();
            int x=0;
            while(x<width) {
                while(x<width&&!mask[y*width+x])x++;
                if(x>=width)break;
                int start=x;
                while(x<width&&mask[y*width+x])x++;
                int end=x;
                long key=(((long)start)<<32)|(end&0xffffffffL);
                MaskRect rect=active.remove(key);
                if(rect==null)rect=new MaskRect(start,y,end,y+1);
                else rect.y1=y+1;
                next.put(key,rect);
            }
            result.addAll(active.values());
            active=next;
        }
        result.addAll(active.values());
        return result;
    }

    /**
     * Convert a downsampled alpha mask to a bounded set of non-overlapping
     * convex rectangles. Transparent holes and disconnected islands stay empty;
     * reducing the grid only happens when the part budget would be exceeded.
     */
    public static float[][] decomposeAlphaMask(boolean[] mask,int columns,int rows,
                                               float targetWidth,float targetHeight,int maxParts) {
        if(mask==null||columns<1||rows<1||mask.length<columns*rows
                ||!(targetWidth>0f)||!(targetHeight>0f))return new float[0][];
        boolean any=false,all=true;
        for(int i=0;i<columns*rows;i++){if(mask[i])any=true;else all=false;}
        if(!any)return new float[0][];
        boolean[] work=new boolean[columns*rows];
        System.arraycopy(mask,0,work,0,work.length);
        int width=columns,height=rows,budget=Math.max(16,Math.min(512,maxParts));
        List<MaskRect> rectangles;
        while(true) {
            rectangles=greedyMaskRectangles(work,width,height);
            if(rectangles.size()<=budget||(width<=8&&height<=8))break;
            int nextWidth=Math.max(1,(width+1)/2),nextHeight=Math.max(1,(height+1)/2);
            boolean[] reduced=new boolean[nextWidth*nextHeight];
            for(int y=0;y<height;y++)for(int x=0;x<width;x++)if(work[y*width+x])
                reduced[(y/2)*nextWidth+(x/2)]=true;
            work=reduced;width=nextWidth;height=nextHeight;
        }
        float sx=targetWidth/width,sy=targetHeight/height;
        float[][] parts=new float[rectangles.size()][];
        for(int i=0;i<rectangles.size();i++) {
            MaskRect r=rectangles.get(i);
            float left=r.x0*sx-targetWidth*.5f;
            float right=r.x1*sx-targetWidth*.5f;
            float top=r.y0*sy-targetHeight*.5f;
            float bottom=r.y1*sy-targetHeight*.5f;
            parts[i]=new float[]{left,top,right,top,right,bottom,left,bottom};
        }
        return parts;
    }


    /**
     * Expand (+) or shrink (-) a raster collider mask by a pixel radius.
     * A circular kernel is used, and samples outside the image count as
     * transparent for erosion so shrinking cannot leave an artificial rim.
     */
    public static boolean[] padAlphaMask(boolean[] mask,int columns,int rows,
                                         int paddingX,int paddingY) {
        if(mask==null||columns<1||rows<1||mask.length<columns*rows)
            return new boolean[0];
        boolean[] source=new boolean[columns*rows];
        System.arraycopy(mask,0,source,0,source.length);
        if(paddingX==0&&paddingY==0)return source;
        if((paddingX<0)!=(paddingY<0))return source;
        int rx=Math.min(16,Math.abs(paddingX)),ry=Math.min(16,Math.abs(paddingY));
        boolean dilate=paddingX>0||paddingY>0;
        boolean[] result=new boolean[source.length];
        for(int y=0;y<rows;y++)for(int x=0;x<columns;x++) {
            boolean value=dilate?false:true;
            int minY=Math.max(-ry,-y),maxY=Math.min(ry,rows-1-y);
            int minX=Math.max(-rx,-x),maxX=Math.min(rx,columns-1-x);
            if(!dilate&&(minY>-ry||maxY<ry||minX>-rx||maxX<rx))value=false;
            for(int dy=-ry;dy<=ry;dy++) {
                for(int dx=-rx;dx<=rx;dx++) {
                    float nx=rx==0?(dx==0?0f:Float.POSITIVE_INFINITY):dx/(float)rx;
                    float ny=ry==0?(dy==0?0f:Float.POSITIVE_INFINITY):dy/(float)ry;
                    if(nx*nx+ny*ny>1.0001f)continue;
                    int sx=x+dx,sy=y+dy;
                    boolean sample=sx>=0&&sx<columns&&sy>=0&&sy<rows&&source[sy*columns+sx];
                    if(dilate&&sample){value=true;dy=ry;break;}
                    if(!dilate&&!sample){value=false;dy=ry;break;}
                }
            }
            result[y*columns+x]=value;
        }
        return result;
    }

    /** A convex rounded rectangle sampled into a closed local-space polygon. */
    public static float[] roundedRectangle(float width,float height,float radius,int segmentsPerCorner) {
        float hw=Math.max(.5f,width*.5f),hh=Math.max(.5f,height*.5f);
        float r=clamp(radius,0f,Math.min(hw,hh));
        if(r<=.001f)return rectangle(hw,hh);
        int steps=Math.max(2,Math.min(12,segmentsPerCorner));
        List<Float> points=new ArrayList<>();
        float[] cx={hw-r,hw-r,-hw+r,-hw+r};
        float[] cy={-hh+r,hh-r,hh-r,-hh+r};
        float[] start={-90f,0f,90f,180f};
        for(int corner=0;corner<4;corner++)for(int i=0;i<=steps;i++) {
            double a=Math.toRadians(start[corner]+90f*i/steps);
            points.add(cx[corner]+(float)Math.cos(a)*r);
            points.add(cy[corner]+(float)Math.sin(a)*r);
        }
        float[] polygon=new float[points.size()];
        for(int i=0;i<polygon.length;i++)polygon[i]=points.get(i);
        return polygon;
    }

    private static float polygonUnitInertia(float[] vertices) {
        if (vertices == null || vertices.length < 6) return .001f;
        double twiceArea = 0d, inertiaNumerator = 0d;
        int count = vertices.length / 2;
        for (int i = 0; i < count; i++) {
            int j = (i + 1) % count;
            double x0 = vertices[i * 2], y0 = vertices[i * 2 + 1];
            double x1 = vertices[j * 2], y1 = vertices[j * 2 + 1];
            double cross = x0 * y1 - x1 * y0;
            twiceArea += cross;
            inertiaNumerator += cross * (x0*x0 + x0*x1 + x1*x1 + y0*y0 + y0*y1 + y1*y1);
        }
        if (Math.abs(twiceArea) < 1e-6d) return .001f;
        double value = inertiaNumerator / (6d * twiceArea);
        if (Double.isNaN(value) || Double.isInfinite(value)) return .001f;
        return (float)Math.max(.001d, Math.abs(value));
    }

    private static float[] rectangle(float hw, float hh) {
        return new float[] { -hw, -hh, hw, -hh, hw, hh, -hw, hh };
    }
    private static float[] rotate(float x, float y, float angle) {
        float c = (float)Math.cos(angle), s = (float)Math.sin(angle);
        return new float[] { x * c - y * s, x * s + y * c };
    }
    private static float cross(float ax, float ay, float bx, float by) { return ax * by - ay * bx; }
    private static float wrapAngle(float a) {
        while (a > Math.PI) a -= (float)(Math.PI * 2d);
        while (a < -Math.PI) a += (float)(Math.PI * 2d);
        return a;
    }
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
}

