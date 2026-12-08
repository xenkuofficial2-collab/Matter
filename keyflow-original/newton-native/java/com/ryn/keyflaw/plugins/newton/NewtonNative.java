package com.ryn.keyflaw.plugins.newton;

/**
 * JNI facade for the Newton-compatible native simulation core.
 *
 * Coordinates passed to this facade are in composition pixels, with 100 px/m
 * by default. Native world Y is positive upward; the editor adapter must invert
 * screen-space Y at the boundary instead of changing native physics conventions.
 */
public final class NewtonNative implements AutoCloseable {
    public static final int BODY_STATIC = 0;
    public static final int BODY_KINEMATIC = 1;
    public static final int BODY_DYNAMIC = 2;
    public static final int BODY_DORMANT = 3;
    public static final int BODY_AEMATIC = 4;
    public static final int BODY_DEAD = 5;
    public static final int BODY_TRIGGERMATIC = 6;

    public static final int JOINT_DISTANCE = 0;
    public static final int JOINT_PISTON = 1;
    public static final int JOINT_PIVOT = 2;
    public static final int JOINT_WELD = 3;
    public static final int JOINT_SPRING = 4;
    public static final int JOINT_WHEEL = 5;
    public static final int JOINT_BLOB = 6;

    public static final int MAGNET_ATTRACT = 0;
    public static final int MAGNET_REPEL = 1;

    private static final int STATE_FLOAT_COUNT = 10;
    private long worldHandle;

    static {
        System.loadLibrary("keyflaw_newton");
    }

    public NewtonNative(float gravityX, float gravityY, float pixelsPerMeter,
                        float timeDivider, float collisionTolerance, int substeps) {
        worldHandle = nativeCreateWorld(gravityX, gravityY, pixelsPerMeter,
                timeDivider, collisionTolerance, substeps);
        if (worldHandle == 0L) {
            throw new IllegalStateException("Could not create Newton physics world");
        }
    }

    public synchronized long createBody(int type, float xPixels, float yPixels,
                                         float angleDegrees, float density, float friction,
                                         float restitution, float linearDamping,
                                         float angularDamping, float gravityScale,
                                         boolean fixedRotation, boolean hidden,
                                         boolean exportContacts, int collisionGroup,
                                         int collidesWithMask, int collisionGroupIndex) {
        requireOpen();
        return nativeCreateBody(worldHandle, type, xPixels, yPixels, angleDegrees,
                density, friction, restitution, linearDamping, angularDamping, gravityScale,
                fixedRotation, hidden, exportContacts, collisionGroup,
                collidesWithMask, collisionGroupIndex);
    }

    /**
     * Creates a static composition-boundary wall body. One-sided walls face inward:
     * bodies can enter the composition from outside, but cannot leave through the wall.
     */
    public synchronized long createBoundaryWalls(float widthPixels, float heightPixels,
                                                   boolean left, boolean top,
                                                   boolean right, boolean bottom,
                                                   boolean oneSided, float friction,
                                                   float restitution) {
        requireOpen();
        return nativeCreateBoundaryWalls(worldHandle, widthPixels, heightPixels,
                left, top, right, bottom, oneSided, friction, restitution);
    }

    /** Each polygon is one convex piece, with local x/y pixel pairs in CCW order. */
    public synchronized boolean addPolygon(long body, float[] localVerticesPixels,
                                            float density, float friction,
                                            float restitution, boolean sensor) {
        requireOpen();
        if (localVerticesPixels == null || localVerticesPixels.length < 6 ||
                (localVerticesPixels.length & 1) != 0) {
            throw new IllegalArgumentException("Polygon vertices must be x/y pairs");
        }
        return nativeAddPolygonFixture(worldHandle, body, localVerticesPixels,
                density, friction, restitution, sensor);
    }

    /** Adds a simple concave contour by triangulating it into convex fixtures. */
    public synchronized boolean addConcavePolygon(long body, float[] localVerticesPixels,
                                                   float density, float friction,
                                                   float restitution, boolean sensor) {
        requireOpen();
        if (localVerticesPixels == null || localVerticesPixels.length < 6 ||
                (localVerticesPixels.length & 1) != 0) {
            throw new IllegalArgumentException("Contour vertices must be x/y pairs");
        }
        return nativeAddConcavePolygonFixture(worldHandle, body, localVerticesPixels,
                density, friction, restitution, sensor);
    }

    public synchronized boolean addCircle(long body, float radiusPixels,
                                           float centerX, float centerY,
                                           float density, float friction,
                                           float restitution, boolean sensor) {
        requireOpen();
        return nativeAddCircleFixture(worldHandle, body, radiusPixels,
                centerX, centerY, density, friction, restitution, sensor);
    }

