const assert = require("node:assert/strict");
const planck = require("../planck.min.js");

for (const name of ["World","Vec2","Box","Edge","DistanceJoint","RevoluteJoint","WeldJoint"]) {
  assert.equal(typeof planck[name], "function", "Planck export missing: " + name);
}

const world = new planck.World({gravity: planck.Vec2(0, 10)});
const ground = world.createBody({type:"static", position:planck.Vec2(0, 5)});
ground.createFixture(planck.Edge(planck.Vec2(-10, 0), planck.Vec2(10, 0)), {friction:0.5});
const body = world.createBody({type:"dynamic", position:planck.Vec2(0, 0)});
body.createFixture(planck.Box(0.5, 0.5), {density:1, friction:0.3, restitution:0.5});
for (let i=0; i<60; i++) world.step(1/60, 8, 3);
assert.ok(body.getPosition().y > 0.1, "dynamic body did not respond to gravity");

const anchor = world.createBody({type:"static", position:planck.Vec2(3, 0)});
const distance = planck.DistanceJoint({length:2, frequencyHz:0, dampingRatio:0.3}, body, body.getPosition(), anchor, anchor.getPosition());
world.createJoint(distance);
assert.ok(world.getJointList(), "distance joint was not created");

const pivotWorld = new planck.World({gravity:planck.Vec2(0, 0)});
const pivotA = pivotWorld.createBody({type:"dynamic", position:planck.Vec2(0, 0)});
pivotA.createFixture(planck.Box(0.5, 0.5), {density:1});
const pivotB = pivotWorld.createBody({type:"static", position:planck.Vec2(1, 0)});
pivotWorld.createJoint(planck.RevoluteJoint({}, pivotA, pivotB, planck.Vec2(0.5, 0)));
const weldWorld = new planck.World({gravity:planck.Vec2(0, 0)});
const weldA = weldWorld.createBody({type:"dynamic"});
weldA.createFixture(planck.Box(0.5, 0.5), {density:1});
const weldB = weldWorld.createBody({type:"static", position:planck.Vec2(1, 0)});
weldWorld.createJoint(planck.WeldJoint({frequencyHz:0, dampingRatio:0}, weldA, weldB, planck.Vec2(0.5, 0)));

console.log("Newton Lite Planck.js smoke test: PASS");
