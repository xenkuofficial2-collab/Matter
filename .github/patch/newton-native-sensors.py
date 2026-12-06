#!/usr/bin/env python3
"""Add native Box2D body sensors and expose overlap pairs to the Keyflow host."""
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
    if new in s:return
    n=s.count(old)
    if n!=1:raise SystemExit(f"{label}: expected one anchor, got {n}")
    p.write_text(s.replace(old,new,1),encoding="utf-8")
def native():
    h="native-newton/include/newton_engine.h";e="native-newton/src/newton_engine.cpp"
    j="native-newton/src/newton_jni.cpp";b="native-newton/NativeNewtonBridge.java"
    t="native-newton/tests/newton_core_test.cpp"
    put(h,"#include <string>\n","#include <string>\n#include <utility>\n","sensor pair include")
    put(h,"    void resetContactEvents();\n","    void resetContactEvents();\n    std::vector<std::pair<int,int>> activeSensorPairs() const;\n","native sensor API")
    old="""class NewtonContactListener final : public b2ContactListener {
public:
    const std::unordered_map<const b2Body*, int>* bodyIds = nullptr;
    std::unordered_set<int>* collidedBodies = nullptr;

    void PreSolve(b2Contact* contact, const b2Manifold*) override {
        if (!contact || !contact->IsEnabled() || !bodyIds || !collidedBodies
                || contact->GetManifold()->pointCount <= 0) return;
        const b2Body* bodyA = contact->GetFixtureA()->GetBody();
        const b2Body* bodyB = contact->GetFixtureB()->GetBody();
        const auto a = bodyIds->find(bodyA);
        const auto b = bodyIds->find(bodyB);
        if (a != bodyIds->end()) collidedBodies->insert(a->second);
        if (b != bodyIds->end()) collidedBodies->insert(b->second);
    }
};"""
    new="""class NewtonContactListener final : public b2ContactListener {
public:
    const std::unordered_map<const b2Body*, int>* bodyIds = nullptr;
    std::unordered_set<int>* collidedBodies = nullptr;
    void BeginContact(b2Contact* contact) override { mark(contact); }
    void PreSolve(b2Contact* contact, const b2Manifold*) override {
        if (!contact || !contact->IsEnabled() || !contact->GetManifold()
                || contact->GetManifold()->pointCount <= 0) return;
        mark(contact);
    }
private:
    void mark(b2Contact* contact) {
        if (!contact || !bodyIds || !collidedBodies) return;
        const b2Body* bodyA = contact->GetFixtureA()->GetBody();
        const b2Body* bodyB = contact->GetFixtureB()->GetBody();
        const auto a = bodyIds->find(bodyA);
        const auto b = bodyIds->find(bodyB);
        if (a != bodyIds->end()) collidedBodies->insert(a->second);
        if (b != bodyIds->end()) collidedBodies->insert(b->second);
    }
};"""
    put(e,old,new,"sensor contact listener")
    anchor="""void World::resetContactEvents() {
    if (impl_) impl_->collidedBodies.clear();
}
"""
    add=anchor+"""
std::vector<std::pair<int,int>> World::activeSensorPairs() const {
    std::vector<std::pair<int,int>> pairs;
    if (!impl_) return pairs;
    for (const b2Contact* contact = impl_->world.GetContactList(); contact; contact = contact->GetNext()) {
        if (!contact->IsTouching()) continue;
        const b2Fixture* fixtureA = contact->GetFixtureA();
        const b2Fixture* fixtureB = contact->GetFixtureB();
        const bool sensorA = fixtureA && fixtureA->IsSensor();
        const bool sensorB = fixtureB && fixtureB->IsSensor();
        if (!sensorA && !sensorB) continue;
        const auto a = impl_->bodyIds.find(fixtureA->GetBody());
        const auto b = impl_->bodyIds.find(fixtureB->GetBody());
        if (a == impl_->bodyIds.end() || b == impl_->bodyIds.end()) continue;
        int sensorId = sensorA ? a->second : b->second;
        int bodyId = sensorA ? b->second : a->second;
        if (sensorA && sensorB && bodyId < sensorId) std::swap(sensorId, bodyId);
        pairs.emplace_back(sensorId, bodyId);
    }
    std::sort(pairs.begin(), pairs.end());
    pairs.erase(std::unique(pairs.begin(), pairs.end()), pairs.end());
    return pairs;
}
"""
    put(e,anchor,add,"active sensor pairs implementation")
    jni="""extern "C" JNIEXPORT jintArray JNICALL
Java_com_ryn_keyflaw_plugins_NativeNewtonBridge_nativeGetSensorPairs(JNIEnv* env, jclass, jlong handle) {
    World* world = worldFrom(handle);
    if (!world) return nullptr;
    const auto pairs = world->activeSensorPairs();
    std::vector<jint> values;
    values.reserve(pairs.size() * 2);
    for (const auto& pair : pairs) { values.push_back(pair.first); values.push_back(pair.second); }
    jintArray result = env->NewIntArray(static_cast<jsize>(values.size()));
    if (result && !values.empty()) env->SetIntArrayRegion(result, 0, static_cast<jsize>(values.size()), values.data());
    return result;
}

"""
    put(j,'extern "C" JNIEXPORT jint JNICALL\nJava_com_ryn_keyflaw_plugins_NativeNewtonBridge_nativeBodyCount',jni+'extern "C" JNIEXPORT jint JNICALL\nJava_com_ryn_keyflaw_plugins_NativeNewtonBridge_nativeBodyCount',"sensor pairs JNI")
    put(b,"    private static native int nativeBodyCount(long handle);\n","    private static native int nativeBodyCount(long handle);\n    private static native int[] nativeGetSensorPairs(long handle);\n","sensor JNI declaration")
    put(b,"        public synchronized int bodyCount() { requireOpen(); return nativeBodyCount(handle); }\n","        public synchronized int bodyCount() { requireOpen(); return nativeBodyCount(handle); }\n        public synchronized int[] activeSensorPairs() { requireOpen(); int[] v=nativeGetSensorPairs(handle); return v==null?new int[0]:v; }\n","sensor Java API")
    tests="""    // Box2D sensor bodies expose touching pairs without solid collision response.
    World sensorWorld(0.0f, 0.0f);
    BodyDefinition sensorBody = box(201, BodyType::Static, 100.0f, 100.0f, 20.0f, 20.0f);
    sensorBody.sensor = true;
    BodyDefinition sensedBody = box(202, BodyType::Dynamic, 100.0f, 100.0f, 8.0f, 8.0f);
    check(sensorWorld.addBody(sensorBody) && sensorWorld.addBody(sensedBody), "sensor body creation");
    sensorWorld.step(1.0f / 60.0f, 8, 3);
    const auto activeSensors = sensorWorld.activeSensorPairs();
    check(activeSensors.size() == 1 && activeSensors[0].first == 201 && activeSensors[0].second == 202,
          "sensor overlap reports the correct sensor/body pair");
    BodyState sensedState;
    check(sensorWorld.getState(201, &sensedState) && sensedState.collided,
          "sensor contact is reflected in collision state");
    check(sensorWorld.setTransform(202, 200.0f, 200.0f, 0.0f), "move body out of sensor");
    sensorWorld.step(1.0f / 60.0f, 8, 3);
    check(sensorWorld.activeSensorPairs().empty(), "sensor pair exits after bodies separate");

"""
    put(t,"    return 0;\n",tests+"    return 0;\n","native sensor regressions")
