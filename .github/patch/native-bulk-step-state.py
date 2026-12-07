#!/usr/bin/env python3
"""Add a bulk native step/state JNI call and use it in the Keyflow simulation session."""
from pathlib import Path
import sys

ROOT = Path.cwd()
MODE = sys.argv[1] if len(sys.argv) > 1 else "all"


def replace_once(path: Path, old: str, new: str, label: str):
    text = path.read_text(encoding="utf-8")
    count = text.count(old)
    if count == 0 and new in text:
        return
    if count != 1:
        raise SystemExit(f"{label}: expected exactly one anchor, found {count}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")


def apply_native():
    jni = ROOT / "native-newton/src/newton_jni.cpp"
    replace_once(
        jni,
        """extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_ryn_keyflaw_plugins_NativeNewtonBridge_nativeGetState(JNIEnv* env, jclass, jlong handle, jint id) {""",
        """extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_ryn_keyflaw_plugins_NativeNewtonBridge_nativeStepAndGetStates(
        JNIEnv* env, jclass, jlong handle, jfloat seconds, jint substeps,
        jint velocityIterations, jint positionIterations, jintArray bodyIds) {
    World* world = worldFrom(handle);
    if (!world || !bodyIds) return nullptr;
    const jsize count = env->GetArrayLength(bodyIds);
    if (count < 0 || count > 8192) return nullptr;
    std::vector<jint> ids(static_cast<std::size_t>(count));
    if (count > 0) {
        env->GetIntArrayRegion(bodyIds, 0, count, ids.data());
        if (env->ExceptionCheck()) return nullptr;
    }
    const jint boundedSteps = substeps < 1 ? 1 : (substeps > 64 ? 64 : substeps);
    const jint boundedVelocityIterations = velocityIterations < 1 ? 1 :
            (velocityIterations > 32 ? 32 : velocityIterations);
    const jint boundedPositionIterations = positionIterations < 1 ? 1 :
            (positionIterations > 32 ? 32 : positionIterations);
    for (jint step = 0; step < boundedSteps; ++step) {
        world->step(seconds, boundedVelocityIterations, boundedPositionIterations);
    }
    std::vector<jfloat> values(static_cast<std::size_t>(count) * 7);
    for (jsize index = 0; index < count; ++index) {
        BodyState state;
        if (!world->getState(ids[static_cast<std::size_t>(index)], &state)) return nullptr;
        const std::size_t offset = static_cast<std::size_t>(index) * 7;
        values[offset] = state.x;
        values[offset + 1] = state.y;
        values[offset + 2] = state.angleRadians;
        values[offset + 3] = state.velocityX;
        values[offset + 4] = state.velocityY;
        values[offset + 5] = state.angularVelocity;
        values[offset + 6] = state.awake ? 1.0f : 0.0f;
    }
    jfloatArray result = env->NewFloatArray(static_cast<jsize>(values.size()));
    if (result && !values.empty()) {
        env->SetFloatArrayRegion(result, 0, static_cast<jsize>(values.size()), values.data());
    }
    return result;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_ryn_keyflaw_plugins_NativeNewtonBridge_nativeGetState(JNIEnv* env, jclass, jlong handle, jint id) {""",
        "JNI bulk step/state implementation",
    )

    bridge = ROOT / "native-newton/NativeNewtonBridge.java"
    replace_once(
        bridge,
        "    private static native void nativeStep(long handle, float seconds, int velocityIterations, int positionIterations);\n",
        "    private static native void nativeStep(long handle, float seconds, int velocityIterations, int positionIterations);\n"
        "    private static native float[] nativeStepAndGetStates(long handle, float seconds, int substeps,\n"
        "            int velocityIterations, int positionIterations, int[] bodyIds);\n",
        "Java JNI bulk step/state declaration",
    )
    replace_once(
        bridge,
        "        public synchronized void step(float seconds, int velocityIterations, int positionIterations) {\n"
        "            requireOpen(); nativeStep(handle, seconds, velocityIterations, positionIterations);\n"
        "        }\n",
        "        public synchronized void step(float seconds, int velocityIterations, int positionIterations) {\n"
        "            requireOpen(); nativeStep(handle, seconds, velocityIterations, positionIterations);\n"
        "        }\n"
        "        public synchronized float[] stepAndGetStates(float seconds, int substeps,\n"
        "                int velocityIterations, int positionIterations, int[] bodyIds) {\n"
        "            requireOpen();\n"
        "            if (bodyIds == null) throw new IllegalArgumentException(\"bodyIds is null\");\n"
        "            return nativeStepAndGetStates(handle, seconds, substeps, velocityIterations, positionIterations, bodyIds);\n"
        "        }\n",
        "Java World bulk step/state wrapper",
    )


