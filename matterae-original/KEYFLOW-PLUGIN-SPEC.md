# Newton-style physics plugin for Keyflow

Status: active, incomplete implementation. This document describes the single built-in Newton workspace. It is not a MatterAE module and there is no separate Newton Lite product.

## Puppet parent-follow progress (2026-12-07)

Keyflow's native ancestor-chain resolver reads `KR2XxHdAY.VcEHm` as the parent layer ID and walks upward by matching it to each layer's `fzZ6OQ2f` ID. The render-only bridge uses this confirmed field, evaluates the parent's Puppet mesh at the requested composition time, and interpolates child displacement inside the actual triangulated mesh. It uses a copied render-transform map so saved transforms and keyframes are not written during preview.

Nested parent chains are processed parent-first with cycle guards. Parent attachment coordinates use Keyflow's native ANCHOR_X/ANCHOR_Y fields in X/Y order. The affine rotation/scale response and combined parent translation, rotation and scale still require Android-device verification.

## Group Puppet mesh preparation

The Group bridge uses Keyflow's native Group compositor bounds routine (`sDnRi.eUCyQ`) with the live renderer, evaluated composition layers and transform map. It resolves the Group's ordered child IDs, builds a bounded rectangular triangle grid, serializes it with Keyflow's native mesh serializer (`xj.S0kCW1EOq`), validates it with Keyflow's native mesh parser, and attaches the generated mesh path to the Group's existing Puppet state. A new Group with a null Puppet state receives Keyflow's own default Puppet state only after a valid mesh has been generated and parsed. The existing Keyflow Group renderer remains responsible for drawing the composite child content, so source layers remain independently editable and native opacity, masks, visibility and stacking continue through that renderer.

The mesh is a uniform deformation grid over the composite bounds, not a traced alpha-contour topology. Generated meshes are refreshed when live renderer bounds change; a cache avoids reparsing an unchanged generated mesh every frame. Only bridge-generated files are replaced or cleaned up. Both PuppetPin rest coordinates and current/deformed coordinates are remapped proportionally from the previous generated mesh dimensions, while imported/user-authored mesh paths and their pins are never overwritten. Parent-follow samples the Group's evaluated Puppet mesh using the same native dimensions. JVM tests cover grid topology, rectangle coverage, bounded resolution, invalid topology, both PuppetPin coordinate pairs, rotated/scaled bounds, transparent mesh-hole rejection and parent deformation math.

**Still requiring a real Android-device check:** the host build cannot prove correct pin editing, mesh deformation on complex Group content, nested Groups at animation time, child mask/opacity behavior in the Puppet overlay, or project save/reopen. Those are explicitly unverified until runtime testing.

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

## Group Puppet mesh preparation

Keyflow already composites Group children in its native renderer and routes the Group model through the ordinary Puppet mesh evaluator. The Group mesh bridge obtains the actual Group bounds through Keyflow's native `sDnRi.eUCyQ` routine (with its required immutable empty-map singleton), creates a bounded rectangular triangle grid, serializes it with the native `xj.S0kCW1EOq` mesh serializer, validates it with Keyflow's own mesh parser, and attaches the mesh path to the existing Group Puppet state. The source children remain separate editable layers.

The PUPPET eligibility branch prepares this mesh only for the native `CWUidU` Group source and enables the tool only when preparation succeeds. This is an initial uniform grid, not an alpha-contour mesh. It does not yet rebuild itself when Group contents or bounds change. Pin editing, deformation, masks, visibility, opacity, transforms and project save/reopen still require device verification.

## Required verification

CI must pass the native C++ tests, Java regression suite, Android JNI/DEX integration, APK rebuild, alignment and signing. That is a build check only. The following still need on-device verification in Keyflow on Android 12:

- Exact text font/style, multiline text and thin glyph counters.
- Complex custom paths, holes, alpha silhouettes and layer pre-compositions.
- Agreement between viewport positions and the actual composition at different anchors, rotations and scales.
- All body and world setting effects, including switches between native and compatibility solver.
- Joint interaction and long-running preview performance.
- Keyframe application, reopening the project, and undo behavior.

Do not claim full Newton parity or exact shape support until these device cases pass.
## Non-destructive Group Puppet mesh preparation (in progress)

The Group mesh source is being routed through Keyflow's existing off-screen layer renderer. The new bridge computes animated descendant bounds from Keyflow's live layer snapshot, including each child's anchor, scale and rotation, then provides dimensions to Keyflow's alpha-mask rasterizer. The actual mask therefore comes from the Group compositor rather than a solid replacement rectangle, retaining transparent gaps and the renderer's child content.

The Puppet inspector is gated on a Group having measurable child content. Children remain separate source layers and are not merged or replaced. This is an initial composite-mesh integration; group-local coordinates, nested groups, masks, re-parenting and full deformed composite rendering still require runtime/device validation.
