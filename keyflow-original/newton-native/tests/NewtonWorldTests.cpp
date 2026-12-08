#include "NewtonWorld.h"

#include <cmath>
#include <cstdlib>
#include <iostream>
#include <string>

using namespace keyflow::newton;

namespace {
void require(bool condition, const std::string& message) {
    if (!condition) {
        std::cerr << "FAIL: " << message << std::endl;
        std::exit(1);
    }
}
void gravityAndStaticBody() {
    SolverSettings settings;
    settings.gravityMetersPerSecond = {0.0f, -9.81f};
    settings.pixelsPerMeter = 100.0f;
    settings.substeps = 2;
    NewtonWorld world(settings);

    BodyDesc groundDesc;
    groundDesc.type = BodyType::Static;
    groundDesc.positionPixels = {0.0f, 0.0f};
    const BodyHandle ground = world.createBody(groundDesc);
    require(ground != 0, "static ground body is created");
    require(world.addEdgeFixture(ground, {-1000.0f, 0.0f}, {1000.0f, 0.0f}),
            "static ground edge fixture is created");

    BodyDesc ballDesc;
    ballDesc.type = BodyType::Dynamic;
    ballDesc.positionPixels = {0.0f, 500.0f};
    const BodyHandle ball = world.createBody(ballDesc);
    require(ball != 0, "dynamic ball body is created");
    require(world.addCircleFixture(ball, 20.0f), "dynamic circle fixture is created");

    const auto initialGround = world.bodyState(ground);
    const auto initialBall = world.bodyState(ball);
    require(initialGround.has_value() && initialBall.has_value(), "body states are readable");
    for (int i = 0; i < 180; ++i) require(world.step(1.0f / 60.0f), "physics frame steps");
    const auto finalGround = world.bodyState(ground);
    const auto finalBall = world.bodyState(ball);
    require(finalGround && finalBall, "final body states remain readable");
    const auto actualSettings = world.solverSettings();
    std::cerr << "gravity diagnostic: gY=" << actualSettings.gravityMetersPerSecond.y
              << " ppm=" << actualSettings.pixelsPerMeter
              << " initialY=" << initialBall->positionPixels.y
              << " initialAwake=" << initialBall->awake
              << " finalY=" << finalBall->positionPixels.y
              << " finalVy=" << finalBall->linearVelocityPixels.y
              << " finalAwake=" << finalBall->awake
              << " active=" << finalBall->active << std::endl;
    require(std::fabs(finalGround->positionPixels.y) < 0.01f, "static body remains fixed");
    std::cerr << "gravity diagnostic: initialY=" << initialBall->positionPixels.y
              << " finalY=" << finalBall->positionPixels.y
              << " finalVy=" << finalBall->linearVelocityPixels.y
              << " awake=" << finalBall->awake
              << " active=" << finalBall->active << std::endl;
    require(finalBall->positionPixels.y < initialBall->positionPixels.y - 100.0f,
            "dynamic body responds to gravity");
    require(finalBall->positionPixels.y > -5.0f, "ground contact prevents tunnelling through floor");
    const auto contacts = world.drainContactEvents();
    require(!contacts.empty(), "begin/end contact events are captured");
}
void compositionBoundaryWalls() {
    SolverSettings settings;
    settings.gravityMetersPerSecond = {0.0f, 0.0f};
    settings.pixelsPerMeter = 100.0f;
    settings.substeps = 4;

    // Verify every independently selectable edge has the correct one-sided
    // normal: bodies cannot leave through it, but may enter from outside.
    const auto verifyOneSided = [&](const std::string& name,
                                    bool left, bool top, bool right, bool bottom,
                                    Vec2 insidePosition, Vec2 outwardVelocity,
                                    Vec2 outsidePosition, Vec2 inwardVelocity,
                                    bool useX, bool lowSide, float extent) {
        NewtonWorld insideWorld(settings);
        const BodyHandle insideWalls = insideWorld.createBoundaryWalls(
            400.0f, 300.0f, left, top, right, bottom, true, 0.2f, 0.0f);
        require(insideWalls != 0, name + " one-sided wall is created");
        BodyDesc insideDesc;
        insideDesc.positionPixels = insidePosition;
        const BodyHandle insideBall = insideWorld.createBody(insideDesc);
        require(insideBall != 0 && insideWorld.addCircleFixture(insideBall, 10.0f),
                name + " inside test fixture is created");
        require(insideWorld.setBodyVelocityPixels(insideBall, outwardVelocity, 0.0f),
                name + " outward velocity is set");
        for (int i = 0; i < 120; ++i)
            require(insideWorld.step(1.0f / 120.0f), name + " inside test steps");
        const auto insideState = insideWorld.bodyState(insideBall);
        require(insideState.has_value(), name + " inside body state is readable");
        const float insideCoordinate = useX ? insideState->positionPixels.x
                                            : insideState->positionPixels.y;
        require(lowSide ? insideCoordinate >= 8.0f : insideCoordinate <= extent - 8.0f,
                name + " one-sided wall blocks exit from the composition");

        NewtonWorld entryWorld(settings);
        const BodyHandle entryWalls = entryWorld.createBoundaryWalls(
            400.0f, 300.0f, left, top, right, bottom, true, 0.2f, 0.0f);
        require(entryWalls != 0, name + " outside-entry wall is created");
        BodyDesc outsideDesc;
        outsideDesc.positionPixels = outsidePosition;
        const BodyHandle enteringBall = entryWorld.createBody(outsideDesc);
        require(enteringBall != 0 && entryWorld.addCircleFixture(enteringBall, 10.0f),
                name + " outside-entry fixture is created");
        require(entryWorld.setBodyVelocityPixels(enteringBall, inwardVelocity, 0.0f),
                name + " inward velocity is set");
        for (int i = 0; i < 60; ++i)
            require(entryWorld.step(1.0f / 120.0f), name + " outside-entry steps");
        const auto enteringState = entryWorld.bodyState(enteringBall);
        require(enteringState.has_value(), name + " entering body state is readable");
        const float entryCoordinate = useX ? enteringState->positionPixels.x
                                           : enteringState->positionPixels.y;
        require(lowSide ? entryCoordinate > 10.0f : entryCoordinate < extent - 10.0f,
                name + " one-sided wall allows entry from outside");
    };

    verifyOneSided("left", true, false, false, false,
                   {35.0f, 150.0f}, {-300.0f, 0.0f},
                   {-35.0f, 150.0f}, {300.0f, 0.0f}, true, true, 400.0f);
    verifyOneSided("right", false, false, true, false,
                   {365.0f, 150.0f}, {300.0f, 0.0f},
                   {435.0f, 150.0f}, {-300.0f, 0.0f}, true, false, 400.0f);
    verifyOneSided("top", false, true, false, false,
                   {200.0f, 265.0f}, {0.0f, 300.0f},
                   {200.0f, 335.0f}, {0.0f, -300.0f}, false, false, 300.0f);
    verifyOneSided("bottom", false, false, false, true,
                   {200.0f, 35.0f}, {0.0f, -300.0f},
                   {200.0f, -35.0f}, {0.0f, 300.0f}, false, true, 300.0f);

    NewtonWorld twoSidedWorld(settings);
    const BodyHandle twoSidedWalls = twoSidedWorld.createBoundaryWalls(
        400.0f, 300.0f, false, false, false, true, false, 0.2f, 0.0f);
    require(twoSidedWalls != 0, "two-sided composition bottom wall is created");
    BodyDesc reverseDesc;
    reverseDesc.positionPixels = {200.0f, -35.0f};
    const BodyHandle reverseBall = twoSidedWorld.createBody(reverseDesc);
    require(reverseBall != 0 && twoSidedWorld.addCircleFixture(reverseBall, 10.0f),
            "two-sided comparison fixture is created");
    require(twoSidedWorld.setBodyVelocityPixels(reverseBall, {0.0f, 300.0f}, 0.0f),
            "two-sided comparison velocity is set");
    for (int i = 0; i < 60; ++i)
        require(twoSidedWorld.step(1.0f / 120.0f), "two-sided comparison steps");
    const auto reverseState = twoSidedWorld.bodyState(reverseBall);
    require(reverseState && reverseState->positionPixels.y < 0.0f,
            "two-sided wall blocks entry from outside");
}

void concaveContourTriangulation() {
    SolverSettings settings; settings.gravityMetersPerSecond = {0.0f,-9.81f};
    NewtonWorld world(settings);
    BodyDesc outlineDesc; outlineDesc.type = BodyType::Static;
    const BodyHandle outline = world.createBody(outlineDesc);
    require(outline != 0, "concave outline body is created");
    const std::vector<Vec2> lShape{{0,0},{200,0},{200,50},{50,50},{50,200},{0,200}};
    require(world.addConcavePolygonFixture(outline,lShape),
            "simple concave L contour triangulates into convex fixtures");
    BodyDesc ballDesc; ballDesc.positionPixels = {150,300};
    const BodyHandle ball = world.createBody(ballDesc);
    require(ball != 0 && world.addCircleFixture(ball,10), "concave contour test ball is created");
    for (int i=0;i<240;++i) require(world.step(1.0f/60.0f),"concave contour frame steps");
    const auto state = world.bodyState(ball);
    require(state.has_value(),"concave contour test body state is readable");
    require(state->positionPixels.y > 35.0f && state->positionPixels.y < 100.0f,
            "concave notch remains empty instead of becoming a convex-hull wall");
    const BodyHandle invalid = world.createBody(outlineDesc);
    const std::vector<Vec2> bowtie{{0,0},{100,100},{0,100},{100,0},{60,150}};
    require(!world.addConcavePolygonFixture(invalid,bowtie),
            "self-intersecting contours are rejected rather than silently mis-shaped");
}

void jointConstraint() {
    SolverSettings settings;
    settings.gravityMetersPerSecond = {0.0f, 0.0f};
    NewtonWorld world(settings);
    BodyDesc aDesc;
    aDesc.type = BodyType::Static;
    aDesc.positionPixels = {0.0f, 0.0f};
    BodyDesc bDesc;
    bDesc.type = BodyType::Dynamic;
    bDesc.positionPixels = {200.0f, 0.0f};
    const BodyHandle a = world.createBody(aDesc);
    const BodyHandle b = world.createBody(bDesc);
    require(world.addCircleFixture(a, 10.0f), "joint anchor A fixture");
    require(world.addCircleFixture(b, 10.0f), "joint anchor B fixture");
    JointDesc joint;
    joint.type = JointType::Distance;
    joint.bodyA = a;
    joint.bodyB = b;
    joint.anchorA_pixels = {0.0f, 0.0f};
    joint.anchorB_pixels = {200.0f, 0.0f};
    joint.restLengthPixels = 200.0f;
    const JointHandle id = world.createJoint(joint);
    require(id != 0, "distance joint is created");
    world.setBodyVelocityPixels(b, {500.0f, 0.0f}, 0.0f);
    for (int i = 0; i < 120; ++i) world.step(1.0f / 60.0f);
    const auto stateA = world.bodyState(a);
    const auto stateB = world.bodyState(b);
    require(stateA && stateB, "jointed bodies remain readable");
    const float dx = stateB->positionPixels.x - stateA->positionPixels.x;
    const float dy = stateB->positionPixels.y - stateA->positionPixels.y;
    const float distance = std::sqrt(dx * dx + dy * dy);
    require(std::fabs(distance - 200.0f) < 12.0f, "distance joint keeps its target length");
    require(world.destroyJoint(id), "joint can be destroyed");
}
void aEmaticAndDormant() {
    SolverSettings settings;
    settings.gravityMetersPerSecond = {0.0f, 0.0f};
    NewtonWorld world(settings);
    BodyDesc aematicDesc;
    aematicDesc.type = BodyType::AEmatic;
    aematicDesc.positionPixels = {0.0f, 0.0f};
    const BodyHandle aematic = world.createBody(aematicDesc);
    require(world.addCircleFixture(aematic, 12.0f), "AEmatic fixture");
    require(world.setAEmaticTargetPixels(aematic, {180.0f, 0.0f}, 0.0f, 8.0f, 1.0f),
            "AEmatic target is accepted");
    for (int i = 0; i < 120; ++i) world.step(1.0f / 60.0f);
    const auto state = world.bodyState(aematic);
    require(state && state->positionPixels.x > 30.0f, "AEmatic follows its animated target through forces");

    BodyDesc dormantDesc;
    dormantDesc.type = BodyType::Dormant;
    dormantDesc.positionPixels = {0.0f, 100.0f};
    const BodyHandle dormant = world.createBody(dormantDesc);
    require(world.addCircleFixture(dormant, 18.0f), "dormant fixture");
    const auto dormantState = world.bodyState(dormant);
    require(dormantState && !dormantState->triggered, "dormant body begins untriggered");
}
void blobAndFiltering() {
    SolverSettings settings;
    settings.gravityMetersPerSecond = {0.0f, 0.0f};
    NewtonWorld world(settings);
    const Vec2 points[] = {{0.0f, 100.0f}, {100.0f, 100.0f}, {50.0f, 190.0f}};
    std::vector<BodyHandle> bodies;
    for (const auto& point : points) {
        BodyDesc desc;
        desc.positionPixels = point;
        const BodyHandle body = world.createBody(desc);
        require(world.addCircleFixture(body, 8.0f), "blob member fixture");
        bodies.push_back(body);
    }
    const JointHandle blob = world.createBlobJoint(bodies, 2.0f, 0.4f, false);
    require(blob != 0, "Blob joint creates a soft closed chain");
    for (int i = 0; i < 60; ++i) world.step(1.0f / 60.0f);
    require(world.destroyJoint(blob), "Blob joint can be destroyed");
}
} // namespace

int main() {
    gravityAndStaticBody();
    compositionBoundaryWalls();
    concaveContourTriangulation();
    jointConstraint();
    aEmaticAndDormant();
    blobAndFiltering();
    std::cout << "Newton native core regression tests passed" << std::endl;
    return 0;
}
