#include <jni.h>

#include <algorithm>
#include <cstdint>
#include <exception>
#include <memory>
#include <vector>

#include "NewtonWorld.h"

using keyflow::newton::BodyDesc;
using keyflow::newton::BodyHandle;
using keyflow::newton::BodyType;
using keyflow::newton::ContactEvent;
using keyflow::newton::FixtureDesc;
using keyflow::newton::GrenadeSettings;
using keyflow::newton::JointDesc;
using keyflow::newton::JointType;
using keyflow::newton::MagnetismSettings;
using keyflow::newton::MagnetismType;
using keyflow::newton::NewtonWorld;
using keyflow::newton::SolverSettings;
using keyflow::newton::TeleportSettings;
using keyflow::newton::Vec2;
using keyflow::newton::WaterlikeSettings;

namespace {
NewtonWorld* worldFrom(jlong handle) {
    return reinterpret_cast<NewtonWorld*>(static_cast<std::uintptr_t>(handle));
}

void throwIllegalState(JNIEnv* env, const char* message) {
    if (env->ExceptionCheck()) return;
    jclass type = env->FindClass("java/lang/IllegalStateException");
    if (type) env->ThrowNew(type, message);
}

bool validWorld(JNIEnv* env, NewtonWorld* world) {
    if (world) return true;
    throwIllegalState(env, "Newton world handle is invalid or closed");
    return false;
}

bool validBodyType(jint value) {
    return value >= static_cast<jint>(BodyType::Static) &&
           value <= static_cast<jint>(BodyType::TriggerMatic);
}

bool validJointType(jint value) {
    return value >= static_cast<jint>(JointType::Distance) &&
           value <= static_cast<jint>(JointType::Blob);
}
} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeCreateWorld(
    JNIEnv* env, jclass, jfloat gravityX, jfloat gravityY, jfloat pixelsPerMeter,
    jfloat timeDivider, jfloat collisionTolerance, jint substeps) {
    try {
        SolverSettings settings;
        settings.gravityMetersPerSecond = {gravityX, gravityY};
        settings.pixelsPerMeter = pixelsPerMeter;
        settings.timeDivider = timeDivider;
        settings.collisionTolerance = collisionTolerance;
        settings.substeps = substeps;
        auto* instance = new NewtonWorld(settings);
        return static_cast<jlong>(reinterpret_cast<std::uintptr_t>(instance));
    } catch (const std::exception& error) {
        throwIllegalState(env, error.what());
    } catch (...) {
        throwIllegalState(env, "Unknown error while creating Newton world");
    }
    return 0;
}

