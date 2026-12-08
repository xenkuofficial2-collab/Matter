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

### Android VerifyError correction — recursive Group renderer argument count
- The first combined test APK failed at app startup with ART `VerifyError` in `Gknxw5QGN.td5dR1AD`.
- Root cause: the method descriptor has 12 parameter words after the receiver, including the two-word `long`; the recursive instance call passed only `p0..p11` (12 total registers), omitting the final integer parameter in `p12`.
- Corrected the range call to `{p0 .. p12}` and added a workflow guard that checks the exact method descriptor and argument range before APK assembly.
- The previous APK is **not safe to use** because Android rejected this class during startup. A replacement APK must pass the new build and startup/device checks before use.

### Group Puppet composite rendering — CI/APK build verified, device check pending
- Replaced the off-screen renderer's Group-source skip with rendering of the Group's ordered children into the same active Puppet render target.
- Added nested Group recursion protection, ordered child resolution, bounds consistency and regression checks.
- **Verified:** the recovered Keyflow APK rebuilt, assembled, aligned and signed successfully in GitHub Actions on 2026-12-08.
- **Not yet verified:** physical/emulator behavior for overlapping Group members, nested Groups and repeated deformation. User test is still required.

### Whole-layer Puppet Link — integrated into the build, device check pending
- Added a **Link layer** action inside the existing Puppet inspector, a native source/target layer picker and persistent target-to-source relationships.
- Linked target layers are routed through the source's composite Puppet mesh and Sway/bounce render path; source and target keep their own composition transforms.
- Self-links and cycles are rejected, and existing source pins are remapped to the composite mesh while the original source mesh file is kept intact.
- **Verified:** Java compilation, DEX generation, inspector injection checks, Smali assembly, APK rebuild, alignment and signing passed in GitHub Actions on 2026-12-08.
- **Not yet verified:** interactive picker behavior and actual linked-layer deformation/local-offset preservation on an Android device. User test is still required.

### Remaining implementation
1. User/device verification of overlapping Group members and nested Groups; fix any issues found.
2. User/device verification of whole-layer Link selection, shared deformation/Sway and independent local transforms; fix any issues found.
3. Only after Puppet behavior is accepted, continue Newton integration with real Keyflow layer contours, timeline/property controls, preview and export.
4. Complete emulator and physical-device verification separately.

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
