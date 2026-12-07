#!/usr/bin/env python3
"""Route Newton magnetism through native Box2D for representable body scenes."""
from pathlib import Path
import sys

R = Path.cwd()
MODE = sys.argv[1] if len(sys.argv) > 1 else "all"

def put(path, old, new, label):
    p = R / path
    s = p.read_text(encoding="utf-8")
    if new in s:
        return
    if s.count(old) != 1:
        raise SystemExit(f"{label}: expected one anchor, got {s.count(old)}")
    p.write_text(s.replace(old, new, 1), encoding="utf-8")

def replace_or_already(path, old, new, label):
    p = R / path
    s = p.read_text(encoding="utf-8")
    if new in s:
        return
    if s.count(old) != 1:
        raise SystemExit(f"{label}: expected one old expression or the new expression, got {s.count(old)}")
    p.write_text(s.replace(old, new, 1), encoding="utf-8")

def remove_line(path, line, label):
    p = R / path
    s = p.read_text(encoding="utf-8")
    if line not in s:
        return
    if s.count(line) != 1:
        raise SystemExit(f"{label}: expected one line, got {s.count(line)}")
    p.write_text(s.replace(line, "", 1), encoding="utf-8")

def native():
    h = "native-newton/include/newton_engine.h"
    e = "native-newton/src/newton_engine.cpp"
    j = "native-newton/src/newton_jni.cpp"
    b = "native-newton/NativeNewtonBridge.java"
    t = "native-newton/tests/newton_core_test.cpp"

    put(h, "    std::int16_t groupIndex = 0;\n", """    std::int16_t groupIndex = 0;
    int magnetismType = 0; // 0 none, 1 positive direction, 2 reverse direction
    float magnetismIntensity = 0.0f;
    float magnetismDistance = 0.0f;
    bool acceptsMagnetism = true;
""", "magnetism body fields")

    put(e, "    std::unordered_set<int> jointIds;\n", """    std::unordered_set<int> jointIds;
    struct Magnetism { int type; float intensity; float distance; bool accepts; };
    std::unordered_map<int, Magnetism> magnetism;
""", "magnetism world state")

    put(e, "            || !finite(definition.angularDamping)\n", """            || !finite(definition.angularDamping) || !finite(definition.magnetismIntensity)
            || !finite(definition.magnetismDistance) || definition.magnetismType < 0 || definition.magnetismType > 2
            || definition.magnetismIntensity < 0.0f || definition.magnetismDistance < 0.0f
""", "magnetism input validation")

    put(e, "    impl_->bodyIds.emplace(body, definition.id);\n", """    impl_->bodyIds.emplace(body, definition.id);
    impl_->magnetism.emplace(definition.id, Impl::Magnetism{definition.magnetismType,
        definition.magnetismIntensity, definition.magnetismDistance, definition.acceptsMagnetism});
""", "store native magnetism properties")

    put(e, "    impl_->bodies.erase(found);\n", """    impl_->bodies.erase(found);
    impl_->magnetism.erase(id);
""", "remove magnetism configuration with body")

    old_step = """    const float bounded = std::min(seconds, 1.0f / 30.0f);
    impl_->world.Step(bounded,
"""
    new_step = """    const float bounded = std::min(seconds, 1.0f / 30.0f);
    // Match the compatibility engine's body-pair velocity change and radial falloff.
    for (const auto& sourceEntry : impl_->magnetism) {
        const int sourceId = sourceEntry.first;
        const auto& magnet = sourceEntry.second;
        if (magnet.type == 0 || magnet.intensity <= 0.0f || magnet.distance <= 0.0f) continue;
        const auto sourceFound = impl_->bodies.find(sourceId);
        if (sourceFound == impl_->bodies.end() || !sourceFound->second->IsEnabled()) continue;
        b2Body* source = sourceFound->second;
        const b2Vec2 sourcePosition = source->GetPosition();
        for (const auto& targetEntry : impl_->bodies) {
            const int targetId = targetEntry.first;
            b2Body* target = targetEntry.second;
            if (targetId == sourceId || !target->IsEnabled() || target->GetType() != b2_dynamicBody) continue;
            const auto targetMagnet = impl_->magnetism.find(targetId);
            if (targetMagnet != impl_->magnetism.end() && !targetMagnet->second.accepts) continue;
            const b2Vec2 delta = target->GetPosition() - sourcePosition;
            const float distancePixels = delta.Length() * kPixelsPerMetre;
            if (distancePixels <= 0.0001f || distancePixels >= magnet.distance) continue;
            const float falloff = 1.0f - distancePixels / magnet.distance;
            const float direction = magnet.type == 2 ? -1.0f : 1.0f;
            const float deltaVelocity = direction * magnet.intensity * falloff * falloff * bounded;
            const b2Vec2 unit = (1.0f / delta.Length()) * delta;
            b2Vec2 velocity = target->GetLinearVelocity();
            velocity += (deltaVelocity / kPixelsPerMetre) * unit;
            target->SetLinearVelocity(velocity);
            target->SetAwake(true);
            if (source->GetType() == b2_dynamicBody) {
                b2Vec2 sourceVelocity = source->GetLinearVelocity();
                sourceVelocity -= (deltaVelocity / kPixelsPerMetre) * unit;
                source->SetLinearVelocity(sourceVelocity);
                source->SetAwake(true);
            }
        }
    }
    impl_->world.Step(bounded,
"""
    if "for (const auto& sourceEntry : impl_->magnetism)" not in (R / e).read_text(encoding="utf-8"):
        put(e, old_step, new_step, "apply native magnetism before Box2D stepping")
    replace_or_already(e, "velocity += unit * (deltaVelocity / kPixelsPerMetre);",
                       "velocity += (deltaVelocity / kPixelsPerMetre) * unit",
                       "target magnetism vector scaling")
    replace_or_already(e, "sourceVelocity -= unit * (deltaVelocity / kPixelsPerMetre);",
                       "sourceVelocity -= (deltaVelocity / kPixelsPerMetre) * unit",
                       "source magnetism vector scaling")

    put(j, "        jfloatArray vertices, jintArray contourOffsets) {", """        jfloatArray vertices, jintArray contourOffsets, jint magnetismType,
        jfloat magnetismIntensity, jfloat magnetismDistance, jboolean acceptsMagnetism) {""",
        "native magnetism JNI args")
    put(j, "    definition.groupIndex = static_cast<std::int16_t>(groupIndex);\n", """    definition.groupIndex = static_cast<std::int16_t>(groupIndex);
    definition.magnetismType = magnetismType;
    definition.magnetismIntensity = magnetismIntensity;
    definition.magnetismDistance = magnetismDistance;
    definition.acceptsMagnetism = acceptsMagnetism == JNI_TRUE;
""", "native magnetism JNI mapping")

    put(b, "            float[] vertices, int[] contourOffsets);\n", """            float[] vertices, int[] contourOffsets, int magnetismType, float magnetismIntensity,
            float magnetismDistance, boolean acceptsMagnetism);
""", "Java native magnetism signature")
    put(b, "        public int categoryBits = 1, maskBits = 0xffff, groupIndex;\n", """        public int categoryBits = 1, maskBits = 0xffff, groupIndex;
        public int magnetismType; public float magnetismIntensity, magnetismDistance;
        public boolean acceptsMagnetism = true;
""", "Java magnetism properties")
    put(b, "                    body.categoryBits, body.maskBits, body.groupIndex, vertices, offsets);\n", """                    body.categoryBits, body.maskBits, body.groupIndex, vertices, offsets,
                    body.magnetismType, body.magnetismIntensity, body.magnetismDistance, body.acceptsMagnetism);
""", "Java native magnetism body call")

    tests = """    // Native magnetism mirrors the compatibility solver's squared radial falloff.
    World magnetWorld(0.0f, 0.0f);
    BodyDefinition magnet = box(100, BodyType::Dynamic, 100.0f, 100.0f, 6.0f, 6.0f);
    magnet.magnetismType = 2; magnet.magnetismIntensity = 200.0f; magnet.magnetismDistance = 100.0f;
    BodyDefinition magnetTarget = box(101, BodyType::Dynamic, 150.0f, 100.0f, 6.0f, 6.0f);
    check(magnetWorld.addBody(magnet), "magnet source body creation");
    check(magnetWorld.addBody(magnetTarget), "magnet target body creation");
    magnetWorld.step(1.0f / 60.0f, 8, 3);
    BodyState magnetState, magnetTargetState;
    check(magnetWorld.getState(100, &magnetState) && magnetWorld.getState(101, &magnetTargetState), "magnet body states");
    check(magnetState.velocityX > 0.2f && magnetTargetState.velocityX < -0.2f, "attraction applies equal and opposite velocity changes");

    World rejectedMagnetWorld(0.0f, 0.0f);
    BodyDefinition acceptedMagnet = box(102, BodyType::Dynamic, 100.0f, 100.0f, 6.0f, 6.0f);
    acceptedMagnet.magnetismType = 2; acceptedMagnet.magnetismIntensity = 200.0f; acceptedMagnet.magnetismDistance = 100.0f;
    BodyDefinition rejectedTarget = box(103, BodyType::Dynamic, 150.0f, 100.0f, 6.0f, 6.0f);
    rejectedTarget.acceptsMagnetism = false;
    check(rejectedMagnetWorld.addBody(acceptedMagnet) && rejectedMagnetWorld.addBody(rejectedTarget), "nonaccepting magnet target creation");
    rejectedMagnetWorld.step(1.0f / 60.0f, 8, 3);
    BodyState rejectedState; check(rejectedMagnetWorld.getState(103, &rejectedState), "nonaccepting target state");
    check(std::abs(rejectedState.velocityX) < 0.001f, "magnetism acceptance toggle must block attraction");

"""
    put(t, '    std::cout << "PASS: native rigid-body gravity, polygon contact, and contour-hole tests\\n";\n',
        tests + '    std::cout << "PASS: native rigid-body gravity, polygon contact, contours, joints and magnetism tests\\n";\n',
        "native magnetism regressions")

def app():
    p = "matterae-original/android/PluginsActivity.java"
    remove_line(p, "                                ||target.magnetismType!=0\n",
                "allow native magnetism-compatible bodies")
    put(p, "                        definition.groupIndex=target.group>0?-Math.min(32767,target.group):0;\n", """                        definition.groupIndex=target.group>0?-Math.min(32767,target.group):0;
                        definition.magnetismType=target.magnetismType;
                        definition.magnetismIntensity=target.magnetismIntensity;
                        definition.magnetismDistance=target.magnetismDistance;
                        definition.acceptsMagnetism=target.acceptsMagnetism;
""", "pass native magnetism options")

if MODE in ("native", "all"):
    native()
if MODE in ("app", "all"):
    app()
print("Native Newton magnetism patch " + MODE + ": PASS")
