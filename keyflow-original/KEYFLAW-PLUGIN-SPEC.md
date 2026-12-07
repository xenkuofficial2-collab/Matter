# Newton for Keyflow — product specification

Status: active target; implementation and parity must be verified against the current source and tests.

## Product target

Integrate Newton into the existing Keyflow application with the complete Newton feature set, settings, controls, workflow, physics behavior, preview and export/bake behavior. Do not create a separate app, toy demo, reduced Lite version, or renamed substitute.

## Engine constraint

**Do not use Box2D.** Do not use Planck.js, Matter.js or another off-the-shelf physics engine as a substitute. Implement the required physics engine behavior as a first-party engine. Newton's proprietary source is not assumed to be available; never claim to possess or reproduce its source verbatim.

## Existing Puppet Tool

Keyflow already has a Puppet Tool. Do not build another Puppet Tool/editor.

Fix the existing parent/child deformation bug: when a parent layer is animated/deformed by the existing Puppet Tool, linked children such as eyes and mouth must follow the parent's actual animated mesh deformation, not just its position, rotation or scale. Preserve child local offsets and independent child animation. Test nested parent chains and tweened Puppet motion.

Grouping must preserve the existing Puppet Tool; it is not a request for a new Puppet feature.

## Newton parity requirements

Build a complete feature/settings inventory from Newton's actual product workflow. Implement and test every relevant area, including:
- Layer/source detection and accurate collision-shape generation.
- Body modes, body properties, hitbox controls and collision filtering.
- World settings, gravity, timing and simulation controls.
- Rigid-body collision/contact behavior and constraints/joints.
- Forces, sensors, triggers and advanced body behaviors.
- Animators and their controls.
- Composition-accurate preview, timeline interaction and deterministic simulation.
- Editable export/bake into native Keyflow animation.
- Presets, settings persistence, undo/history and complete UI behavior.

This list is a scope guide, not permission to omit features not enumerated here. No visible control may be a no-op. Do not silently replace accurate source geometry with crude bounds.

## Verification

Report source inspection, unit tests, build/CI, APK inspection, emulator and physical-device tests separately. Compilation alone does not verify physics, UI, parenting, preview or export. Do not claim full Newton parity until every feature and setting is implemented and verified.