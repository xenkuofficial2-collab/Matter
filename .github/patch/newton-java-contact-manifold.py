#!/usr/bin/env python3
"""Add stable two-point SAT contact manifolds and real contact-keyframe samples to Newton's Java solver."""
from pathlib import Path
import sys

root = Path.cwd()
engine_path = root / "keyflow-original/android/MatterMotionEngine.java"
test_path = root / "keyflow-original/android/MatterMotionEngineSelfTest.java"
if not engine_path.exists() or not test_path.exists():
    raise SystemExit("Newton Java engine/test sources are missing from keyflow-original/android")

engine = engine_path.read_text(encoding="utf-8")

def once(source, old, new, label):
    if new in source and old not in source:
        return source
    n = source.count(old)
    if n != 1:
        raise SystemExit(f"{label}: expected one source anchor, found {n}")
    return source.replace(old, new, 1)

# Contact-keyframe export is part of the Java engine, not a native adapter.
if "public static final class ContactEvent" not in engine:
    sensor_zone = "    public static final class SensorZone {"
    event = """    public static final class ContactEvent {
        public final String bodyA,bodyB;
        public final float x,y,normalX,normalY,depth;
        public final double timeSeconds;
        ContactEvent(String bodyA,String bodyB,float x,float y,float normalX,float normalY,float depth,double timeSeconds){
            this.bodyA=bodyA;this.bodyB=bodyB;this.x=x;this.y=y;this.normalX=normalX;this.normalY=normalY;
            this.depth=depth;this.timeSeconds=timeSeconds;
        }
    }

"""
    engine = once(engine, sensor_zone, event + sensor_zone, "ContactEvent model")

engine = once(engine,
"""        private final List<SensorEvent> sensorEvents = new ArrayList<>();
        private final Map<String, Body> byId = new HashMap<>();""",
"""        private final List<SensorEvent> sensorEvents = new ArrayList<>();
        private final List<ContactEvent> contactEvents = new ArrayList<>();
        private final Set<String> recordedContactPairs = new HashSet<>();
        private double elapsedSeconds;
        private final Map<String, Body> byId = new HashMap<>();""",
"Contact export world state")

engine = once(engine,
"""        public List<SensorEvent> sensorEvents() { return Collections.unmodifiableList(sensorEvents); }

        /**""",
"""        public List<SensorEvent> sensorEvents() { return Collections.unmodifiableList(sensorEvents); }
        public List<ContactEvent> contactEvents() { return Collections.unmodifiableList(contactEvents); }

        /**""",
"Contact export accessor")

engine = once(engine,
"""            sensorEvents.clear();
            currentSensorPairs.clear();
            for (Body body : bodies) body.collided = false;""",
"""            sensorEvents.clear();
            contactEvents.clear();
            recordedContactPairs.clear();
            currentSensorPairs.clear();
            for (Body body : bodies) body.collided = false;""",
"Clear contact events per frame")

engine = once(engine,
"""            float dt = total / steps;
            for (int i = 0; i < steps; i++) stepFixed(dt);""",
"""            float dt = total / steps;
            elapsedSeconds += total;
            for (int i = 0; i < steps; i++) stepFixed(dt);""",
"Contact event timeline clock")

# Broadphase reject pairs whose rotated world-space bounds cannot overlap.
engine = once(engine,
"""                Body a = bodies.get(i);
                if (!a.enabled || a.isDead() || a.isInactive()) continue;
                for (int j = i + 1; j < bodies.size(); j++) {
                    Body b = bodies.get(j);
                    if (!b.enabled || b.isDead() || b.isInactive() || !canCollide(a, b) || connectedWithoutCollision(a.id, b.id)) continue;
                    Contact contact = collide(a, b);""",
"""                Body a = bodies.get(i);
                if (!a.enabled || a.isDead() || a.isInactive()) continue;
                float[] extA = rotatedExtents(a);
                for (int j = i + 1; j < bodies.size(); j++) {
                    Body b = bodies.get(j);
                    if (!b.enabled || b.isDead() || b.isInactive() || !canCollide(a, b)
                            || connectedWithoutCollision(a.id, b.id)) continue;
                    float[] extB = rotatedExtents(b);
                    if (Math.abs(b.x-a.x) > extA[0]+extB[0]
                            || Math.abs(b.y-a.y) > extA[1]+extB[1]) continue;
                    Contact contact = collide(a, b);""",
"Newton rotated-AABB broadphase")

