# Keyflow — current implementation handoff

Last updated: 2026-12-08

## User's latest direction

- Revert all experimental **Group Puppet** work because Group pins still do not work.
- Keep only the existing whole-layer **Puppet Link** feature.
- Stop spending time on Group Puppet and start working on the real **Newton** plugin integrated into Keyflow.
- Do not merge to `main`; work only on `work/newton-clean-restart`.

## Group Puppet status

The Group-specific experiment has been reverted from the active build workflow and source branch. The Group bridge and its regression test source files were deleted. The workflow no longer patches Group mesh creation, recursive child rendering, Group-specific inspector eligibility, Group pin preparation, Group viewport coordinate offsets, or Group Puppet state overlays.

Do not re-add these features unless the user explicitly changes direction.

## Whole-layer Puppet Link retained

- Link appears in the existing Puppet Tool's **Sway** panel, in both empty and populated Sway states.
- The Link row is bound to the active `QjdSO9` Puppet model.
- The actual selected Puppet layer is captured by `PuppetLayerLinkBridge.captureTarget`.
- The complete editor layer list is snapshotted by `PuppetLayerLinkBridge.captureLayers` for the native layer picker.
- Target-to-source mappings persist in SharedPreferences, support unlinking, resolve chained links, and reject cycles.
- `sDnRi.yY3OkS` resolves a target to the terminal source layer before reading its Puppet mesh/pins/Sway state; `sDnRi.NKHyr3Q6` uses the same source for the Puppet-presence check.
- The Link bridge and picker no longer depend on a Group-specific Java helper.

**Device verification:** User previously confirmed the Link feature worked before the Group cleanup. Re-test the retained Link after this cleanup build. Do not assume the cleanup build works until the user tests it.

## Newton current state

A clean-room Android Newton-compatible port exists under `keyflow-original/newton-native/`. The supplied Newton 4.0.76 Windows guide/archive did not include proprietary C++ source/PDB, and the Windows `.aex` cannot be loaded on Android. The current native port uses Box2D v2.4.2 as a solver foundation; it is not an exact rebuild of Newton's proprietary internals.

Present:
- `NewtonWorld.cpp` native world and Box2D integration.
- Composition-wall API: independently selectable top/bottom/left/right static edges with friction, restitution, and one-sided inward-facing collision so bodies may enter from outside.
- Newton workspace has composition width/height fields, wall toggles, one-sided toggle, friction/bounciness controls, Apply/Clear actions and a visual boundary preview.
- `NewtonJni.cpp` and `NewtonNative.java` JNI bridge.
- Host regression tests and Android builds for arm64-v8a and armeabi-v7a.
- `NewtonPanelActivity` first interactive native solver workspace.
- `NewtonEditorBridge` for limited evaluated-frame Shape/Vector contour import.

Incomplete:
- The Newton button is not yet verified in the actual always-visible Keyflow editor toolbar.
- `NewtonToolbarClick.smali` and `NewtonPanelLauncher` exist, but copying a callback into the APK does not add a working toolbar item.
- The first workspace is not full Newton parity; multi-contour/hole imports, broad layer types, timeline/keyframe integration, export and many original controls/settings still need work.
- The supplied Windows plugin binary and guide can inform behavior, but do not claim proprietary source or exact internals that are not present.

## Newton toolbar investigation notes

- `VpmfFa1.invoke` is a layer-settings detail composer, not the editor toolbar.
- `VhIZPM1.CndAFIXdM` is a generic icon/text row helper, not by itself proof of a toolbar host.
- `cg1V1.KUafst` is an audio/media permission and selection interface.
- `w8.cXGPd` and `Fp5lC.jGzDquGpG` contain contextual Puppet/bone Undo/Redo UI, not verified global toolbar hosts.
- `WHNQv.B1BE0` enumerates layer inspector sections such as Position, Scale, Rotation, Effects, Puppet and Keyframes; it is not the editor toolbar.
- `WHNQv.AiWWH8vR` and `WHNQv.v1mQyGQ4` are Compose entry points that still need complete caller/context mapping before patching. Do not infer toolbar status from their names or from generic row helpers.
- Trace the actual always-visible tool strip's item model, icon resource, click callback and composition context before adding Newton. Reuse `NewtonToolbarClick` only after the real host and register contract are established.

### Composition wall verification

Build #669 passed the native CMake test suite after adding `compositionBoundaryWalls()` coverage for a one-sided bottom wall (blocks exit, allows entry) and a two-sided wall (blocks entry), plus Android ABI compilation, Java/DEX, APK packaging, alignment and v2 signing. The UI exposes all four wall directions; individual side orientations are implemented in native code but only the bottom orientation has explicit directional behavior cases so far. Physical-device workspace interaction remains unverified.

## Required next steps

1. Complete the Link-only build and verify Group code is absent from the rebuilt APK.
2. Keep Puppet Link intact and run its JVM chain/cycle/layer-snapshot tests.
3. Deep-trace the actual editor toolbar in the decoded APK; identify the exact tool-item host and click callback.
4. Add a real Newton entry there, launch the existing Newton workspace from it, and verify it on-device.
5. Once entry and lifecycle are verified, continue implementing the documented Newton controls and feature set.

## Verification and delivery

Keep patches incremental. A green CI run validates only the tests and packaging it executes. Distinguish source checks, JVM/native tests, Smali/Dex assembly, APK packaging/signing, emulator runtime and physical-device runtime. For project updates provide a small ZIP patch with only changed/new files, clear status, remaining tasks, exact Actions/install steps, and tested vs. untested items.

## Repository

- https://github.com/xenkuofficial2-collab/Matter/tree/work/newton-clean-restart
- Branch: `work/newton-clean-restart`
- Do not merge to `main`.
