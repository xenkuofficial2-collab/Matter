# Keyflow implementation notes

Last reviewed: 2026-12-08
Working branch: `work/newton-clean-restart`

## Critical crash finding — Puppet Link inspector

- Run #603 built successfully, but its Link-row bytecode was not safe at Android runtime.
- The actual crash reported on the device is an ART `VerifyError` in `rKVRNJNi.td5dR1AD(...)`, at the instruction copying `v14` into the temporary save register `v34`.
- In the unmodified method prologue, `v14` is the Compose sentinel object `Lxg1;` (loaded from `LzZwsj1;->fzZ6OQ2f`). It is a reference, not an integer.
- The patch incorrectly used `move/from16 v34, v14` and `move/from16 v14, v34`. Both must be `move-object/from16`.
- The other temporary values have distinct types: `v8` boolean/int, `v9` object, `v10` Composer object, `v11` object, `v12` integer flags, `v13` object, `v14` object sentinel, `v15` boolean/int. Preserve each with the matching DEX move opcode.
- Do not trust a successful APK assembly as proof of DEX verifier safety. Keep register-type-aware assertions and, where possible, run DEX/ART verification before handing out a build.
- The Link picker/bridge code exists, but its UI and shared deformation still require device testing.

## Group Puppet integration findings

- Group type is `CWUidU`; its child collection contains layer IDs.
- `PuppetGroupMeshBridge` maps child IDs to layer objects in the captured composition frame, computes composite bounds, builds a native grid mesh and guards nested/cyclic Group rendering.
- The Group raster path is injected into `Gknxw5QGN.td5dR1AD(...)`, recursively rendering child layers through Keyflow's renderer.
- The Puppet mesh source-size route is handled in `gx0`; Group eligibility is routed in `WHNQv.CA3hf12K(...)`.
- The pin gesture handler is `QjdSO9.v1mQyGQ4(FFLjava/lang/Float;Ljava/lang/Float;)V`. It must create/validate a composite mesh before reading the Group's Puppet state and must abort pin creation if mesh setup fails. A void call or discarded Boolean result is not sufficient.
- Existing host tests cover composite bounds, grid topology, pin remapping and nested render guards. They do not prove actual overlapping multi-layer Group deformation on the Android device.

## Newton toolbar and engine status

- The Newton native code is a clean-room Android port foundation based on the supplied Newton guide, using upstream Box2D v2.4.2 as its compatibility baseline. The provided archive did not include Newton's C++ source; the Windows `.aex` is not an Android library.
- The build includes native C++/JNI libraries for arm64-v8a and armeabi-v7a, a Newton workspace Activity and a frame adapter.
- Current shape import only handles suitable single filled-contour Keyflow Shape/Vector inputs. Multi-contour/hole support, general source extraction and decomposition, timeline baking, property graphs, full serialization and composition import/export remain incomplete.
- The actual editor-level Plugins toolbar entry is NOT integrated as of run #603. The previous `VpmfFa1` experiment targeted a layer-settings detail composer, not the editor toolbar, and must not be reused as the toolbar integration point.
- Do not add a floating shortcut or a second plugin screen. Find the actual editor tool-strip composition and wire the Newton Activity through that host path.

## Build and verification discipline

- Run #603 (`ce4fb0478d17c5d7e7f32a8e76d720625b7ab98e`) completed successfully at the APK packaging/DEX assembly level. That did not catch the device's Puppet inspector VerifyError.
- Run #602 and #603 are build evidence only; neither proves Android runtime behavior.
- No device/emulator/ADB runtime test is available in the current development environment.
- Preserve the existing Keyflow project and all established native/Group/Puppet work. Do not merge to `main` without explicit user approval.