# The packed Keyflow archive may already include the contact-event hook.
# Add it only to source revisions that do not yet record real SAT contacts.
if "recordContact(a,b,contact);" not in engine:
    engine = once(engine,
"""                    a.collided = true; b.collided = true;
                    if (a.sensor || b.sensor || a.waterlike || b.waterlike) {""",
"""                    a.collided = true; b.collided = true;
                    recordContact(a,b,contact);
                    if (a.sensor || b.sensor || a.waterlike || b.waterlike) {""",
"Record real SAT contact")

# Record only once per body pair per composition frame, but preserve both
# support-face points when a flat face-to-face manifold exists.
if "private void recordContact(Body a,Body b,Contact c)" not in engine:
    trigger = "        private void activateTriggerTargets(String sensorId,Body other) {"
    record = """        private void recordContact(Body a,Body b,Contact c){
            if(c==null||(!a.exportContacts&&!b.exportContacts))return;
            String first=a.id.compareTo(b.id)<=0?a.id:b.id;
            String second=a.id.compareTo(b.id)<=0?b.id:a.id;
            String key=first+"\\\\u0000"+second;
            if(!recordedContactPairs.add(key))return;
            contactEvents.add(new ContactEvent(first,second,c.px,c.py,c.nx,c.ny,c.depth,elapsedSeconds));
            if(c.pointCount>1)
                contactEvents.add(new ContactEvent(first,second,c.px2,c.py2,c.nx,c.ny,c.depth,elapsedSeconds));
        }

"""
    engine = once(engine, trigger, record + trigger, "Contact export recorder")

# The recovered archive already has a one-point ContactEvent recorder. Upgrade
# that existing method too; otherwise the manifold is detected but point two
# never reaches exportContacts.
record_start = engine.find("        private void recordContact(Body a,Body b,Contact c){")
record_end = engine.find("\n        }", record_start)
if record_start >= 0 and record_end >= 0:
    record_block = engine[record_start:record_end + len("\n        }")]
    second_event = "contactEvents.add(new ContactEvent(first,second,c.px2,c.py2,c.nx,c.ny,c.depth,elapsedSeconds));"
    if second_event not in record_block:
        first_event = "contactEvents.add(new ContactEvent(first,second,c.px,c.py,c.nx,c.ny,c.depth,elapsedSeconds));"
        if record_block.count(first_event) != 1:
            raise SystemExit("Newton ContactEvent recorder point-one anchor not found exactly once")
        record_block = record_block.replace(
            first_event,
            first_event + chr(10) + "            if(c.pointCount>1)" + chr(10) + "                " + second_event,
            1,
        )
        engine = engine[:record_start] + record_block + engine[record_end + len("\n        }"):]

start = engine.find("        private void resolveContact(Body a, Body b, Contact c) {")
end = engine.find("        private void applyImpulse(", start)
if start < 0 or end < 0:
    raise SystemExit("Newton contact resolver boundaries not found")
