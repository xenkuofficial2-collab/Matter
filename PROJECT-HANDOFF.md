# Keyflow — current implementation handoff

Last updated: 2026-12-08

## User-confirmed priority

1. **Group Puppet:** the selected Group must own its Puppet mesh, pins and keyframes. They must not continue going to one child image.
2. **Whole-layer Puppet Link:** fix the Link setting inside the existing Puppet Tool and prevent the previous Android 12 ART VerifyError.
3. **Newton icon:** add a native icon/action to the actual Keyflow editor toolbar. This is in scope now.
4. **Full Newton:** defer engine parity and the rest of Newton until the icon is correctly placed and opens its screen.

Do not create a second Puppet Tool, fake Plugins row in a layer inspector, floating More button, generic ZIP installer, or separate Newton application. Do not remove existing project features. Do not merge to `main`.

## Latest Group Puppet and Link changes

**Current tested CI baseline:** commit `2f705a3a66eea839fabe2de90e8800bf27f798f3`, workflow run #622:

https://github.com/xenkuofficial2-collab/Matter/actions/runs/48085308971

Verified by that workflow:
- Java and DEX compilation.
- Group Puppet bridge regression tests, including Group bounds, grid, pin remapping, ordered child resolution, nested Group resolution and recursion guards.
- The existing Puppet selected-layer getter now resolves a child image to its nearest containing Group via `LIgRnol01.v1mQyGQ4()`.
- The existing Puppet state-save method resolves the selected ID to that Group ID via `LIgRnol01.cXGPd(LXe0mZuJH;)`.
- The Group bitmap origin uses the Group union bounds; high-register array indexing uses `const/16 v25` and the renderer recursion keeps `invoke-virtual/range {p0 .. p12}`.
- The Link row now uses fresh registers `v28..v35`, wide constants for high registers and a range constructor invoke. The previous save/restore of live Compose registers was removed.
- Apktool Smali assembly, APK rebuild, zip alignment, signature and artifact packaging.

**Not yet verified on-device:** Group keyframes/pins truly remain on the Group after editing; overlapping child deformation; nested Groups; Link picker opens; Link relationships and shared deformation work; Android 12 app launches without a runtime VerifyError. A successful build is not a crash-free device test.

### Key code paths
- Group source/mesh and Puppet target resolution: `keyflow-original/android/PuppetGroupMeshBridge.java`.
- Group keyframe tests: `keyflow-original/android/PuppetGroupMeshBridgeSelfTest.java`.
- Existing Puppet selected target and persistence: decoded class `LIgRnol01`, methods `v1mQyGQ4()` and `cXGPd(LXe0mZuJH;)`.
- Group pin pointer handler: `QjdSO9.v1mQyGQ4(FFLjava/lang/Float;Ljava/lang/Float;)V`.
- Group off-screen bitmap renderer: `JcUBBk.fzZ6OQ2f`.
- Group recursive renderer: `Gknxw5QGN.td5dR1AD`, recursive range must include `p12`.
- Puppet Link UI host currently patched: `rKVRNJNi.td5dR1AD`; it must be left register-safe.

### Prior Link crash
User reported Android 12 ART:
`VerifyError: rKVRNJNi.td5dR1AD ... copy-cat1 v34<-v14 type=Reference`.
Cause: the previous Link row clobbered/restored live Compose values with incorrect verifier types. The replacement row uses fresh locals `v28..v35` and does not touch the live `v8..v15` values. Also use `const/16` and `invoke-direct/range` when targeting high registers. This fix has passed Smali/DEX assembly in run #622; device launch remains unverified.

## Newton toolbar research — do not repeat false integrations

- `VpmfFa1.invoke` is a layer-settings detail composer, **not** the editor toolbar. A Plugins row inserted there is wrong.
- `VhIZPM1.CndAFIXdM` is a generic icon/text row helper, not proof of a toolbar host.
- `cg1V1.KUafst` is an audio/media permission and selection interface, not the requested Plugins toolbar.
- `w8.cXGPd` and `Fp5lC.jGzDquGpG` contain Puppet/bone or other contextual Undo/Redo UI; these are not yet proven to be the global editor toolbar.
- The editor root is composed through `WHNQv.AiWWH8vR`. Its children include `BbQcL`, `B3bkGg`, `B1BE0`, and layer inspector composition. These must be traced to the actual always-visible editor toolbar before inserting the icon.
- Existing callback source `keyflow-original/newton-native/smali/NewtonToolbarClick.smali` opens `NewtonPanelLauncher`. Reuse it only after identifying the real toolbar item host and the correct Compose context/register contract.
- **Current status:** no correct Newton toolbar icon has been installed yet. Do not claim otherwise.

## Newton scope after the icon
Full engine/feature work is paused until the actual toolbar icon is present and opens the Newton workspace. The current Newton native sources are only a preliminary physics foundation; do not describe them as full Newton parity.

## Required verification and delivery
Distinguish source checks, JVM/native tests, Smali/Dex assembly, APK packaging/signing, emulator runtime and physical-device runtime. Never claim a UI feature works just because CI compiled it.

Keep changes incremental, preserve the branch, and report exact GitHub commit/workflow links. The user's preference is concise status updates; avoid long investigations and unnecessary rebuilds.

## Repository
- https://github.com/xenkuofficial2-collab/Matter/tree/work/newton-clean-restart
- Do not merge to `main` without user review.
