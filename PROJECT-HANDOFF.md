# Keyflow Newton — canonical project handoff

Last updated: 2026-12-07

## READ THIS FIRST — authoritative requirements

This file supersedes older MatterAE/Matter Motion/Box2D implementation notes in this repository whenever they conflict.

### Product target

The user wants **Newton**, integrated into the existing Keyflow application, with Newton's complete feature set, settings, controls, workflow, physics behavior, preview and export/bake behavior. This is not permission to create a toy physics demo, a renamed engine, a reduced “lite” version, a separate application or a superficial visual imitation.

Do not describe the target as MatterAE, Matter Motion, Newton Lite or Newton 4. The requested product is Newton inside Keyflow.

### Physics engine constraint

**Do not use Box2D.** Do not substitute Box2D, Planck.js, Matter.js or another third-party physics engine and label it Newton. Implement the required physics behavior as a first-party engine. Newton's proprietary source code is not assumed to be available; never claim that the proprietary source has been obtained or reproduced verbatim.

The target is full Newton feature parity, not a small set of rigid-body features. Build a feature inventory from the Newton reference and track every setting and behavior to implementation and tests. Do not mark parity complete while any requested feature, setting or workflow remains missing or unverified.

### Existing Puppet Tool — do not create another one

Keyflow already contains a Puppet Tool. The user is **not** asking for a new Puppet Tool, a new Puppet editor, or a separate Puppet product.

The concrete bug to fix:
1. A parent image/head layer is animated or deformed with Keyflow's existing Puppet Tool.
2. Child layers such as eyes or a mouth are linked/parented to that head.
3. The parent visibly deforms/moves, but the linked children remain frozen.

The existing parent-child system must propagate the parent's **actual animated Puppet mesh deformation** to linked descendants, not only parent position, rotation and scale. Child layers must retain their local offsets and their own animation while following the parent's deformation. Validate with a head plus separate eye/mouth layers over a tweened Puppet animation. Grouping must preserve the existing Puppet behavior; it does not imply a request to build another tool.

## Implementation rules

- Modify the existing Keyflow app/repository. Preserve existing screens, tools, assets and behavior unless a change is required for the requested integration or bug fix.
- Inspect the actual current branch and source before editing. Do not rely on stale handoff claims or old build numbers.
- Do not add a dependency on Box2D or another substitute physics engine.
- Do not call a setting implemented merely because it appears in the UI. Verify that it changes the actual simulation/result.
- Newton parity includes accurate source/layer geometry, body and collider controls, world settings, constraints/joints, collision behavior, animation/preview, and export/bake workflows. Derive the complete checklist from Newton's actual feature set; do not silently omit features.
- Do not add a new Puppet editor. Fix deformation propagation in Keyflow's existing Puppet/parenting pipeline.
- Keep previews composition-accurate. Do not substitute inaccurate bounding boxes for supported source geometry and do not claim exact geometry when it is approximated.
- Preview and export must use consistent deterministic simulation state and timing.
- Preserve original project data and editability. Export/baked animation must remain usable as native Keyflow animation.
- Do not claim a feature works based only on code presence or compilation.

## Verification requirements

Report each layer of verification separately:
- Source/static inspection
- Unit/model/solver tests
- Android/Gradle build and CI result
- APK structure/signature inspection
- Emulator installation and runtime
- Physical-device installation and runtime

A successful build is not proof of correct physics, UI, parenting, preview or export behavior. Never claim device testing unless it was actually performed.

## Update delivery workflow

For every project update:
1. Provide a small incremental ZIP containing only changed/new files, never the whole application.
2. Give a clear progress report and a remaining-work list.
3. Give exact installation instructions and actionable GitHub upload instructions.
4. State exactly what was tested and what remains unverified.
5. Preserve the existing project and avoid unrelated rewrites.

## Known repository context

- Repository: https://github.com/xenkuofficial2-collab/Matter
- Default branch: main
- Existing project contains recovered Keyflow material and an Android implementation/build workspace.
- Historical recovery reports under `recovery/` may describe earlier MatterAE experiments. They are archival evidence only and are not the current product specification.
- Previous handoff notes about Box2D, Matter.js/Planck.js, Matter Motion, MatterAE parity, or creating a new Puppet tool are obsolete and must not guide implementation.

## Current status

The current source branch, latest commits, build results and implementation status must be re-inspected before work resumes. Historical build numbers and claims in the replaced handoff are not a reliable statement of the current build state.

### Required first engineering tasks

1. Inspect the current Newton implementation and remove/replace any Box2D or other substitute-engine dependency and all code paths that misrepresent that dependency as Newton.
2. Build a complete Newton feature/settings parity checklist and map each item to real implementation, UI, and tests.
3. Trace Keyflow's existing Puppet mesh evaluation and parent/child transform pipeline. Fix child-layer deformation inheritance for linked eyes/mouth and other descendants, preserving local offsets and child animation.
4. Run targeted tests for nested parent links, animated Puppet deformation, tweening, offsets, rotation/scale, and export/bake.
5. Continue Newton feature implementation until the full requested parity checklist is implemented and verified.

**Do not report the project as finished until these tasks and the full feature checklist are genuinely complete.**