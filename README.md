# Keyflow — Newton integration

Last updated: 2026-12-08.

This branch preserves the recovered Keyflow application. The unsuccessful Group Puppet experiment has been reverted. The existing whole-layer Puppet Link feature is retained inside the Puppet Tool's Sway section.

## Current priorities

1. Preserve ordinary Keyflow Puppet behavior and whole-layer Puppet Link.
2. Integrate Newton as a real tool inside the existing editor, using its native physics workflow and documented controls.
3. Identify and patch the actual always-visible editor toolbar host so Newton opens from the correct Plugins/tool-strip location.
4. After correct entry/lifecycle integration, continue toward Newton feature parity: shapes, bodies, joints, constraints, collision options, Sway/bounce behavior, force fields, simulation controls, timeline/keyframe integration, settings, and export.

## Puppet Link retained

- Link is displayed in the existing Puppet Tool's Sway panel.
- It opens a native layer picker.
- Target-to-source mappings persist in app preferences and reject cycles.
- Linked targets resolve to the source layer's actual Puppet mesh, pins and time-dependent Sway state.
- The Group Puppet-specific renderer, mesh, inspector, pin and viewport patches have been removed.

The Link path is build-verified once the revert build completes, but it still needs a fresh device test. CI compilation does not prove runtime behavior.

## Newton status

The repository contains a clean-room Android Newton-compatible engine foundation. The supplied Newton 4.0.76 archive did not include proprietary C++ source/PDB, and its Windows `.aex` cannot be loaded on Android. The current native port uses pinned Box2D 2.4.2 as a 2D solver baseline; it is not claimed to be an exact rebuild of Newton's proprietary internals.

Already present:
- Native C++ world and JNI facade.
- Body and joint models, simulation settings, contact events, and additional Newton-inspired behaviors in the native world.
- Host-side native tests and Android ABI build pipeline.
- A first Newton workspace Activity and a Keyflow frame adapter for limited Shape/Vector contour import.
- Composition-boundary walls with independent Left/Top/Right/Bottom switches, friction, restitution (bounciness), and inward-facing one-sided mode.

Still missing or incomplete:
- Verified placement of the Newton button in the real editor toolbar.
- Reliable editor lifecycle and two-way model integration.
- Multi-contour paths/holes and broad layer-type support.
- More guide features remain to be ported, including full wall settings (infinite options), force fields, portals and additional simulation controls; current one-sided composition walls are a first implemented subset.
- Full Newton controls/settings and documented feature parity.
- Timeline keyframe baking/animation integration, export and production-grade preview.

Do not describe the current port as full Newton parity or as an exact copy of Newton. The next step is the real editor toolbar entry, then validate opening Newton from there before expanding engine parity.

## Delivery and verification

- Keep work incremental on `work/newton-clean-restart`; do not merge to `main`.
- Supply small ZIP patches containing only changed/new files, not the full application.
- Report completed work, remaining work, installation/GitHub steps, and verified vs. unverified tests.
- Separate JVM/native tests, Smali/Dex assembly, APK packaging/signing, emulator runtime and physical-device runtime.
- CI passing is not proof that a feature works on the device.

## Repository areas

- `keyflow-original/newton-native/`: Newton-compatible Android port and editor workspace.
- `keyflow-original/android/PuppetLayerLinkBridge.java`: standalone whole-layer Link behavior.
- `reconstructed-project/`: reconstructed Android workspace.
- `recovered-apk/`: original APK entries used by the build pipeline.
