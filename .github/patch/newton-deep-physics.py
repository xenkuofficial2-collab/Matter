#!/usr/bin/env python3
"""Deep Newton correctness patch: native contacts, collider parity, and settings routing."""
from pathlib import Path
import sys

ROOT = Path.cwd()
MODE = sys.argv[1] if len(sys.argv) > 1 else "all"


def replace_once(path: Path, old: str, new: str, label: str) -> None:
    text = path.read_text(encoding="utf-8")
    # Idempotency: the desired block may already exist even when the old
    # snippet remains elsewhere in the file.
    if new in text:
        return
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"{label}: expected one source anchor, found {count}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")


def apply_native() -> None:
    header = ROOT / "native-newton/include/newton_engine.h"
    engine = ROOT / "native-newton/src/newton_engine.cpp"
    jni = ROOT / "native-newton/src/newton_jni.cpp"
    bridge = ROOT / "native-newton/NativeNewtonBridge.java"
    test = ROOT / "native-newton/tests/newton_core_test.cpp"

    replace_once(header,
        "    bool setEnabled(int id, bool enabled);\n",
        "    bool setEnabled(int id, bool enabled);\n    void resetContactEvents();\n",
        "declare contact event reset")
    replace_once(header,
        "    bool awake = false;\n",
        "    bool awake = false;\n    bool collided = false;\n",
        "expose per-body collision bit")

    replace_once(engine,
        "b2_dynamicBody;\n    }\n}\n}  // namespace\n\nstruct World::Impl {",
        "b2_dynamicBody;\n    }\n}\n\nclass NewtonContactListener final : public b2ContactListener {\npublic:\n"
        "    const std::unordered_map<const b2Body*, int>* bodyIds = nullptr;\n"
        "    std::unordered_set<int>* collidedBodies = nullptr;\n\n"
        "    void PreSolve(b2Contact* contact, const b2Manifold*) override {\n"
        "        if (!contact || !contact->IsEnabled() || !bodyIds || !collidedBodies\n"
        "                || contact->GetManifold()->pointCount <= 0) return;\n"
        "        const b2Body* bodyA = contact->GetFixtureA()->GetBody();\n"
        "        const b2Body* bodyB = contact->GetFixtureB()->GetBody();\n"
        "        const auto a = bodyIds->find(bodyA);\n"
        "        const auto b = bodyIds->find(bodyB);\n"
        "        if (a != bodyIds->end()) collidedBodies->insert(a->second);\n"
        "        if (b != bodyIds->end()) collidedBodies->insert(b->second);\n"
        "    }\n};\n}  // namespace\n\nstruct World::Impl {",
        "install Box2D PreSolve contact listener")
    replace_once(engine,
        "    explicit Impl(float gravityX, float gravityY)\n"
        "        : world(b2Vec2(gravityX / kPixelsPerMetre, gravityY / kPixelsPerMetre)) {}\n"
        "    b2World world;\n    std::unordered_map<int, b2Body*> bodies;\n"
        "    std::unordered_set<int> jointIds;",
        "    explicit Impl(float gravityX, float gravityY)\n"
        "        : world(b2Vec2(gravityX / kPixelsPerMetre, gravityY / kPixelsPerMetre)) {\n"
        "        contactListener.bodyIds = &bodyIds;\n"
        "        contactListener.collidedBodies = &collidedBodies;\n"
        "        world.SetContactListener(&contactListener);\n    }\n"
        "    b2World world;\n    std::unordered_map<int, b2Body*> bodies;\n"
        "    std::unordered_map<const b2Body*, int> bodyIds;\n"
        "    std::unordered_set<int> collidedBodies;\n"
        "    NewtonContactListener contactListener;\n    std::unordered_set<int> jointIds;",
        "own contact listener and body lookup in World::Impl")
    replace_once(engine,
        "    impl_->bodies.emplace(definition.id, body);\n    return true;\n",
        "    impl_->bodies.emplace(definition.id, body);\n"
        "    impl_->bodyIds.emplace(body, definition.id);\n    return true;\n",
        "register native body for contact events")
    replace_once(engine,
        "    impl_->world.DestroyBody(found->second);\n    impl_->bodies.erase(found);\n    return true;\n",
        "    impl_->bodyIds.erase(found->second);\n"
        "    impl_->world.DestroyBody(found->second);\n    impl_->bodies.erase(found);\n"
        "    impl_->collidedBodies.erase(id);\n    return true;\n",
        "remove body from contact listener lookup")
    replace_once(engine,
        "bool World::setVelocity(int id, float vxPixels, float vyPixels, float angularVelocity) {\n",
        "void World::resetContactEvents() {\n    if (impl_) impl_->collidedBodies.clear();\n}\n\n"
        "bool World::setVelocity(int id, float vxPixels, float vyPixels, float angularVelocity) {\n",
        "clear frame collision bits")
    replace_once(engine,
        "    state->awake = body->IsAwake();\n    return true;\n",
        "    state->awake = body->IsAwake();\n"
        "    state->collided = impl_->collidedBodies.find(id) != impl_->collidedBodies.end();\n"
        "    return true;\n",
        "copy contact listener result into BodyState")

    # Bulk JNI is inserted by the existing native-bulk-step-state.py patch.
    replace_once(jni,
        "    const jint boundedPositionIterations = positionIterations < 1 ? 1 :\n"
        "            (positionIterations > 32 ? 32 : positionIterations);\n"
        "    for (jint step = 0; step < boundedSteps; ++step) {",
        "    const jint boundedPositionIterations = positionIterations < 1 ? 1 :\n"
        "            (positionIterations > 32 ? 32 : positionIterations);\n"
        "    world->resetContactEvents();\n"
        "    for (jint step = 0; step < boundedSteps; ++step) {",
        "reset contacts once before all substeps")
    replace_once(jni,
        "    std::vector<jfloat> values(static_cast<std::size_t>(count) * 7);",
        "    std::vector<jfloat> values(static_cast<std::size_t>(count) * 8);",
        "expand bulk state stride")
    replace_once(jni,
        "        const std::size_t offset = static_cast<std::size_t>(index) * 7;",
        "        const std::size_t offset = static_cast<std::size_t>(index) * 8;",
        "expand bulk state offset")
    replace_once(jni,
        "        values[offset + 6] = state.awake ? 1.0f : 0.0f;\n",
        "        values[offset + 6] = state.awake ? 1.0f : 0.0f;\n"
        "        values[offset + 7] = state.collided ? 1.0f : 0.0f;\n",
        "write collision flag into bulk state")
    replace_once(jni,
        "    const jfloat values[7] = {state.x, state.y, state.angleRadians, state.velocityX,\n"
        "                              state.velocityY, state.angularVelocity, state.awake ? 1.0f : 0.0f};\n"
        "    jfloatArray result = env->NewFloatArray(7);\n"
        "    if (result) env->SetFloatArrayRegion(result, 0, 7, values);",
        "    const jfloat values[8] = {state.x, state.y, state.angleRadians, state.velocityX,\n"
        "                              state.velocityY, state.angularVelocity, state.awake ? 1.0f : 0.0f,\n"
        "                              state.collided ? 1.0f : 0.0f};\n"
        "    jfloatArray result = env->NewFloatArray(8);\n"
        "    if (result) env->SetFloatArrayRegion(result, 0, 8, values);",
        "expand single state JNI result")

    replace_once(bridge,
        "        public final boolean awake;\n",
        "        public final boolean awake, collided;\n",
        "add Java contact field")
    replace_once(bridge,
        "            angularVelocity=v[5]; awake=v[6] != 0f;\n",
        "            angularVelocity=v[5]; awake=v[6] != 0f; collided=v[7] != 0f;\n",
        "read Java contact field")
    replace_once(bridge,
        "            return result == null || result.length != 7 ? null : new BodyState(result);\n",
        "            return result == null || result.length != 8 ? null : new BodyState(result);\n",
        "validate eight state values")

    # Avoid inserting a second copy when the runtime adapter has already
    # installed the same triangle-contact regression.
    test_source = test.read_text(encoding="utf-8")
    contact_marker = "circle landing on triangle must report a real Box2D contact"
    if contact_marker not in test_source:
        replace_once(test,
            '    check(std::abs(falling.velocityY) < 30.0f, "resting contact should dissipate vertical velocity");',
            '    check(std::abs(falling.velocityY) < 30.0f, "resting contact should dissipate vertical velocity");\n'
            '    check(falling.collided, "Box2D contact listener must report resting floor contact");\n'
            '    world.resetContactEvents();\n'
            '    check(world.getState(2, &falling) && !falling.collided, "resetContactEvents must clear frame collision flags");\n'
            '\n'
            '    // Regression for the reported circle-above-triangle gap.\n'
            '    World pointContactWorld(0.0f, 980.0f);\n'
            '    BodyDefinition pointTriangle;\n'
            '    pointTriangle.id = 40; pointTriangle.type = BodyType::Static;\n'
            '    pointTriangle.x = 320.0f; pointTriangle.y = 420.0f;\n'
            '    pointTriangle.contours.push_back({{-80.0f,60.0f},{0.0f,-60.0f},{80.0f,60.0f}});\n'
            '    check(pointContactWorld.addBody(pointTriangle), "triangle apex fixture creation");\n'
            '    BodyDefinition pointCircle;\n'
            '    pointCircle.id = 41; pointCircle.type = BodyType::Dynamic;\n'
            '    pointCircle.x = 320.0f; pointCircle.y = 220.0f;\n'
            '    pointCircle.fixedRotation = true; pointCircle.friction = 1.0f; pointCircle.restitution = 0.0f;\n'
            '    std::vector<Vec2> circleRing;\n'
            '    for (int i = 0; i < 48; ++i) {\n'
            '        const float angle = 6.28318530718f * static_cast<float>(i) / 48.0f;\n'
            '        circleRing.push_back({std::cos(angle) * 24.0f, std::sin(angle) * 24.0f});\n'
            '    }\n'
            '    pointCircle.contours.push_back(circleRing);\n'
            '    check(pointContactWorld.addBody(pointCircle), "circle apex fixture creation");\n'
            '    bool sawTriangleContact = false;\n'
            '    BodyState pointState;\n'
            '    for (int i = 0; i < 180; ++i) {\n'
            '        pointContactWorld.resetContactEvents();\n'
            '        pointContactWorld.step(1.0f / 60.0f, 8, 3);\n'
            '        check(pointContactWorld.getState(41, &pointState), "circle apex state retrieval");\n'
            '        sawTriangleContact = sawTriangleContact || pointState.collided;\n'
            '    }\n'
            '    check(sawTriangleContact, "circle landing on triangle must report a real Box2D contact");\n'
            '    check(pointState.y > 328.0f && pointState.y < 344.0f, "resting circle must sit against the triangle apex rather than hover above its outline");\n'
            '    check(std::abs(pointState.velocityY) < 30.0f, "circle must settle after triangle-apex impact");\\n'
            '    // The native body gravity multiplier must be applied linearly.\\n'
            '    World gravityScaleWorld(0.0f, 980.0f);\\n'
            '    BodyDefinition fullGravity = box(50, BodyType::Dynamic, 100.0f, 200.0f, 6.0f, 6.0f);\\n'
            '    BodyDefinition halfGravity = box(51, BodyType::Dynamic, 240.0f, 200.0f, 6.0f, 6.0f);\\n'
            '    fullGravity.gravityScale = 1.0f; halfGravity.gravityScale = 0.5f;\\n'
            '    check(gravityScaleWorld.addBody(fullGravity), "full gravity body creation");\\n'
            '    check(gravityScaleWorld.addBody(halfGravity), "half gravity body creation");\\n'
            '    for (int i = 0; i < 60; ++i) gravityScaleWorld.step(1.0f / 60.0f, 8, 3);\\n'
            '    BodyState fullGravityState, halfGravityState;\\n'
            '    check(gravityScaleWorld.getState(50, &fullGravityState), "full gravity state");\\n'
            '    check(gravityScaleWorld.getState(51, &halfGravityState), "half gravity state");\\n'
            '    check(halfGravityState.velocityY > 0.0f && fullGravityState.velocityY > halfGravityState.velocityY * 1.9f && fullGravityState.velocityY < halfGravityState.velocityY * 2.1f, "body gravity scale must be applied exactly once");',
            "test contact and final resting position on the triangle apex from the recording")


