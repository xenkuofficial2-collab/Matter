#pragma once

#include <cstdint>
#include <memory>
#include <optional>
#include <vector>
#include "box2d/box2d.h"

namespace keyflow::newton {
using BodyHandle = std::uint64_t;
using JointHandle = std::uint64_t;

struct Vec2 { float x = 0.0f; float y = 0.0f; };

enum class BodyType : std::int32_t {
    Static = 0, Kinematic = 1, Dynamic = 2, Dormant = 3,
    AEmatic = 4, Dead = 5, TriggerMatic = 6
};
enum class JointType : std::int32_t {
    Distance = 0, Piston = 1, Pivot = 2, Weld = 3,
    Spring = 4, Wheel = 5, Blob = 6
};
enum class MagnetismType : std::int32_t { Attract = 0, Repel = 1 };

struct SolverSettings {
    Vec2 gravityMetersPerSecond{0.0f, -9.81f};
    float pixelsPerMeter = 100.0f;
    float timeDivider = 1.0f;
    float collisionTolerance = 50.0f;
    std::int32_t substeps = 2;
    std::int32_t velocityIterations = 8;
    std::int32_t positionIterations = 3;
};
struct MagnetismSettings {
    bool enabled = false;
    bool accepts = true;
    MagnetismType type = MagnetismType::Attract;
    float intensity = 0.0f;
    float distancePixels = 0.0f;
};
struct WaterlikeSettings {
    bool enabled = false;
    float density = 1.0f;
    float dragFactor = 1.0f;
    float liftFactor = 1.0f;
};
struct GrenadeSettings {
    bool enabled = false;
    float blastDelaySeconds = 0.0f;
    float radiusPixels = 0.0f;
    float intensity = 0.0f;
    std::int32_t rayCount = 24;
};
struct TeleportSettings {
    bool teleportable = false;
    bool portal = false;
    bool triggerOnBeginContact = true;
    BodyHandle destinationBody = 0;
    bool useDestinationInitialPosition = false;
    std::int32_t linearVelocityMode = 1;
    std::int32_t angularVelocityMode = 1;
    bool useInitialRotation = false;
    float velocityFactor = 1.0f;
    bool invertAngularVelocity = false;
};
struct BodyDesc {
    BodyType type = BodyType::Dynamic;
    Vec2 positionPixels{};
    float angleDegrees = 0.0f;
    float density = 1.0f;
    float friction = 0.3f;
    float restitution = 0.0f;
    float linearDamping = 0.0f;
    float angularDamping = 0.0f;
    float gravityScale = 1.0f;
    bool fixedRotation = false;
    bool hidden = false;
    bool exportContacts = false;
    std::int32_t collisionGroup = 0;
    std::uint16_t collidesWithMask = 0x001f;
    std::int16_t collisionGroupIndex = 0;
    MagnetismSettings magnetism{};
    WaterlikeSettings waterlike{};
    GrenadeSettings grenade{};
    TeleportSettings teleport{};
};
struct FixtureDesc {
    float density = -1.0f;
    float friction = -1.0f;
    float restitution = -1.0f;
    bool sensor = false;
    std::int32_t collisionGroup = -1;
    std::uint16_t collidesWithMask = 0xffff;
    std::int16_t collisionGroupIndex = 0;
};
struct JointDesc {
    JointType type = JointType::Distance;
    BodyHandle bodyA = 0;
    BodyHandle bodyB = 0;
    Vec2 anchorA_pixels{};
    Vec2 anchorB_pixels{};
    Vec2 axis{1.0f, 0.0f};
    float restLengthPixels = 0.0f;
    float minimumLengthPixels = 0.0f;
    float maximumLengthPixels = 0.0f;
    float lowerLimit = 0.0f;
    float upperLimit = 0.0f;
    bool enableLimit = false;
    bool enableMotor = false;
    float motorSpeed = 0.0f;
    float maximumMotorForce = 0.0f;
    float stiffness = 0.0f;
    float damping = 0.0f;
    bool collideConnected = false;
};
struct BodyState {
    BodyHandle handle = 0;
    Vec2 positionPixels{};
    Vec2 linearVelocityPixels{};
    float angleDegrees = 0.0f;
    float angularVelocityDegrees = 0.0f;
    bool awake = false;
    bool triggered = false;
    bool hidden = false;
    bool active = false;
};
struct ContactEvent {
    BodyHandle bodyA = 0;
    BodyHandle bodyB = 0;
    bool began = false;
    Vec2 pointPixels{};
    Vec2 normal{};
};

class NewtonWorld final : private b2ContactListener {
public:
    explicit NewtonWorld(const SolverSettings& settings = {});
    ~NewtonWorld();
    NewtonWorld(const NewtonWorld&) = delete;
    NewtonWorld& operator=(const NewtonWorld&) = delete;

