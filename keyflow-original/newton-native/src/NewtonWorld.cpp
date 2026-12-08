#include "NewtonWorld.h"

#include <algorithm>
#include <array>
#include <cmath>
#include <limits>
#include <stdexcept>
#include <utility>
#include <unordered_set>

namespace keyflow::newton {
namespace {
constexpr float kPi = 3.14159265358979323846f;
constexpr std::size_t kMaximumQueuedContacts = 4096;

b2Filter makeFilter(std::int32_t group, std::uint16_t mask, std::int16_t groupIndex,
                    bool disableCollision) {
    b2Filter filter;
    const auto safeGroup = std::clamp(group, 0, 4);
    filter.categoryBits = disableCollision ? 0 : static_cast<std::uint16_t>(1u << safeGroup);
    filter.maskBits = disableCollision ? 0 : static_cast<std::uint16_t>(mask & 0x001f);
    filter.groupIndex = groupIndex;
    return filter;
}

float signedArea(const std::vector<b2Body*>& bodies) {
    if (bodies.size() < 3) return 0.0f;
    float twiceArea = 0.0f;
    for (std::size_t i = 0; i < bodies.size(); ++i) {
        const b2Vec2 a = bodies[i]->GetWorldCenter();
        const b2Vec2 b = bodies[(i + 1) % bodies.size()]->GetWorldCenter();
        twiceArea += a.x * b.y - a.y * b.x;
    }
    return 0.5f * twiceArea;
}

struct RadialRayHit final : b2RayCastCallback {
    BodyHandle ignoredBody = 0;
    BodyHandle body = 0;
    b2Vec2 point{0.0f, 0.0f};
    b2Vec2 normal{0.0f, 0.0f};

