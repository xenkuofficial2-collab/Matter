#!/usr/bin/env python3
"""Make saved Follow Parent links participate in Newton preview and bake physics."""
from pathlib import Path
import sys

path = Path(sys.argv[1] if len(sys.argv) > 1 else "matterae-original/android/PluginsActivity.java")
s = path.read_text(encoding="utf-8")

field_old = """            final Map<Body,String> ids=new IdentityHashMap<>();
            final Set<String> sensorMemory;
"""
field_new = """            final Map<Body,String> ids=new IdentityHashMap<>();
            // Child -> parent relationships saved by the Follow Parent inspector.
            // They are converted into real Weld constraints for both preview and bake.
            final Map<Body,Body> linkedParents=new IdentityHashMap<>();
            final Set<String> sensorMemory;
"""
if field_new not in s:
    if s.count(field_old) != 1:
        raise SystemExit("SimulationSession field anchor not found exactly once")
    s = s.replace(field_old, field_new, 1)

constructor_old = """                for(Body body:state){
                    MatterMotionEngine.Body nativeBody=engineBody(body);
                    String id=nativeBody.id;
                    ids.put(body,id);engineBodies.put(id,nativeBody);engine.addBody(nativeBody);
                }
                if(joints!=null)for(MatterMotionEngine.Constraint joint:joints)engine.addConstraint(joint);
                if(zones!=null)for(MatterMotionEngine.SensorZone zone:zones)engine.addSensorZone(zone);
                if(sensorSeed!=null)engine.seedSensorPairs(sensorSeed);
                if(linked&&state.size()>1){
                    Body first=state.get(0),second=state.get(1);
                    MatterMotionEngine.Body a=engineBodies.get(ids.get(first)),b=engineBodies.get(ids.get(second));
                    if(a!=null&&b!=null)engine.addConstraint(MatterMotionEngine.Constraint.between(
                            "legacy-link",a,b,MatterMotionEngine.ConstraintType.DISTANCE));
                }                nativeActive=tryCreateNativeWorld(joints,zones,sensorSeed,linked);
"""
constructor_new = """                for(Body body:state){
                    MatterMotionEngine.Body nativeBody=engineBody(body);
                    String id=nativeBody.id;
                    ids.put(body,id);engineBodies.put(id,nativeBody);engine.addBody(nativeBody);
                }
                List<MatterMotionEngine.Constraint> sessionJoints=new ArrayList<>();
                if(joints!=null)sessionJoints.addAll(joints);
                Map<String,Body> bodiesByLayerId=new HashMap<>();
                for(Body body:state)if(body!=null&&body.targetLayerId!=null&&!body.targetLayerId.isEmpty())
                    bodiesByLayerId.put(body.targetLayerId,body);
                for(Body child:state){
                    if(child==null||child.targetLayerId==null||child.targetLayerId.isEmpty())continue;
                    String parentId=PuppetParentFollowBridge.getParentLink(child.targetLayerId);
                    Body parent=parentId==null?null:bodiesByLayerId.get(parentId);
                    if(parent==null||parent==child)continue;
                    MatterMotionEngine.Body parentBody=engineBodies.get(ids.get(parent));
                    MatterMotionEngine.Body childBody=engineBodies.get(ids.get(child));
                    if(parentBody==null||childBody==null)continue;
                    linkedParents.put(child,parent);
                    // A linked child inherits the parent's participation mode. This prevents
                    // an unselected child from becoming a static anchor that freezes its parent.
                    int parentType=parentBody.physicsType();
                    if(parentBody.isDynamicActive()||parentType==MatterMotionEngine.NEWTON_KINEMATIC){
                        childBody.newtonType=MatterMotionEngine.NEWTON_DYNAMIC;childBody.mode=0;
                    }else{
                        childBody.newtonType=parentType;childBody.mode=parentBody.mode;
                    }
                    childBody.enabled=childBody.enabled&&parentBody.enabled;
                    childBody.gravityScale=parentBody.gravityScale;
                    boolean hasWeld=false;
                    for(MatterMotionEngine.Constraint joint:sessionJoints){
                        if(joint.type==MatterMotionEngine.ConstraintType.WELD
                                &&((joint.bodyA.equals(parentBody.id)&&joint.bodyB.equals(childBody.id))
                                ||(joint.bodyA.equals(childBody.id)&&joint.bodyB.equals(parentBody.id)))){
                            hasWeld=true;break;
                        }
                    }
                    if(!hasWeld)sessionJoints.add(MatterMotionEngine.Constraint.between(
                            "parent-follow-"+childBody.id,parentBody,childBody,MatterMotionEngine.ConstraintType.WELD));
                }
                for(MatterMotionEngine.Constraint joint:sessionJoints)engine.addConstraint(joint);
                if(zones!=null)for(MatterMotionEngine.SensorZone zone:zones)engine.addSensorZone(zone);
                if(sensorSeed!=null)engine.seedSensorPairs(sensorSeed);
                if(linked&&state.size()>1){
                    Body first=state.get(0),second=state.get(1);
                    MatterMotionEngine.Body a=engineBodies.get(ids.get(first)),b=engineBodies.get(ids.get(second));
                    if(a!=null&&b!=null)engine.addConstraint(MatterMotionEngine.Constraint.between(
                            "legacy-link",a,b,MatterMotionEngine.ConstraintType.DISTANCE));
                }
                // Linked child bodies can inherit a parent's runtime body mode (for example,
                // when a trigger wakes). Keep these scenes on the compatibility solver until
                // the native JNI bridge supports live body-type switching for linked pairs.
                nativeActive=linkedParents.isEmpty()&&tryCreateNativeWorld(sessionJoints,zones,sensorSeed,linked);
"""
if constructor_new not in s:
    if s.count(constructor_old) != 1:
        raise SystemExit("SimulationSession constructor anchor not found exactly once")
    s = s.replace(constructor_old, constructor_new, 1)