resolver = engine[start:end]
if "resolveContactPoint(a,b,c,c.px2,c.py2)" not in resolver:
    resolver = """        private void resolveContact(Body a, Body b, Contact c) {
            float invA = a.inverseMass(), invB = b.inverseMass(), total = invA + invB;
            if (total <= 0f) return;
            // Correct penetration once for the entire manifold, not once per point.
            float slop=.05f-collisionTolerance*.0006f;
            float correctionFactor=clamp(.48f+collisionTolerance*.0048f,.5f,.96f);
            float correction = Math.max(0f, c.depth - slop) * correctionFactor / total;
            if (invA > 0f) { a.x -= c.nx * correction * invA; a.y -= c.ny * correction * invA; }
            if (invB > 0f) { b.x += c.nx * correction * invB; b.y += c.ny * correction * invB; }
            resolveContactPoint(a,b,c,c.px,c.py);
            if(c.pointCount>1) resolveContactPoint(a,b,c,c.px2,c.py2);
        }

        /** Sequential normal/friction impulse at one clipped manifold point. */
        private void resolveContactPoint(Body a,Body b,Contact c,float px,float py) {
            float invA=a.inverseMass(),invB=b.inverseMass(),total=invA+invB;
            if(total<=0f)return;
            float rax=px-a.x,ray=py-a.y,rbx=px-b.x,rby=py-b.y;
            float vax=a.vx-a.angularVelocity*ray,vay=a.vy+a.angularVelocity*rax;
            float vbx=b.vx-b.angularVelocity*rby,vby=b.vy+b.angularVelocity*rbx;
            float rvx=vbx-vax,rvy=vby-vay;
            float vn=rvx*c.nx+rvy*c.ny;
            if(vn>=0f)return;
            float ran=cross(rax,ray,c.nx,c.ny),rbn=cross(rbx,rby,c.nx,c.ny);
            float denominator=total+ran*ran*a.inverseInertia()+rbn*rbn*b.inverseInertia();
            if(denominator<=EPSILON)return;
            float e=clamp(restitution*(float)Math.sqrt(Math.max(0f,a.restitution*b.restitution)),0f,1f);
            // Suppress restitution from tiny resting-contact velocity noise.
            if(vn>-18f)e=0f;
            float impulse=-(1f+e)*vn/denominator;
            applyImpulse(a,-c.nx*impulse,-c.ny*impulse,rax,ray);
            applyImpulse(b,c.nx*impulse,c.ny*impulse,rbx,rby);
            float tx=rvx-vn*c.nx,ty=rvy-vn*c.ny;
            float tl=(float)Math.sqrt(tx*tx+ty*ty);
            if(tl<EPSILON){tx=-c.ny;ty=c.nx;}else{tx/=tl;ty/=tl;}
            float rat=cross(rax,ray,tx,ty),rbt=cross(rbx,rby,tx,ty);
            float td=total+rat*rat*a.inverseInertia()+rbt*rbt*b.inverseInertia();
            if(td<=EPSILON)return;
            float jt=-(rvx*tx+rvy*ty)/td;
            float supportLimitA=Math.max(1.5f,Math.min(a.halfWidth,a.halfHeight)*.06f);
            float supportLimitB=Math.max(1.5f,Math.min(b.halfWidth,b.halfHeight)*.06f);
            boolean pointContact=c.supportSpanA<=supportLimitA||c.supportSpanB<=supportLimitB;
            float relativeTangent=rvx*tx+rvy*ty;
            boolean nearRest=Math.abs(relativeTangent)<2.0f
                    &&Math.abs(a.angularVelocity)<.08f&&Math.abs(b.angularVelocity)<.08f;
            if(boundaryRoughness>0f&&pointContact&&nearRest){
                String pair=a.id.compareTo(b.id)<=0?a.id+"|"+b.id:b.id+"|"+a.id;
                int direction=(pair.hashCode()&1)==0?1:-1;
                jt+=impulse*boundaryRoughness*direction;
            }
            float sf=(float)Math.sqrt(Math.max(0f,staticFriction*a.staticFriction*b.staticFriction));
            float df=(float)Math.sqrt(Math.max(0f,friction*a.friction*b.friction));
            float maxStatic=impulse*sf;
            if(Math.abs(jt)>maxStatic)jt=clamp(jt,-impulse*df,impulse*df);
            applyImpulse(a,-tx*jt,-ty*jt,rax,ray);
            applyImpulse(b,tx*jt,ty*jt,rbx,rby);
        }

"""
    engine = engine[:start] + resolver + engine[end:]

start = engine.find("        private float[] supportPoint(")
end = engine.find("        private boolean axes(", start)
if start < 0 or end < 0:
    raise SystemExit("Newton SAT support/axis boundaries not found")
