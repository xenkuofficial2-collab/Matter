#!/usr/bin/env python3
"""Deep Newton correctness patch: native contacts, collider parity, and settings routing."""
from pathlib import Path
import re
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

    # Place the gravity-scale regression after the ring/hole test variables
    # have been declared and exercised. This keeps it independent of that test's scope.
    replace_once(test,
        '    check(outsideState.x > 48.0f, "outer ring contour must remain a solid collider");',
        '    check(outsideState.x > 48.0f, "outer ring contour must remain a solid collider");\n'
        '    // Reproduce the reported circle-above-triangle support case.\n'
        '    World pointContactWorld(0.0f, 980.0f);\n'
        '    BodyDefinition pointTriangle;\n'
        '    pointTriangle.id=40;pointTriangle.type=BodyType::Static;\n'
        '    pointTriangle.x=320.0f;pointTriangle.y=420.0f;\n'
        '    pointTriangle.contours.push_back({{-80.0f,60.0f},{0.0f,-60.0f},{80.0f,60.0f}});\n'
        '    check(pointContactWorld.addBody(pointTriangle), "triangle apex fixture creation");\n'
        '    BodyDefinition pointCircle;\n'
        '    pointCircle.id=41;pointCircle.type=BodyType::Dynamic;pointCircle.x=320.0f;pointCircle.y=200.0f;\n'
        '    pointCircle.fixedRotation=true;pointCircle.friction=1.0f;pointCircle.restitution=0.0f;\n'
        '    std::vector<Vec2> circleRing;\n'
        '    for(int i=0;i<48;i++){float a=6.28318530718f*static_cast<float>(i)/48.0f;circleRing.push_back({std::cos(a)*24.0f,std::sin(a)*24.0f});}\n'
        '    pointCircle.contours.push_back(circleRing);\n'
        '    check(pointContactWorld.addBody(pointCircle), "circle apex fixture creation");\n'
        '    bool sawTriangleContact=false;float firstContactY=0.0f;\n'
        '    for(int i=0;i<240;i++){pointContactWorld.resetContactEvents();pointContactWorld.step(1.0f/60.0f,8,3);BodyState state;check(pointContactWorld.getState(41,&state),"triangle contact state");if(state.collided&&!sawTriangleContact){sawTriangleContact=true;firstContactY=state.y;}}\n'
        '    check(sawTriangleContact, "circle must report a real contact with the triangle contour");\n'
        '    check(std::abs(firstContactY-336.0f)<8.0f, "circle centre must meet the triangle apex at apexY-radius, not its bounding rectangle");\n'
        '    // Body gravity scale is a linear multiplier, not a squared one.\n'
        '    World gravityScaleWorld(0.0f, 980.0f);\n'
        '    BodyDefinition fullGravity = box(50, BodyType::Dynamic, 100.0f, 200.0f, 6.0f, 6.0f);\n'
        '    BodyDefinition halfGravity = box(51, BodyType::Dynamic, 240.0f, 200.0f, 6.0f, 6.0f);\n'
        '    fullGravity.gravityScale = 1.0f; halfGravity.gravityScale = 0.5f;\n'
        '    check(gravityScaleWorld.addBody(fullGravity), "full gravity body creation");\n'
        '    check(gravityScaleWorld.addBody(halfGravity), "half gravity body creation");\n'
        '    for (int i = 0; i < 60; ++i) gravityScaleWorld.step(1.0f / 60.0f, 8, 3);\n'
        '    BodyState fullGravityState, halfGravityState;\n'
        '    check(gravityScaleWorld.getState(50, &fullGravityState), "full gravity state");\n'
        '    check(gravityScaleWorld.getState(51, &halfGravityState), "half gravity state");\n'
        '    check(halfGravityState.velocityY > 0.0f && fullGravityState.velocityY > halfGravityState.velocityY * 1.9f && fullGravityState.velocityY < halfGravityState.velocityY * 2.1f, "body gravity scale must be applied exactly once");',
        "test native gravity-scale ratio")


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

    # Keep fallback/Java collider contours in the same centred, aspect-preserving
    # coordinate space as the visible Path and native contour sampler.
    replace_once(ui,
        "                if(bounds.width()>0.01f&&bounds.height()>0.01f) {\n                    PathMeasure measure=new PathMeasure(path,true);",
        "                if(bounds.width()>0.01f&&bounds.height()>0.01f) {\n"
        "                    float fitScale=Math.min(targetWidth/bounds.width(),targetHeight/bounds.height());\n"
        "                    PathMeasure measure=new PathMeasure(path,true);",
        "uniform fit for primary local collider polygon")
    replace_once(ui,
        "            List<float[]> allParts=new ArrayList<>();\n            PathMeasure measure=new PathMeasure(path,true);",
        "            List<float[]> allParts=new ArrayList<>();\n"
        "            float fitScale=Math.min(targetWidth/bounds.width(),targetHeight/bounds.height());\n"
        "            PathMeasure measure=new PathMeasure(path,true);",
        "uniform fit for every compound local collider contour")
    ui_source=ui.read_text(encoding="utf-8")
    collider_pattern=re.compile(
        r"(?m)^(?P<indent>[ \t]*)float x=\(point\[0\]-bounds\.centerX\(\)\)\*\(targetWidth/bounds\.width\(\)\);\n"
        r"(?P=indent)float y=\(point\[1\]-bounds\.centerY\(\)\)\*\(targetHeight/bounds\.height\(\)\);"
    )
    matches=list(collider_pattern.finditer(ui_source))
    if len(matches)!=2:
        raise SystemExit("Expected two non-uniform collider transforms, found "+str(len(matches)))
    ui_source=collider_pattern.sub(
        lambda match: match.group("indent")+"float x=(point[0]-bounds.centerX())*fitScale;\n"
                +match.group("indent")+"float y=(point[1]-bounds.centerY())*fitScale;",
        ui_source
    )
    ui.write_text(ui_source,encoding="utf-8")

    final = ui.read_text(encoding="utf-8")
    required = [
        "e.gravityScale=gravityScale*b.gravityScale;",
        "definition.gravityScale=target.gravityScale;",
        "Math.abs(source.hitboxPadding)>.001f",
        "float fitScale=Math.min((source.halfW*2f)/bounds.width(),(source.halfH*2f)/bounds.height());",
        "states.length!=nativeStateIds.length*8",
        "target.collided=states[offset+7]!=0f;",
        "float fitScale=Math.min(targetWidth/bounds.width(),targetHeight/bounds.height());",

    ]
    for needle in required:
        if needle not in final:
            raise SystemExit("Newton deep physics postcondition missing: " + needle)
    if final.count("float x=(point[0]-bounds.centerX())*fitScale;") != 2:
        raise SystemExit("Both collider contour builders must use the preview's uniform fit")
    if final.count("float y=(point[1]-bounds.centerY())*fitScale;") != 2:
        raise SystemExit("Both collider contour builders must use the preview's uniform fit")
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

    # The Newton panel exposes keyframe application as a timeline operation.
    # Keep implementation method names private; never show MatterAE's "bake" wording.
    replacements = [
        ('final String[] workspaceNames={"VIEW","BODIES","BODY PROPS","JOINTS","WORLD","EXPORT"};',
         'final String[] workspaceNames={"VIEW","BODIES","BODY PROPS","JOINTS","WORLD","TIMELINE"};',
         "Newton Timeline workspace tab"),
        ('section("BAKE MOTION");', 'section("TIMELINE");', "timeline section heading"),
        ('Bake simulated X/Y position and rotation onto selected layers. A new bake replaces the previous baked keys in the selected time range; Undo restores the state immediately before the latest bake.',
         'Apply simulated position and rotation keyframes to selected layers. Applying again replaces generated keys in the selected range; Undo restores the previous timeline state.',
         "timeline action description"),
        ('action("Undo last bake",this::undoNative)', 'action("Undo Timeline Apply",this::undoNative)', "timeline undo action"),
        ('action("Bake / replace motion",this::bakeNative)', 'action("Apply to Timeline",this::bakeNative)', "timeline apply action"),
        ('A native bake is already running', 'A timeline update is already running', "native timeline busy status"),
        ('A bake is already running', 'A timeline update is already running', "timeline busy status"),
        ('Bake cancelled', 'Timeline update cancelled', "timeline cancellation status"),
        ('Physics tracks saved. This is an interchange export, not a native timeline bake.',
         'Physics tracks exported. Use Apply to Timeline to write simulated motion onto the selected layers.',
         "timeline export explanation"),
        ('Export failed: ', 'Timeline export failed: ', "timeline export error"),
        ("Bake is too large for this device's memory limit", "Timeline update is too large for this device's memory limit", "timeline size error"),
        ("Bake needs more memory than is safely available. Reduce the number of selected layers.",
         "Timeline update needs more memory than is safely available. Reduce the number of selected layers.",
         "timeline memory error"),
        ('Selected bake body disappeared: ', 'Selected timeline body disappeared: ', "timeline body lookup error"),
        ('Baked motion onto ', 'Applied motion onto ', "timeline success status"),
        ('Bake failed: ', 'Timeline update failed: ', "timeline failure status"),
        ('Bake unavailable: ', 'Timeline update unavailable: ', "timeline unavailable status"),
        ('No native bake to undo', 'No timeline action to undo', "timeline undo empty status"),
    ]
    ui_source=ui.read_text(encoding="utf-8")
    for old,new,label in replacements:
        if new in ui_source and old not in ui_source:
            continue
        count=ui_source.count(old)
        if count<1:
            raise SystemExit(label+": expected source text not found")
        ui_source=ui_source.replace(old,new)
    ui.write_text(ui_source,encoding="utf-8")
    final=ui.read_text(encoding="utf-8")
    for visible in ("BAKE MOTION","Undo last bake","Bake / replace motion","Bake cancelled","Bake failed:"):
        if visible in final:
            raise SystemExit("MatterAE bake wording remains visible in Newton: "+visible)
    if 'final String[] workspaceNames={"VIEW","BODIES","BODY PROPS","JOINTS","WORLD","TIMELINE"};' not in final:
        raise SystemExit("Newton Timeline workspace tab was not applied")


if MODE in ("native", "all"):
    apply_native()
if MODE in ("app", "all"):
    apply_app()
print(f"Newton deep physics correctness patch ({MODE}): PASS")
