# Archived reference material — not the current product target

This directory contains historical user-supplied MatterAE reference material from an earlier project direction. It is retained only as archival context.

**Current target: Newton integrated into the existing Keyflow app.** Do not treat MatterAE, Matter Motion, Box2D, Planck.js or Matter.js as the requested product or engine. The user explicitly requires a first-party implementation without Box2D and full Newton feature/settings parity.

The readable `hostscript-readable.jsx` file is a legacy reference artifact. It is not a required runtime dependency and must not redirect implementation away from Newton.

See the root `PROJECT-HANDOFF.md` for the authoritative scope, including the requirement to fix the existing Keyflow Puppet parent-deformation propagation bug without creating a new Puppet Tool.

## Current implementation notes — 2026-12-08

### User priority (confirmed 2026-12-08)

1. Fix Group Puppet so pin editing, Puppet state and keyframes target the selected Group itself, not a child image.
2. Fix the whole-layer Puppet Link control inside the existing Puppet Tool, without Compose/ART verifier crashes.
3. Add a Newton icon/action to the actual Keyflow editor toolbar. Do this before further Newton engine parity work.
4. After the toolbar entry works, continue with Newton's actual engine and feature/settings integration.

### Verified reverse-engineering findings

- Run #609 failed while assembling `JcUBBk.smali`: `const/4 v25` was invalid because that instruction only addresses registers v0–v15. The current branch's Group bitmap patch now uses `v0` as the array index instead; the latest workflow must be rerun to verify this source state.
- The Group recursive renderer in `Gknxw5QGN.td5dR1AD` must keep the exact `invoke-virtual/range {p0 .. p12}` call. Omitting p12 previously caused an Android ART VerifyError.
- The Group off-screen bitmap method is `JcUBBk.fzZ6OQ2f`; the current patch uses `PuppetGroupMeshBridge.groupDrawOffsets` to align the bitmap origin to the composite bounds.
- Group pin setup is patched in `QjdSO9.v1mQyGQ4`; the Boolean result from `ensureGroupMesh` must be checked and a failed Group mesh preparation must exit before reading the Puppet state.
- The Java regression tests cover Group bounds, transforms, grid topology, pin remapping, child order, nested Groups and recursion protection. These tests do **not** prove GPU rendering, pin hit-testing or Group deformation on a physical Android device.
- The old Newton Plugins insertion in `VpmfFa1.invoke` was in a layer-settings detail composer, not the editor toolbar. Do not reuse that insertion point. Generic row helpers such as `VhIZPM1.CndAFIXdM` are not themselves proof of a toolbar call site.
- Group Puppet's actual state path is `LIgRnol01.v1mQyGQ4()` (selected layer getter) plus `LIgRnol01.cXGPd(LXe0mZuJH;)` (Puppet state persistence). Before the Group resolver was added, both used the selected child image ID, even when Group mesh setup attached a mesh to the Group object. The new workflow hook calls `PuppetGroupMeshBridge.resolvePuppetTarget` for reads and `resolvePuppetTargetId` for writes.
- The current target resolver preserves an explicitly selected Group and maps a child image to its nearest containing Group. Regression tests now cover child-to-parent resolution, nested Groups, explicit Group selection, persistence ID and ordinary layers. This is JVM-level verification only; the live UI/Android behavior still needs testing.
- Group bitmap rendering uses `JcUBBk.fzZ6OQ2f` and `groupDrawOffsets`; the current safe instruction sequence uses `const/16 v25` for indexing while keeping X/Y offsets in v0/v3. The Group recursive renderer must keep `invoke-virtual/range {p0 .. p12}`.
- The previous Link inspector patch caused an ART VerifyError in `rKVRNJNi.td5dR1AD`. The current workflow no longer spills/restores live Compose registers; it allocates v28..v35 as fresh locals and uses `const/16` for high local registers (because `const/4` only supports v0–v15). This is not yet considered crash-free until the Android 12 app launches and the Link action opens.
- The Link bridge/picker already provides persistence, layer selection, link/unlink actions and cycle checks. Shared mesh deformation and inherited motion must still be verified.

### Crash-safety requirements

- Preserve original registers and Compose state around any inserted composable; do not infer register types from register numbers alone.
- Keep Smali invoke argument ranges exact and verify them against the method prototype.
- Require Apktool smali assembly and DEX assembly to pass before calling a change build-verified.
- A successful CI build is not a device runtime test. Do not claim the app is crash-free until it has been launched and exercised on Android 12.