    public synchronized long createJoint(int type, long bodyA, long bodyB,
                                          float anchorAx, float anchorAy,
                                          float anchorBx, float anchorBy,
                                          float axisX, float axisY,
                                          float restLengthPixels,
                                          float minLengthPixels, float maxLengthPixels,
                                          float lowerLimit, float upperLimit,
                                          boolean enableLimit, boolean enableMotor,
                                          float motorSpeed, float maximumMotorForce,
                                          float stiffness, float damping,
                                          boolean collideConnected) {
        requireOpen();
        return nativeCreateJoint(worldHandle, type, bodyA, bodyB,
                anchorAx, anchorAy, anchorBx, anchorBy, axisX, axisY,
                restLengthPixels, minLengthPixels, maxLengthPixels,
                lowerLimit, upperLimit, enableLimit, enableMotor,
                motorSpeed, maximumMotorForce, stiffness, damping, collideConnected);
    }

    public synchronized long createBlobJoint(long[] orderedBodyHandles, float tension,
                                               float damping, boolean collideConnected) {
        requireOpen();
        if (orderedBodyHandles == null || orderedBodyHandles.length < 3) {
            throw new IllegalArgumentException("Blob joint requires at least three bodies");
        }
        return nativeCreateBlobJoint(worldHandle, orderedBodyHandles,
                tension, damping, collideConnected);
    }

    public synchronized boolean setBodyTransform(long body, float xPixels,
                                                   float yPixels, float angleDegrees) {
        requireOpen();
        return nativeSetBodyTransform(worldHandle, body, xPixels, yPixels, angleDegrees);
    }

    public synchronized boolean setBodyVelocity(long body, float vxPixels,
                                                 float vyPixels, float angularVelocityDegrees) {
        requireOpen();
        return nativeSetBodyVelocity(worldHandle, body, vxPixels,
                vyPixels, angularVelocityDegrees);
    }

    public synchronized boolean setAEmaticTarget(long body, float xPixels, float yPixels,
                                                   float angleDegrees, float tension, float damping) {
        requireOpen();
        return nativeSetAEmaticTarget(worldHandle, body, xPixels, yPixels,
                angleDegrees, tension, damping);
    }

    public synchronized boolean setMagnetism(long body, boolean enabled, boolean accepts,
                                               int type, float intensity, float distancePixels) {
        requireOpen();
        return nativeSetMagnetism(worldHandle, body, enabled, accepts,
                type, intensity, distancePixels);
    }

    public synchronized boolean setWaterlike(long body, boolean enabled, float density,
                                              float dragFactor, float liftFactor) {
        requireOpen();
        return nativeSetWaterlike(worldHandle, body, enabled, density, dragFactor, liftFactor);
    }

    public synchronized boolean setGrenade(long body, boolean enabled, float blastDelaySeconds,
                                            float radiusPixels, float intensity, int rayCount) {
        requireOpen();
        return nativeSetGrenade(worldHandle, body, enabled, blastDelaySeconds,
                radiusPixels, intensity, rayCount);
    }

    public synchronized boolean setTeleport(long body, boolean teleportable, boolean portal,
                                             boolean triggerOnBegin, long destinationBody,
                                             boolean useDestinationInitialPosition,
                                             int linearVelocityMode, int angularVelocityMode,
                                             boolean useInitialRotation, float velocityFactor,
                                             boolean invertAngularVelocity) {
        requireOpen();
        return nativeSetTeleport(worldHandle, body, teleportable, portal,
                triggerOnBegin, destinationBody, useDestinationInitialPosition,
                linearVelocityMode, angularVelocityMode, useInitialRotation,
                velocityFactor, invertAngularVelocity);
    }

    public synchronized boolean triggerGrenade(long body) {
        requireOpen();
        return nativeTriggerGrenade(worldHandle, body);
    }

    public synchronized void setGravity(float gravityX, float gravityY) {
        requireOpen();
        nativeSetGravity(worldHandle, gravityX, gravityY);
    }

    public synchronized void setSolver(float gravityX, float gravityY, float pixelsPerMeter,
                                       float timeDivider, float collisionTolerance, int substeps) {
        requireOpen();
        nativeSetSolverSettings(worldHandle, gravityX, gravityY, pixelsPerMeter,
                timeDivider, collisionTolerance, substeps);
    }

    public synchronized boolean step(float frameDeltaSeconds) {
        requireOpen();
        return nativeStep(worldHandle, frameDeltaSeconds);
    }