    float ReportFixture(b2Fixture* fixture, const b2Vec2& hitPoint,
                        const b2Vec2& hitNormal, float fraction) override {
        if (!fixture || !fixture->GetBody()) return -1.0f;
        const BodyHandle candidate =
            static_cast<BodyHandle>(fixture->GetBody()->GetUserData().pointer);
        if (candidate == ignoredBody) return -1.0f;
        body = candidate;
        point = hitPoint;
        normal = hitNormal;
        return fraction; // clip to the nearest fixture on this radial ray.
    }
};

float cross2(const Vec2& a, const Vec2& b, const Vec2& c) {
    return (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x);
}
float polygonArea(const std::vector<Vec2>& points) {
    float twiceArea = 0.0f;
    for (std::size_t i = 0; i < points.size(); ++i) {
        const Vec2& a = points[i]; const Vec2& b = points[(i + 1) % points.size()];
        twiceArea += a.x * b.y - b.x * a.y;
    }
    return 0.5f * twiceArea;
}
bool onSegment(const Vec2& a, const Vec2& b, const Vec2& p) {
    constexpr float epsilon = 1.0e-5f;
    return p.x >= std::min(a.x,b.x)-epsilon && p.x <= std::max(a.x,b.x)+epsilon &&
           p.y >= std::min(a.y,b.y)-epsilon && p.y <= std::max(a.y,b.y)+epsilon;
}
bool segmentsIntersect(const Vec2& a, const Vec2& b, const Vec2& c, const Vec2& d) {
    constexpr float epsilon = 1.0e-5f;
    const float abC = cross2(a,b,c), abD = cross2(a,b,d);
    const float cdA = cross2(c,d,a), cdB = cross2(c,d,b);
    if (((abC > epsilon && abD < -epsilon) || (abC < -epsilon && abD > epsilon)) &&
        ((cdA > epsilon && cdB < -epsilon) || (cdA < -epsilon && cdB > epsilon))) return true;
    return (std::fabs(abC) <= epsilon && onSegment(a,b,c)) ||
           (std::fabs(abD) <= epsilon && onSegment(a,b,d)) ||
           (std::fabs(cdA) <= epsilon && onSegment(c,d,a)) ||
           (std::fabs(cdB) <= epsilon && onSegment(c,d,b));
}
bool pointInTriangle(const Vec2& p, const Vec2& a, const Vec2& b, const Vec2& c) {
    constexpr float epsilon = 1.0e-5f;
    return cross2(a,b,p) >= -epsilon && cross2(b,c,p) >= -epsilon &&
           cross2(c,a,p) >= -epsilon;
}

float overlapArea(const b2AABB& a, const b2AABB& b) {
    const float left = std::max(a.lowerBound.x, b.lowerBound.x);
    const float right = std::min(a.upperBound.x, b.upperBound.x);
    const float bottom = std::max(a.lowerBound.y, b.lowerBound.y);
    const float top = std::min(a.upperBound.y, b.upperBound.y);
    if (right <= left || top <= bottom) return 0.0f;
    return (right - left) * (top - bottom);
}

b2AABB fixtureBounds(const b2Fixture* fixture) {
    b2AABB result;
    result.lowerBound.Set(std::numeric_limits<float>::max(), std::numeric_limits<float>::max());
    result.upperBound.Set(-std::numeric_limits<float>::max(), -std::numeric_limits<float>::max());
    if (!fixture) return result;
    for (int32 child = 0; child < fixture->GetShape()->GetChildCount(); ++child) {
        const b2AABB& box = fixture->GetAABB(child);
        result.lowerBound = b2Min(result.lowerBound, box.lowerBound);
        result.upperBound = b2Max(result.upperBound, box.upperBound);
    }
    return result;
}
} // namespace

struct NewtonWorld::BodyRecord {
    BodyHandle handle = 0;
    BodyDesc desc{};
    b2Body* body = nullptr;
    b2Vec2 initialPosition{0.0f, 0.0f};
    float initialAngle = 0.0f;
    b2Vec2 initialVelocity{0.0f, 0.0f};
    float initialAngularVelocity = 0.0f;
    bool triggered = false;
    bool hasAEmaticTarget = false;
    b2Vec2 aEmaticTarget{0.0f, 0.0f};
    float aEmaticTargetAngle = 0.0f;
    float aEmaticTension = 1.0f;
    float aEmaticDamping = 0.2f;
    float elapsedSeconds = 0.0f;
    bool grenadeFired = false;
    std::unordered_set<BodyHandle> teleportedThisFrame;
};

struct NewtonWorld::JointRecord {
    JointHandle handle = 0;
    JointType type = JointType::Distance;
    b2Joint* native = nullptr;
    std::vector<b2Joint*> parts;
    std::vector<BodyHandle> blobBodies;
    float restArea = 0.0f;
    float stiffness = 0.0f;
    float damping = 0.0f;
};

NewtonWorld::NewtonWorld(const SolverSettings& settings)
    : settings_(settings), world_(b2Vec2(settings.gravityMetersPerSecond.x,
                                         settings.gravityMetersPerSecond.y)) {
    setSolverSettings(settings);
    world_.SetContactListener(this);
    world_.SetAllowSleeping(true);
    world_.SetContinuousPhysics(true);
    world_.SetWarmStarting(true);
}

NewtonWorld::~NewtonWorld() {
    clear();
    world_.SetContactListener(nullptr);
}

float NewtonWorld::clampFinite(float value, float minimum, float maximum, float fallback) {
    if (!std::isfinite(value)) return fallback;
    return std::clamp(value, minimum, maximum);
}

b2Vec2 NewtonWorld::toWorld(Vec2 pixels, float pixelsPerMeter) {
    const float ppm = std::max(1.0f, pixelsPerMeter);
    return b2Vec2(pixels.x / ppm, pixels.y / ppm);
}

Vec2 NewtonWorld::toPixels(const b2Vec2& meters, float pixelsPerMeter) {
    return Vec2{meters.x * pixelsPerMeter, meters.y * pixelsPerMeter};
}

float NewtonWorld::radians(float value) { return value * kPi / 180.0f; }
float NewtonWorld::degrees(float value) { return value * 180.0f / kPi; }

b2BodyType NewtonWorld::nativeBodyType(BodyType type) {
    switch (type) {
        case BodyType::Static: return b2_staticBody;
        case BodyType::Kinematic: return b2_kinematicBody;
        case BodyType::Dynamic:
        case BodyType::Dormant:
        case BodyType::AEmatic:
        case BodyType::Dead:
        case BodyType::TriggerMatic:
        default: return b2_dynamicBody;
    }
}

NewtonWorld::BodyRecord* NewtonWorld::findBody(BodyHandle handle) {
    for (auto& item : bodies_) if (item->handle == handle) return item.get();
    return nullptr;
}
const NewtonWorld::BodyRecord* NewtonWorld::findBody(BodyHandle handle) const {
    for (const auto& item : bodies_) if (item->handle == handle) return item.get();
    return nullptr;
}

BodyHandle NewtonWorld::createBody(const BodyDesc& desc) {
    if (settings_.pixelsPerMeter <= 0.0f || !std::isfinite(desc.positionPixels.x) ||
        !std::isfinite(desc.positionPixels.y) || !std::isfinite(desc.angleDegrees)) {
        return 0;
    }
    const BodyHandle handle = nextBodyHandle_++;
    auto record = std::make_unique<BodyRecord>();
    record->handle = handle;
    record->desc = desc;

    b2BodyDef definition;
    definition.type = nativeBodyType(desc.type);
    definition.position = toWorld(desc.positionPixels, settings_.pixelsPerMeter);
    definition.angle = radians(desc.angleDegrees);
    definition.linearDamping = clampFinite(desc.linearDamping, 0.0f, 1000.0f, 0.0f);
    definition.angularDamping = clampFinite(desc.angularDamping, 0.0f, 1000.0f, 0.0f);
    definition.gravityScale = (desc.type == BodyType::Dormant || desc.type == BodyType::TriggerMatic)
                                  ? 0.0f
                                  : clampFinite(desc.gravityScale, -1000.0f, 1000.0f, 1.0f);
    definition.fixedRotation = desc.fixedRotation;
    definition.allowSleep = true;
    definition.awake = true;
    definition.userData.pointer = static_cast<uintptr_t>(handle);

    record->body = world_.CreateBody(&definition);
    if (!record->body) return 0;
    record->initialPosition = record->body->GetPosition();
    record->initialAngle = record->body->GetAngle();
    record->initialVelocity = record->body->GetLinearVelocity();
    record->initialAngularVelocity = record->body->GetAngularVelocity();
    bodies_.push_back(std::move(record));
    return handle;
}

bool NewtonWorld::destroyBody(BodyHandle handle) {
    BodyRecord* record = findBody(handle);
    if (!record || !record->body) return false;

    for (auto it = joints_.begin(); it != joints_.end();) {
        auto& joint = **it;
        const bool references = std::find(joint.blobBodies.begin(), joint.blobBodies.end(), handle)
                                    != joint.blobBodies.end() ||
                                (joint.native && (joint.native->GetBodyA() == record->body ||
                                                  joint.native->GetBodyB() == record->body));
        if (references) {
            if (joint.native) world_.DestroyJoint(joint.native);
            for (b2Joint* part : joint.parts) if (part) world_.DestroyJoint(part);
            it = joints_.erase(it);
        } else {
            ++it;
        }
    }
    world_.DestroyBody(record->body);
    bodies_.erase(std::remove_if(bodies_.begin(), bodies_.end(),
        [handle](const auto& item) { return item->handle == handle; }), bodies_.end());
    return true;
}

bool NewtonWorld::addPolygonFixture(BodyHandle handle,
                                    const std::vector<Vec2>& localVerticesPixels,
                                    const FixtureDesc& desc) {
    BodyRecord* record = findBody(handle);
    if (!record || !record->body || localVerticesPixels.size() < 3 ||
        localVerticesPixels.size() > b2_maxPolygonVertices) return false;

    std::vector<b2Vec2> vertices;
    vertices.reserve(localVerticesPixels.size());
    for (const auto& vertex : localVerticesPixels) {
        if (!std::isfinite(vertex.x) || !std::isfinite(vertex.y)) return false;
        vertices.push_back(toWorld(vertex, settings_.pixelsPerMeter));
    }

    b2PolygonShape shape;
    shape.Set(vertices.data(), static_cast<int32>(vertices.size()));
    if (!shape.Validate()) return false;

    b2FixtureDef fixture;
    fixture.shape = &shape;
    const float density = desc.density < 0.0f ? record->desc.density : desc.density;
    const float friction = desc.friction < 0.0f ? record->desc.friction : desc.friction;
    const float restitution = desc.restitution < 0.0f ? record->desc.restitution : desc.restitution;
    fixture.density = clampFinite(density, 0.0f, 100000.0f, 1.0f);
    fixture.friction = clampFinite(friction, 0.0f, 10.0f, 0.3f);
    fixture.restitution = clampFinite(restitution, 0.0f, 1.0f, 0.0f);
    fixture.isSensor = desc.sensor || record->desc.type == BodyType::TriggerMatic;
    const auto group = desc.collisionGroup >= 0 ? desc.collisionGroup : record->desc.collisionGroup;
    const auto mask = desc.collidesWithMask != 0xffff ? desc.collidesWithMask : record->desc.collidesWithMask;
    const auto groupIndex = desc.collisionGroupIndex != 0 ? desc.collisionGroupIndex : record->desc.collisionGroupIndex;
    fixture.filter = makeFilter(group, mask, groupIndex, record->desc.type == BodyType::Dead);
    record->body->CreateFixture(&fixture);
    record->body->SetAwake(true);
    return true;
}

bool NewtonWorld::addCircleFixture(BodyHandle handle, float radiusPixels, Vec2 localCenterPixels,
                                   const FixtureDesc& desc) {
    BodyRecord* record = findBody(handle);
    if (!record || !record->body || !std::isfinite(radiusPixels) || radiusPixels <= 0.0f)
        return false;
    b2CircleShape shape;
    shape.m_radius = radiusPixels / settings_.pixelsPerMeter;
    shape.m_p = toWorld(localCenterPixels, settings_.pixelsPerMeter);
    b2FixtureDef fixture;
    fixture.shape = &shape;
    const float density = desc.density < 0.0f ? record->desc.density : desc.density;
    const float friction = desc.friction < 0.0f ? record->desc.friction : desc.friction;
    const float restitution = desc.restitution < 0.0f ? record->desc.restitution : desc.restitution;
    fixture.density = clampFinite(density, 0.0f, 100000.0f, 1.0f);
    fixture.friction = clampFinite(friction, 0.0f, 10.0f, 0.3f);
    fixture.restitution = clampFinite(restitution, 0.0f, 1.0f, 0.0f);
    fixture.isSensor = desc.sensor || record->desc.type == BodyType::TriggerMatic;
    const auto group = desc.collisionGroup >= 0 ? desc.collisionGroup : record->desc.collisionGroup;
    const auto mask = desc.collidesWithMask != 0xffff ? desc.collidesWithMask : record->desc.collidesWithMask;
    const auto groupIndex = desc.collisionGroupIndex != 0 ? desc.collisionGroupIndex : record->desc.collisionGroupIndex;
    fixture.filter = makeFilter(group, mask, groupIndex, record->desc.type == BodyType::Dead);
    record->body->CreateFixture(&fixture);
    record->body->SetAwake(true);
    return true;
}

bool NewtonWorld::addEdgeFixture(BodyHandle handle, Vec2 firstLocalPixels,
                                 Vec2 secondLocalPixels, const FixtureDesc& desc,
                                 bool oneSided) {
    BodyRecord* record = findBody(handle);
    if (!record || !record->body ||
        !std::isfinite(firstLocalPixels.x) || !std::isfinite(firstLocalPixels.y) ||
        !std::isfinite(secondLocalPixels.x) || !std::isfinite(secondLocalPixels.y))
        return false;
    const b2Vec2 v1 = toWorld(firstLocalPixels, settings_.pixelsPerMeter);
    const b2Vec2 v2 = toWorld(secondLocalPixels, settings_.pixelsPerMeter);
    if ((v2 - v1).LengthSquared() < 1.0e-8f) return false;
    b2EdgeShape shape;
    if (oneSided) {
        // Box2D's front face is on the right when looking from v1 to v2.
        // Extend the straight wall to provide valid ghost vertices at both ends.
        const b2Vec2 edge = v2 - v1;
        shape.SetOneSided(v1 - edge, v1, v2, v2 + edge);
    } else {
        shape.SetTwoSided(v1, v2);
    }
    b2FixtureDef fixture;
    fixture.shape = &shape;
    fixture.density = 0.0f;
    const float friction = desc.friction < 0.0f ? record->desc.friction : desc.friction;
    const float restitution = desc.restitution < 0.0f ? record->desc.restitution : desc.restitution;
    fixture.friction = clampFinite(friction, 0.0f, 10.0f, 0.3f);
    fixture.restitution = clampFinite(restitution, 0.0f, 1.0f, 0.0f);
    fixture.isSensor = desc.sensor;
    const auto group = desc.collisionGroup >= 0 ? desc.collisionGroup : record->desc.collisionGroup;
    const auto mask = desc.collidesWithMask != 0xffff ? desc.collidesWithMask : record->desc.collidesWithMask;
    const auto groupIndex = desc.collisionGroupIndex != 0 ? desc.collisionGroupIndex : record->desc.collisionGroupIndex;
    fixture.filter = makeFilter(group, mask, groupIndex, record->desc.type == BodyType::Dead);
    record->body->CreateFixture(&fixture);
    record->body->SetAwake(true);
    return true;
}

BodyHandle NewtonWorld::createBoundaryWalls(float widthPixels, float heightPixels,
                                      bool left, bool top, bool right, bool bottom,
                                      bool oneSided, float friction, float restitution) {
    if (!std::isfinite(widthPixels) || !std::isfinite(heightPixels) ||
        widthPixels < 1.0f || heightPixels < 1.0f ||
        (!left && !top && !right && !bottom)) return 0;

    BodyDesc bodyDesc;
    bodyDesc.type = BodyType::Static;
    bodyDesc.positionPixels = {0.0f, 0.0f};
    bodyDesc.density = 0.0f;
    const BodyHandle handle = createBody(bodyDesc);
    if (handle == 0) return 0;

    FixtureDesc fixture;
    fixture.density = 0.0f;
    fixture.friction = clampFinite(friction, 0.0f, 10.0f, 0.3f);
    fixture.restitution = clampFinite(restitution, 0.0f, 1.0f, 0.0f);

    // Each segment is oriented so its right-hand normal points into the comp.
    // This makes one-sided walls block bodies leaving the comp but permit entry.
    bool ok = true;
    if (bottom) ok = addEdgeFixture(handle, {widthPixels, 0.0f}, {0.0f, 0.0f},
                                    fixture, oneSided);
    if (ok && right) ok = addEdgeFixture(handle, {widthPixels, heightPixels},
                                         {widthPixels, 0.0f}, fixture, oneSided);
    if (ok && top) ok = addEdgeFixture(handle, {0.0f, heightPixels},
                                       {widthPixels, heightPixels}, fixture, oneSided);
    if (ok && left) ok = addEdgeFixture(handle, {0.0f, 0.0f},
                                        {0.0f, heightPixels}, fixture, oneSided);
    if (!ok) {
        destroyBody(handle);
        return 0;
    }
    return handle;
}

bool NewtonWorld::addConcavePolygonFixture(BodyHandle handle,
                                           const std::vector<Vec2>& localVerticesPixels,
                                           const FixtureDesc& desc) {
    BodyRecord* record = findBody(handle);
    if (!record || !record->body || localVerticesPixels.size() < 3 ||
        localVerticesPixels.size() > 4096) return false;
    std::vector<Vec2> contour;
    contour.reserve(localVerticesPixels.size());
    constexpr float duplicateEpsilonSquared = 1.0e-8f;
    for (const Vec2& point : localVerticesPixels) {
        if (!std::isfinite(point.x) || !std::isfinite(point.y)) return false;
        if (!contour.empty()) {
            const float dx = point.x - contour.back().x, dy = point.y - contour.back().y;
            if (dx * dx + dy * dy <= duplicateEpsilonSquared) continue;
        }
        contour.push_back(point);
    }
    if (contour.size() > 2) {
        const float dx = contour.front().x - contour.back().x;
        const float dy = contour.front().y - contour.back().y;
        if (dx * dx + dy * dy <= duplicateEpsilonSquared) contour.pop_back();
    }
    if (contour.size() < 3) return false;
    // Remove redundant collinear vertices before ear clipping.
    bool removed = true;
    while (removed && contour.size() > 3) {
        removed = false;
        for (std::size_t i = 0; i < contour.size(); ++i) {
            const Vec2& previous = contour[(i + contour.size() - 1) % contour.size()];
            const Vec2& current = contour[i];
            const Vec2& next = contour[(i + 1) % contour.size()];
            if (std::fabs(cross2(previous,current,next)) <= 1.0e-5f) {
                contour.erase(contour.begin() + static_cast<std::ptrdiff_t>(i));
                removed = true;
                break;
            }
        }
    }
    if (contour.size() < 3 || std::fabs(polygonArea(contour)) < 1.0e-5f) return false;
    // Newton's guide explicitly excludes self-intersecting contours. Reject
    // crossing or touching non-adjacent edges before attempting triangulation.
    for (std::size_t i = 0; i < contour.size(); ++i) {
        const std::size_t iNext = (i + 1) % contour.size();
        for (std::size_t j = i + 1; j < contour.size(); ++j) {
            const std::size_t jNext = (j + 1) % contour.size();
            if (i == j || iNext == j || jNext == i) continue;
            if (segmentsIntersect(contour[i],contour[iNext],contour[j],contour[jNext]))
                return false;
        }
    }
    if (polygonArea(contour) < 0.0f) std::reverse(contour.begin(), contour.end());

    std::vector<std::size_t> remaining(contour.size());
    for (std::size_t i = 0; i < remaining.size(); ++i) remaining[i] = i;
    std::vector<std::array<std::size_t, 3>> triangles;
    triangles.reserve(contour.size() - 2);
    std::size_t guard = 0;
    while (remaining.size() > 3 && guard++ < contour.size() * contour.size()) {
        bool clipped = false;
        for (std::size_t i = 0; i < remaining.size(); ++i) {
            const std::size_t previous = remaining[(i + remaining.size() - 1) % remaining.size()];
            const std::size_t current = remaining[i], next = remaining[(i + 1) % remaining.size()];
            const Vec2& a = contour[previous]; const Vec2& b = contour[current];
            const Vec2& c = contour[next];
            if (cross2(a,b,c) <= 1.0e-5f) continue;
            bool containsVertex = false;
            for (std::size_t candidate : remaining) {
                if (candidate == previous || candidate == current || candidate == next) continue;
                if (pointInTriangle(contour[candidate],a,b,c)) { containsVertex = true; break; }
            }
            if (containsVertex) continue;
            triangles.push_back({previous,current,next});
            remaining.erase(remaining.begin() + static_cast<std::ptrdiff_t>(i));
            clipped = true; break;
        }
        if (!clipped) return false;
    }
    if (remaining.size() != 3) return false;
    triangles.push_back({remaining[0],remaining[1],remaining[2]});

    std::vector<b2Fixture*> created;
    created.reserve(triangles.size());
    for (const auto& tri : triangles) {
        const std::vector<Vec2> piece{contour[tri[0]],contour[tri[1]],contour[tri[2]]};
        if (!addPolygonFixture(handle,piece,desc)) {
            for (b2Fixture* fixture : created) record->body->DestroyFixture(fixture);
            return false;
        }
        created.push_back(record->body->GetFixtureList());
    }
    record->body->ResetMassData();
    record->body->SetAwake(true);
    return true;
}

JointHandle NewtonWorld::createJoint(const JointDesc& desc) {
    if (desc.type == JointType::Blob) return 0;
    BodyRecord* recordA = findBody(desc.bodyA);
    BodyRecord* recordB = findBody(desc.bodyB);
    if (!recordA || !recordB || !recordA->body || !recordB->body ||
        recordA->body == recordB->body) return 0;

    b2Body* a = recordA->body;
    b2Body* b = recordB->body;
    const b2Vec2 anchorA = toWorld(desc.anchorA_pixels, settings_.pixelsPerMeter);
    const b2Vec2 anchorB = toWorld(desc.anchorB_pixels, settings_.pixelsPerMeter);
    const float ppm = settings_.pixelsPerMeter;
    const float stiffness = clampFinite(desc.stiffness, 0.0f, 1000000.0f, 0.0f);
    const float damping = clampFinite(desc.damping, 0.0f, 1000000.0f, 0.0f);
    b2Joint* native = nullptr;

    switch (desc.type) {
        case JointType::Distance:
        case JointType::Spring: {
            b2DistanceJointDef definition;
            definition.Initialize(a, b, anchorA, anchorB);
            if (desc.restLengthPixels > 0.0f) {
                definition.length = desc.restLengthPixels / ppm;
                definition.minLength = desc.minimumLengthPixels > 0.0f
                                           ? desc.minimumLengthPixels / ppm : definition.length;
                definition.maxLength = desc.maximumLengthPixels > 0.0f
                                           ? desc.maximumLengthPixels / ppm : definition.length;
            }
            definition.stiffness = desc.type == JointType::Spring ? stiffness : 0.0f;
            definition.damping = desc.type == JointType::Spring ? damping : 0.0f;
            definition.collideConnected = desc.collideConnected;
            native = world_.CreateJoint(&definition);
            break;
        }
        case JointType::Piston: {
            b2PrismaticJointDef definition;
            b2Vec2 axis(desc.axis.x, desc.axis.y);
            if (axis.LengthSquared() < 1.0e-8f) axis.Set(1.0f, 0.0f);
            axis.Normalize();
            definition.Initialize(a, b, anchorA, axis);
            definition.enableLimit = desc.enableLimit;
            definition.lowerTranslation = desc.lowerLimit / ppm;
            definition.upperTranslation = desc.upperLimit / ppm;
            definition.enableMotor = desc.enableMotor;
            definition.motorSpeed = desc.motorSpeed / ppm;
            definition.maxMotorForce = desc.maximumMotorForce;
            definition.collideConnected = desc.collideConnected;
            native = world_.CreateJoint(&definition);
            break;
        }
        case JointType::Pivot: {
            b2RevoluteJointDef definition;
            definition.Initialize(a, b, anchorA);
            definition.enableLimit = desc.enableLimit;
            definition.lowerAngle = radians(desc.lowerLimit);
            definition.upperAngle = radians(desc.upperLimit);
            definition.enableMotor = desc.enableMotor;
            definition.motorSpeed = radians(desc.motorSpeed);
            definition.maxMotorTorque = desc.maximumMotorForce;
            definition.collideConnected = desc.collideConnected;
            native = world_.CreateJoint(&definition);
            break;
        }
        case JointType::Weld: {
            b2WeldJointDef definition;
            definition.Initialize(a, b, anchorA);
            definition.stiffness = stiffness;
            definition.damping = damping;
            definition.collideConnected = desc.collideConnected;
            native = world_.CreateJoint(&definition);
            break;
        }
        case JointType::Wheel: {
            b2WheelJointDef definition;
            b2Vec2 axis(desc.axis.x, desc.axis.y);
            if (axis.LengthSquared() < 1.0e-8f) axis.Set(1.0f, 0.0f);
            axis.Normalize();
            definition.Initialize(a, b, anchorA, axis);
            definition.enableLimit = desc.enableLimit;
            definition.lowerTranslation = desc.lowerLimit / ppm;
            definition.upperTranslation = desc.upperLimit / ppm;
            definition.enableMotor = desc.enableMotor;
            definition.motorSpeed = radians(desc.motorSpeed);
            definition.maxMotorTorque = desc.maximumMotorForce;
            definition.stiffness = stiffness;
            definition.damping = damping;
            definition.collideConnected = desc.collideConnected;
            native = world_.CreateJoint(&definition);
            break;
        }
        case JointType::Blob:
        default:
            return 0;
    }
    if (!native) return 0;
    auto record = std::make_unique<JointRecord>();
    record->handle = nextJointHandle_++;
    record->type = desc.type;
    record->native = native;
    const JointHandle result = record->handle;
    joints_.push_back(std::move(record));
    return result;
}

JointHandle NewtonWorld::createBlobJoint(const std::vector<BodyHandle>& orderedBodies,
                                         float tension, float damping, bool collideConnected) {
    if (orderedBodies.size() < 3) return 0;
    std::vector<b2Body*> nativeBodies;
    nativeBodies.reserve(orderedBodies.size());
    for (BodyHandle handle : orderedBodies) {
        BodyRecord* record = findBody(handle);
        if (!record || !record->body) return 0;
        nativeBodies.push_back(record->body);
    }

    auto joint = std::make_unique<JointRecord>();
    joint->handle = nextJointHandle_++;
    joint->type = JointType::Blob;
    joint->blobBodies = orderedBodies;
    joint->restArea = signedArea(nativeBodies);
    joint->stiffness = clampFinite(tension, 0.0f, 10000.0f, 1.0f) * 100.0f;
    joint->damping = clampFinite(damping, 0.0f, 1000.0f, 0.2f) * 10.0f;

    for (std::size_t i = 0; i < nativeBodies.size(); ++i) {
        b2Body* a = nativeBodies[i];
        b2Body* b = nativeBodies[(i + 1) % nativeBodies.size()];
        b2DistanceJointDef definition;
        definition.Initialize(a, b, a->GetWorldCenter(), b->GetWorldCenter());
        definition.stiffness = joint->stiffness;
        definition.damping = joint->damping;
        definition.collideConnected = collideConnected;
        b2Joint* part = world_.CreateJoint(&definition);
        if (!part) {
            for (b2Joint* created : joint->parts) world_.DestroyJoint(created);
            return 0;
        }
        joint->parts.push_back(part);
    }
    const JointHandle result = joint->handle;
    joints_.push_back(std::move(joint));
    return result;
}

bool NewtonWorld::destroyJoint(JointHandle handle) {
    auto it = std::find_if(joints_.begin(), joints_.end(),
                           [handle](const auto& value) { return value->handle == handle; });
    if (it == joints_.end()) return false;
    if ((*it)->native) world_.DestroyJoint((*it)->native);
    for (b2Joint* part : (*it)->parts) if (part) world_.DestroyJoint(part);
    joints_.erase(it);
    return true;
}

bool NewtonWorld::setBodyTransformPixels(BodyHandle handle, Vec2 position, float angleDegrees) {
    BodyRecord* record = findBody(handle);
    if (!record || !record->body || !std::isfinite(position.x) ||
        !std::isfinite(position.y) || !std::isfinite(angleDegrees)) return false;
    record->body->SetTransform(toWorld(position, settings_.pixelsPerMeter), radians(angleDegrees));
    record->body->SetAwake(true);
    return true;
}

bool NewtonWorld::setBodyVelocityPixels(BodyHandle handle, Vec2 velocity, float angularVelocityDegrees) {
    BodyRecord* record = findBody(handle);
    if (!record || !record->body || !std::isfinite(velocity.x) ||
        !std::isfinite(velocity.y) || !std::isfinite(angularVelocityDegrees)) return false;
    record->body->SetLinearVelocity(toWorld(velocity, settings_.pixelsPerMeter));
    record->body->SetAngularVelocity(radians(angularVelocityDegrees));
    record->body->SetAwake(true);
    return true;
}

bool NewtonWorld::setBodyType(BodyHandle handle, BodyType type) {
    BodyRecord* record = findBody(handle);
    if (!record || !record->body) return false;
    record->desc.type = type;
    record->body->SetType(nativeBodyType(type));
    const float gravityScale = (type == BodyType::Dormant || type == BodyType::TriggerMatic)
                                   ? 0.0f
                                   : clampFinite(record->desc.gravityScale, -1000.0f, 1000.0f, 1.0f);
    record->body->SetGravityScale(gravityScale);
    for (b2Fixture* fixture = record->body->GetFixtureList(); fixture; fixture = fixture->GetNext()) {
        fixture->SetSensor(type == BodyType::TriggerMatic && !record->triggered);
        b2Filter filter = fixture->GetFilterData();
        if (type == BodyType::Dead) {
            filter.categoryBits = 0;
            filter.maskBits = 0;
        } else if (record->desc.collisionGroup >= 0 && record->desc.collisionGroup < 5) {
            filter.categoryBits = static_cast<std::uint16_t>(1u << record->desc.collisionGroup);
            filter.maskBits = record->desc.collidesWithMask;
        }
        fixture->SetFilterData(filter);
    }
    record->body->SetAwake(true);
    return true;
}

bool NewtonWorld::setAEmaticTargetPixels(BodyHandle handle, Vec2 position, float angleDegrees,
                                         float tension, float damping) {
    BodyRecord* record = findBody(handle);
    if (!record || !record->body || record->desc.type != BodyType::AEmatic ||
        !std::isfinite(position.x) || !std::isfinite(position.y) || !std::isfinite(angleDegrees))
        return false;
    record->aEmaticTarget = toWorld(position, settings_.pixelsPerMeter);
    record->aEmaticTargetAngle = radians(angleDegrees);
    record->aEmaticTension = clampFinite(tension, 0.0f, 1000.0f, 1.0f) * 10.0f;
    record->aEmaticDamping = clampFinite(damping, 0.0f, 1000.0f, 0.2f) * 10.0f;
    record->hasAEmaticTarget = true;
    record->body->SetAwake(true);
    return true;
}

bool NewtonWorld::setMagnetism(BodyHandle handle, const MagnetismSettings& settings) {
    BodyRecord* record = findBody(handle);
    if (!record) return false;
    record->desc.magnetism = settings;
    record->desc.magnetism.intensity = clampFinite(settings.intensity, 0.0f, 1.0e6f, 0.0f);
    record->desc.magnetism.distancePixels = clampFinite(settings.distancePixels, 0.0f, 1.0e7f, 0.0f);
    return true;
}
bool NewtonWorld::setWaterlike(BodyHandle handle, const WaterlikeSettings& settings) {
    BodyRecord* record = findBody(handle);
    if (!record) return false;
    record->desc.waterlike.enabled = settings.enabled;
    record->desc.waterlike.density = clampFinite(settings.density, 0.0f, 1.0e5f, 1.0f);
    record->desc.waterlike.dragFactor = clampFinite(settings.dragFactor, 0.0f, 1.0e4f, 1.0f);
    record->desc.waterlike.liftFactor = clampFinite(settings.liftFactor, 0.0f, 1.0e4f, 1.0f);
    return true;
}
bool NewtonWorld::setGrenade(BodyHandle handle, const GrenadeSettings& settings) {
    BodyRecord* record = findBody(handle);
    if (!record) return false;
    record->desc.grenade = settings;
    record->desc.grenade.blastDelaySeconds = clampFinite(settings.blastDelaySeconds, 0.0f, 1.0e6f, 0.0f);
    record->desc.grenade.radiusPixels = clampFinite(settings.radiusPixels, 0.0f, 1.0e7f, 0.0f);
    record->desc.grenade.intensity = clampFinite(settings.intensity, 0.0f, 1.0e7f, 0.0f);
    record->desc.grenade.rayCount = std::clamp(settings.rayCount, 1, 512);
    record->grenadeFired = false;
    return true;
}
bool NewtonWorld::setTeleport(BodyHandle handle, const TeleportSettings& settings) {
    BodyRecord* record = findBody(handle);
    if (!record) return false;
    record->desc.teleport = settings;
    record->desc.teleport.velocityFactor = clampFinite(settings.velocityFactor, -1000.0f, 1000.0f, 1.0f);
    return true;
}

bool NewtonWorld::triggerGrenade(BodyHandle handle) {
    BodyRecord* record = findBody(handle);
    if (!record || !record->body || !record->desc.grenade.enabled) return false;
    explode(*record);
    record->grenadeFired = true;
    return true;
}

void NewtonWorld::setSolverSettings(const SolverSettings& settings) {
    settings_.pixelsPerMeter = clampFinite(settings.pixelsPerMeter, 1.0f, 100000.0f, 100.0f);
    settings_.timeDivider = clampFinite(settings.timeDivider, 0.01f, 1000.0f, 1.0f);
    settings_.collisionTolerance = clampFinite(settings.collisionTolerance, 0.0f, 100.0f, 50.0f);
    settings_.substeps = std::clamp(settings.substeps, 1, 32);
    settings_.velocityIterations = std::clamp(settings.velocityIterations, 1, 32);
    settings_.positionIterations = std::clamp(settings.positionIterations, 1, 32);
    settings_.gravityMetersPerSecond.x = clampFinite(settings.gravityMetersPerSecond.x, -1.0e4f, 1.0e4f, 0.0f);
    settings_.gravityMetersPerSecond.y = clampFinite(settings.gravityMetersPerSecond.y, -1.0e4f, 1.0e4f, -9.81f);
    world_.SetGravity(b2Vec2(settings_.gravityMetersPerSecond.x, settings_.gravityMetersPerSecond.y));
}
SolverSettings NewtonWorld::solverSettings() const { return settings_; }
void NewtonWorld::setGravity(Vec2 gravity) {
    settings_.gravityMetersPerSecond.x = clampFinite(gravity.x, -1.0e4f, 1.0e4f, 0.0f);
    settings_.gravityMetersPerSecond.y = clampFinite(gravity.y, -1.0e4f, 1.0e4f, -9.81f);
    world_.SetGravity(b2Vec2(settings_.gravityMetersPerSecond.x, settings_.gravityMetersPerSecond.y));
}

void NewtonWorld::applyMagnetism() {
    for (const auto& sourceOwner : bodies_) {
        const BodyRecord& source = *sourceOwner;
        const auto& magnet = source.desc.magnetism;
        if (!source.body || !magnet.enabled || magnet.distancePixels <= 0.0f ||
            magnet.intensity <= 0.0f) continue;
        const float range = magnet.distancePixels / settings_.pixelsPerMeter;
        for (const auto& targetOwner : bodies_) {
            BodyRecord& target = *targetOwner;
            if (!target.body || target.handle == source.handle || !target.desc.magnetism.accepts ||
                target.body->GetType() != b2_dynamicBody) continue;
            b2Vec2 delta = target.body->GetWorldCenter() - source.body->GetWorldCenter();
            const float distance = delta.Length();
            if (distance <= 1.0e-5f || distance >= range) continue;
            delta *= 1.0f / distance;
            const float falloff = 1.0f - distance / range;
            const float sign = magnet.type == MagnetismType::Repel ? -1.0f : 1.0f;
            target.body->ApplyForceToCenter(sign * magnet.intensity * falloff * delta, true);
        }
    }
}

void NewtonWorld::applyWaterlike() {
    for (b2Contact* contact = world_.GetContactList(); contact; contact = contact->GetNext()) {
        if (!contact->IsTouching()) continue;
        b2Fixture* fixtureA = contact->GetFixtureA();
        b2Fixture* fixtureB = contact->GetFixtureB();
        if (!fixtureA || !fixtureB) continue;
        // Box2D user data carries stable Newton body handles, never owning pointers.
        const BodyHandle handleA = static_cast<BodyHandle>(fixtureA->GetBody()->GetUserData().pointer);
        const BodyHandle handleB = static_cast<BodyHandle>(fixtureB->GetBody()->GetUserData().pointer);
        BodyRecord* recordA = findBody(handleA);
        BodyRecord* recordB = findBody(handleB);
        if (!recordA || !recordB) continue;
        BodyRecord* water = recordA->desc.waterlike.enabled ? recordA :
                            (recordB->desc.waterlike.enabled ? recordB : nullptr);
        BodyRecord* other = water == recordA ? recordB : (water == recordB ? recordA : nullptr);
        if (!water || !other || !other->body || other->body->GetType() != b2_dynamicBody) continue;
        b2Fixture* waterFixture = water == recordA ? fixtureA : fixtureB;
        b2Fixture* otherFixture = other == recordA ? fixtureA : fixtureB;
        const b2AABB waterBounds = fixtureBounds(waterFixture);
        const b2AABB otherBounds = fixtureBounds(otherFixture);
        const float area = overlapArea(waterBounds, otherBounds);
        const float otherArea = std::max(1.0e-4f,
            (otherBounds.upperBound.x - otherBounds.lowerBound.x) *
            (otherBounds.upperBound.y - otherBounds.lowerBound.y));
        if (area <= 0.0f) continue;
        const float submerged = std::clamp(area / otherArea, 0.0f, 1.0f);
        const b2Vec2 gravity = world_.GetGravity();
        const float gravityMagnitude = gravity.Length();
        if (gravityMagnitude > 1.0e-4f) {
            b2Vec2 buoyancyDirection = -gravity;
            buoyancyDirection *= (1.0f / gravityMagnitude);
            const b2Vec2 buoyancy = (water->desc.waterlike.density * area * gravityMagnitude) *
                                    buoyancyDirection;
            other->body->ApplyForceToCenter(buoyancy, true);
        }
        const b2Vec2 velocity = other->body->GetLinearVelocity();
        const float mass = other->body->GetMass();
        other->body->ApplyForceToCenter(
            -water->desc.waterlike.dragFactor * mass * submerged * velocity, true);
        const b2Vec2 liftDirection(velocity.y, -velocity.x);
        other->body->ApplyForceToCenter(
            water->desc.waterlike.liftFactor * mass * submerged * liftDirection, true);
    }
}

void NewtonWorld::applyAEmatic(float dt) {
    (void)dt;
    for (auto& owner : bodies_) {
        BodyRecord& record = *owner;
        if (!record.body || record.desc.type != BodyType::AEmatic || !record.hasAEmaticTarget ||
            record.body->GetType() != b2_dynamicBody) continue;
        const b2Vec2 positionError = record.aEmaticTarget - record.body->GetPosition();
        const b2Vec2 force = record.aEmaticTension * positionError -
                             record.aEmaticDamping * record.body->GetLinearVelocity();
        record.body->ApplyForceToCenter(record.body->GetMass() * force, true);

        float angleError = record.aEmaticTargetAngle - record.body->GetAngle();
        while (angleError > kPi) angleError -= 2.0f * kPi;
        while (angleError < -kPi) angleError += 2.0f * kPi;
        const float torque = record.aEmaticTension * angleError -
                             record.aEmaticDamping * record.body->GetAngularVelocity();
        record.body->ApplyTorque(torque * std::max(record.body->GetInertia(), 0.01f), true);
    }
}

void NewtonWorld::applyBlobConstraints(float dt) {
    (void)dt;
    for (const auto& owner : joints_) {
        const JointRecord& joint = *owner;
        if (joint.type != JointType::Blob || joint.blobBodies.size() < 3) continue;
        std::vector<BodyRecord*> records;
        std::vector<b2Body*> nativeBodies;
        records.reserve(joint.blobBodies.size());
        nativeBodies.reserve(joint.blobBodies.size());
        bool valid = true;
        for (BodyHandle handle : joint.blobBodies) {
            BodyRecord* record = findBody(handle);
            if (!record || !record->body || record->body->GetType() != b2_dynamicBody) {
                valid = false;
                break;
            }
            records.push_back(record);
            nativeBodies.push_back(record->body);
        }
        if (!valid) continue;
        const float currentArea = signedArea(nativeBodies);
        const float areaError = joint.restArea - currentArea;
        if (std::fabs(areaError) < 1.0e-6f) continue;
        const std::size_t count = nativeBodies.size();
        for (std::size_t i = 0; i < count; ++i) {
            const b2Vec2 previous = nativeBodies[(i + count - 1) % count]->GetWorldCenter();
            const b2Vec2 next = nativeBodies[(i + 1) % count]->GetWorldCenter();
            const b2Vec2 gradient(0.5f * (next.y - previous.y),
                                  0.5f * (previous.x - next.x));
            const float velocityAlongGradient = b2Dot(nativeBodies[i]->GetLinearVelocity(), gradient);
            const b2Vec2 force = joint.stiffness * areaError * gradient -
                                 joint.damping * velocityAlongGradient * gradient;
            nativeBodies[i]->ApplyForceToCenter(force, true);
        }
    }
}

void NewtonWorld::processTriggeredBodies() {
    std::sort(pendingActivation_.begin(), pendingActivation_.end());
    pendingActivation_.erase(std::unique(pendingActivation_.begin(), pendingActivation_.end()),
                             pendingActivation_.end());
    for (BodyHandle handle : pendingActivation_) {
        BodyRecord* record = findBody(handle);
        if (!record || !record->body || record->triggered) continue;
        if (record->desc.type == BodyType::Dormant) {
            record->triggered = true;
            record->body->SetGravityScale(record->desc.gravityScale);
            record->body->SetAwake(true);
        } else if (record->desc.type == BodyType::TriggerMatic) {
            record->triggered = true;
            record->body->SetType(b2_kinematicBody);
            for (b2Fixture* fixture = record->body->GetFixtureList(); fixture; fixture = fixture->GetNext())
                fixture->SetSensor(false);
            record->body->SetAwake(true);
        }
    }
    pendingActivation_.clear();
}

void NewtonWorld::processTeleports() {
    for (const auto& pair : pendingTeleportPairs_) {
        BodyRecord* portal = findBody(pair.first);
        BodyRecord* traveler = findBody(pair.second);
        if (!portal || !traveler || !portal->body || !traveler->body ||
            !traveler->desc.teleport.teleportable) continue;

        const TeleportSettings& config = traveler->desc.teleport;
        const BodyHandle selectedDestination = portal->desc.teleport.destinationBody
                                                   ? portal->desc.teleport.destinationBody
                                                   : config.destinationBody;
        BodyRecord* destination = selectedDestination ? findBody(selectedDestination) : portal;
        if (!destination || !destination->body) continue;
        const b2Vec2 initialDestination = destination->initialPosition;
        const b2Vec2 currentDestination = destination->body->GetPosition();
        const b2Vec2 destinationPosition =
            config.useDestinationInitialPosition ? initialDestination : currentDestination;
        const float destinationAngle = config.useInitialRotation
                                           ? traveler->initialAngle : traveler->body->GetAngle();

        b2Vec2 velocity = traveler->body->GetLinearVelocity();
        float angularVelocity = traveler->body->GetAngularVelocity();
        switch (std::clamp(config.linearVelocityMode, 0, 3)) {
            case 0: velocity = traveler->initialVelocity; break;
            case 1: break;
            case 2: velocity = destination->initialVelocity; break;
            case 3: velocity = destination->body->GetLinearVelocity(); break;
        }
        switch (std::clamp(config.angularVelocityMode, 0, 3)) {
            case 0: angularVelocity = traveler->initialAngularVelocity; break;
            case 1: break;
            case 2: angularVelocity = destination->initialAngularVelocity; break;
            case 3: angularVelocity = destination->body->GetAngularVelocity(); break;
        }
        const float linearFactor = config.velocityFactor;
        const float angularFactor = config.velocityFactor *
            ((portal->desc.teleport.portal && portal->desc.teleport.invertAngularVelocity) ? -1.0f : 1.0f);
        traveler->body->SetTransform(destinationPosition, destinationAngle);
        traveler->body->SetLinearVelocity(linearFactor * velocity);
        traveler->body->SetAngularVelocity(angularFactor * angularVelocity);
        traveler->body->SetAwake(true);
    }
    pendingTeleportPairs_.clear();
}

void NewtonWorld::explode(BodyRecord& record) {
    if (!record.body || record.desc.grenade.radiusPixels <= 0.0f ||
        record.desc.grenade.intensity <= 0.0f) return;

    const b2Vec2 center = record.body->GetWorldCenter();
    const float radius = record.desc.grenade.radiusPixels / settings_.pixelsPerMeter;
    const int rayCount = std::clamp(record.desc.grenade.rayCount, 1, 512);
    const float impulsePerRay = record.desc.grenade.intensity / static_cast<float>(rayCount);

    // Newton exposes a configurable ray count. Each ray contributes a share of
    // the blast impulse to its first visible dynamic body, preserving occlusion.
    for (int index = 0; index < rayCount; ++index) {
        const float angle = 2.0f * kPi * static_cast<float>(index) /
                            static_cast<float>(rayCount);
        const b2Vec2 direction(std::cos(angle), std::sin(angle));
        RadialRayHit hit;
        hit.ignoredBody = record.handle;
        world_.RayCast(&hit, center, center + radius * direction);

        BodyRecord* target = hit.body ? findBody(hit.body) : nullptr;
        if (!target || !target->body || target->body->GetType() != b2_dynamicBody) continue;

        const float distance = (hit.point - center).Length();
        const float falloff = std::clamp(1.0f - distance / radius, 0.0f, 1.0f);
        if (falloff <= 0.0f) continue;
        const b2Vec2 impulse = impulsePerRay * falloff * direction;
        target->body->ApplyLinearImpulse(impulse, hit.point, true);
    }
}

bool NewtonWorld::step(float frameDeltaSeconds) {
    if (!std::isfinite(frameDeltaSeconds) || frameDeltaSeconds <= 0.0f) return false;
    const float frameDt = std::clamp(frameDeltaSeconds, 1.0f / 1000.0f, 0.25f) /
                          settings_.timeDivider;
    const int steps = std::clamp(settings_.substeps, 1, 32);
    const float dt = frameDt / static_cast<float>(steps);
    const int velocityIterations = settings_.velocityIterations;
    // Newton exposes collision tolerance as a solver-quality control. In this
    // Box2D-backed port it adjusts position-solver work; the exact Newton solver
    // implementation is unavailable in the supplied compiled-only archive.
    const int toleranceIterations = std::clamp(
        3 + static_cast<int>(std::lround((50.0f - settings_.collisionTolerance) / 10.0f)),
        1, 12);
    const int positionIterations = std::max(settings_.positionIterations, toleranceIterations);

    for (int i = 0; i < steps; ++i) {
        for (auto& owner : bodies_) owner->elapsedSeconds += dt;
        for (auto& owner : bodies_) {
            BodyRecord& record = *owner;
            if (record.desc.grenade.enabled && !record.grenadeFired &&
                record.elapsedSeconds >= record.desc.grenade.blastDelaySeconds) {
                explode(record);
                record.grenadeFired = true;
            }
        }
        applyMagnetism();
        applyWaterlike();
        applyAEmatic(dt);
        applyBlobConstraints(dt);
        world_.Step(dt, velocityIterations, positionIterations);
        processTriggeredBodies();
        processTeleports();
    }
    return true;
}

std::optional<BodyState> NewtonWorld::bodyState(BodyHandle handle) const {
    const BodyRecord* record = findBody(handle);
    if (!record || !record->body) return std::nullopt;
    BodyState state;
    state.handle = handle;
    state.positionPixels = toPixels(record->body->GetPosition(), settings_.pixelsPerMeter);
    state.linearVelocityPixels = toPixels(record->body->GetLinearVelocity(), settings_.pixelsPerMeter);
    state.angleDegrees = degrees(record->body->GetAngle());
    state.angularVelocityDegrees = degrees(record->body->GetAngularVelocity());
    state.awake = record->body->IsAwake();
    state.triggered = record->triggered;
    state.hidden = record->desc.hidden;
    state.active = record->body->IsEnabled();
    return state;
}

std::vector<ContactEvent> NewtonWorld::drainContactEvents() {
    std::vector<ContactEvent> result;
    result.swap(contactEvents_);
    return result;
}

void NewtonWorld::BeginContact(b2Contact* contact) {
    if (!contact) return;
    b2Body* a = contact->GetFixtureA()->GetBody();
    b2Body* b = contact->GetFixtureB()->GetBody();
    if (!a || !b) return;
    const BodyHandle handleA = static_cast<BodyHandle>(a->GetUserData().pointer);
    const BodyHandle handleB = static_cast<BodyHandle>(b->GetUserData().pointer);
    if (contactEvents_.size() < kMaximumQueuedContacts) {
        b2WorldManifold manifold;
        contact->GetWorldManifold(&manifold);
        const Vec2 point = toPixels(manifold.points[0], settings_.pixelsPerMeter);
        contactEvents_.push_back(ContactEvent{handleA, handleB, true, point,
                                               Vec2{manifold.normal.x, manifold.normal.y}});
    }
    BodyRecord* recordA = findBody(handleA);
    BodyRecord* recordB = findBody(handleB);
    if (recordA && (recordA->desc.type == BodyType::Dormant ||
                    recordA->desc.type == BodyType::TriggerMatic)) pendingActivation_.push_back(handleA);
    if (recordB && (recordB->desc.type == BodyType::Dormant ||
                    recordB->desc.type == BodyType::TriggerMatic)) pendingActivation_.push_back(handleB);
    if (recordA && recordB) {
        if (recordA->desc.teleport.portal && recordB->desc.teleport.teleportable &&
            recordB->desc.teleport.triggerOnBeginContact) pendingTeleportPairs_.emplace_back(handleA, handleB);
        if (recordB->desc.teleport.portal && recordA->desc.teleport.teleportable &&
            recordA->desc.teleport.triggerOnBeginContact) pendingTeleportPairs_.emplace_back(handleB, handleA);
    }
}

void NewtonWorld::EndContact(b2Contact* contact) {
    if (!contact) return;
    b2Body* a = contact->GetFixtureA()->GetBody();
    b2Body* b = contact->GetFixtureB()->GetBody();
    if (!a || !b) return;
    if (contactEvents_.size() >= kMaximumQueuedContacts) return;
    const BodyHandle handleA = static_cast<BodyHandle>(a->GetUserData().pointer);
    const BodyHandle handleB = static_cast<BodyHandle>(b->GetUserData().pointer);
    contactEvents_.push_back(ContactEvent{handleA, handleB, false, {}, {}});
    BodyRecord* recordA = findBody(handleA);
    BodyRecord* recordB = findBody(handleB);
    if (recordA && recordB) {
        if (recordA->desc.teleport.portal && recordB->desc.teleport.teleportable &&
            !recordB->desc.teleport.triggerOnBeginContact) pendingTeleportPairs_.emplace_back(handleA, handleB);
        if (recordB->desc.teleport.portal && recordA->desc.teleport.teleportable &&
            !recordA->desc.teleport.triggerOnBeginContact) pendingTeleportPairs_.emplace_back(handleB, handleA);
    }
}

void NewtonWorld::PostSolve(b2Contact* contact, const b2ContactImpulse* impulse) {
    if (!contact || !impulse) return;
    b2Body* a = contact->GetFixtureA()->GetBody();
    b2Body* b = contact->GetFixtureB()->GetBody();
    if (!a || !b) return;
    const BodyHandle handleA = static_cast<BodyHandle>(a->GetUserData().pointer);
    const BodyHandle handleB = static_cast<BodyHandle>(b->GetUserData().pointer);
    const BodyRecord* recordA = findBody(handleA);
    const BodyRecord* recordB = findBody(handleB);
    if ((!recordA || !recordA->desc.exportContacts) &&
        (!recordB || !recordB->desc.exportContacts)) return;
    if (contactEvents_.size() >= kMaximumQueuedContacts) return;
    b2WorldManifold manifold;
    contact->GetWorldManifold(&manifold);
    contactEvents_.push_back(ContactEvent{handleA, handleB, true,
        toPixels(manifold.points[0], settings_.pixelsPerMeter),
        Vec2{manifold.normal.x, manifold.normal.y}});
}

void NewtonWorld::clear() {
    for (auto& joint : joints_) {
        if (joint->native) world_.DestroyJoint(joint->native);
        for (b2Joint* part : joint->parts) if (part) world_.DestroyJoint(part);
    }
    joints_.clear();
    for (auto& body : bodies_) if (body->body) world_.DestroyBody(body->body);
    bodies_.clear();
    contactEvents_.clear();
    pendingActivation_.clear();
    pendingTeleportPairs_.clear();
}

} // namespace keyflow::newton
