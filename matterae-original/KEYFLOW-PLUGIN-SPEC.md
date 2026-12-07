# Newton-style physics plugin for Keyflow

Status: active, incomplete implementation. This document describes the single built-in Newton workspace. It is not a MatterAE module and there is no separate Newton Lite product.

## Puppet parent and Group inheritance

The render-only Puppet bridge reads the native `parentId` field (`VcEHm`) first. If there is no explicit parent, it may use `groupId` (`SxeTCYIx`) only when that ID resolves to a Keyflow `CWUidU` Group layer with an active Puppet mesh. Ordinary Group membership alone never creates an implicit parent link.

The bridge samples the mesh's piecewise-affine deformation and applies its translation plus local rotation/scale Jacobian to the child's temporary transform. Nested links are processed parent-first. Saved transforms and keyframe tracks remain unchanged. This lets a rigged Group drive its top-level members; children explicitly parented to one of those members inherit the result through Keyflow's existing parent matrix chain.

## Puppet parent-follow correction (2026-12-07)

Keyflow's native layer model stores `parentId` in `VcEHm` and `groupId` in `SxeTCYIx`. The parent-follow bridge reads the former only. It evaluates the parent's Puppet mesh at composition time, samples the mesh displacement at the child's source-local attachment point, and applies the offset to a copied render-transform map. Saved transforms and keyframe tracks are not modified.

Nested parent chains are processed parent-first. Group membership alone is not treated as parentage; a Group layer can act as a Puppet parent when Keyflow supplies a real parent relationship and an evaluable Puppet mesh for that group layer.

## Product goal

Provide one Newton-like 2D rigid-body physics workspace inside the existing Keyflow Android editor. Keep Keyflow's composition, project layers, timeline, original screens and installed non-physics tools intact. The Newton entry opens a composition-aware viewport and its body, joint, world and export controls.

The experience should be modelled on Newton's documented layer/body workflow: turn composition layers into rigid bodies, derive collision shapes from source geometry, preview their motion, edit body/world settings, add constraints, and write standard editable position/rotation keyframes back to the project when requested.

## Workspace

Phone navigation:
1. **VIEW** — composition preview, selection, fit, hand tool and collision overlay.
2. **BODIES** — project layer list, selection and participation controls.
3. **BODY PROPS** — selected body's type, hitbox, density, friction, bounce, damping, gravity scale, velocity and other properties.
4. **JOINTS** — add and edit constraints between bodies.
5. **WORLD** — gravity, time scale, material, solver, bounds and global controls.
6. **EXPORT** — apply or undo standard editable timeline keyframes.

These are pages of one integrated plugin, not separate plugin products. The preview stays composition-aware and must agree with the actual Keyflow layer positions, dimensions, anchor points, scale, rotation and visibility.

## Shape requirements

Collision shapes must represent the source layer, not merely its rectangular bounds.

- Prefer real Keyflow vector/custom paths when exposed by the source model.
- Use text glyph outlines, preserving the source Typeface where available, font proportions, counters/holes, multiline layout and line metrics.
- Use alpha silhouettes for raster-only artwork, preserving transparent holes and thin features within the selected mesh precision.
- Preserve path aspect ratio. Preview geometry, collision geometry, and source layer transforms must use the same scaling and anchor rules.
- Offer explicit shape modes such as exact source shape, rectangle, ellipse, circle and convex hull.
- Detect invalid or unsupported contours. Never silently replace a complex shape with a fattened rectangle without indicating the fallback.

## Physics requirements

Newton-style body controls should have real effects, including Dynamic, Static, Kinematic and dormant/sleeping behavior; density; friction and restitution; linear/angular damping; fixed rotation; initial linear/angular velocity; gravity scale, including inverted gravity; collision groups and masks; and world-level gravity, time scale, solver controls and boundaries.

Joint families should include Distance, Spring, Rope, Pin, Pivot, Piston, Wheel, Weld and Blob-style constraints. Sensors, forces, portals and trigger behavior should be available where their Keyflow integration is implemented.

A setting must never remain in the UI as a no-op. When the selected scene or setting is not represented by the native Box2D backend, Newton must use the compatibility solver and visibly report the active route.

## Single-plugin rule

There is one Newton entry in Keyflow. Do not auto-install, publish or advertise a second Newton Lite/Planck.js physics page. Preserve unrelated user-installed tools; migration may remove only the known old bundled Newton Lite ID.

## Current implementation boundary

The independent native backend uses Box2D 2.4.0 and Poly2Tri through JNI. It is not Motion Boutique's proprietary source or binary and it is not yet feature-identical.

Current native routing covers ordinary Dynamic, Static and Kinematic contour bodies, world gravity, signed body gravity scale, density, friction, restitution, damping, fixed rotation, collision filters and composition bounds. It also routes representable Distance, Spring, Rope, Pin, Pivot, Piston, Wheel and Weld constraints to native Box2D; Blob is represented as its Spring-link network. Magnetism body-pair velocity changes use the same squared radial falloff and acceptance switch in native Box2D. Unsupported constraint controls (including Wheel translation limits and linear motors), sensor zones, linked trigger actions, portals and advanced body behaviors continue to use the Java compatibility solver rather than being silently ignored. Ordinary Box2D sensor bodies report native overlap pairs and ENTER/STAY/EXIT state. AEmatic bodies with sampled targets use the native spring/damper update; their target position, angle, tension and damping are passed through JNI and refreshed every simulation frame. Waterlike bodies use non-solid fluid regions with buoyancy, drag, lift and density-based surface response. Grenade bodies use a native fuse timer, ray-count sampling, solid occlusion and mass-scaled radial impulses.

The recent stabilization pass also separates the six workspace pages, applies aspect-preserving geometry mapping, corrects anchor-to-centre placement, refreshes native material settings when world sliders change, and batches native body-state transfer through JNI.

## Required verification

CI must pass the native C++ tests, Java regression suite, Android JNI/DEX integration, APK rebuild, alignment and signing. That is a build check only. The following still need on-device verification in Keyflow on Android 12:

- Exact text font/style, multiline text and thin glyph counters.
- Complex custom paths, holes, alpha silhouettes and layer pre-compositions.
- Agreement between viewport positions and the actual composition at different anchors, rotations and scales.
- All body and world setting effects, including switches between native and compatibility solver.
- Joint interaction and long-running preview performance.
- Keyframe application, reopening the project, and undo behavior.

Do not claim full Newton parity or exact shape support until these device cases pass.