def apply_app():
    path = ROOT / "matterae-original/android/PluginsActivity.java"
    text = path.read_text(encoding="utf-8")

    replace_once(
        path,
        "            final Map<Body,Boolean> nativeEnabled=new IdentityHashMap<>();\n",
        "            final Map<Body,Boolean> nativeEnabled=new IdentityHashMap<>();\n"
        "            final List<Body> nativeStateBodies=new ArrayList<>();\n"
        "            int[] nativeStateIds=new int[0];\n",
        "SimulationSession cached native state order",
    )

    replace_once(
        path,
        "                    float wall=Math.max(80f,Math.max(stageWidth,stageHeight)*.2f);\n",
        "                    nativeStateBodies.clear();\n"
        "                    nativeStateIds=new int[nativeIds.size()];\n"
        "                    int stateIndex=0;\n"
        "                    for(Body source:sourceBodies) {\n"
        "                        Integer bodyId=nativeIds.get(source);\n"
        "                        if(bodyId!=null) {\n"
        "                            if(stateIndex>=nativeStateIds.length) return failNative();\n"
        "                            nativeStateIds[stateIndex]=bodyId;\n"
        "                            nativeStateBodies.add(source);\n"
        "                            stateIndex++;\n"
        "                        }\n"
        "                    }\n"
        "                    if(stateIndex!=nativeStateIds.length) return failNative();\n"
        "                    float wall=Math.max(80f,Math.max(stageWidth,stageHeight)*.2f);\n",
        "cache native state IDs after fixture creation",
    )

    old_step = """                int frameSlices=Math.max(1,(int)Math.ceil(total/(1f/60f)));
                int count=Math.max(1,Math.min(64,frameSlices*Math.max(1,Math.min(8,solverSubsteps))));
                float substep=total/count;
                for(int i=0;i<count;i++)nativeWorld.step(substep,solverIterations,Math.max(3,solverIterations/2));
                for(Body source:sourceBodies) {
                    Integer id=nativeIds.get(source);
                    if(id==null)continue;
                    MatterMotionEngine.Body target=engineBodies.get(ids.get(source));
                    NativeNewtonBridge.BodyState state=nativeWorld.getState(id);
                    if(target==null||state==null)continue;
                    target.x=state.x;target.y=state.y;target.angle=state.angleRadians;
                    target.vx=state.velocityX;target.vy=state.velocityY;
                    target.angularVelocity=state.angularVelocity;target.sleeping=!state.awake;
                    target.collided=false;target.animatorTime+=dt;
                }"""
    new_step = """                int frameSlices=Math.max(1,(int)Math.ceil(total/(1f/60f)));
                int count=Math.max(1,Math.min(64,frameSlices*Math.max(1,Math.min(8,solverSubsteps))));
                float substep=total/count;
                float[] states=nativeWorld.stepAndGetStates(substep,count,solverIterations,
                        Math.max(3,solverIterations/2),nativeStateIds);
                if(states==null||states.length!=nativeStateIds.length*7)
                    throw new IllegalStateException("Native bulk state snapshot was incomplete");
                for(int index=0;index<nativeStateBodies.size();index++) {
                    Body source=nativeStateBodies.get(index);
                    MatterMotionEngine.Body target=engineBodies.get(ids.get(source));
                    if(target==null)continue;
                    int offset=index*7;
                    target.x=states[offset];target.y=states[offset+1];target.angle=states[offset+2];
                    target.vx=states[offset+3];target.vy=states[offset+4];
                    target.angularVelocity=states[offset+5];target.sleeping=states[offset+6]==0f;
                    target.collided=false;target.animatorTime+=dt;
                }"""
    replace_once(path, old_step, new_step, "replace per-body JNI reads with bulk state snapshot")

    text = path.read_text(encoding="utf-8")
    old_cleanup = "nativeWorld=null;nativeIds.clear();nativeEnabled.clear();nativeActive=false;"
    new_cleanup = "nativeWorld=null;nativeIds.clear();nativeEnabled.clear();nativeStateBodies.clear();nativeStateIds=new int[0];nativeActive=false;"
    if text.count(old_cleanup) != 1:
        raise SystemExit(f"native close cleanup anchor expected once, found {text.count(old_cleanup)}")
    text = text.replace(old_cleanup, new_cleanup, 1)

    old_fail = """            private boolean failNative() {
                if(nativeWorld!=null)nativeWorld.close();
                nativeWorld=null;nativeIds.clear();nativeEnabled.clear();return false;
            }"""
    new_fail = """            private boolean failNative() {
                if(nativeWorld!=null)nativeWorld.close();
                nativeWorld=null;nativeIds.clear();nativeEnabled.clear();
                nativeStateBodies.clear();nativeStateIds=new int[0];return false;
            }"""
    replace_once(path, old_fail, new_fail, "native state-order cleanup on wall failure")

    old_catch = """                    if(nativeWorld!=null)nativeWorld.close();
                    nativeWorld=null;nativeIds.clear();nativeEnabled.clear();
                    return false;
                }
            }

            private boolean failNative() {"""
    new_catch = """                    if(nativeWorld!=null)nativeWorld.close();
                    nativeWorld=null;nativeIds.clear();nativeEnabled.clear();
                    nativeStateBodies.clear();nativeStateIds=new int[0];
                    return false;
                }
            }

            private boolean failNative() {"""
    replace_once(path, old_catch, new_catch, "native state-order cleanup on constructor failure")
    path.write_text(text, encoding="utf-8")


if MODE in ("native", "all"):
    apply_native()
if MODE in ("app", "all"):
    apply_app()
print(f"Native bulk step/state patch ({MODE}): PASS")