step_old = """                if(nativeActive) {
                    try { stepNative(dt); }
"""
step_new = """                // Keep linked children in the same participation state as their parent
                // when a trigger/dormant body changes state during the simulation.
                for(Map.Entry<Body,Body> relation:linkedParents.entrySet()){
                    MatterMotionEngine.Body childTarget=engineBodies.get(ids.get(relation.getKey()));
                    MatterMotionEngine.Body parentTarget=engineBodies.get(ids.get(relation.getValue()));
                    if(childTarget==null||parentTarget==null)continue;
                    int parentType=parentTarget.physicsType();
                    if(parentTarget.isDynamicActive()||parentType==MatterMotionEngine.NEWTON_KINEMATIC){
                        childTarget.newtonType=MatterMotionEngine.NEWTON_DYNAMIC;childTarget.mode=0;
                    }else{
                        childTarget.newtonType=parentType;childTarget.mode=parentTarget.mode;
                    }
                    childTarget.enabled=relation.getKey().physicsEnabled&&parentTarget.enabled;
                    childTarget.gravityScale=parentTarget.gravityScale;
                    childTarget.sleeping=parentTarget.sleeping;
                }
                if(nativeActive) {
                    try { stepNative(dt); }
"""
if step_new not in s:
    if s.count(step_old) != 1:
        raise SystemExit("SimulationSession step anchor not found exactly once")
    s = s.replace(step_old, step_new, 1)

bake_old = """        List<String> targetLayerIds() {
            List<String> ids=new ArrayList<>();
            for(Body b:bodies)if(b.simulationSelected&&b.physicsEnabled&&b.targetLayerId!=null&&!ids.contains(b.targetLayerId))ids.add(b.targetLayerId);
            return ids;
        }
"""
bake_new = """        List<String> targetLayerIds() {
            List<String> ids=new ArrayList<>();
            for(Body b:bodies)if(b.simulationSelected&&b.physicsEnabled&&b.targetLayerId!=null&&!ids.contains(b.targetLayerId))ids.add(b.targetLayerId);
            // A selected parent carries every saved linked descendant into the bake,
            // even when the child is not separately selected in the Bodies panel.
            boolean changed;
            do {
                changed=false;
                for(Body child:bodies){
                    if(child==null||!child.physicsEnabled||child.targetLayerId==null
                            ||child.targetLayerId.isEmpty()||ids.contains(child.targetLayerId))continue;
                    String parentId=PuppetParentFollowBridge.getParentLink(child.targetLayerId);
                    if(parentId!=null&&ids.contains(parentId)){
                        ids.add(child.targetLayerId);changed=true;
                    }
                }
            } while(changed);
            return ids;
        }
"""
if bake_new not in s:
    if s.count(bake_old)!=1:
        raise SystemExit("targetLayerIds bake anchor not found exactly once")
    s=s.replace(bake_old,bake_new,1)

path.write_text(s, encoding="utf-8")
print("Newton parent links now create Weld constraints in preview and bake, and linked descendants are included in timeline export")
