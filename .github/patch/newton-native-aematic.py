#!/usr/bin/env python3
"""Pass sampled AEmatic target springs to native Box2D and test their response."""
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
def app():
    p="matterae-original/android/PluginsActivity.java"
    # Prior feature patches add/remove predicates in this block, so edit only the
    # route guard rather than depending on the whole multi-line expression.
    routeStart=p.read_text(encoding="utf-8")
    methodAt=routeStart.find("private boolean tryCreateNativeWorld")
    if methodAt<0: raise SystemExit("native world factory not found")
    guardStart=routeStart.find("if(type< MatterMotionEngine.NEWTON_DYNAMIC",methodAt)
    if guardStart<0: raise SystemExit("native route type condition not found")
    guardEnd=routeStart.find(") {",guardStart)
    if guardEnd<0: raise SystemExit("native route condition terminator not found")
    guard=routeStart[guardStart:guardEnd+3]
    oldType="type>MatterMotionEngine.NEWTON_KINEMATIC"
    newType="(type>MatterMotionEngine.NEWTON_KINEMATIC&&type!=MatterMotionEngine.NEWTON_AEMATIC)"
    if newType not in guard:
        if guard.count(oldType)!=1: raise SystemExit("AEmatic route type gate is ambiguous")
        guard=guard.replace(oldType,newType,1)
    guard=guard.replace("||target.hasAematicTarget","")
    if "target.hasAematicTarget" in guard: raise SystemExit("sampled target still forces Java fallback")
    routeStart=routeStart[:guardStart]+guard+routeStart[guardStart+len(routeStart[guardStart:guardEnd+3]):]
    p.write_text(routeStart,encoding="utf-8")
    put(p,"                        definition.animatorTime=target.animatorTime;\n","""                        definition.animatorTime=target.animatorTime;
                        definition.hasAematicTarget=target.hasAematicTarget;
                        definition.aematicTargetX=target.aematicTargetX;
                        definition.aematicTargetY=target.aematicTargetY;
                        definition.aematicTargetAngle=target.aematicTargetAngle;
                        definition.aematicTension=target.aematicTension;
                        definition.aematicDamping=target.aematicDamping;
""","AEmatic fields to native body")
    # Refresh the target sampled for this frame before the bulk native step.
    put(p,"                float[] states=nativeWorld.stepAndGetStates(substep,count,solverIterations,\n","""                for(Body source:sourceBodies) {
                    Integer nativeId=nativeIds.get(source);
                    if(nativeId==null)continue;
                    MatterMotionEngine.Body target=engineBodies.get(ids.get(source));
                    if(target==null)continue;
                    boolean activeAematic=target.newtonType==MatterMotionEngine.NEWTON_AEMATIC
                            &&target.hasAematicTarget;
                    if(!nativeWorld.setAematicTarget(nativeId,activeAematic,
                            target.aematicTargetX,target.aematicTargetY,target.aematicTargetAngle,
                            target.aematicTension,target.aematicDamping))
                        throw new IllegalStateException("Native AEmatic target update failed");
                }
                float[] states=nativeWorld.stepAndGetStates(substep,count,solverIterations,
""","per-frame AEmatic target update")
def native():
    h="native-newton/include/newton_engine.h";e="native-newton/src/newton_engine.cpp"
    j="native-newton/src/newton_jni.cpp";b="native-newton/NativeNewtonBridge.java"
    t="native-newton/tests/newton_core_test.cpp"
    put(h,"    float animatorTime = 0.0f;\n","""    float animatorTime = 0.0f;
    bool hasAematicTarget = false;
    float aematicTargetX = 0.0f, aematicTargetY = 0.0f, aematicTargetAngle = 0.0f;
    float aematicTension = 0.65f, aematicDamping = 0.15f;
""","AEmatic body properties")
    put(h,"    bool setEnabled(int id, bool enabled);\n","    bool setEnabled(int id, bool enabled);\n    bool setAematicTarget(int id, bool active, float x, float y, float angle, float tension, float damping);\n","AEmatic native API")
    put(e,"    std::unordered_map<int, Animator> animators;\n","""    std::unordered_map<int, Animator> animators;
    struct AEmatic { bool active; float x, y, angle, tension, damping; };
    std::unordered_map<int, AEmatic> aematics;
""","AEmatic world state")
    put(e,"            || !finite(definition.animatorTime) || definition.animatorAmplitude < 0.0f\n","""            || !finite(definition.animatorTime) || !finite(definition.aematicTargetX)
            || !finite(definition.aematicTargetY) || !finite(definition.aematicTargetAngle)
            || !finite(definition.aematicTension) || !finite(definition.aematicDamping)
            || definition.aematicTension < 0.0f || definition.aematicTension > 2.0f
            || definition.aematicDamping < 0.0f || definition.aematicDamping > 2.0f
            || definition.animatorAmplitude < 0.0f
""","validate AEmatic fields")
    put(e,"    impl_->animators.emplace(definition.id, Impl::Animator{definition.animatorMask,\n        definition.animatorAmplitude, definition.animatorFrequency, definition.animatorTime});\n","""    impl_->animators.emplace(definition.id, Impl::Animator{definition.animatorMask,
        definition.animatorAmplitude, definition.animatorFrequency, definition.animatorTime});
    impl_->aematics.emplace(definition.id, Impl::AEmatic{definition.hasAematicTarget,
        definition.aematicTargetX, definition.aematicTargetY, definition.aematicTargetAngle,
        definition.aematicTension, definition.aematicDamping});
""","store AEmatic configuration")
    put(e,"    impl_->animators.erase(id);\n","    impl_->animators.erase(id);\n    impl_->aematics.erase(id);\n","remove AEmatic configuration")
    # Add the per-frame setter beside setEnabled().
    anchor="""bool World::setEnabled(int id, bool enabled) {
"""
    setter="""bool World::setAematicTarget(int id, bool active, float x, float y, float angle,
                              float tension, float damping) {
    if (!impl_ || !std::isfinite(x) || !std::isfinite(y) || !std::isfinite(angle)
            || !std::isfinite(tension) || !std::isfinite(damping)
            || tension < 0.0f || tension > 2.0f || damping < 0.0f || damping > 2.0f) return false;
    const auto found = impl_->aematics.find(id);
    if (found == impl_->aematics.end()) return false;
    found->second = Impl::AEmatic{active, x, y, angle, tension, damping};
    return true;
}

"""
    put(e,anchor,setter+anchor,"AEmatic target setter")
    stepAnchor="""    // Match the compatibility engine's body-pair velocity change and radial falloff.
"""
    aematic="""    // Match MatterMotionEngine's gravity-then-AEmatic spring/damper velocity update.
    // Box2D adds gravity inside Step(), so remove that same increment after solving the
    // Java compatibility solver's post-gravity spring velocity.
    for (const auto& entry : impl_->aematics) {
        const auto bodyEntry = impl_->bodies.find(entry.first);
        if (bodyEntry == impl_->bodies.end()) continue;
        b2Body* body = bodyEntry->second;
        const auto& target = entry.second;
        if (!target.active || !body->IsEnabled() || body->GetType() != b2_dynamicBody
                || !body->IsAwake()) continue;
        const float spring = std::max(0.01f, target.tension) * 18.0f;
        const float dampingFactor = std::max(0.0f, target.damping) * 8.0f;
        const b2Vec2 gravity = body->GetGravityScale() * impl_->world.GetGravity();
        const b2Vec2 velocity = body->GetLinearVelocity();
        const b2Vec2 postGravity = velocity + bounded * gravity;
        const b2Vec2 positionPixels = kPixelsPerMetre * body->GetPosition();
        const float correctionX = (target.x - positionPixels.x) * spring * bounded / kPixelsPerMetre;
        const float correctionY = (target.y - positionPixels.y) * spring * bounded / kPixelsPerMetre;
        const b2Vec2 expectedVelocity(postGravity.x + correctionX - postGravity.x * dampingFactor * bounded,
                                      postGravity.y + correctionY - postGravity.y * dampingFactor * bounded);
        body->SetLinearVelocity(expectedVelocity - bounded * gravity);
        if (!body->IsFixedRotation()) {
            float angleError = target.angle - body->GetAngle();
            constexpr float pi = 3.14159265358979323846f;
            while (angleError > pi) angleError -= 2.0f * pi;
            while (angleError < -pi) angleError += 2.0f * pi;
            const float angularVelocity = body->GetAngularVelocity();
            body->SetAngularVelocity(angularVelocity + angleError * spring * 0.35f * bounded
                    - angularVelocity * dampingFactor * bounded);
        }
    }
"""
    put(e,stepAnchor,aematic+stepAnchor,"AEmatic spring step")
    put(j,"        jint animatorMask, jfloat animatorAmplitude, jfloat animatorFrequency, jfloat animatorTime) {","""        jint animatorMask, jfloat animatorAmplitude, jfloat animatorFrequency, jfloat animatorTime,
        jboolean hasAematicTarget, jfloat aematicTargetX, jfloat aematicTargetY,
        jfloat aematicTargetAngle, jfloat aematicTension, jfloat aematicDamping) {""","AEmatic JNI args")
    put(j,"    definition.animatorTime = animatorTime;\n","""    definition.animatorTime = animatorTime;
    definition.hasAematicTarget = hasAematicTarget == JNI_TRUE;
    definition.aematicTargetX = aematicTargetX;
    definition.aematicTargetY = aematicTargetY;
    definition.aematicTargetAngle = aematicTargetAngle;
    definition.aematicTension = aematicTension;
    definition.aematicDamping = aematicDamping;
""","AEmatic JNI body fields")
    jniFn="""extern "C" JNIEXPORT jboolean JNICALL
Java_com_ryn_keyflaw_plugins_NativeNewtonBridge_nativeSetAematicTarget(
        JNIEnv*, jclass, jlong handle, jint id, jboolean active,
        jfloat x, jfloat y, jfloat angle, jfloat tension, jfloat damping) {
    World* world = worldFrom(handle);
    return world && world->setAematicTarget(id, active == JNI_TRUE, x, y, angle, tension, damping)
            ? JNI_TRUE : JNI_FALSE;
}

"""
    put(j,'extern "C" JNIEXPORT jboolean JNICALL\nJava_com_ryn_keyflaw_plugins_NativeNewtonBridge_nativeRemoveBody',jniFn+'extern "C" JNIEXPORT jboolean JNICALL\nJava_com_ryn_keyflaw_plugins_NativeNewtonBridge_nativeRemoveBody',"AEmatic target JNI setter")
    put(b,"            float animatorAmplitude, float animatorFrequency, float animatorTime);\n","""            float animatorAmplitude, float animatorFrequency, float animatorTime,
            boolean hasAematicTarget, float aematicTargetX, float aematicTargetY,
            float aematicTargetAngle, float aematicTension, float aematicDamping);
""","AEmatic Java native declaration")
    put(b,"        public int animatorMask; public float animatorAmplitude = 1f, animatorFrequency = 1f, animatorTime;\n","""        public int animatorMask; public float animatorAmplitude = 1f, animatorFrequency = 1f, animatorTime;
        public boolean hasAematicTarget;
        public float aematicTargetX, aematicTargetY, aematicTargetAngle, aematicTension = .65f, aematicDamping = .15f;
""","AEmatic Java body properties")
    put(b,"    private static native boolean nativeSetEnabled(long handle, int id, boolean enabled);\n","    private static native boolean nativeSetEnabled(long handle, int id, boolean enabled);\n    private static native boolean nativeSetAematicTarget(long handle, int id, boolean active, float x, float y, float angle, float tension, float damping);\n","AEmatic JNI declaration")
    put(b,"        public synchronized boolean setEnabled(int id, boolean enabled) { requireOpen(); return nativeSetEnabled(handle, id, enabled); }\n","""        public synchronized boolean setEnabled(int id, boolean enabled) { requireOpen(); return nativeSetEnabled(handle, id, enabled); }
        public synchronized boolean setAematicTarget(int id, boolean active, float x, float y, float angle, float tension, float damping) {
            requireOpen(); return nativeSetAematicTarget(handle, id, active, x, y, angle, tension, damping);
        }
""","AEmatic Java API")
    put(b,"                    body.animatorMask, body.animatorAmplitude, body.animatorFrequency, body.animatorTime);\n","""                    body.animatorMask, body.animatorAmplitude, body.animatorFrequency, body.animatorTime,
                    body.hasAematicTarget, body.aematicTargetX, body.aematicTargetY, body.aematicTargetAngle,
                    body.aematicTension, body.aematicDamping);
""","pass initial AEmatic data")
    tests="""    // AEmatic reproduces Java's gravity-then-spring/damper response and tracks live targets.
    World aematicWorld(0.0f, 980.0f);
    BodyDefinition aematicBody = box(401, BodyType::AEmatic, 100.0f, 100.0f, 8.0f, 8.0f);
    aematicBody.hasAematicTarget = true;
    aematicBody.aematicTargetX = 140.0f;
    aematicBody.aematicTargetY = 180.0f;
    aematicBody.aematicTargetAngle = 0.5f;
    aematicBody.aematicTension = 0.65f;
    aematicBody.aematicDamping = 0.15f;
    check(aematicWorld.addBody(aematicBody), "AEmatic body creation");
    aematicWorld.step(1.0f / 60.0f, 8, 3);
    BodyState aematicState;
    check(aematicWorld.getState(401, &aematicState), "AEmatic body state");
    const float aematicDt = 1.0f / 60.0f;
    const float aematicSpring = 0.65f * 18.0f, aematicDamping = 0.15f * 8.0f;
    const float aematicBaseVy = 980.0f * aematicDt;
    const float expectedAematicVx = 40.0f * aematicSpring * aematicDt;
    const float expectedAematicVy = aematicBaseVy + 80.0f * aematicSpring * aematicDt
            - aematicBaseVy * aematicDamping * aematicDt;
    const float expectedAematicAngular = 0.5f * aematicSpring * 0.35f * aematicDt;
    check(std::abs(aematicState.velocityX - expectedAematicVx) < 0.01f, "AEmatic X spring response");
    check(std::abs(aematicState.velocityY - expectedAematicVy) < 0.01f, "AEmatic Y gravity and spring response");
    check(std::abs(aematicState.angularVelocity - expectedAematicAngular) < 0.001f, "AEmatic angular response");
    check(aematicWorld.setAematicTarget(401, true, 180.0f, 120.0f, -0.25f, 0.8f, 0.2f),
          "AEmatic target refresh");
"""
    put(t,"    return 0;\n",tests+"    return 0;\n","AEmatic regression tests")
if MODE in ("native","all"):native()
if MODE in ("app","all"):app()
print("Native Newton AEmatic patch "+MODE+": PASS")
