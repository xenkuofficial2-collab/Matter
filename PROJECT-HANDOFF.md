# Keyflaw / MatterAE project handoff

Last updated: 2026-12-05 (after run #6 failure)

## Non-negotiable project rules
- Work on the recovered original Keyflaw APK, not the separate reconstructed editor shell.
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

## Current build pipeline
Workflow: `.github/workflows/original-apk-build.yml`
- Reassembles recovered APK entries as a decode input.
- Uses Apktool to decode and rebuild resources/DEX.
- Changes the manifest application ID to `com.ryn.keyflaw.matterae`.
- Signs with a generated temporary key for artifact testing.
- Checks ZIP integrity, DEX/resource/native/assets presence, signature and package metadata.
- No arbitrary file-size threshold.

## Latest known failure and correction
- Latest failed run #6: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47509022892
- The manifest rewrite now succeeds. The actual failure is the rebuild step: Ubuntu's packaged Apktool 2.7.0 decodes resource filenames such as `$avd_hide_password__0.xml`, then its bundled/available aapt rejects those filenames as invalid. The failure occurs during `apktool b`, not during manifest editing.
- Workflow commit `dd1e7d74476ed8e59b240586621c036b83f3b0ab` replaces the old apt Apktool with the official Apktool 3.0.3 JAR, pinned by SHA-256 `dbf930b076c6b9be08d57c449cacefc3bdd6b71ebd59b3066fc0e1f5b14f9423`, and uses Java 21. This is a new attempt, not yet verified.
- Preserve the manifest class namespace and validate all four DEX files, resources, assets, both ABIs, package ID, ZIP integrity, alignment and signature. If Apktool 3.0.3 still rejects the resource names, inspect its exact log and choose a targeted resource-preserving rebuild path; do not blindly rename resources or patch resource IDs.

## User-provided MatterAE inputs
- The original MatterAE 2.1.2 package was previously supplied as `MatterAE_v2.1.2(1)(3).zxp` and duplicate ZIP `baby(3).zip`; the latest identical-size upload is `MatterAE_v2.1.2(1)(6).zxp` (493,933 bytes). It contains 53 archive entries including `panel/index.html`, panel CSS/JS, Matter.js, CSInterface.js, `CSXS/manifest.xml`, and compiled `jsx/hostscript.jsxbin`.
- Readable host script supplied separately as `hostscript(5).jsx`; latest duplicate is `hostscript(7).jsx` (142,746 bytes). It has now been added to this repository at `matterae-original/hostscript-readable.jsx` (commit `a1016b62b26925608eb38e43c1e96b19510fadc9`).
- The ZXP binary itself is still in the user's ChatGPT Library; it has not yet been committed into GitHub. Do not claim otherwise. Need add it as a binary Git blob or obtain it through an authorized user-controlled repository upload. Do not substitute the small reconstructed APK or a placeholder UI.
- `recovery/MATTERAE-API-MAP.md` documents the extension identity and host function categories. The ZXP package and readable JSX must be treated as user-provided MatterAE inputs for actual integration, not just a feature reference.

## Plugin system request
User wants a persistent Plugins section in the app UI (placement can be top-right or another sensible location), with a clean native GUI rather than full compatibility with third-party AE plugin formats.
- This is intended to be extensible: first plugin now, more plugins later.
- Each plugin should have its own entry, description, version, enabled state, settings, and a documented integration point/API.
- The first plugin is described by the user as behaving approximately 99% like “Matter AE”, without AE plugin-format support.
- Do not pretend a plugin has been implemented until its actual identity/specification and features are known and working.
- Need clarify the exact Matter AE product/app or obtain its public link/name and define which feature set is in scope. Then inspect the original app architecture and implement a first-party module integrated into the original app. Do not create a fake plugin tile that does nothing.
- Future plugins should be addable as independent modules without rewriting the host app.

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
1. Inspect the next run of `original-apk-build.yml` and fix the exact failing step from logs.
2. If build succeeds, inspect artifact: package ID, signature, ZIP integrity, DEX/resources/native/assets, and APK size only as informational data.
3. Only then test install/launch where a device/emulator is available.
4. Inspect original app navigation/resources/smali and identify a safe insertion point for Plugin Manager.
5. Ask user for the exact “Matter AE” reference if it is not present in chat/repo; map requested features before implementing.
6. Implement a real first plugin and Plugin Manager in the recovered original app; add regression checks for existing app behavior.