def app():
    p="matterae-original/android/PluginsActivity.java"
    replace(p,"target.sensor||target.sleeping","target.sleeping","allow native body sensors")
    replace(p,"target.sleeping||target.waterlike","||target.sleeping||target.waterlike","preserve native route predicate")
    put(p,"                        definition.sensor=false;\n","                        definition.sensor=target.sensor;\n","pass sensor fixture flag")
    old="""                sensorMemory.clear();sensorMemory.addAll(engine.activeSensorPairs());
                if(!engine.sensorEvents().isEmpty())lastSensorEvent=engine.sensorEvents().get(engine.sensorEvents().size()-1).toString();"""
    new="""                if(nativeActive&&nativeWorld!=null)updateNativeSensorMemory();
                else {
                    sensorMemory.clear();sensorMemory.addAll(engine.activeSensorPairs());
                    if(!engine.sensorEvents().isEmpty())lastSensorEvent=engine.sensorEvents().get(engine.sensorEvents().size()-1).toString();
                }"""
    put(p,old,new,"native sensor event update route")
    method="""            private void updateNativeSensorMemory() {
                int[] pairs=nativeWorld.activeSensorPairs();
                Set<String> current=new HashSet<>();
                for(int i=0;i+1<pairs.length;i+=2) {
                    Body sensorBody=null,otherBody=null;
                    for(Map.Entry<Body,Integer> entry:nativeIds.entrySet()) {
                        if(entry.getValue()==pairs[i])sensorBody=entry.getKey();
                        if(entry.getValue()==pairs[i+1])otherBody=entry.getKey();
                    }
                    if(sensorBody==null||otherBody==null)continue;
                    String sensorId=ids.get(sensorBody),bodyId=ids.get(otherBody);
                    if(sensorId==null||bodyId==null)continue;
                    current.add("body:"+sensorId+"\\u0000"+bodyId);
                }
                for(String pair:current) {
                    int split=pair.indexOf('\\u0000');if(split<0)continue;
                    String sensor=pair.substring(0,split),bodyId=pair.substring(split+1);
                    String sensorId=sensor.startsWith("body:")?sensor.substring(5):sensor;
                    lastSensorEvent=(sensorMemory.contains(pair)?"STAY":"ENTER")+": "+sensorId+" → "+bodyId;
                }
                for(String pair:sensorMemory)if(!current.contains(pair)) {
                    int split=pair.indexOf('\\u0000');if(split<0)continue;
                    String sensor=pair.substring(0,split),bodyId=pair.substring(split+1);
                    String sensorId=sensor.startsWith("body:")?sensor.substring(5):sensor;
                    lastSensorEvent="EXIT: "+sensorId+" → "+bodyId;
                }
                sensorMemory.clear();sensorMemory.addAll(current);
            }

"""
    put(p,"            @Override public void close() {\n",method+"            @Override public void close() {\n","native sensor event Java adapter")
if MODE in ("native","all"):native()
if MODE in ("app","all"):app()
print("Native Newton body-sensor patch "+MODE+": PASS")