def apply_app() -> None:
    ui = ROOT / "matterae-original/android/PluginsActivity.java"
    replace_once(ui,
        "                        definition.gravityScale=gravityScale*target.gravityScale;",
        "                        definition.gravityScale=target.gravityScale;",
        "avoid applying world gravity scale twice to native body gravity")
    replace_once(ui,
        "                                ||target.hasAematicTarget||!target.triggerSensorId.isEmpty()) {",
        "                                ||target.hasAematicTarget||!target.triggerSensorId.isEmpty()\n"
        "                                ||Math.abs(source.hitboxPadding)>.001f) {",
        "fallback when native contour cannot represent hitbox padding")
    replace_once(ui,
        "                        float scaleX=(source.halfW*2f)/bounds.width();\n"
        "                        float scaleY=(source.halfH*2f)/bounds.height();\n"
        "                        android.graphics.PathMeasure measure=new android.graphics.PathMeasure(source.shapePath,false);",
        "                        float fitScale=Math.min((source.halfW*2f)/bounds.width(),(source.halfH*2f)/bounds.height());\n"
        "                        float scaleX=fitScale,scaleY=fitScale;\n"
        "                        android.graphics.PathMeasure measure=new android.graphics.PathMeasure(source.shapePath,true);",
        "keep native collider aligned to preview ScaleToFit.CENTER")
    replace_once(ui,
        "                if(states==null||states.length!=nativeStateIds.length*7)",
        "                if(states==null||states.length!=nativeStateIds.length*8)",
        "validate native bulk snapshot eight-float layout")
    replace_once(ui,
        "                    int offset=index*7;",
        "                    int offset=index*8;",
        "read native eight-float body state")
    replace_once(ui,
        "                    target.collided=false;target.animatorTime+=dt;",
        "                    target.collided=states[offset+7]!=0f;target.animatorTime+=dt;",
        "preserve real collision flag in Newton preview")
    replace_once(ui,
        'extraRow1.addView(settingSlider("Static friction",100,80,n->{world.staticFriction=n/100f;world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));',
        'extraRow1.addView(settingSlider("Static friction",100,80,n->{world.staticFriction=n/100f;world.clearLiveSession();world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));',
        "rebuild session when static friction requires Java fallback")
    replace_once(ui,
        'extraRow3.addView(settingSlider("Sleep threshold",50,8,n->{world.sleepThreshold=n/10f;world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));',
        'extraRow3.addView(settingSlider("Sleep threshold",50,8,n->{world.sleepThreshold=n/10f;world.clearLiveSession();world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));',
        "rebuild session when sleep threshold requires Java fallback")

    final = ui.read_text(encoding="utf-8")
    required = [
        "e.gravityScale=gravityScale*b.gravityScale;",
        "definition.gravityScale=target.gravityScale;",
        "Math.abs(source.hitboxPadding)>.001f",
        "float fitScale=Math.min((source.halfW*2f)/bounds.width(),(source.halfH*2f)/bounds.height());",
        "states.length!=nativeStateIds.length*8",
        "target.collided=states[offset+7]!=0f;",
    ]
    for needle in required:
        if needle not in final:
            raise SystemExit("Newton deep physics postcondition missing: " + needle)
    if "definition.gravityScale=gravityScale*target.gravityScale;" in final:
        raise SystemExit("Global Newton gravity scale was applied twice to native bodies")
    if 'world.staticFriction=n/100f;world.clearLiveSession();' not in final:
        raise SystemExit("Changing static friction must rebuild the solver route")
    if 'world.sleepThreshold=n/10f;world.clearLiveSession();' not in final:
        raise SystemExit("Changing sleep threshold must rebuild the solver route")

    replace_once(ui,
        '            status.setText("Baking "+Math.ceil(seconds*60)+" frames · streaming to disk");',
        '            status.setText("Simulating timeline · "+Math.ceil(seconds*60)+" frames");',
        "use Newton timeline terminology while simulating")
    replace_once(ui,
        '                        (frame,total)->runOnUiThread(()->{if(!cancelExport)status.setText("Baking frame "+frame+" / "+total);}),',
        '                        (frame,total)->runOnUiThread(()->{if(!cancelExport)status.setText("Simulating frame "+frame+" / "+total);}),',
        "remove bake terminology from timeline progress")


if MODE in ("native", "all"):
    apply_native()
if MODE in ("app", "all"):
    apply_app()
print(f"Newton deep physics correctness patch ({MODE}): PASS")
