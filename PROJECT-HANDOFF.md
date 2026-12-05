# Keyflaw / MatterAE project handoff

Last updated: 2026-12-05 (run #7 succeeded; scope clarified)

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
- This is only baseline packaging, **not completion of the requested in-place app modifications**.

## Build status
- Run #7 succeeded: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47509378103
- APK artifact ID: `15928445800`; artifact name `keyflaw-parallel-install-apk`.
- Downloaded and inspected APK: `Keyflaw-Parallel.apk`, 109,877,357 bytes, SHA-256 `e1cf7e50d70e17e030b3a7a2155a7ced01534dd23108426c59d9289e47492982`.
- APK ZIP integrity passed; contains all four DEX files, resources table, 14 asset entries, arm64-v8a and armeabi-v7a native libraries. Package metadata reports `com.ryn.keyflaw.matterae`, version 1.6.0 / code 42. GitHub Actions `apksigner verify` passed.
- Device installation/launch has NOT been tested. Audit the leftover custom permission string `com.ryn.keyflaw.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` and other package-bound authorities/permissions before production use.
- Workflow commit `dd1e7d74476ed8e59b240586621c036b83f3b0ab` fixed the Apktool 2.7.0 resource filename failure by using pinned Apktool 3.0.3 and Java 21.
- Workflow commit `b5a0480ca9339a6f8440bca1dce1e59a6d2ade20` adds a decoded workbench artifact (smali, manifest and selected resources) for actual in-place feature integration.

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

## Plugin architecture direction (proposed, not yet implemented)
- Host-owned plugin registry with stable plugin IDs and metadata.
- Plugin lifecycle: install/register, enable/disable, initialize, open, settings, dispose.
- Versioned host capability API; plugins request only supported capabilities.
- Isolated plugin UI entry point and per-plugin state/storage.
- Explicit permissions/capability declarations; no arbitrary code loading from untrusted sources.
- Plugin Manager screen lists installed plugins, details, enabled toggle, settings, and an “Add plugin” path for future first-party modules.

## Issue tracking
- Previous open issues were closed at user's request. Create new issues only for concrete tasks that need independent tracking, not as a substitute for implementation.

## Next actions
1. Inspect the decoded workbench artifact from the successful run and map the actual Keyflaw activity/navigation/UI/runtime.
2. Audit package-bound manifest permissions, authorities and hardcoded package references; preserve DEX class names and test installation/launch on a device.
3. Inspect the user-supplied MatterAE files and map features to Keyflaw-native equivalents. Do not assume After Effects APIs exist on Android.
4. Implement Plugin Manager inside the existing Keyflaw UI, with a stable versioned plugin API and future first-party plugin registration.
5. Implement the MatterAE-inspired physics editor/preview and unlimited native bake as the first real plugin; no license check or time cap.
6. Add tests for deterministic preview/bake equivalence, collision/animation cases, and regressions in existing Keyflaw behavior.
7. Produce a parallel-install APK only after actual in-place code changes, inspect it, and report exactly what has and has not been device-tested.
