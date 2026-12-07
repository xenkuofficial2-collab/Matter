#!/usr/bin/env python3
"""Add native Box2D regressions for Keyflaw's exact composition-edge wall geometry."""
from pathlib import Path

p = Path("native-newton/tests/newton_core_test.cpp")
s = p.read_text(encoding="utf-8")
marker = "    // A ring with an inner contour must leave its hole empty, while the solid\n"
if "Composition-edge walls must contain falling bodies" not in s:
    if marker not in s:
        raise SystemExit("Newton core test insertion point not found")
    test = r"""    // Reproduce the exact thin right/bottom composition walls constructed by
    // PluginsActivity. The strips must begin on the stage edge, remain static,
    // and stop bodies before they leave the visible composition.
    {
        const float stageWidth = 1280.0f;
        const float stageHeight = 720.0f;
        const float largestStageSide = stageWidth > stageHeight ? stageWidth : stageHeight;
        const float wallCandidate = largestStageSide * 0.2f;
        const float wall = wallCandidate > 80.0f ? wallCandidate : 80.0f;
        World boundaryWorld(0.0f, 980.0f);
        BodyDefinition bottom = box(-4, BodyType::Static,
                stageWidth * 0.5f, stageHeight + wall * 0.5f,
                stageWidth * 0.5f + wall, wall * 0.5f);
        bottom.restitution = 0.0f;
        BodyDefinition right = box(-2, BodyType::Static,
                stageWidth + wall * 0.5f, stageHeight * 0.5f,
                wall * 0.5f, stageHeight * 0.5f + wall);
        right.restitution = 0.0f;
        BodyDefinition fallingCircle = box(50, BodyType::Dynamic,
                stageWidth * 0.5f, 480.0f, 18.0f, 18.0f);
        fallingCircle.restitution = 0.0f;
        check(boundaryWorld.addBody(bottom), "composition bottom wall fixture");
        check(boundaryWorld.addBody(right), "composition right wall fixture");
        check(boundaryWorld.addBody(fallingCircle), "composition falling circle fixture");
        for (int i = 0; i < 240; ++i) boundaryWorld.step(1.0f / 60.0f, 8, 3);
        BodyState boundedCircle;
        check(boundaryWorld.getState(50, &boundedCircle), "composition-bound circle state");
        check(boundedCircle.y <= stageHeight - 18.0f + 3.0f,
                "Composition-edge walls must contain falling bodies");
        check(std::abs(boundedCircle.velocityY) < 30.0f,
                "composition bottom wall must stop vertical velocity");

        World rightBoundaryWorld(0.0f, 0.0f);
        BodyDefinition rightWall = box(-2, BodyType::Static,
                stageWidth + wall * 0.5f, stageHeight * 0.5f,
                wall * 0.5f, stageHeight * 0.5f + wall);
        rightWall.restitution = 0.0f;
        BodyDefinition movingBody = box(51, BodyType::Dynamic,
                stageWidth - 100.0f, 300.0f, 18.0f, 18.0f);
        movingBody.restitution = 0.0f;
        check(rightBoundaryWorld.addBody(rightWall), "composition right wall fixture");
        check(rightBoundaryWorld.addBody(movingBody), "composition horizontal body fixture");
        check(rightBoundaryWorld.setVelocity(51, 900.0f, 0.0f, 0.0f),
                "composition horizontal body initial velocity");
        for (int i = 0; i < 120; ++i) rightBoundaryWorld.step(1.0f / 60.0f, 8, 3);
        BodyState rightBoundedBody;
        check(rightBoundaryWorld.getState(51, &rightBoundedBody), "composition right-bound body state");
        check(rightBoundedBody.x <= stageWidth - 18.0f + 3.0f,
                "Composition right wall must contain horizontal bodies");
        check(std::abs(rightBoundedBody.velocityX) < 30.0f,
                "composition right wall must stop horizontal velocity");
    }

"""
    s = s.replace(marker, test + marker, 1)
else:
    print("Native composition-edge regression already present")
    raise SystemExit(0)
if "composition bottom wall must stop vertical velocity" not in s:
    raise SystemExit("Composition-edge regression insertion failed")
p.write_text(s, encoding="utf-8")
print("Native composition-edge collision regression: PASS")