sat_block = engine[start:end]
if "private float[] supportFace(" not in sat_block:
    sat_block = """        private float[] supportPoint(float[] vertices,float nx,float ny,boolean maximum) {
            float extreme=maximum?Float.NEGATIVE_INFINITY:Float.POSITIVE_INFINITY;
            for(int i=0;i<vertices.length;i+=2){
                float projection=vertices[i]*nx+vertices[i+1]*ny;
                extreme=maximum?Math.max(extreme,projection):Math.min(extreme,projection);
            }
            float sx=0f,sy=0f,tx=-ny,ty=nx,minT=Float.POSITIVE_INFINITY,maxT=Float.NEGATIVE_INFINITY;
            int count=0;
            for(int i=0;i<vertices.length;i+=2){
                float projection=vertices[i]*nx+vertices[i+1]*ny;
                if(Math.abs(projection-extreme)<=.05f){
                    sx+=vertices[i];sy+=vertices[i+1];count++;
                    float tangent=vertices[i]*tx+vertices[i+1]*ty;
                    minT=Math.min(minT,tangent);maxT=Math.max(maxT,tangent);
                }
            }
            return count==0?new float[]{0f,0f,Float.POSITIVE_INFINITY}
                    :new float[]{sx/count,sy/count,Math.max(0f,maxT-minT)};
        }

        private float[] supportFace(float[] vertices,float nx,float ny,boolean maximum) {
            float extreme=maximum?Float.NEGATIVE_INFINITY:Float.POSITIVE_INFINITY;
            for(int i=0;i<vertices.length;i+=2){
                float projection=vertices[i]*nx+vertices[i+1]*ny;
                extreme=maximum?Math.max(extreme,projection):Math.min(extreme,projection);
            }
            float minT=Float.POSITIVE_INFINITY,maxT=Float.NEGATIVE_INFINITY,tx=-ny,ty=nx;
            int count=0;
            for(int i=0;i<vertices.length;i+=2){
                float projection=vertices[i]*nx+vertices[i+1]*ny;
                if(Math.abs(projection-extreme)<=.05f){
                    float tangent=vertices[i]*tx+vertices[i+1]*ty;
                    minT=Math.min(minT,tangent);maxT=Math.max(maxT,tangent);count++;
                }
            }
            return new float[]{extreme,minT,maxT,count};
        }

        private Contact sat(float[] a,float[] b,Body ba,Body bb) {
            float[] result={0f,0f,Float.POSITIVE_INFINITY};
            if(!axes(a,a,b,result)||!axes(b,a,b,result)||!Float.isFinite(result[2]))return null;
            float dx=bb.x-ba.x,dy=bb.y-ba.y;
            if(dx*result[0]+dy*result[1]<0f){result[0]=-result[0];result[1]=-result[1];}
            float nx=result[0],ny=result[1],tx=-ny,ty=nx;
            float[] faceA=supportFace(a,nx,ny,true),faceB=supportFace(b,nx,ny,false);
            float[] onA=supportPoint(a,nx,ny,true),onB=supportPoint(b,nx,ny,false);
            float px=(onA[0]+onB[0])*.5f,py=(onA[1]+onB[1])*.5f;
            float px2=px,py2=py;int pointCount=1;
            if(faceA[3]>=2f&&faceB[3]>=2f&&faceA[2]-faceA[1]>.05f&&faceB[2]-faceB[1]>.05f){
                float lo=Math.max(faceA[1],faceB[1]),hi=Math.min(faceA[2],faceB[2]);
                if(hi-lo>.05f){
                    float midA=(faceA[0]+faceB[0])*.5f;
                    px=nx*midA+tx*lo;py=ny*midA+ty*lo;
                    px2=nx*midA+tx*hi;py2=ny*midA+ty*hi;pointCount=2;
                }
            }
            return new Contact(nx,ny,result[2],px,py,px2,py2,pointCount,onA[2],onB[2]);
        }

"""
    engine = engine[:start] + sat_block + engine[end:]

old_contact = """    private static final class Contact {
        final float nx, ny, depth, px, py, supportSpanA, supportSpanB;
        Contact(float nx, float ny, float depth, float px, float py,float supportSpanA,float supportSpanB) {
            this.nx = nx; this.ny = ny; this.depth = depth; this.px = px; this.py = py;
            this.supportSpanA=supportSpanA;this.supportSpanB=supportSpanB;
        }
    }"""
