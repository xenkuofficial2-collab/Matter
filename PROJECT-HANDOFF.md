# Keyflaw / MatterAE project handoff

Last updated: 2026-12-05 (run #31 succeeded; parser metadata fix and expanded native Matter Motion batch)

## Non-negotiable project rules
- **Modify the existing recovered Keyflaw app in place. Do not create a replacement app, separate shell, or reconstructed editor.** Repackage/re-sign only as needed to deliver those modifications.
- Preserve the original app's screens, behavior, assets, engines, native libraries, and features unless the user explicitly asks to change them.
- New app ID target: `com.ryn.keyflaw.matterae`, intended to coexist with the original `com.ryn.keyflaw`.
- The original APK signing private key is unavailable. Any rebuilt APK uses a new signing key and cannot update-install over an APK signed by the original key. Parallel install is the goal.
- Never impose a minimum APK file size. Validate structure, manifest, dex/resources/native payload, signature, and runtime behavior instead.
- Never call a build successful until GitHub Actions reports success and the produced artifact is inspected. Do not claim device installation or launch without device testing.
- Do not ask the user to resend the original APK. The recovered payload is tracked in `recovered-apk/`.
- Keep this file updated after every material change so a fresh assistant can resume without relying on chat history.

## Repository
- GitHub: https://github.com/xenkuofficial2-collab/Matter
- Default branch: `main`
- Original recovered payload: `recovered-apk/`
- Original compiled APK package: `com.ryn.keyflaw`
- Original version: 1.6.0
- Payload includes four DEX files, binary manifest/resources, assets and native libraries.
- Original source project is not present. Decompiled output had substantial errors; direct app changes will require careful smali/resource work and validation.

## Current baseline packaging pipeline
Workflow: `.github/workflows/original-apk-build.yml`
- Reassembles recovered APK entries as a decode input.
- Uses official Apktool 3.0.3 with Java 21 to decode and reassemble the recovered original payload.
- Changes manifest application ID to `com.ryn.keyflaw.matterae` while retaining original DEX implementation class names.
- Signs with a generated key for parallel installation; this cannot update-install over the original signature.
- Checks ZIP integrity, DEX/resource/native/assets presence, signature and package metadata.
- The workflow now also patches the existing More Tools row, adds the native PluginsActivity, compiles it as classes5.dex, and verifies the plugin entry point. This is the first in-place feature batch, not completion of the full MatterAE-equivalent feature set.

## Build status

- Latest successful run #31: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47512383145
- APK artifact ID: `15929586065`; artifact name: `keyflaw-parallel-install-apk`.
- Downloaded and inspected APK: `Keyflaw-Parallel.apk`, 109,901,008 bytes, SHA-256 `8561095b28f64baaf6c8efb20de5faeb8a755baf9533c6daf585c40fe2af161f`.
- ZIP integrity passed. It contains the original four DEX files plus `classes5.dex`, original resources/assets/native libraries, and package metadata `com.ryn.keyflaw.matterae`, version 1.6.0 / code 42.
- GitHub Actions `apksigner verify` passed: APK Signature Scheme v2 and v3 valid, one signer. This new signing certificate cannot update-install over the original app; install in parallel.
- **Parsing fix:** the recovered decoded manifest omitted the `<uses-sdk>` element even though `apktool.yml` carried minSdk 26 / targetSdk 36. The rebuilt APK now explicitly includes `<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36"/>`. Both `aapt dump badging` and `aapt dump xmltree` now report the SDK declaration. This is the concrete manifest defect corrected after the user's package-parse report. Device installation is still not tested, so do not claim the parse issue is conclusively fixed on their phone until they install this build.
- Plugin host DEX includes `PluginsActivity`, `MatterMotionBridge`, selection discovery and streaming bake code. The main editor composition in `WHNQv.smali` now binds its live layer list, transform store, keyframe store and selected-layer state to the bridge. The bridge uses weakly scoped app-owned references and resolves selected layers through the existing Keyflaw helper.
- Run #30 failed at smali assembly because the first bridge call used high register v28 in a non-range invoke. Run #31 fixes this by moving references into safe low registers; run #31 completed successfully.
- Device installation, launch, and in-device UI behavior have **not** been tested. The user must confirm whether the new APK installs; if Android still reports a parse problem, request the exact screenshot and Android version and inspect that specific failure.

## Expanded in-place plugin batch (run #31)

- Existing More Tools menu now routes its Plugins row to native `PluginsActivity`; Telegram and Effect Suites remain separate.
- Plugins screen has a Matter Motion enable/disable control stored in app preferences, version/capability description, and live selected-layer status from the original editor.
- Matter Motion currently supports circles/boxes, gravity, bounce, five body modes, collision groups 1–8, kinematic touch-drag/release, sensors, collision markers, and a simple distance constraint between the first two bodies.
- Preview and export use the same fixed-step simulation routine at 60 Hz. Bake starts from a reset frame-zero state.
- Export is now frame-major JSON streamed to a temporary file and atomically renamed on success. This avoids retaining every keyframe in memory, reports progress, supports cancellation, and checks available storage. There is no artificial 3-second/75-frame limit.
- Export records the current selected Keyflaw layer labels as targets, but **it still writes an app-private `.kfphysics.json` interchange file; it does not yet mutate the native Keyflaw timeline/project.** Do not describe this as a native bake.
- Physics collision solver is still a first-party lightweight implementation, not a full Matter.js-equivalent solver. Box/box collisions use axis-aligned overlap; mixed circle/box pairs still use a simplified radial collision approximation.
- Remaining MatterAE-inspired work: robust native keyframe transactions/undo/save, composition coordinate mapping, actual selected-layer binding for each physics body, polygon/silhouette hitboxes, collision filters beyond same-group matching, more complete constraints, animator stack, shape studio, full timeline UI, sensor event outputs, and regression/performance testing.
- Plugin enable/disable is implemented for the built-in plugin. A general installable plugin registry, migrations and public versioned host API remain incomplete.

## Native Keyflaw project model findings

- `KR2XxHdAY` is the layer model; `LtHyXZiAF` is its transform object (position, scale, rotation, opacity, anchor and 3D values).
- `Nydd6` is a copied-layer snapshot carrying layer data, transforms, keyframes, expressions, effects, blend/mask/visibility/motion-blur state and related properties.
- `LVUGjXn` is the keyframe store, with property keys such as `kfPosX`, `kfPosY`, `kfScale`, `kfScaleY`, `kfRotate`, `kfOpacity` and anchor/3D variants.
- `LC9ptsmgBM` is the keyframe record (timestamp in milliseconds, value, interpolation/easing metadata, optional controls).
- `LoCgoyQK` holds current transforms keyed by layer ID/property.
- `KeyflawPresetEffectsHelper` binds live editor references to layer lists, selected layers, transform/keyframe stores, effects/expressions, and a native apply callback. It also has a native snapshot paste path.
- The new bridge captures the live `Lv61bO` layer list, `LoCgoyQK` transform store, `LVUGjXn` keyframe store, and selected-ID state from the main editor Compose function. It calls the existing helper's selected-layer resolver to report selection in the plugin UI. It intentionally does not write native tracks yet: composition dimensions, transaction/undo integration, and save/persistence behavior must be verified before mutating project state.

## User-provided MatterAE inputs
- The original MatterAE 2.1.2 package `MatterAE_v2.1.2(1)(6).zxp` is in the user's Library (493,933 bytes; SHA-256 `f422f1776b8461c3414c85e5abfb00041ffca5086e42ceb684f7f386059fbb85`). ZIP integrity passed. It contains 53 entries: panel HTML/CSS/JS, physics-engine.js, animators.js, ae-bridge.js, app.js, Matter.js, CSInterface.js, CEP manifest, SVG assets, and compiled `jsx/hostscript.jsxbin`.
- Readable host script supplied separately as `hostscript(7).jsx` (142,746 bytes). It has been added to this repository at `matterae-original/hostscript-readable.jsx` (commit `a1016b62b26925608eb38e43c1e96b19510fadc9`).
- The ZXP binary itself is still in the user's ChatGPT Library; it has not yet been committed into GitHub. Do not claim otherwise. Need add it as a binary Git blob or obtain it through an authorized user-controlled repository upload. Do not substitute the small reconstructed APK or a placeholder UI.
- `recovery/MATTERAE-API-MAP.md` documents the extension identity and host function categories. The ZXP package and readable JSX must be treated as user-provided MatterAE inputs for actual integration, not just a feature reference.

## User's clarified main goal and MatterAE reference
- User explicitly corrected scope: **modify the existing Keyflaw app itself**. Do not recreate Keyflaw as a new app or offer the reconstructed editor shell. Preserve the existing app and integrate new features into it.
- MatterAE reference supplied by user: https://www.matterae.com/index.html
- User wants a first-party Keyflaw plugin inspired by MatterAE's workflow and feature set, adapted to Keyflaw's actual host APIs so it does not depend on After Effects, CEP, or ExtendScript. User wants unlimited baking with no paid license, 3-second cap, or watermark.
- Public MatterAE Lite includes all features but caps baking at 75 frames / 3 seconds; paid tier removes only that cap. Do not reproduce this restriction. Public feature reference: https://www.matterae.com/features.html and https://www.matterae.com/changelog.html
- Implement equivalent behavior independently against Keyflaw's native project/animation model. Do not copy AE-only host calls literally. Preserve useful concepts: deterministic 2D physics, layer modes, collision groups, hitboxes, kinematic release, animators, physics timeline, shape studio, sensors, collision markers, and baking to editable native keyframes/project data.
- Baking must be unlimited and durable: baked output should remain editable and usable without the plugin runtime.
- Preview and bake must use the same deterministic simulation step and start from the same frame-zero state; MatterAE 2.1.2 specifically highlights this as a correctness requirement.
- The supplied ZXP is a reference input, not an AE-compatible plugin target. Matter.js is included in the package; inspect licenses before reuse. Do not bundle CEP/CSInterface or ExtendScript dependencies into Android.

## Plugin architecture direction

- Implemented: native in-app Plugins entry point and one built-in Matter Motion card.
- Still planned: stable plugin IDs/metadata, versioned host API, lifecycle (register/enable/initialize/open/settings/dispose), per-plugin storage/migrations, and explicit capabilities.
- Do not load arbitrary third-party code packages. Start with first-party built-in plugins and a safe capability-based API.

## Issue tracking
- Previous open issues were closed at user's request. Create new issues only for concrete tasks that need independent tracking, not as a substitute for implementation.

## Next actions

1. Have the user install run #31 alongside original Keyflaw. Confirm whether the explicit SDK declaration resolves the package-parse error; if not, obtain the exact installer error and Android version.
2. Test opening the Plugins entry from the original editor and confirm the live selected-layer status resolves without crashing.
3. Add a physics timeline scrubber and deterministic seek-from-frame-zero preview; ensure bake always starts from frame zero even after manual preview/dragging.
4. Map composition width/height/aspect ratio and layer transform coordinate units from the real project model.
5. Implement native keyframe transaction using `LVUGjXn` / `LC9ptsmgBM`, preserving existing property tracks, app-native undo/redo, save persistence and rollback. Do not guess coordinates or mutate maps without a verified transaction.
6. Bind physics bodies to explicit selected layers and write X/Y tracks to actual layers only after native transaction tests pass.
7. Improve solver accuracy and add tests for deterministic preview/bake, collision modes/groups, sensors, constraints, long durations, storage failure and cancellation.
8. Add polygon/silhouette hitboxes, more complete constraints, animator stack, shape studio, collision event output and a full timeline.
9. Complete the general plugin registry/versioned host API and plugin lifecycle.
10. Test installation, launch, export and native bake on a physical Android device; CI currently verifies build/package/signature only.
11. Add the original MatterAE ZXP to GitHub only through an authorized binary upload path; it remains in the user's Library.

