# Archived reference material — not the current product target

This directory contains historical user-supplied MatterAE reference material from an earlier project direction. It is retained only as archival context.

**Current target: Newton integrated into the existing Keyflow app.** Do not treat MatterAE, Matter Motion, Box2D, Planck.js or Matter.js as the requested product or engine. The user explicitly requires a first-party implementation without Box2D and full Newton feature/settings parity.

The readable `hostscript-readable.jsx` file is a legacy reference artifact. It is not a required runtime dependency and must not redirect implementation away from Newton.

See the root `PROJECT-HANDOFF.md` for the authoritative scope, including the requirement to fix the existing Keyflow Puppet parent-deformation propagation bug without creating a new Puppet Tool.

## Current implementation notes — 2026-12-08

### User priority for the next repair pass

1. Make Group Puppet deform the complete Group composite, with pins belonging to the Group rather than one child image.
2. Add a Newton icon/action to the actual Keyflow editor toolbar, using the app's existing toolbar item construction pattern.
3. Defer the whole-layer Puppet Link UI and broader Newton parity work until the user explicitly returns to them.

### Verified reverse-engineering findings

- Run #609 failed while assembling `JcUBBk.smali`: `const/4 v25` was invalid because that instruction only addresses registers v0–v15. The current branch's Group bitmap patch now uses `v0` as the array index instead; the latest workflow must be rerun to verify this source state.
- The Group recursive renderer in `Gknxw5QGN.td5dR1AD` must keep the exact `invoke-virtual/range {p0 .. p12}` call. Omitting p12 previously caused an Android ART VerifyError.
- The Group off-screen bitmap method is `JcUBBk.fzZ6OQ2f`; the current patch uses `PuppetGroupMeshBridge.groupDrawOffsets` to align the bitmap origin to the composite bounds.
- Group pin setup is patched in `QjdSO9.v1mQyGQ4`; the Boolean result from `ensureGroupMesh` must be checked and a failed Group mesh preparation must exit before reading the Puppet state.
- The Java regression tests cover Group bounds, transforms, grid topology, pin remapping, child order, nested Groups and recursion protection. These tests do **not** prove GPU rendering, pin hit-testing or Group deformation on a physical Android device.
- The old Newton Plugins insertion in `VpmfFa1.invoke` was in a layer-settings detail composer, not the editor toolbar. Do not reuse that insertion point. Generic row helpers such as `VhIZPM1.CndAFIXdM` are not themselves proof of a toolbar call site.
- The previous whole-layer Link inspector patch has caused an ART VerifyError in `rKVRNJNi.td5dR1AD`. Leave that inspector method untouched while Group Puppet and the Newton toolbar are prioritized.

### Crash-safety requirements

- Preserve original registers and Compose state around any inserted composable; do not infer register types from register numbers alone.
- Keep Smali invoke argument ranges exact and verify them against the method prototype.
- Require Apktool smali assembly and DEX assembly to pass before calling a change build-verified.
- A successful CI build is not a device runtime test. Do not claim the app is crash-free until it has been launched and exercised on Android 12.

