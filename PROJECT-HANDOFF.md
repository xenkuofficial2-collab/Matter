# Keyflaw / MatterAE project handoff

Last updated: 2026-12-05 (run #21 succeeded; first native plugin batch integrated)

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

- Latest successful run #21: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47510894257
- APK artifact ID: `15928687872`; artifact name: `keyflaw-parallel-install-apk`.
- Downloaded and inspected APK: `Keyflaw-Parallel.apk`, 109,885,631 bytes, SHA-256 `bcb5403da108685cb888f90438f48d4d7c0d18057bec0bd338b7757cb15db51e`.
- ZIP integrity passed. It contains the original four DEX files plus `classes5.dex`, original resources/assets/native libraries, and package metadata `com.ryn.keyflaw.matterae`, version 1.6.0 / code 42.
- GitHub Actions `apksigner verify` passed: APK Signature Scheme v2 and v3 are valid, one signer. This new signing certificate is not the original app certificate, so install as a parallel app; it cannot update the original Keyflaw install.
- The new DEX contains `com/ryn/keyflaw/plugins/PluginsActivity` and the `keyflaw.physics.keyframes` export format. Decoded manifest parses as XML and contains the non-exported plugin activity.
- Package audit fixes in the build: dynamic receiver permission and FileProvider authority use `com.ryn.keyflaw.matterae`; the FileProvider helper uses the same authority; suite discovery and export display paths use the parallel package ID. DEX implementation class names remain under `com.ryn.keyflaw`.
- Device installation, app launch, and in-device UI behavior have **not** been tested. Do not claim they have.
- Run #18 was the first successful plugin-host build. Run #19 failed because the XML validation import was missing; run #21 includes the fix and is the latest verified artifact. Earlier javac/D8 workflow issues are resolved.

## First in-place plugin batch (implemented in run #21)

- The original app's More Tools Compose sheet is in `Xh2HLAC5V.smali`. Its “More tools by Ryn” row now displays “Plugins” and opens the new native `PluginsActivity`. The separate Official Telegram row and existing Effect Suites subsystem are preserved.
- `matterae-original/android/PluginsActivity.java` adds a native plugin hub with a built-in Matter Motion card and a working 2D physics playground.
- Current editor controls: add circle/box bodies, play/pause/reset, gravity, bounce, five body modes (Dynamic, Static, Sleeping, Kinematic, Inactive), collision groups 1–8, touch impulse, duration input, and 60 Hz fixed-step sampled keyframe export.
- Preview and export use the same fixed-step simulation routine and export starts from reset frame zero. No artificial 3-second/75-frame limit is imposed.
- Export currently writes `.kfphysics.json` into the app-private plugin folder. **This is an intermediate interchange export, not a native editable Keyflaw project bake yet.** The current solver is a lightweight first implementation, not full MatterAE parity: constraints, true polygon hitboxes, sensors, collision markers, animators, shape studio, and project timeline UI remain outstanding.
- Plugin hub currently registers one built-in plugin in code. A general installable plugin registry/lifecycle and versioned public host API are not complete.
- `matterae-original/KEYFLAW-ARCHITECTURE.md` records the decoded host structure and native model discoveries.

## Native Keyflaw project model findings

- `KR2XxHdAY` is the layer model; `LtHyXZiAF` is its transform object (position, scale, rotation, opacity, anchor, and 3D values).
- `Nydd6` is a copied-layer snapshot carrying layer data, transforms, keyframes, expressions, effects, blend/mask/visibility/motion-blur state, and related properties.
- `LVUGjXn` is the keyframe store, with property keys such as `kfPosX`, `kfPosY`, `kfScale`, `kfScaleY`, `kfRotate`, `kfOpacity`, and anchor/3D variants.
- `LC9ptsmgBM` is the keyframe record (timestamp in milliseconds, value, interpolation/easing metadata, optional controls).
- `LoCgoyQK` holds current transforms keyed by layer ID/property.
- `KeyflawPresetEffectsHelper` binds live editor references to layer lists, selected layers, transform/keyframe stores, effects/expressions, and a native apply callback. It also has a native snapshot paste path.
- Remaining blocker for safe native bake: map the active composition coordinate system/dimensions and the editor's transaction/undo path, then write to the native keyframe store through the app's own apply mechanism. Do not guess project dimensions or mutate internal maps without undo/redo and persistence tests.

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

1. Map composition dimensions/aspect ratio and the existing editor's undo/transaction/apply path.
2. Implement a native keyframe bridge that maps Matter Motion tracks onto selected Keyflaw layers using `LVUGjXn` / `LC9ptsmgBM` and the app's own apply mechanism; preserve undo/redo and saved-project persistence.
3. Add a selected-layer workflow so physics bodies can be assigned to real Keyflaw layers and initialized from their current transforms.
4. Improve the solver and add regression tests for collision groups, modes, deterministic preview/bake, repeatable output, and longer durations.
5. Add the remaining MatterAE-inspired features in stages: polygon/silhouette hitboxes, constraints, kinematic release, collision markers, animators, sensors, and a physics timeline.
6. Implement the general plugin registry/versioned host API after the native bridge is stable.
7. Test installation and launch on a physical Android device; CI currently verifies build/package/signature only.
8. Add the original MatterAE ZXP to the repository only through an authorized binary upload path; it remains in the user's Library, not in GitHub.