extern "C" JNIEXPORT void JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeDestroyWorld(
    JNIEnv*, jclass, jlong handle) {
    delete worldFrom(handle);
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeCreateBody(
    JNIEnv* env, jclass, jlong worldHandle, jint type, jfloat x, jfloat y,
    jfloat angle, jfloat density, jfloat friction, jfloat restitution,
    jfloat linearDamping, jfloat angularDamping, jfloat gravityScale,
    jboolean fixedRotation, jboolean hidden, jboolean exportContacts,
    jint collisionGroup, jint collidesWithMask, jint collisionGroupIndex) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world) || !validBodyType(type)) return 0;
    try {
        BodyDesc desc;
        desc.type = static_cast<BodyType>(type);
        desc.positionPixels = {x, y};
        desc.angleDegrees = angle;
        desc.density = density;
        desc.friction = friction;
        desc.restitution = restitution;
        desc.linearDamping = linearDamping;
        desc.angularDamping = angularDamping;
        desc.gravityScale = gravityScale;
        desc.fixedRotation = fixedRotation == JNI_TRUE;
        desc.hidden = hidden == JNI_TRUE;
        desc.exportContacts = exportContacts == JNI_TRUE;
        desc.collisionGroup = collisionGroup;
        desc.collidesWithMask = static_cast<std::uint16_t>(collidesWithMask);
        desc.collisionGroupIndex = static_cast<std::int16_t>(collisionGroupIndex);
        return static_cast<jlong>(world->createBody(desc));
    } catch (const std::exception& error) {
        throwIllegalState(env, error.what());
    }
    return 0;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeCreateBoundaryWalls(
    JNIEnv* env, jclass, jlong worldHandle, jfloat width, jfloat height,
    jboolean left, jboolean top, jboolean right, jboolean bottom,
    jboolean oneSided, jfloat friction, jfloat restitution) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return 0;
    try {
        return static_cast<jlong>(world->createBoundaryWalls(
            width, height,
            left == JNI_TRUE, top == JNI_TRUE, right == JNI_TRUE, bottom == JNI_TRUE,
            oneSided == JNI_TRUE, friction, restitution));
    } catch (const std::exception& error) {
        throwIllegalState(env, error.what());
    } catch (...) {
        throwIllegalState(env, "Unknown error while creating Newton composition walls");
    }
    return 0;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeAddPolygonFixture(
    JNIEnv* env, jclass, jlong worldHandle, jlong bodyHandle, jfloatArray vertices,
    jfloat density, jfloat friction, jfloat restitution, jboolean sensor) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world) || !vertices) return JNI_FALSE;
    const jsize length = env->GetArrayLength(vertices);
    if (length < 6 || (length & 1) != 0) return JNI_FALSE;
    jfloat* raw = env->GetFloatArrayElements(vertices, nullptr);
    if (!raw) return JNI_FALSE;
    std::vector<Vec2> points;
    points.reserve(static_cast<std::size_t>(length / 2));
    for (jsize i = 0; i < length; i += 2) points.push_back({raw[i], raw[i + 1]});
    env->ReleaseFloatArrayElements(vertices, raw, JNI_ABORT);
    FixtureDesc desc;
    desc.density = density;
    desc.friction = friction;
    desc.restitution = restitution;
    desc.sensor = sensor == JNI_TRUE;
    return world->addPolygonFixture(static_cast<BodyHandle>(bodyHandle), points, desc)
               ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeAddConcavePolygonFixture(
    JNIEnv* env, jclass, jlong worldHandle, jlong bodyHandle, jfloatArray vertices,
    jfloat density, jfloat friction, jfloat restitution, jboolean sensor) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world) || !vertices) return JNI_FALSE;
    const jsize length = env->GetArrayLength(vertices);
    if (length < 6 || (length & 1) != 0) return JNI_FALSE;
    jfloat* raw = env->GetFloatArrayElements(vertices, nullptr);
    if (!raw) return JNI_FALSE;
    std::vector<Vec2> points;
    points.reserve(static_cast<std::size_t>(length / 2));
    for (jsize i = 0; i < length; i += 2) points.push_back({raw[i], raw[i + 1]});
    env->ReleaseFloatArrayElements(vertices, raw, JNI_ABORT);
    FixtureDesc desc;
    desc.density = density; desc.friction = friction; desc.restitution = restitution;
    desc.sensor = sensor == JNI_TRUE;
    return world->addConcavePolygonFixture(static_cast<BodyHandle>(bodyHandle), points, desc)
               ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeAddCircleFixture(
    JNIEnv* env, jclass, jlong worldHandle, jlong bodyHandle, jfloat radius,
    jfloat centerX, jfloat centerY, jfloat density, jfloat friction,
    jfloat restitution, jboolean sensor) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return JNI_FALSE;
    FixtureDesc desc;
    desc.density = density;
    desc.friction = friction;
    desc.restitution = restitution;
    desc.sensor = sensor == JNI_TRUE;
    return world->addCircleFixture(static_cast<BodyHandle>(bodyHandle), radius,
                                   {centerX, centerY}, desc) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeCreateJoint(
    JNIEnv* env, jclass, jlong worldHandle, jint type, jlong bodyA, jlong bodyB,
    jfloat anchorAx, jfloat anchorAy, jfloat anchorBx, jfloat anchorBy,
    jfloat axisX, jfloat axisY, jfloat restLength, jfloat minimumLength,
    jfloat maximumLength, jfloat lowerLimit, jfloat upperLimit,
    jboolean enableLimit, jboolean enableMotor, jfloat motorSpeed,
    jfloat maximumMotorForce, jfloat stiffness, jfloat damping,
    jboolean collideConnected) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world) || !validJointType(type)) return 0;
    JointDesc desc;
    desc.type = static_cast<JointType>(type);
    desc.bodyA = static_cast<BodyHandle>(bodyA);
    desc.bodyB = static_cast<BodyHandle>(bodyB);
    desc.anchorA_pixels = {anchorAx, anchorAy};
    desc.anchorB_pixels = {anchorBx, anchorBy};
    desc.axis = {axisX, axisY};
    desc.restLengthPixels = restLength;
    desc.minimumLengthPixels = minimumLength;
    desc.maximumLengthPixels = maximumLength;
    desc.lowerLimit = lowerLimit;
    desc.upperLimit = upperLimit;
    desc.enableLimit = enableLimit == JNI_TRUE;
    desc.enableMotor = enableMotor == JNI_TRUE;
    desc.motorSpeed = motorSpeed;
    desc.maximumMotorForce = maximumMotorForce;
    desc.stiffness = stiffness;
    desc.damping = damping;
    desc.collideConnected = collideConnected == JNI_TRUE;
    return static_cast<jlong>(world->createJoint(desc));
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeCreateBlobJoint(
    JNIEnv* env, jclass, jlong worldHandle, jlongArray handles,
    jfloat tension, jfloat damping, jboolean collideConnected) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world) || !handles) return 0;
    const jsize count = env->GetArrayLength(handles);
    if (count < 3) return 0;
    jlong* raw = env->GetLongArrayElements(handles, nullptr);
    if (!raw) return 0;
    std::vector<BodyHandle> bodies;
    bodies.reserve(static_cast<std::size_t>(count));
    for (jsize i = 0; i < count; ++i) bodies.push_back(static_cast<BodyHandle>(raw[i]));
    env->ReleaseLongArrayElements(handles, raw, JNI_ABORT);
    return static_cast<jlong>(world->createBlobJoint(
        bodies, tension, damping, collideConnected == JNI_TRUE));
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeSetBodyTransform(
    JNIEnv* env, jclass, jlong worldHandle, jlong body, jfloat x, jfloat y, jfloat angle) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return JNI_FALSE;
    return world->setBodyTransformPixels(static_cast<BodyHandle>(body), {x, y}, angle)
               ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeSetBodyVelocity(
    JNIEnv* env, jclass, jlong worldHandle, jlong body, jfloat vx, jfloat vy,
    jfloat angularVelocity) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return JNI_FALSE;
    return world->setBodyVelocityPixels(static_cast<BodyHandle>(body), {vx, vy}, angularVelocity)
               ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeSetAEmaticTarget(
    JNIEnv* env, jclass, jlong worldHandle, jlong body, jfloat x, jfloat y,
    jfloat angle, jfloat tension, jfloat damping) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return JNI_FALSE;
    return world->setAEmaticTargetPixels(static_cast<BodyHandle>(body),
        {x, y}, angle, tension, damping) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeSetMagnetism(
    JNIEnv* env, jclass, jlong worldHandle, jlong body, jboolean enabled,
    jboolean accepts, jint type, jfloat intensity, jfloat distance) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return JNI_FALSE;
    MagnetismSettings settings;
    settings.enabled = enabled == JNI_TRUE;
    settings.accepts = accepts == JNI_TRUE;
    settings.type = type == 1 ? MagnetismType::Repel : MagnetismType::Attract;
    settings.intensity = intensity;
    settings.distancePixels = distance;
    return world->setMagnetism(static_cast<BodyHandle>(body), settings) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeSetWaterlike(
    JNIEnv* env, jclass, jlong worldHandle, jlong body, jboolean enabled,
    jfloat density, jfloat drag, jfloat lift) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return JNI_FALSE;
    WaterlikeSettings settings;
    settings.enabled = enabled == JNI_TRUE;
    settings.density = density;
    settings.dragFactor = drag;
    settings.liftFactor = lift;
    return world->setWaterlike(static_cast<BodyHandle>(body), settings) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeSetGrenade(
    JNIEnv* env, jclass, jlong worldHandle, jlong body, jboolean enabled,
    jfloat delay, jfloat radius, jfloat intensity, jint rays) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return JNI_FALSE;
    GrenadeSettings settings;
    settings.enabled = enabled == JNI_TRUE;
    settings.blastDelaySeconds = delay;
    settings.radiusPixels = radius;
    settings.intensity = intensity;
    settings.rayCount = rays;
    return world->setGrenade(static_cast<BodyHandle>(body), settings) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeSetTeleport(
    JNIEnv* env, jclass, jlong worldHandle, jlong body, jboolean teleportable,
    jboolean portal, jboolean triggerOnBegin, jlong destination,
    jboolean useDestinationInitial, jint linearMode, jint angularMode,
    jboolean useInitialRotation, jfloat velocityFactor, jboolean invertAngularVelocity) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return JNI_FALSE;
    TeleportSettings settings;
    settings.teleportable = teleportable == JNI_TRUE;
    settings.portal = portal == JNI_TRUE;
    settings.triggerOnBeginContact = triggerOnBegin == JNI_TRUE;
    settings.destinationBody = static_cast<BodyHandle>(destination);
    settings.useDestinationInitialPosition = useDestinationInitial == JNI_TRUE;
    settings.linearVelocityMode = linearMode;
    settings.angularVelocityMode = angularMode;
    settings.useInitialRotation = useInitialRotation == JNI_TRUE;
    settings.velocityFactor = velocityFactor;
    settings.invertAngularVelocity = invertAngularVelocity == JNI_TRUE;
    return world->setTeleport(static_cast<BodyHandle>(body), settings) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeTriggerGrenade(
    JNIEnv* env, jclass, jlong worldHandle, jlong body) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return JNI_FALSE;
    return world->triggerGrenade(static_cast<BodyHandle>(body)) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeSetGravity(
    JNIEnv* env, jclass, jlong worldHandle, jfloat x, jfloat y) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (validWorld(env, world)) world->setGravity({x, y});
}