    BodyHandle createBody(const BodyDesc& desc);
    bool destroyBody(BodyHandle handle);
    bool addPolygonFixture(BodyHandle body, const std::vector<Vec2>& localVerticesPixels,
                           const FixtureDesc& desc = {});
    // Triangulates a simple concave contour into convex Box2D fixtures.
    bool addConcavePolygonFixture(BodyHandle body, const std::vector<Vec2>& localVerticesPixels,
                                  const FixtureDesc& desc = {});
    bool addCircleFixture(BodyHandle body, float radiusPixels, Vec2 localCenterPixels = {},
                          const FixtureDesc& desc = {});
    bool addEdgeFixture(BodyHandle body, Vec2 firstLocalPixels, Vec2 secondLocalPixels,
                        const FixtureDesc& desc = {}, bool oneSided = false);
    // Creates selected composition-boundary walls on a static body. In one-sided mode
    // the collision front faces the composition interior, so outside bodies may enter.
    BodyHandle createBoundaryWalls(float widthPixels, float heightPixels,
                                   bool left, bool top, bool right, bool bottom,
                                   bool oneSided, float friction, float restitution);

    JointHandle createJoint(const JointDesc& desc);
    JointHandle createBlobJoint(const std::vector<BodyHandle>& orderedBodies,
                                float tension, float damping, bool collideConnected = false);
    bool destroyJoint(JointHandle handle);

    bool setBodyTransformPixels(BodyHandle body, Vec2 position, float angleDegrees);
    bool setBodyVelocityPixels(BodyHandle body, Vec2 linearVelocity, float angularVelocityDegrees);
    bool setBodyType(BodyHandle body, BodyType type);
    bool setAEmaticTargetPixels(BodyHandle body, Vec2 position, float angleDegrees,
                                float tension, float damping);
    bool setMagnetism(BodyHandle body, const MagnetismSettings& settings);
    bool setWaterlike(BodyHandle body, const WaterlikeSettings& settings);
    bool setGrenade(BodyHandle body, const GrenadeSettings& settings);
    bool setTeleport(BodyHandle body, const TeleportSettings& settings);
    bool triggerGrenade(BodyHandle body);

    void setSolverSettings(const SolverSettings& settings);
    SolverSettings solverSettings() const;
    void setGravity(Vec2 gravityMetersPerSecond);
    bool step(float frameDeltaSeconds);
    std::optional<BodyState> bodyState(BodyHandle body) const;
    std::vector<ContactEvent> drainContactEvents();
    void clear();

private:
    struct BodyRecord;
    struct JointRecord;
    static b2Vec2 toWorld(Vec2 pixels, float pixelsPerMeter);
    static Vec2 toPixels(const b2Vec2& meters, float pixelsPerMeter);
    static float radians(float degrees);
    static float degrees(float radiansValue);
    static b2BodyType nativeBodyType(BodyType type);
    static float clampFinite(float value, float minimum, float maximum, float fallback);
    BodyRecord* findBody(BodyHandle handle);
    const BodyRecord* findBody(BodyHandle handle) const;
    void applyMagnetism();
    void applyWaterlike();
    void applyAEmatic(float dt);
    void applyBlobConstraints(float dt);
    void processTriggeredBodies();
    void processTeleports();
    void explode(BodyRecord& record);
    void BeginContact(b2Contact* contact) override;
    void EndContact(b2Contact* contact) override;
    void PostSolve(b2Contact* contact, const b2ContactImpulse* impulse) override;

    SolverSettings settings_;
    b2World world_;
    BodyHandle nextBodyHandle_ = 1;
    JointHandle nextJointHandle_ = 1;
    std::vector<std::unique_ptr<BodyRecord>> bodies_;
    std::vector<std::unique_ptr<JointRecord>> joints_;
    std::vector<ContactEvent> contactEvents_;
    std::vector<BodyHandle> pendingActivation_;
    std::vector<std::pair<BodyHandle, BodyHandle>> pendingTeleportPairs_;
};
} // namespace keyflow::newton