    /** Returns [xPx,yPx,vxPx,vyPx,angleDeg,angularVelocityDeg,awake,triggered,hidden,active]. */
    public synchronized float[] bodyState(long body) {
        requireOpen();
        float[] state = new float[STATE_FLOAT_COUNT];
        return nativeGetBodyState(worldHandle, body, state) ? state : null;
    }

    /** Events are packed as groups of seven floats: bodyA, bodyB, began, x, y, normalX, normalY. */
    public synchronized float[] drainContactEvents() {
        requireOpen();
        return nativeDrainContactEvents(worldHandle);
    }

    public synchronized boolean destroyBody(long body) {
        requireOpen();
        return nativeDestroyBody(worldHandle, body);
    }

    public synchronized boolean destroyJoint(long joint) {
        requireOpen();
        return nativeDestroyJoint(worldHandle, joint);
    }

    private void requireOpen() {
        if (worldHandle == 0L) throw new IllegalStateException("Newton world is closed");
    }

    @Override
    public synchronized void close() {
        if (worldHandle != 0L) {
            nativeDestroyWorld(worldHandle);
            worldHandle = 0L;
        }
    }

    private static native long nativeCreateWorld(float gravityX, float gravityY,
            float pixelsPerMeter, float timeDivider, float collisionTolerance, int substeps);
    private static native long nativeCreateBoundaryWalls(long world, float width, float height,
            boolean left, boolean top, boolean right, boolean bottom, boolean oneSided,
            float friction, float restitution);

    private static native void nativeDestroyWorld(long world);
    private static native long nativeCreateBody(long world, int type, float x, float y,
            float angle, float density, float friction, float restitution,
            float linearDamping, float angularDamping, float gravityScale,
            boolean fixedRotation, boolean hidden, boolean exportContacts,
            int collisionGroup, int collidesWithMask, int collisionGroupIndex);
    private static native boolean nativeAddPolygonFixture(long world, long body, float[] vertices,
            float density, float friction, float restitution, boolean sensor);
    private static native boolean nativeAddConcavePolygonFixture(long world, long body,
            float[] vertices, float density, float friction, float restitution, boolean sensor);
    private static native boolean nativeAddCircleFixture(long world, long body, float radius,
            float centerX, float centerY, float density, float friction,
            float restitution, boolean sensor);
    private static native long nativeCreateJoint(long world, int type, long bodyA, long bodyB,
            float anchorAx, float anchorAy, float anchorBx, float anchorBy,
            float axisX, float axisY, float restLength, float minimumLength, float maximumLength,
            float lowerLimit, float upperLimit, boolean enableLimit, boolean enableMotor,
            float motorSpeed, float maximumMotorForce, float stiffness, float damping,
            boolean collideConnected);
    private static native long nativeCreateBlobJoint(long world, long[] bodyHandles,
            float tension, float damping, boolean collideConnected);
    private static native boolean nativeSetBodyTransform(long world, long body,
            float x, float y, float angle);
    private static native boolean nativeSetBodyVelocity(long world, long body,
            float vx, float vy, float angularVelocity);
    private static native boolean nativeSetAEmaticTarget(long world, long body,
            float x, float y, float angle, float tension, float damping);
    private static native boolean nativeSetMagnetism(long world, long body, boolean enabled,
            boolean accepts, int type, float intensity, float distance);
    private static native boolean nativeSetWaterlike(long world, long body, boolean enabled,
            float density, float drag, float lift);
    private static native boolean nativeSetGrenade(long world, long body, boolean enabled,
            float delay, float radius, float intensity, int rays);
    private static native boolean nativeSetTeleport(long world, long body, boolean teleportable,
            boolean portal, boolean triggerOnBegin, long destination,
            boolean useDestinationInitialPosition, int linearVelocityMode,
            int angularVelocityMode, boolean useInitialRotation, float velocityFactor,
            boolean invertAngularVelocity);
    private static native boolean nativeTriggerGrenade(long world, long body);
    private static native void nativeSetGravity(long world, float gravityX, float gravityY);
    private static native void nativeSetSolverSettings(long world, float gravityX, float gravityY,
            float pixelsPerMeter, float timeDivider, float collisionTolerance, int substeps);
    private static native boolean nativeStep(long world, float deltaSeconds);
    private static native boolean nativeGetBodyState(long world, long body, float[] outState);
    private static native float[] nativeDrainContactEvents(long world);
    private static native boolean nativeDestroyBody(long world, long body);
    private static native boolean nativeDestroyJoint(long world, long joint);
}