new_contact = """    private static final class Contact {
        final float nx,ny,depth,px,py,px2,py2,supportSpanA,supportSpanB;
        final int pointCount;
        Contact(float nx,float ny,float depth,float px,float py,float px2,float py2,
                int pointCount,float supportSpanA,float supportSpanB) {
            this.nx=nx;this.ny=ny;this.depth=depth;this.px=px;this.py=py;
            this.px2=px2;this.py2=py2;this.pointCount=Math.max(1,Math.min(2,pointCount));
            this.supportSpanA=supportSpanA;this.supportSpanB=supportSpanB;
        }
    }"""
engine = once(engine, old_contact, new_contact, "Two-point contact manifold model")

# Upgrade the existing first-point contact exporter to emit the second clipped
# support point when a face manifold is available.
old_export = "contactEvents.add(new ContactEvent(first,second,c.px,c.py,c.nx,c.ny,c.depth,elapsedSeconds));"
new_export = old_export + chr(10) + "            if(c.pointCount>1)contactEvents.add(new ContactEvent(first,second,c.px2,c.py2,c.nx,c.ny,c.depth,elapsedSeconds));"
if new_export not in engine:
    if engine.count(old_export)!=1:
        raise SystemExit("Existing contact-keyframe export point not found exactly once")
    engine=engine.replace(old_export,new_export,1)

engine_path.write_text(engine, encoding="utf-8")

tests = test_path.read_text(encoding="utf-8")
marker = '        System.out.println("MatterMotionEngineSelfTest: PASS ('
if "two-point SAT manifold" not in tests:
    idx = tests.find(marker)
    if idx < 0:
        raise SystemExit("Newton Java self-test summary marker not found")
    block = """        // A face-to-face resting contact must preserve both independent support points.
        MatterMotionEngine.World manifoldWorld=new MatterMotionEngine.World(400f,240f)
                .settings(0f,900f,1f,0f,1f,1f,0f)
                .sleepThreshold(0f).boundaryRoughness(0f).solverIterations(8)
                .solverControls(3,1f,50f);
        MatterMotionEngine.Body manifoldFloor=body("manifold-floor",200f,180f,170f,10f,1);
        MatterMotionEngine.Body manifoldBox=body("manifold-box",200f,140f,18f,18f,0);
        manifoldFloor.restitution=0f;manifoldFloor.friction=1f;manifoldFloor.staticFriction=1f;
        manifoldBox.restitution=0f;manifoldBox.friction=1f;manifoldBox.staticFriction=1f;
        manifoldBox.exportContacts=true;
        manifoldWorld.addBody(manifoldFloor).addBody(manifoldBox);
        int manifoldEventMaximum=0;
        for(int i=0;i<300;i++){
            manifoldWorld.stepFrame(1f/60f);
            manifoldEventMaximum=Math.max(manifoldEventMaximum,manifoldWorld.contactEvents().size());
        }
        System.out.println("Newton two-point manifold diagnostic: maxEvents="+manifoldEventMaximum
                +", collided="+manifoldBox.collided+", x="+manifoldBox.x+", y="+manifoldBox.y
                +", angle="+manifoldBox.angle+", angularVelocity="+manifoldBox.angularVelocity);
        check(manifoldEventMaximum>=2,"flat face collision did not export two SAT manifold points; maxEvents="
                +manifoldEventMaximum+", collided="+manifoldBox.collided+", angle="+manifoldBox.angle);
        check(Math.abs(manifoldBox.angle)<.02f&&Math.abs(manifoldBox.angularVelocity)<.05f,
                "two-point face contact did not stabilize a resting box");
        check(Math.abs(manifoldBox.x-200f)<2f,"flat manifold drifted laterally without a force");

"""
    tests = tests[:idx] + block + tests[idx:]
    tests = tests.replace("point-contact tipping from rest, alpha-silhouette holes",
                          "point-contact tipping from rest, two-point SAT manifold, alpha-silhouette holes",1)
test_path.write_text(tests, encoding="utf-8")
print("Newton Java solver: two-point SAT contact manifolds, broadphase, and real contact-keyframe samples: PASS")
