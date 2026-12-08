# Keyflow — Newton clean restart handoff

Last updated: 2026-12-08

## Exact product request

Build **Newton inside the existing Keyflow application**. The user will supply Newton source files. Inspect those exact files before choosing an engine architecture or adapting its interface.

Newton must ultimately include its actual feature set, settings, controls, workflow, physics behavior, preview and export. Do not ship a toy demo or cosmetic Newton-branded simulation.

**Engine choice:** Box2D is permitted if Newton requires it. The user did not prohibit Box2D. Choose based on supplied Newton files and evidence; do not categorically exclude it or add it without a reason. Do not claim access to proprietary Newton source unless it is supplied.

## Work order

1. Fix the existing Keyflow Puppet physics parent-child linking bug.
2. Verify parent-linked children follow actual evaluated Puppet mesh deformation, including position, rotation and stretch.
3. Preserve independent child animation, local offsets, nested parent chains and Group Puppet behavior.
4. Inspect the Newton source files supplied by the user.
5. Implement Newton itself and add it under a proper native Plugins section in the existing editor toolbar.

## Existing Puppet Tool

Keyflow already has a Puppet Tool. Do not create a new Puppet Tool or editor. A known bug: when a parent image/head is deformed by the existing Puppet Tool, linked children such as eyes and mouth remain frozen. Fix inheritance of the parent's actual animated mesh deformation while preserving child-local offsets and independent child animation.

A correction is now present in `PuppetParentFollowBridge.java`: it converts child composition-space positions into parent mesh-local coordinates using the parent's position, rotation and non-uniform scale. It also converts local mesh displacement and deformation Jacobians back into composition space. Regression tests cover rotated/scaled parent coordinates and world-space deformation. These source-level tests have passed in GitHub Actions, but the complete APK and on-device behavior are not yet verified.

## Latest incremental progress — 2026-12-08

### Whole-layer Puppet Link — UI and storage added, integration pending
- Added a native layer picker launched by a new **Link layer** row inside the existing Puppet inspector.
- Link relationships persist as target-layer → Puppet-source-layer mappings, reject self-links and prevent ancestor cycles.
- The renderer bridge now resolves linked source layers as a composite child list and creates a composite-sized mesh while preserving/remapping source pins. The intended result is that linked artwork shares the source's Puppet mesh and Sway/bounce while keeping independent composition transforms.
- **Verification boundary:** APK wiring and runtime behavior are not yet verified. Do not call Link usable until CI passes and linked artwork deforms together inside Keyflow.

### Group composite raster correction — implementation added, CI pending
- Root cause: the recovered off-screen GL layer renderer explicitly skipped `CWUidU` Group sources. The Group's generated Puppet mesh therefore existed, but the rendered source texture was not the flattened contents of the Group.
- The build patch now recursively renders the Group's ordered child layers into the same active off-screen target. Nested Groups are supported with a per-thread recursion guard and a depth limit.
- The bridge resolves child IDs in Group order, removes duplicate/missing references, and exposes deterministic tests for the resolver and recursion guard.
- **Verification boundary:** this source change is awaiting the Android rebuild and artifact checks. Do not treat overlapping Group deformation as verified until the user tests the APK.

### Group Puppet frame-snapshot lifetime hardening
- Updated `PuppetGroupMeshBridge.captureFrame` to keep defensive copies of the current layer and transform collection containers strongly until the next frame is captured. The renderer instance remains weakly referenced.
- This removes a GC-sensitive failure mode where weak references to short-lived frame collections could be cleared between preview rendering and a later pin-placement gesture.
- Added JVM regression checks proving the captured collections do not change when the caller later mutates its original containers.
- **Verification boundary:** source/test changes are committed on the work branch; CI/APK and runtime checks are still required before calling Group Puppet fixed. This is one reliability fix, not proof that every Group pin-placement failure is resolved.

### Remaining implementation
1. Build and verify the Group composite raster correction on the real overlapping-layer Puppet workflow, including nested Groups and mesh creation failures.
2. Build and verify the whole-layer Puppet Link setting, including persistent target selection, composite deformation/Sway and preserved local offsets.
3. Connect Newton's native runtime to real Keyflow layer contours, timeline/property controls, preview and export; then add it to the existing native Plugins toolbar section.
4. Run CI/APK, emulator and physical-device verification separately.

## UI requirements

The old floating More pill, floating Plugins button, placeholder Newton screen, generic ZIP/web plugin installer and old experimental Newton workspace are not part of the product. Do not restore them.

Newton must be exposed through a real Plugins section in Keyflow's existing editor toolbar, not a floating overlay or repurposed More menu. Implement that integration after inspecting the supplied Newton files and the recovered host toolbar structure.

## Verification requirements

Report separately:
1. Source/static checks.
2. Java/Puppet regression tests.
3. GitHub Actions and APK build.
4. APK structure and signature verification.
5. Emulator installation/runtime.
6. Physical-device installation/runtime.

A green CI build does not prove correct toolbar placement or real physics behavior.

## Delivery requirements

Every update must include a small incremental ZIP containing only changed/new files, a clear progress report, remaining work, exact installation/GitHub upload instructions, and verified vs. unverified test results. Do not send the whole application.

## Current branch

- Repository: https://github.com/xenkuofficial2-collab/Matter
- Clean restart branch: `work/newton-clean-restart`
- Default branch: `main`
- Do not merge into `main` until the user has reviewed the rebuilt integration and supplied Newton sources.
