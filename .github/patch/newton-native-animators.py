#!/usr/bin/env python3
"""Port Keyflow's Float, Wiggle and Orbit body animators to native Box2D."""
from pathlib import Path
import sys
ROOT=Path.cwd()
MODE=sys.argv[1] if len(sys.argv)>1 else "all"
def put(path,old,new,label):
 p=ROOT/path;s=p.read_text(encoding="utf-8")
 if new in s:return
 n=s.count(old)
 if n!=1:raise SystemExit(f"{label}: expected one anchor, got {n}")
 p.write_text(s.replace(old,new,1),encoding="utf-8")
def replace(path,old,new,label):
 p=ROOT/path;s=p.read_text(encoding="utf-8")
 if old not in s:
  if new in s:return
  raise SystemExit(f"{label}: source and already-patched anchors are both missing")
 n=s.count(old)
 if n!=1:raise SystemExit(f"{label}: expected one anchor, got {n}")
 p.write_text(s.replace(old,new,1),encoding="utf-8")
def native():
 h="native-newton/include/newton_engine.h";e="native-newton/src/newton_engine.cpp";j="native-newton/src/newton_jni.cpp";b="native-newton/NativeNewtonBridge.java";t="native-newton/tests/newton_core_test.cpp"
 put(h,"    bool acceptsMagnetism = true;\n","""    bool acceptsMagnetism = true;
    int animatorMask = 0; // Bit 1 Float, 2 Wiggle, 4 Orbit.
    float animatorAmplitude = 1.0f;
    float animatorFrequency = 1.0f;
    float animatorTime = 0.0f;
""","native animator body fields")
 put(e,"    std::unordered_map<int, Magnetism> magnetism;\n","""    std::unordered_map<int, Magnetism> magnetism;
    struct Animator { int mask; float amplitude; float frequency; float time; };
    std::unordered_map<int, Animator> animators;
""","native animator state map")
 put(e,"            || definition.magnetismIntensity < 0.0f || definition.magnetismDistance < 0.0f\n","""            || definition.magnetismIntensity < 0.0f || definition.magnetismDistance < 0.0f
            || definition.animatorMask < 0 || (definition.animatorMask & ~7) != 0
            || !finite(definition.animatorAmplitude) || !finite(definition.animatorFrequency)
            || !finite(definition.animatorTime) || definition.animatorAmplitude < 0.0f
            || definition.animatorAmplitude > 2.0f || definition.animatorFrequency < 0.05f
            || definition.animatorFrequency > 10.0f || definition.animatorTime < 0.0f
""","validate animator settings")
 put(e,"    impl_->magnetism.emplace(definition.id, Impl::Magnetism{definition.magnetismType,\n        definition.magnetismIntensity, definition.magnetismDistance, definition.acceptsMagnetism});\n","""    impl_->magnetism.emplace(definition.id, Impl::Magnetism{definition.magnetismType,
        definition.magnetismIntensity, definition.magnetismDistance, definition.acceptsMagnetism});
    impl_->animators.emplace(definition.id, Impl::Animator{definition.animatorMask,
        definition.animatorAmplitude, definition.animatorFrequency, definition.animatorTime});
""","store animator config")
 put(e,"    impl_->magnetism.erase(id);\n","    impl_->magnetism.erase(id);\n    impl_->animators.erase(id);\n","remove animator with body")
 anchor="""    const float bounded = std::min(seconds, 1.0f / 30.0f);
    // Match the compatibility engine's body-pair velocity change and radial falloff.
"""
 code="""    const float bounded = std::min(seconds, 1.0f / 30.0f);
    // Port the Java compatibility solver's Float, Wiggle and Orbit velocity curves.
    // These update dynamic awake bodies before gravity/integration, matching stepFixed().
    const b2Vec2 worldGravity = impl_->world.GetGravity();
    const float gravityXPixels = worldGravity.x * kPixelsPerMetre;
    const float gravityYPixels = worldGravity.y * kPixelsPerMetre;
    const float gravityStrength = std::sqrt(gravityXPixels * gravityXPixels
            + gravityYPixels * gravityYPixels);
    for (auto& entry : impl_->animators) {
        const auto bodyEntry = impl_->bodies.find(entry.first);
        if (bodyEntry == impl_->bodies.end()) continue;
        b2Body* body = bodyEntry->second;
        auto& animator = entry.second;
        if (animator.mask == 0 || !body->IsEnabled() || body->GetType() != b2_dynamicBody
                || !body->IsAwake()) continue;
        animator.time += bounded;
        const float frequency = std::max(0.05f, animator.frequency);
        const float amplitude = animator.amplitude;
        float deltaVxPixels = 0.0f;
        float deltaVyPixels = 0.0f;
        if ((animator.mask & 1) != 0) {
            deltaVyPixels += std::sin(animator.time * 2.4f * frequency)
                    * gravityYPixels * 0.20f * amplitude * bounded;
        }
        if ((animator.mask & 2) != 0) {
            deltaVxPixels += std::sin(animator.time * 7.5f * frequency)
                    * gravityStrength * 0.08f * amplitude * bounded;
        }
        if ((animator.mask & 4) != 0) {
            const float phase = animator.time * 1.6f * frequency;
            deltaVxPixels += std::cos(phase) * gravityStrength * 0.12f * amplitude * bounded;
            deltaVyPixels += std::sin(phase) * gravityStrength * 0.12f * amplitude * bounded;
        }
        if (deltaVxPixels != 0.0f || deltaVyPixels != 0.0f) {
            b2Vec2 velocity = body->GetLinearVelocity();
            velocity.x += deltaVxPixels / kPixelsPerMetre;
            velocity.y += deltaVyPixels / kPixelsPerMetre;
            body->SetLinearVelocity(velocity);
        }
    }
    // Match the compatibility engine's body-pair velocity change and radial falloff.
"""
 put(e,anchor,code,"native animator velocity update")
 put(j,"        jfloat magnetismIntensity, jfloat magnetismDistance, jboolean acceptsMagnetism) {","""        jfloat magnetismIntensity, jfloat magnetismDistance, jboolean acceptsMagnetism,
        jint animatorMask, jfloat animatorAmplitude, jfloat animatorFrequency, jfloat animatorTime) {""","animator JNI arguments")
 put(j,"    definition.acceptsMagnetism = acceptsMagnetism == JNI_TRUE;\n","""    definition.acceptsMagnetism = acceptsMagnetism == JNI_TRUE;
    definition.animatorMask = animatorMask;
    definition.animatorAmplitude = animatorAmplitude;
    definition.animatorFrequency = animatorFrequency;
    definition.animatorTime = animatorTime;
""","map animator JNI values")
 put(b,"            float magnetismDistance, boolean acceptsMagnetism);\n","""            float magnetismDistance, boolean acceptsMagnetism, int animatorMask,
            float animatorAmplitude, float animatorFrequency, float animatorTime);
""","animator Java native signature")
 put(b,"        public boolean acceptsMagnetism = true;\n","""        public boolean acceptsMagnetism = true;
        public int animatorMask; public float animatorAmplitude = 1f, animatorFrequency = 1f, animatorTime;
""","animator Java body properties")
 put(b,"                    body.magnetismType, body.magnetismIntensity, body.magnetismDistance, body.acceptsMagnetism);\n","""                    body.magnetismType, body.magnetismIntensity, body.magnetismDistance, body.acceptsMagnetism,
                    body.animatorMask, body.animatorAmplitude, body.animatorFrequency, body.animatorTime);
""","pass animator fields to JNI")
 tests="""    // Animator bit flags match Float (1), Wiggle (2), and Orbit (4) velocity curves.
    World animatorBaselineWorld(0.0f, 980.0f);
    World animatorWorld(0.0f, 980.0f);
    BodyDefinition baselineAnimatorBody = box(301, BodyType::Dynamic, 100.0f, 100.0f, 8.0f, 8.0f);
    BodyDefinition animatedBody = box(302, BodyType::Dynamic, 100.0f, 100.0f, 8.0f, 8.0f);
    animatedBody.animatorMask = 7;
    animatedBody.animatorAmplitude = 0.8f;
    animatedBody.animatorFrequency = 1.4f;
    check(animatorBaselineWorld.addBody(baselineAnimatorBody) && animatorWorld.addBody(animatedBody),
          "animator test bodies created");
    animatorBaselineWorld.step(1.0f / 60.0f, 8, 3);
    animatorWorld.step(1.0f / 60.0f, 8, 3);
    BodyState baselineAnimatorState, animatedState;
    check(animatorBaselineWorld.getState(301, &baselineAnimatorState)
            && animatorWorld.getState(302, &animatedState), "animator state snapshots");
    const float animatorTime = 1.0f / 60.0f;
    const float animatorAmplitude = 0.8f, animatorFrequency = 1.4f, animatorGravity = 980.0f;
    const float expectedAnimatorX = std::sin(animatorTime * 7.5f * animatorFrequency)
            * animatorGravity * 0.08f * animatorAmplitude * animatorTime
            + std::cos(animatorTime * 1.6f * animatorFrequency)
            * animatorGravity * 0.12f * animatorAmplitude * animatorTime;
    const float expectedAnimatorY = std::sin(animatorTime * 2.4f * animatorFrequency)
            * animatorGravity * 0.20f * animatorAmplitude * animatorTime
            + std::sin(animatorTime * 1.6f * animatorFrequency)
            * animatorGravity * 0.12f * animatorAmplitude * animatorTime;
    check(std::abs((animatedState.velocityX - baselineAnimatorState.velocityX) - expectedAnimatorX) < 0.01f,
          "Wiggle plus Orbit matches compatibility X velocity");
    check(std::abs((animatedState.velocityY - baselineAnimatorState.velocityY) - expectedAnimatorY) < 0.01f,
          "Float plus Orbit matches compatibility Y velocity");

"""
 put(t,"    return 0;\n",tests+"    return 0;\n","animator regression tests")
def app():
 p="matterae-original/android/PluginsActivity.java"
 replace(p,"||target.teleportable||target.animatorMask!=0||target.exportContacts","||target.teleportable||target.exportContacts","allow native animator bodies")
 put(p,"                        definition.acceptsMagnetism=target.acceptsMagnetism;\n","""                        definition.acceptsMagnetism=target.acceptsMagnetism;
                        definition.animatorMask=target.animatorMask;
                        definition.animatorAmplitude=target.animatorAmplitude;
                        definition.animatorFrequency=target.animatorFrequency;
                        definition.animatorTime=target.animatorTime;
""","pass animator options to native body")
if MODE in ("native","all"): native()
if MODE in ("app","all"): app()
print("Native Newton body-animator patch "+MODE+": PASS")