extern "C" JNIEXPORT void JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeSetSolverSettings(
    JNIEnv* env, jclass, jlong worldHandle, jfloat gx, jfloat gy,
    jfloat pixelsPerMeter, jfloat timeDivider, jfloat collisionTolerance, jint substeps) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return;
    SolverSettings settings = world->solverSettings();
    settings.gravityMetersPerSecond = {gx, gy};
    settings.pixelsPerMeter = pixelsPerMeter;
    settings.timeDivider = timeDivider;
    settings.collisionTolerance = collisionTolerance;
    settings.substeps = substeps;
    world->setSolverSettings(settings);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeStep(
    JNIEnv* env, jclass, jlong worldHandle, jfloat deltaSeconds) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return JNI_FALSE;
    return world->step(deltaSeconds) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeGetBodyState(
    JNIEnv* env, jclass, jlong worldHandle, jlong body, jfloatArray output) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world) || !output || env->GetArrayLength(output) < 10) return JNI_FALSE;
    const auto state = world->bodyState(static_cast<BodyHandle>(body));
    if (!state) return JNI_FALSE;
    const jfloat values[10] = {
        state->positionPixels.x, state->positionPixels.y,
        state->linearVelocityPixels.x, state->linearVelocityPixels.y,
        state->angleDegrees, state->angularVelocityDegrees,
        state->awake ? 1.0f : 0.0f, state->triggered ? 1.0f : 0.0f,
        state->hidden ? 1.0f : 0.0f, state->active ? 1.0f : 0.0f
    };
    env->SetFloatArrayRegion(output, 0, 10, values);
    return env->ExceptionCheck() ? JNI_FALSE : JNI_TRUE;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeDrainContactEvents(
    JNIEnv* env, jclass, jlong worldHandle) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return nullptr;
    const std::vector<ContactEvent> events = world->drainContactEvents();
    std::vector<jfloat> values;
    values.reserve(events.size() * 7);
    for (const ContactEvent& event : events) {
        values.push_back(static_cast<jfloat>(event.bodyA));
        values.push_back(static_cast<jfloat>(event.bodyB));
        values.push_back(event.began ? 1.0f : 0.0f);
        values.push_back(event.pointPixels.x);
        values.push_back(event.pointPixels.y);
        values.push_back(event.normal.x);
        values.push_back(event.normal.y);
    }
    jfloatArray output = env->NewFloatArray(static_cast<jsize>(values.size()));
    if (output && !values.empty())
        env->SetFloatArrayRegion(output, 0, static_cast<jsize>(values.size()), values.data());
    return output;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeDestroyBody(
    JNIEnv* env, jclass, jlong worldHandle, jlong body) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return JNI_FALSE;
    return world->destroyBody(static_cast<BodyHandle>(body)) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_newton_NewtonNative_nativeDestroyJoint(
    JNIEnv* env, jclass, jlong worldHandle, jlong joint) {
    NewtonWorld* world = worldFrom(worldHandle);
    if (!validWorld(env, world)) return JNI_FALSE;
    return world->destroyJoint(static_cast<keyflow::newton::JointHandle>(joint)) ? JNI_TRUE : JNI_FALSE;
}
