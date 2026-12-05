# Keyflaw / MatterAE project handoff

Last updated: 2026-12-05 (build #61 verified; Matter Motion animator stack added)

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

- Latest successful run #53: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47515224805
- APK artifact ID: `15930534129`; artifact name: `keyflaw-parallel-install-apk`.
- Downloaded and inspected APK: `Keyflaw-Parallel.apk`, 109,897,919 bytes, SHA-256 `7484d67604059b9da83de2ce27f0ea6ad6c69504d4be438946c192d26e7475ce`.
- ZIP integrity passed. It contains original four DEX files plus `classes5.dex`, original resources/assets/native libraries, and package metadata `com.ryn.keyflaw.matterae`, version 1.6.0 / code 42.
- GitHub Actions `apksigner verify` passed: APK Signature Scheme v2 and v3 valid, one signer. New signing key means parallel installation only; it cannot update the original signed app.
- **Package parsing correction:** the recovered decoded manifest omitted `<uses-sdk>` even though `apktool.yml` carried minSdk 26 / targetSdk 36. The workflow now explicitly inserts `<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36"/>` and asserts it with `aapt dump badging` and `aapt dump xmltree`. This is the concrete manifest defect fixed after the package-parse report. Android PackageManager installation on the user's phone is still untested.
- New DEX contains `PluginsActivity`, `MatterMotionBridge`, `ExportQualityBridge`, live composition/layer binding, streamed JSON export and native keyframe bake/undo code.
- Run #53 disables `KeyflawGateManager.showFirstLaunchTelegramDialogIfNeeded(Activity)` by returning immediately; this suppresses the startup Telegram promotion while preserving Telegram import/scanning functionality.
- Run #53 adds an opt-in **High-quality video export** switch in Plugins. When enabled, `ExportQualityBridge` raises the original H.264 export bitrate to at least 1.5× the requested bitrate or 8 bits-per-pixel-per-second, capped at 45 Mbps. The original dimensions, FPS and color-format setup remain unchanged. This is a bitrate improvement only; it cannot restore detail lost earlier in the render pipeline or make H.264 lossless. The actual preview/export visual match must be checked on-device. Main editor Compose path in `WHNQv.smali` binds actual layer list, transform store, keyframe store, selected IDs and composition model.
- Run #30 failed due high-register smali invoke; run #31 fixed it. Run #43/#44 included native bake code and passed CI. Run #46 includes memory-safety and UI polish and passed.
- Device installation, launch, plugin interaction, native bake persistence and undo behavior have **not** been tested on a physical Android device. CI currently verifies compile, APK structure, manifest metadata, ZIP integrity and signature only.

## Expanded in-place plugin batch (run #46)

- Existing Keyflaw More Tools sheet routes its Plugins row to native `PluginsActivity`; Telegram and Effect Suites remain separate.
- Plugin hub has a persistent Matter Motion enable/disable control, plugin ID/version/host API metadata, and live selected-layer/composition information.
- Matter Motion supports circles/boxes, gravity, bounce, five body modes, collision groups 1–8, kinematic touch-drag/release, sensors, collision markers, a simple two-body distance constraint, and a 60fps timeline scrubber.
- Physics preview, timeline seek and baking use the same fixed-step 60Hz simulation routine. Baking always resets to frame zero first.
- Streaming interchange export writes frame-major `.kfphysics.json` to a temporary file and renames on success; it reports progress, supports cancellation, checks free disk space, and has no artificial 3-second/75-frame cap.
- **Native Keyflaw bake is now implemented in code:** physics bodies map in order to selected native layer IDs; the export captures active composition width/height/FPS; normalized positions are converted to composition pixels. The bridge uses Keyflaw's existing `WHNQv.c03f0n(LVUGjXn, LoCgoyQK, String, List<FzZL6>)` importer, which writes native position X/Y plus preserved Z/rotation tracks and updates the native transform store.
- Before native bake, the bridge snapshots the six affected keyframe tracks and transform values. It restores them if an exception occurs and exposes a **plugin-level undo** for the most recent bake. This is not integrated into Keyflaw's own undo stack, and the undo snapshot is in-memory only.
- Native bake is resource-guarded based on available heap because Keyflaw stores native keyframes in memory. The streaming JSON interchange export remains available for longer exports. No fixed duration limit is imposed.
- **Important runtime caveat:** although the native importer path and bridge compile successfully, native timeline visibility, project save persistence, and plugin-level undo must be verified on-device before calling native bake production-ready.
- The physics solver remains a first-party lightweight implementation, not full Matter.js. Box/box collisions are axis-aligned; mixed circle/box collisions are simplified. Remaining MatterAE features include polygon/silhouette hitboxes, robust collision filtering, richer constraints, animator stack, shape studio, full timeline UI, sensor event outputs and generalized plugin lifecycle/install support.

## Native Keyflaw project model and bridge findings

- `KR2XxHdAY` is the layer model; `LtHyXZiAF` is its transform object.
- `LVUGjXn` is the native keyframe store. Property enum `rCEYVi` contains position X/Y/Z, scale, rotation and opacity keys.
- `LC9ptsmgBM` is the native keyframe record (timestamp in milliseconds, value, interpolation/easing metadata and optional controls).
- `LoCgoyQK` is the current transform store; enum `oFFN83ek` contains POSITION_X/Y/Z, ROTATION_X/Y/ROTATION, SCALE_X/Y, OPACITY and anchors.
- `fzZL6` is the native six-transform frame DTO used by Keyflaw's own keyframe import helper. `WHNQv.c03f0n` converts a list of these frames into six native keyframe tracks and updates current transforms.
- The bridge captures the active `Lv61bO` layer list, `oCgoyQK` transform store, `VUGjXn` keyframe store, selected-ID state, and `LlqMEPc2X` composition dimensions/FPS using weak references.
- The bridge resolves selected layers through `KeyflawPresetEffectsHelper.getSelectedSheetLayers()`. It calls the app's existing `WHNQv.c03f0n` importer for native bake, preserving current Z and rotation values while writing X/Y animation. A plugin-level rollback restores prior tracks/transforms; it is not Keyflaw's native undo stack.
- Composition coordinates are now grounded in the actual model rather than guessed device dimensions. The preview viewport still needs aspect-ratio refinement and device validation.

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

1. Have the user install run #53 alongside original Keyflaw on Android 12. Confirm whether the explicit SDK declaration resolves the package-parse error; if not, obtain the exact installer screenshot and Android 12 build number.
2. Open Plugins from the original editor and verify the selected-layer/composition summary.
3. Run a short native bake on a disposable project with one selected layer. Confirm the generated X/Y tracks appear in Keyflaw's timeline, survive project save/reopen, and plugin-level undo restores the exact prior tracks/transforms.
4. Verify that switching projects clears the prior plugin undo snapshot and that long native bakes fail gracefully before exhausting memory.
5. Refine the physics viewport to match composition aspect ratio and validate coordinate alignment against visible layer transforms.
6. Improve collision accuracy, polygon/silhouette hitboxes, collision filters, kinematic release, constraints, animator stack, shape studio, sensor events and full physics timeline.
7. Complete the general plugin registry/lifecycle and versioned capability API; external plugin packages are not currently installed or executed.
8. Test the entire flow on a physical Android device. CI verifies build/package/signature only.
9. Add the original MatterAE ZXP to GitHub only through an authorized binary upload path; it remains in the user's Library.



## Android 12 package-install investigation (build #54)

- User confirmed the target device runs Android 12 (API 31). Do not ask for build number as a substitute for diagnosing the package error.
- Build #53 was downloaded and inspected locally: ZIP integrity passed, manifest package is `com.ryn.keyflaw.matterae`, minSdk 26, targetSdk 36, and it contains both arm64-v8a and armeabi-v7a libraries. These static checks do not prove PackageManager installation.
- Build #54 changes targetSdk to 31 (Android 12) and signs with v1+v2 only, explicitly disabling v3/v3.1 and v4. This is a conservative Android 12 compatibility test; it is not yet device-confirmed.
- Keep the package diagnosis first priority. Build #53 generated a fresh signing key per workflow run, so signatures differ between builds; this also prevents in-place updates across builds. Do not hide this limitation. A stable signing identity requires a persistent protected keystore.
- Every implementation/workflow change must update this handoff and the relevant architecture/spec Markdown in the same batch.


## Matter Motion animator-stack batch (commit 1e3f4d8)

- Added three deterministic procedural animator layers to the existing Matter Motion body model: Float, Wiggle and Orbit. They can be toggled independently on the selected body and combined as a stack.
- Animator phase is part of the body state and is copied into bake snapshots. The same fixed-step simulation applies the modifiers during preview, timeline seek and both bake paths; exported body metadata includes the animator bitmask.
- This is an initial native procedural animator foundation, not the full MatterAE animator library. Remaining: per-animator parameter controls, keyframed animator parameters, remaining animator types, per-layer stack ordering/limits, and device verification.
- Build validation is pending. Do not tell the user the new controls are in an APK until the workflow completes and the artifact is inspected.


Build trigger note: after the documentation commit for the animator batch, run a single consolidated build and wait for completion before making further pushes, because the workflow concurrency group cancels older in-progress runs on every new main-branch push.


## Build #61 verified artifact

- Run #61: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47517008089 (success).
- Artifact ID: 15931895030, `keyflaw-parallel-install-apk`.
- Downloaded artifact locally and verified APK ZIP integrity. SHA-256: `e5448efafdbcf24acf34cd7c95fa374ec5a91e0e692be897dbd61450b8f45f26`.
- Package metadata: `com.ryn.keyflaw.matterae`, versionCode 42/versionName 1.6.0, minSdk 26, targetSdk 31. APK contains classes5.dex and 7 arm64-v8a plus 7 armeabi-v7a native libraries.
- DEX strings confirm Float, Wiggle, Orbit, Animator stack and animatorMask are compiled into classes5.dex.
- This is static artifact verification. No Android 12 device install or plugin runtime test has been performed by CI.
- Downloadable local artifact produced at `/mnt/data/keyflaw-build61/Keyflaw-Parallel.apk` in the assistant runtime; only use this path when linking the current session artifact.

## Android 12 install-parse validation (Build #62)
- Added a post-sign `zipalign -c -v 4` check and an Android 12 / API 31 x86_64 emulator install test using `adb install -r`.
- Purpose: obtain the actual PackageManager install result instead of treating successful APK assembly, aapt manifest inspection, or apksigner verification as proof that Android accepts the package.
- The emulator test is install-only; the APK contains ARM native libraries, so this does not validate app runtime on x86_64.
- Build #61 passed ZIP integrity, aapt package/SDK checks, and apksigner verification, but no device installation was performed. Its parsing failure is therefore still unresolved pending the API 31 emulator result.
- Follow-up to the first emulator attempt: its ADB boot wait repeatedly reported `emulator-5554` missing, so that attempt did not reach APK installation and provides no package diagnosis. The workflow now explicitly requests the API-31 `google_apis` x86_64 image, software rendering, bounded emulator resources, and a boot-completion check before `adb install`.


## Android 12 editor VerifyError fix (2026-12-05)

- User reported a crash when opening or creating a project on Android 12: ART rejected `WHNQv.v1mQyGQ4` with a register type mismatch (`yg4GTD` versus `U7YTqA`).
- Root cause identified in the workflow's injected MatterMotion bridge hook: it reused local register `v13`, which is live in the original obfuscated editor method and is subsequently consumed as an object register. The injection overwrote its original type and made the entire class fail verification before project UI could open.
- Fix: increase that method's `.locals` from 280 to 284 and place bridge arguments in newly allocated locals `v280-v283`; use those isolated locals for both bridge calls. Parameter aliases remain stable. No project/editor logic is intentionally changed.
- Build is required to validate the revised DEX. Do not claim runtime fixed until the user confirms opening and creating projects on-device.

## Export quality scope clarification

- Current "High-quality video export" preference is stored in plugin-registry SharedPreferences and is read by one hooked H.264 MediaFormat factory. It raises the requested bitrate floor; it is not yet a global app-wide export policy and cannot restore detail lost before encoding or guarantee preview/export parity.
- Keep this scoped as a follow-up after the project-open/create crash is verified. A true app-wide setting must be applied consistently to every video export path, with the same preference and clear resolution/FPS/bitrate behavior.


## Follow-up correction: wide Smali register encoding (2026-12-05)

- Build #66 failed during Smali assembly, before APK creation. The failure was not a new app/runtime crash: `move-object/from16` only permits an 8-bit destination register and ordinary `invoke-static` only permits 4-bit argument registers. The allocated temporary locals `v280-v283` exceeded those instruction encodings.
- Corrected the injected bridge to use `move-object/16` for destinations `v280-v283`, and `invoke-static/range {v280 .. v280}` for the composition bind call. The four-register range invocation remains valid.
- Next validation gate is a successful DEX assemble/build, followed by device testing of opening and creating a project. The original VerifyError is not yet confirmed fixed on-device.


- Build #67 confirmed the four bridge-argument moves assembled, but one remaining second move into `v280` was still encoded as `move-object/from16`. That instruction's destination is limited to v255. Changed that last instruction to `move-object/16`; the next build must confirm full Smali assembly and APK signing before device verification.


## Build #68: editor bridge crash patch assembled (2026-12-05)

- Build #68 succeeded: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47519918250 (commit `8e891c71a37d08b4637567c790ff1fa5710a2773`).
- The generated workbench confirms the final hook now uses `move-object/16` plus `invoke-static/range` for temporary registers v280-v283; the missing second `move-object/16` was corrected after Build #67's assembler diagnostic.
- APK artifact ID: `15932179113`, artifact name `keyflaw-parallel-install-apk`. Local inspection: ZIP integrity passes; package `com.ryn.keyflaw.matterae`, version 1.6.0 / code 42, minSdk 26, targetSdk 31; all five DEX files present; seven arm64-v8a native libraries present; `resources.arsc` is uncompressed and 4-byte aligned at offset 109773904; workflow apksigner v2 verification and zipalign checks passed.
- Build validation is not ART runtime validation. User must test project open/create on Android 12. The workflow currently generates an ephemeral signing key each run; a prior parallel package signed by a different run cannot be updated in place. Back up project data before uninstalling an older parallel build. Stable cross-build signing requires a persistent keystore secret.


## In-editor More menu entry (2026-12-05)

- User clarified that Plugins should be discoverable from inside the active editor, not only from Settings.
- Added a small **More** pill in the unused strip immediately below the editor project toolbar, implemented by `MatterMotionBridge.installEditorMoreEntry(Context)`. The editor composition supplies its existing Android Context; the bridge unwraps the Activity and adds one guarded overlay view to `android.R.id.content`.
- Tapping More opens a native popup with **Plugins** as the first entry, launching the built-in Matter Motion plugin hub. Future editor utilities can be added to this same menu.
- Removed the Plugins row from the Settings card so the primary entry point is the editor's More menu. Official Telegram, Effect Suites, and tablet-orientation settings remain unchanged.
- This is a first implementation using a small native overlay rather than altering the obfuscated Compose toolbar. Build and on-device placement/visibility must be verified; do not claim it is visible until the next APK has been built and the user confirms it on-device.


## Build #71: editor More menu implementation (2026-12-05)

- Run #71 succeeded: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47521324576 (commit `fb0dc8d565e248f9a2244a563ced1c10bdbf6370`).
- Added `MatterMotionBridge.installEditorMoreEntry(Context)`, injected at the live editor Compose method. It unwraps the Activity context, attaches one guarded native **More** pill to `android.R.id.content` in the strip below the editor toolbar, and opens a popup containing **Plugins**. The Plugins item launches Matter Motion.
- Removed the Settings > Keyflaw Pro > Plugins row. Official Telegram, Effect Suites, and tablet options remain.
- Workbench inspection confirms the editor injection exists and the Settings composable no longer contains the Plugins row. Compiled DEX contains `installEditorMoreEntry`, `More`, and `Plugins` strings.
- Artifact `keyflaw-parallel-install-apk`, ID `15933576308`; downloaded APK at `/mnt/data/keyflaw-build71/Keyflaw-Parallel.apk`. SHA-256: `bfae04236bf0c390a9ab18eb31f6674960db5ae28b115dbc136f6f11baec64e5`. ZIP integrity passed. Package `com.ryn.keyflaw.matterae`, version 1.6.0 / code 42, minSdk 26, targetSdk 31, ABIs arm64-v8a and armeabi-v7a. Workflow also passed APK signature verification and zipalign/resource-table checks.
- This is static verification only. The More pill's actual on-device position, visibility, persistence, and popup interaction still require Android 12 device confirmation. The bridge intentionally avoids Compose toolbar rewrites and adds no new editor activity crash path other than the guarded optional overlay.
- Signing key remains ephemeral per build. Installing Build #71 over an earlier parallel build signed by a different generated key will require backing up app data and uninstalling the older parallel package first; the original `com.ryn.keyflaw` app is separate.


## Matter Motion project-layer UI / smart bake / app icon update (2026-12-05)

- User reported that the plugin showed demo objects rather than real project layers, its UI looked too rectangular, and native baking created an excessive number of keyframes. User also requested a warm skin-tone-inspired app icon.
- Replaced the three hard-coded demo physics bodies with an empty-on-start viewport populated from the live Keyflaw project layer list. `MatterMotionBridge.projectLayers()` reads the host's selectable layer objects and their IDs/names, plus position/rotation from the live transform store; if the complete list is unavailable, it falls back to the host's current selected layers.
- Added a scrollable in-plugin layer selector. It displays real layer names and IDs, lets the user activate one or more layers, and rebuilds the preview bodies from their real composition positions. The preview labels each body with its source layer. Bake targets now come from the selected bodies inside Matter Motion, not a separately queried selection that could disagree with the visible layer list.
- Restyled the plugin hub, stage, layer rows, buttons, controls and bake area with a dark warm-sand / rose palette, rounded cards and pill buttons. Removed the demo-object "+Ball/+Box" controls; added sensor toggle for the selected project layer instead.
- Replaced per-frame native baking with Ramer-Douglas-Peucker style simplification across all selected layer tracks. The 60 Hz simulation still runs for accuracy, but only samples whose interpolation error exceeds the composition-scaled tolerance are written as native keyframes. Bake UI reports the reduced count. This should remove redundant keys while retaining curve changes; confirm visual smoothness on-device.
- Added a custom Android adaptive launcher icon with a warm sand/skin-tone background and a dark K/orbit mark. Manifest icon and roundIcon now point to the new resource.
- Build and device validation pending. The plugin preview still draws lightweight physics handles labelled with actual layer names; it is not yet a full-resolution compositor preview of image/video/text layer artwork. Remaining MatterAE scope includes real visual thumbnails/compositing, shape/silhouette hitboxes, constraints, kinematic release, richer animator types and parameters, sensor events, zoom/fit, persistent presets and project-level undo/save validation.


## Build #80: project-layer UI, smart bake and new icon compiled (2026-12-05)

- Run #80 succeeded: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47522683073 (commit `68b3a60bb64ba37663fcce505b1bac8ea87c5da8`).
- Java/D8 compilation passed for the revised `PluginsActivity.java` and `MatterMotionBridge.java`; APK signing, v2 verification, zipalign, and Android 11+ `resources.arsc` uncompressed/4-byte alignment checks passed.
- APK artifact ID `15933148383`, downloaded as `/mnt/data/Keyflaw-Parallel-build80.apk`. SHA-256: `48fd265f6dc0119f685185b0aa139633b92dcee55fd1dea02adb056de6c35c39`.
- Static artifact inspection: package `com.ryn.keyflaw.matterae`, versionCode 42 / versionName 1.6.0, minSdk 26, targetSdk 31; original native ABIs retained; ZIP integrity passes; `resources.arsc` is stored and aligned at offset 109783444; new adaptive icon resources are packaged and manifest icon/roundIcon reference `@mipmap/keyflaw_app_icon`.
- This build has not been installed/launched on the user's Android 12 device. In particular, real project-layer discovery, layer selection, preview positions, adaptive icon appearance and reduced-key bake fidelity remain device-test items. The plugin preview represents each connected project layer as a labelled physics handle, not yet its full original artwork.


## Build #81: unrestricted smart bake duration (2026-12-05)

- Run #81 succeeded: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47523016323 (commit `b81dcaeda65d330c7ef5be334333ab434864736d`).
- Removed the temporary 120-second validation cap from native baking. The user-entered duration is now constrained only by valid numeric/frame representation and the existing runtime-memory safety check, not an arbitrary fixed duration. Default UI duration remains 3 seconds as an editable starting value, not a cap.
- APK artifact ID `15933314857`, file `/mnt/data/Keyflaw-Parallel-build81.apk`. SHA-256: `a44671b12c9770bbbe1721a9630f0e74f43d2170d39039ee3aee9fcebc220214`.
- ZIP integrity, v2 signature verification, zipalign, and stored/aligned Android 12 resource-table checks passed. No emulator/device test was performed. Live layer discovery, visual quality, keyframe reduction smoothness, and icon appearance remain to be confirmed on the user's Android 12 phone.


## Matter Motion native-layer / composition-space bake update (Build 84 and follow-up)

- Replaced the prior incorrect reflective method calls for native layer IDs/names with field reads from Keyflaw's `KR2XxHdAY` models. The bridge now returns actual IDs, display names, transform values, composition bounds, source types, source paths, text content and layer in/out points.
- Bound the actual mutable root `Lv61bO` collection into the plugin bridge. Image/video artwork is loaded from the media source path; video layers use a first-frame poster. Thumbnail decoding is now asynchronous and cached. Text content is carried into the preview. Other native source types still need dedicated rendering.
- Physics state is in composition pixels and the preview draws an aspect-fitted comp frame. The ground is at the exact comp bottom, and native bake uses the same composition-space dimensions rather than plugin-view dimensions.
- Removed keyframe reduction. Bake writes frame 0 and every subsequent composition frame at the composition FPS. After tracks are written, selected original model objects are nested under one Keyflaw GROUP via the original host factory, leaving one collapsed group in the root timeline. Plugin undo restores prior tracks and unwraps that group.
- Build #84 passed Java/D8 compilation, ZIP integrity, APK v2 signature, zipalign, and Android 12 resource-table checks. Build #85 contains the asynchronous thumbnail/text-preview refinements. Runtime behavior still requires a device test.
- Not full MatterAE v2.1.2 parity yet: exact compositor rendering for all source types, Matter.js-level collision fidelity, silhouette/polygon hitboxes, complete joints/constraints, kinematic release, full animator catalogue/timelines and sensor events remain to be implemented and verified.


## Build #88: native composition layer preview and anchor-correct bake (2026-12-05)

- Run #88 succeeded: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47527868621 (commit `400d0664b778b83585288bac1ecde81c9a662574`).
- The layer adapter now enumerates the exact root timeline list bound from the editor hook, rather than using the clipboard/effect-sheet helper's separate list. The plugin intersects any editor-selected IDs with the actual root IDs and defaults to all root layers when those IDs do not match.
- Native layer snapshots include source type, image/video path, text, dimensions, anchor, scale, rotation, style colour and native vector Path when Keyflaw exposes it. The preview renders decoded stills/video frames, text, native vector paths and true SOLID layers. An unsupported/unreadable source is shown as a neutral dashed collider outline rather than a fake filled rectangle.
- Fixed the coordinate mismatch: Keyflaw stores position at its anchor/origin, while the physics preview uses a visual centre. The adapter calculates the visual centre from source size, anchor, scale and rotation; native bake converts that centre back to Keyflaw's stored origin. The composition bottom is now the physics ground in the same pixel coordinate space, and the preview height follows the composition aspect ratio.
- The editor can still show a collapsed Matter Motion group in the root timeline. Its children retain every composition-FPS sample; no RDP/keyframe reduction is applied. Enter the group to inspect the original layers and dense keys. The plugin-level Undo restores the previous layer rows and original tracks.
- Bake duration starts from the best available duration inferred from root layer out-points. Keyflaw's editor context exposes width, height and FPS but not a direct composition-duration field at this hook; if all layers end early, the inferred duration can be shorter than the composition's true duration. This remains a known mismatch against MatterAE's exact CompItem.duration source.
- Build checks passed (Java/D8, APK rebuild, v2 signature, zipalign and Android 11+ resource-table storage/alignment). No runtime emulator test was run. On-device layer enumeration, actual source paths/SAF access, vector appearance, exact ground alignment and precompose group expansion still need Android 12 confirmation.
- This is closer to MatterAE's real-source workflow, not yet feature-equivalent. Collision resolution is still simplified bounds-based rather than Matter.js/poly-decomp exact concave geometry; advanced MatterAE animators, hitbox options, kinematic release, sensors/constraints, deforming/alpha colliders, Shape Studio and project-persistent setup management remain incomplete.


## Build #95: Matter Motion recovery pass (2026-12-05)

- Build run #95 succeeded: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47531297768. Commit `970116fbc9be1de8d683a85380ca8da4f718eff6`.
- The actual root timeline layer collection is used as the plugin's source list. Existing group containers are traversed so child layers remain visible after pre-compose.
- Parametric Keyflaw shapes use the native `U1bO46f` source path conversion (the Java simple class name; do not prepend the descriptor `L`). Keyframe-store scale values are percentages and are normalized to model fractions before computing visual bounds. This corrects the Circle/shape case where the preview had shown an unsupported placeholder and would calculate an enormous 100x bounding box.
- Image/video/text/solid/vector artwork is drawn from native source data when it is readable. Shape preview uses the Keyflaw-generated Path. Unreadable/unsupported sources remain dashed collider outlines rather than fabricated source boxes.
- Composition preview background is now pure black and the viewport follows the composition aspect ratio. Layer anchor/size/scale/rotation are converted into the physics preview's visual-centre coordinates; bake converts back to Keyflaw's native transform origin.
- Grouping now requires the native Compose-aware `v61bO` list for both group children and their parent collection. It creates a real Keyflaw GROUP model, renames the generated default `Scene N` label to `Matter Motion`, retains original child IDs/tracks and supports plugin-level ungroup/track restore. This remains unverified on the user's device.
- UI controls use separated rounded-rectangle surfaces rather than fused pill buttons. Added Refresh Layers, a compact world-settings section and collapsible advanced settings.
- Physics additions: polygon/SAT collision for path-derived convex hitboxes, rotated wall/ground extents, gravity X/Y, gravity scale, restitution/bounce, dynamic and static friction, air resistance, time scale, wind X/Y, basic world presets and collision markers. Current polygon SAT uses a sampled first contour; complex concave geometry decomposition/holes and Matter.js-quality collision response are still unfinished.
- Duration shown/defaulted is inferred from root layer out-points and rounded up to the next whole second because the bound editor hook does not expose the active composition's true duration. This matches the user's 5s example but is an approximation for arbitrary project durations.
- Build validation: Java compilation/D8 and APK rebuild succeeded; APK v2 signature verification and Android 11+ resource-table storage/alignment checks passed. No Android emulator or physical-device install test was run. Verify the preview source, black canvas, group label/children and bake positions on Android 12 before considering this complete.
- Remaining MatterAE parity: full concave polygon decomposition/holes, exact Matter.js solver and constraints, full animator stack (beyond Float/Wiggle/Orbit), kinematic release/follow behavior, editable per-layer hitbox controls, animated alpha/deform colliders, sensor trigger graph, Shape Studio and durable project-level save/load/presets.
- Signing caveat: CI still creates a fresh key per APK build. Build #95 cannot update an older parallel app signed by a previous build. Do not uninstall the existing parallel app until app-private projects are backed up; configure a persistent GitHub Actions keystore secret before the next update cycle.


## Build #102: composition preview/source geometry correction (2026-12-05)

- Run #102 succeeded: https://github.com/xenkuofficial2-collab/Matter/actions/runs/47535437470 (commit `ca0001154d4fd1a258fc5bb6c5c39020824aee53`). Java/D8 build, APK signing, v2 signature verification, zipalign and Android 11+ resource table storage/alignment checks passed.
- Root cause for Circle 1 being reported as unsupported: Keyflaw's parametric-shape source `U1bO46f` stores native width in `l5z18uwsb` and height in `vrK4gU`. The adapter previously supplied zero dimensions to `RWPvQzx.vrK4gU`, which intentionally returns no `Path` for non-positive dimensions. Correct dimensions are now read before asking Keyflaw for its native path.
- Corrected the `KR2XxHdAY.fzZ6OQ2f()` bounds fallback: its `xF8XICOE` return object stores width in `fzZ6OQ2f` and height in `v1mQyGQ4`; the previous adapter read them backwards.
- `sqNQyj4` vector and `iiIXfGJZC` solid source dimensions corrected from their actual model fields. Fill color is converted using Keyflaw's packed-Color converter rather than truncating the packed long.
- Keyflaw `CWUidU.fzZ6OQ2f` group contents are child layer-ID strings, not nested layer-model objects. Preview traversal now resolves these IDs against the live root timeline list so children inside existing groups remain visible.
- Anchor values now read `ANCHOR_X` / `ANCHOR_Y` from the live transform store (percent units) and normalize to fractions. This keeps the composition-centre calculation aligned with Keyflaw's own transform math.
- The preview now builds from all composition layers; layer toggles control which bodies participate in physics/bake, not which source layers are displayed. It no longer hides unselected composition layers.
- The preview opens paused at the exact authored layer pose. Previously `setProjectLayers()` auto-started physics immediately, so gravity moved the layer before the user could inspect its original placement. Play is now an explicit user action. Bake copies only physics-enabled layer bodies.
- Build #102 APK artifact downloaded at `/mnt/data/keyflaw-build102/Keyflaw-Parallel.apk`, SHA-256 `ecf59f2a2cbf5198be990d4708b73d327f95a0229d6f4c0196bc2bac230202fc`. APK ZIP integrity passed; CI reported successful v2 signature verification and resources.arsc alignment.
- Runtime on the user's Xiaomi has not been verified. The custom preview reconstructs native source artwork/geometry (not Keyflaw's full renderer pipeline with every effect/blend/mask), and the existing Scene/GROUP pre-compose implementation was not changed in this pass. Keep those claims separate from this preview repair.



