#!/usr/bin/env python3
"""Merge adjacent Poly2Tri triangles into convex Box2D fixtures to remove internal seam contacts."""
from pathlib import Path
import sys

ROOT = Path.cwd()
MODE = sys.argv[1] if len(sys.argv) > 1 else "all"

def replace_once(path: Path, old: str, new: str, label: str) -> None:
    text = path.read_text(encoding="utf-8")
    if new in text:
        return
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"{label}: expected one anchor, found {count}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")

def apply_native() -> None:
    header = ROOT / "native-newton/include/newton_engine.h"
    engine = ROOT / "native-newton/src/newton_engine.cpp"
    test = ROOT / "native-newton/tests/newton_core_test.cpp"

    replace_once(header,
        "    int bodyCount() const;\n",
        "    int bodyCount() const;\n    int fixtureCount(int id) const;\n",
        "expose fixture count for regression tests")

    helper_marker = "struct RingInfo {\n"
    helpers = r"""// Adjacent triangulation cells must not remain independent fixtures.
// Box2D reports contacts on internal triangle edges too, which can create tiny
// normal changes/jitter for round bodies resting or sliding on other shapes.
bool samePoint(const b2Vec2& a, const b2Vec2& b) {
    const float dx = a.x - b.x;
    const float dy = a.y - b.y;
    return dx * dx + dy * dy <= 1.0e-10f;
}

double polygonArea(const std::vector<b2Vec2>& polygon) {
    double area = 0.0;
    for (std::size_t i = 0; i < polygon.size(); ++i) {
        const b2Vec2& a = polygon[i];
        const b2Vec2& b = polygon[(i + 1) % polygon.size()];
        area += static_cast<double>(a.x) * b.y - static_cast<double>(b.x) * a.y;
    }
    return area * 0.5;
}

float turn(const b2Vec2& a, const b2Vec2& b, const b2Vec2& c) {
    return (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x);
}

bool normalizeConvexPolygon(std::vector<b2Vec2>* polygon) {
    if (!polygon) return false;
    std::vector<b2Vec2> clean;
    clean.reserve(polygon->size());
    for (const b2Vec2& point : *polygon) {
        if (clean.empty() || !samePoint(clean.back(), point)) clean.push_back(point);
    }
    if (clean.size() > 2 && samePoint(clean.front(), clean.back())) clean.pop_back();

    bool changed = true;
    while (changed && clean.size() > 3) {
        changed = false;
        for (std::size_t i = 0; i < clean.size(); ++i) {
            const b2Vec2& a = clean[(i + clean.size() - 1) % clean.size()];
            const b2Vec2& b = clean[i];
            const b2Vec2& c = clean[(i + 1) % clean.size()];
            if (std::abs(turn(a, b, c)) <= 1.0e-7f) {
                clean.erase(clean.begin() + static_cast<std::ptrdiff_t>(i));
                changed = true;
                break;
            }
        }
    }
    if (clean.size() < 3 || clean.size() > b2_maxPolygonVertices) return false;
    if (std::abs(polygonArea(clean)) <= 1.0e-10) return false;
    if (polygonArea(clean) < 0.0) std::reverse(clean.begin(), clean.end());

    bool hasPositiveTurn = false;
    for (std::size_t i = 0; i < clean.size(); ++i) {
        const float crossValue = turn(clean[i], clean[(i + 1) % clean.size()],
                                       clean[(i + 2) % clean.size()]);
        if (crossValue < -1.0e-7f) return false;
        hasPositiveTurn = hasPositiveTurn || crossValue > 1.0e-7f;
    }
    if (!hasPositiveTurn) return false;

    b2PolygonShape shape;
    shape.Set(clean.data(), static_cast<int>(clean.size()));
    if (!shape.Validate()) return false;
    *polygon = std::move(clean);
    return true;
}

bool tryMergeAdjacent(const std::vector<b2Vec2>& a, const std::vector<b2Vec2>& b,
                      std::vector<b2Vec2>* merged) {
    if (!merged || a.size() < 3 || b.size() < 3
            || a.size() + b.size() - 2 > b2_maxPolygonVertices) return false;
    const double expectedArea = std::abs(polygonArea(a)) + std::abs(polygonArea(b));

    for (std::size_t i = 0; i < a.size(); ++i) {
        const std::size_t iNext = (i + 1) % a.size();
        for (std::size_t j = 0; j < b.size(); ++j) {
            const std::size_t jNext = (j + 1) % b.size();
            // Shared edge must have opposite directions in the two CCW faces.
            if (!samePoint(a[i], b[jNext]) || !samePoint(a[iNext], b[j])) continue;

            std::vector<b2Vec2> candidate;
            candidate.reserve(a.size() + b.size() - 2);
            candidate.push_back(a[iNext]);
            for (std::size_t k = (i + 2) % a.size(); ; k = (k + 1) % a.size()) {
                candidate.push_back(a[k]);
                if (k == i) break;
            }
            for (std::size_t k = (j + 2) % b.size(); k != j; k = (k + 1) % b.size()) {
                candidate.push_back(b[k]);
            }

            if (!normalizeConvexPolygon(&candidate)) continue;
            const double actualArea = std::abs(polygonArea(candidate));
            const double areaTolerance = std::max(1.0e-9, expectedArea * 1.0e-4);
            if (std::abs(actualArea - expectedArea) > areaTolerance) continue;
            *merged = std::move(candidate);
            return true;
        }
    }
    return false;
}

void mergeAdjacentConvexPolygons(std::vector<std::vector<b2Vec2>>* polygons) {
    if (!polygons || polygons->size() < 2 || polygons->size() > 256) return;
    for (auto& polygon : *polygons) {
        if (polygonArea(polygon) < 0.0) std::reverse(polygon.begin(), polygon.end());
    }

    // A bounded greedy pass avoids expensive work on pathological high-detail
    // meshes while merging the normal 32–256 point contours used in the editor.
    for (int pass = 0; pass < 12; ++pass) {
        bool mergedThisPass = false;
        for (std::size_t i = 0; i < polygons->size(); ++i) {
            std::size_t j = i + 1;
            while (j < polygons->size()) {
                std::vector<b2Vec2> merged;
                if (tryMergeAdjacent((*polygons)[i], (*polygons)[j], &merged)) {
                    (*polygons)[i] = std::move(merged);
                    polygons->erase(polygons->begin() + static_cast<std::ptrdiff_t>(j));
                    mergedThisPass = true;
                } else {
                    ++j;
                }
            }
        }
        if (!mergedThisPass) break;
    }
}

bool tryCreateCircleFixture(b2Body* body, const std::vector<Vec2>& contour,
                             const b2FixtureDef& prototype) {
    // Only classify a sufficiently sampled, nearly perfect full circle. Ellipses,
    // rounded rectangles, text, irregular artwork and contours with holes continue
    // through the polygon/Poly2Tri path below.
    if (!body || contour.size() < 16 || contour.size() > 512) return false;

    double centerX = 0.0;
    double centerY = 0.0;
    for (const Vec2& point : contour) {
        if (!std::isfinite(point.x) || !std::isfinite(point.y)) return false;
        centerX += point.x;
        centerY += point.y;
    }
    centerX /= static_cast<double>(contour.size());
    centerY /= static_cast<double>(contour.size());

    std::vector<float> angles;
    angles.reserve(contour.size());
    double radiusSum = 0.0;
    float minRadius = std::numeric_limits<float>::max();
    float maxRadius = 0.0f;
    for (const Vec2& point : contour) {
        const float dx = point.x - static_cast<float>(centerX);
        const float dy = point.y - static_cast<float>(centerY);
        const float radius = std::sqrt(dx * dx + dy * dy);
        if (!std::isfinite(radius) || radius <= 0.5f) return false;
        radiusSum += radius;
        minRadius = std::min(minRadius, radius);
        maxRadius = std::max(maxRadius, radius);
        angles.push_back(std::atan2(dy, dx));
    }

    const float radius = static_cast<float>(radiusSum / contour.size());
    if (!std::isfinite(radius) || radius <= 0.5f
            || maxRadius - minRadius > std::max(0.20f, radius * 0.01f)) return false;

    std::sort(angles.begin(), angles.end());
    constexpr float twoPi = 6.28318530717958647692f;
    float largestAngularGap = 0.0f;
    for (std::size_t i = 0; i < angles.size(); ++i) {
        float next = angles[(i + 1) % angles.size()];
        if (i + 1 == angles.size()) next += twoPi;
        largestAngularGap = std::max(largestAngularGap, next - angles[i]);
    }
    if (largestAngularGap > 0.50f) return false;

    constexpr double pi = 3.14159265358979323846;
    const double areaRatio = std::abs(signedArea(contour)) / (pi * radius * radius);
    if (!std::isfinite(areaRatio) || areaRatio < 0.96 || areaRatio > 1.02) return false;

    b2CircleShape circle;
    circle.m_p.Set(static_cast<float>(centerX / kPixelsPerMetre),
                   static_cast<float>(centerY / kPixelsPerMetre));
    circle.m_radius = radius / kPixelsPerMetre;
    b2FixtureDef fixture = prototype;
    fixture.shape = &circle;
    body->CreateFixture(&fixture);
    return true;
}

"""
    replace_once(engine, helper_marker, helpers + helper_marker,
                 "insert convex fixture merge helpers")

    old_triangle_loop = r"""            const std::vector<p2t::Triangle*>& triangles = triangulator.GetTriangles();
            for (p2t::Triangle* triangle : triangles) {
                b2Vec2 vertices[3];
                for (int i = 0; i < 3; ++i) {
                    const p2t::Point* point = triangle->GetPoint(i);
                    vertices[i].Set(static_cast<float>(point->x), static_cast<float>(point->y));
                }
                const float e01x = vertices[1].x - vertices[0].x;
                const float e01y = vertices[1].y - vertices[0].y;
                const float e12x = vertices[2].x - vertices[1].x;
                const float e12y = vertices[2].y - vertices[1].y;
                const float e20x = vertices[0].x - vertices[2].x;
                const float e20y = vertices[0].y - vertices[2].y;
                const float twiceArea = e01x * (vertices[2].y - vertices[0].y)
                        - e01y * (vertices[2].x - vertices[0].x);
                const float minEdgeSquared = std::min({e01x*e01x+e01y*e01y,
                        e12x*e12x+e12y*e12y, e20x*e20x+e20y*e20y});
                if (!std::isfinite(twiceArea) || std::abs(twiceArea) < 1.0e-8f
                        || !std::isfinite(minEdgeSquared) || minEdgeSquared < 1.0e-10f) continue;
                b2PolygonShape shape;
                shape.Set(vertices, 3);
                if (!shape.Validate()) continue;
                if (fixtureCount >= 2048) {
                    if (error) *error = "Body mesh exceeds the native fixture budget";
                    return false;
                }
                fixtureDefinition.shape = &shape;
                body->CreateFixture(&fixtureDefinition);
                ++fixtureCount;
            }
"""
    new_triangle_loop = r"""            const std::vector<p2t::Triangle*>& triangles = triangulator.GetTriangles();
            std::vector<std::vector<b2Vec2>> polygons;
            polygons.reserve(triangles.size());
            for (p2t::Triangle* triangle : triangles) {
                std::vector<b2Vec2> vertices(3);
                for (int i = 0; i < 3; ++i) {
                    const p2t::Point* point = triangle->GetPoint(i);
                    vertices[static_cast<std::size_t>(i)].Set(
                        static_cast<float>(point->x), static_cast<float>(point->y));
                }
                const float twiceArea = turn(vertices[0], vertices[1], vertices[2]);
                const float e01x = vertices[1].x - vertices[0].x;
                const float e01y = vertices[1].y - vertices[0].y;
                const float e12x = vertices[2].x - vertices[1].x;
                const float e12y = vertices[2].y - vertices[1].y;
                const float e20x = vertices[0].x - vertices[2].x;
                const float e20y = vertices[0].y - vertices[2].y;
                const float minEdgeSquared = std::min({e01x*e01x+e01y*e01y,
                        e12x*e12x+e12y*e12y, e20x*e20x+e20y*e20y});
                if (!std::isfinite(twiceArea) || std::abs(twiceArea) < 1.0e-8f
                        || !std::isfinite(minEdgeSquared) || minEdgeSquared < 1.0e-10f) continue;
                if (twiceArea < 0.0f) std::reverse(vertices.begin(), vertices.end());
                polygons.push_back(std::move(vertices));
            }

            mergeAdjacentConvexPolygons(&polygons);
            for (const auto& vertices : polygons) {
                if (vertices.size() < 3 || vertices.size() > b2_maxPolygonVertices) continue;
                b2PolygonShape shape;
                shape.Set(vertices.data(), static_cast<int>(vertices.size()));
                if (!shape.Validate()) continue;
                if (fixtureCount >= 2048) {
                    if (error) *error = "Body mesh exceeds the native fixture budget";
                    return false;
                }
                fixtureDefinition.shape = &shape;
                body->CreateFixture(&fixtureDefinition);
                ++fixtureCount;
            }
"""
    replace_once(engine, old_triangle_loop, new_triangle_loop,
                 "replace one-fixture-per-triangle generation")

    replace_once(engine,
        "    for (std::size_t outerIndex = 0; outerIndex < rings.size(); ++outerIndex) {\n"
        "        if ((rings[outerIndex].depth & 1) != 0) continue;\n\n"
        "        std::vector<std::unique_ptr<p2t::Point>> pointStorage;",
        "    for (std::size_t outerIndex = 0; outerIndex < rings.size(); ++outerIndex) {\n"
        "        if ((rings[outerIndex].depth & 1) != 0) continue;\n"
        "        bool hasDirectHole = false;\n"
        "        for (std::size_t holeIndex = 0; holeIndex < rings.size(); ++holeIndex) {\n"
        "            if (rings[holeIndex].parent == static_cast<int>(outerIndex)\n"
        "                    && rings[holeIndex].depth == rings[outerIndex].depth + 1) {\n"
        "                hasDirectHole = true;\n"
        "                break;\n"
        "            }\n"
        "        }\n"
        "        if (!hasDirectHole && tryCreateCircleFixture(body, rings[outerIndex].points, fixtureDefinition)) {\n"
        "            ++fixtureCount;\n"
        "            continue;\n"
        "        }\n\n"
        "        std::vector<std::unique_ptr<p2t::Point>> pointStorage;",
        "use exact Box2D circle fixture for near-perfect circular contours")

    replace_once(engine,
        "int World::bodyCount() const {\n    return impl_ ? static_cast<int>(impl_->bodies.size()) : 0;\n}\n",
        "int World::bodyCount() const {\n    return impl_ ? static_cast<int>(impl_->bodies.size()) : 0;\n}\n\n"
        "int World::fixtureCount(int id) const {\n"
        "    if (!impl_) return 0;\n"
        "    const auto found = impl_->bodies.find(id);\n"
        "    if (found == impl_->bodies.end()) return 0;\n"
        "    int count = 0;\n"
        "    for (b2Fixture* fixture = found->second->GetFixtureList(); fixture; fixture = fixture->GetNext()) ++count;\n"
        "    return count;\n"
        "}\n",
        "implement fixture count regression API")

    test_marker = '    check(pointContactWorld.addBody(pointCircle), "circle apex fixture creation");'
    test_add = test_marker + '\n    const int circleFixtureCount = pointContactWorld.fixtureCount(41);\n' + \
        '    check(circleFixtureCount == 1, "near-perfect circular contour should use one exact Box2D circle fixture");'
    replace_once(test, test_marker, test_add, "assert near-perfect circles use one exact fixture")

if MODE in ("native", "all"):
    apply_native()
print(f"Newton fixture seam reduction patch ({MODE}): PASS")
