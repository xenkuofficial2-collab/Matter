# Newton for Keyflow — implementation notes and acceptance criteria

This file is subordinate to the canonical requirements in `../PROJECT-HANDOFF.md`. It must not reintroduce Box2D, Matter.js, Planck.js, MatterAE, or a new Puppet editor as implementation targets.

## Product and engine requirements

Newton must be integrated into the existing Keyflow app with full Newton feature/settings/workflow parity. Do not build a toy demo, simplified Lite edition, separate app, or renamed engine.

**No Box2D.** Do not use Box2D, Planck.js, Matter.js or another off-the-shelf engine as a substitute. Implement the required physics behavior in a first-party engine. Do not claim access to Newton's proprietary source.

## Existing Puppet Tool — parent deformation propagation

Keyflow already has a Puppet Tool. Do not build another Puppet tool/editor.

Required behavior: a parent image/head layer animated with Keyflow Puppet deforms; parent-linked child layers (eyes, mouth, etc.) must follow that actual time-varying mesh deformation. The implementation must preserve child local offsets and the child's own animation. Propagating only translation, rotation and scale is insufficient.

Technical investigation recorded in earlier work:
- The native layer model's `KR2XxHdAY.VcEHm` field was identified as a parent layer ID; `fzZ6OQ2f` was identified as the layer ID.
- An earlier render-only bridge attempted to evaluate the parent's Puppet mesh and interpolate child displacement inside its triangulated mesh, using a copied render-transform map.
- Nested parent chains, affine response, parent-first evaluation and cycle guards were explored.
- These are historical implementation notes, not proof that the feature currently works. Re-inspect the current branch and validate the actual renderer, animation-time evaluation, offsets, masks and save/reopen behavior.

## Grouping

Use Keyflow's existing Puppet Tool for groups. Do not invent a second Puppet feature. Any Group mesh preparation must preserve child layers as editable native layers and must not damage existing Puppet states or pins.

## Newton feature acceptance

Create a full parity checklist from Newton's actual controls and workflow, then map each item to code, UI, and a test. Include accurate layer geometry and collision shapes, body modes and properties, world controls, collision response, joints/constraints, forces, sensors/triggers, animators, timeline/preview, deterministic export/bake, persistence, presets, history and undo. Do not omit features because they are difficult.

Every setting must affect the real simulation/result. Preview and export must agree. Baked output must remain editable in Keyflow.

## Verification

Separate source-level checks, automated tests, CI/build, APK inspection, emulator runtime and physical-device runtime. Do not describe an attempted bridge or compiled UI as a verified user-visible feature. Do not claim full Newton parity until the complete checklist passes.