## Build #105: actual composition-layer binding correction (2026-12-05)

- Root cause of the "No project layers detected" regression: the editor hook called `KeyflawPresetEffectsHelper.bindEditorLiveRefs(context, v4, v27, v28)`. Inspection of its smali implementation shows argument `p1/v4` is stored in `sSheetLayers1Ref`, the sheet selection list. It is not the actual composition's layer list.
- The actual composition collection is passed to `KeyflawPresetEffectsHelper.bindSheetMtLayers(v6)`, which stores `v6` in `sSheetLayers2Ref`. The helper's own `getSelectableProjectLayers()` iterates this precise `sSheetLayers2Ref` collection, reads native `KR2XxHdAY` layer models and returns valid, non-audio models. This is now the verified source of truth.
- Corrected the smali hook to bind the same live `v6` object to `MatterMotionBridge.bindRootLayers(Object)` after the editor helper has bound it. Removed the incorrect root binding from `bind(Object...) v4`. Kept `getSelectableProjectLayers()` as a defensive fallback if the weak root reference is unavailable.
- The empty state now reports the root collection class/row count and helper-selectable count, rather than only saying zero layers. This makes future binding regressions diagnosable without guessing.
- Build #105 compilation, APK signing and resource-table checks pending. This root cause was verified from the original APK's `KeyflawPresetEffectsHelper.smali`: `bindEditorLiveRefs` writes p1 to `sSheetLayers1Ref`; `bindSheetMtLayers` writes p0 to `sSheetLayers2Ref`; `getSelectableProjectLayers` reads `sSheetLayers2Ref`.
