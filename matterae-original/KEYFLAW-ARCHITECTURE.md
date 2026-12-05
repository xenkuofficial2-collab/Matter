# Keyflaw integration findings (decoded original APK)

Inspection target: original Keyflaw 1.6.0 / versionCode 42, decoded with Apktool 3.0.3. The workbench contains four original DEX files and 9,202 smali classes across four DEX partitions.

## Confirmed host structure

- Launcher activity: `com.ryn.keyflaw.MainActivity`; the parallel-install application ID is `com.ryn.keyflaw.matterae`.
- MainActivity extends the app's obfuscated `KeyflowMainBase` / `WpXrdryq` activity chain.
- The More Tools sheet is Jetpack Compose UI assembled in `Xh2HLAC5V.smali`.
- Its rows include Official Telegram, More tools by Ryn, Effect Suites, and tablet landscape controls.
- The More tools row is repurposed as an in-app Plugins route. Official Telegram remains separate.
- An existing Effect Suites subsystem lives under `com.ryn.keyflaw.effects.loader`; it imports and manages effect-suite packages, not a general plugin runtime. It is preserved.
- The project/layer/timeline model is heavily obfuscated. MainActivity does not expose a stable public project adapter, so native project writing is not yet claimed.

## First native plugin-host batch

- A non-exported `PluginsActivity` is added inside the existing app.
- Built-in Matter Motion includes a 2D preview, circles/boxes, gravity, bounce, five body modes, collision groups 1–8, play/pause/reset, touch impulses, and 60 Hz deterministic sampled keyframe export.
- Export duration is user-entered; there is no artificial 3-second/75-frame cap.
- Export currently writes an intermediate `.kfphysics.json` track file to app-private storage. **This is not yet a native editable Keyflaw project bake.** The next phase must map tracks into the app's real layer/keyframe model and implement transaction/undo handling.
- Java code is compiled to `classes5.dex`; the original four DEX files, native libraries, assets, and existing app UI are retained.

## Package identity audit

- Parallel-install ID: `com.ryn.keyflaw.matterae`.
- DEX implementation class names intentionally remain under `com.ryn.keyflaw`.
- Provider authorities and the signature-protected dynamic receiver permission use the parallel ID.
- CI verifies assembly, package metadata, DEX presence, and APK signature. Physical installation and launch are not covered by CI.

## Limitation

The original Java/Kotlin source project and a stable project-model API are not present in the recovered repository. Avoid broad edits to obfuscated editor internals until the model is mapped and regression-tested.


## Native layer/keyframe model mapping (reverse-engineered)

The decoded original exposes a concrete native animation model, which is the intended next bridge target:

- `KR2XxHdAY` is the layer model. It carries a layer ID/name, layer type/content, transform, timing bounds, blend state, and effect/mask data.
- `LtHyXZiAF` is the transform value object. Its fields resolve to position X/Y/Z, scale X/Y, rotation, opacity, and anchor X/Y, plus 3D rotation values.
- `Nydd6` is a copied-layer snapshot. Its named fields include the layer, transforms, keyframes, expressions, effects, visibility, blend mode/opacity/strength, mask mode, motion blur, and volume.
- `LVUGjXn` is the keyframe store. It maps layer IDs and property keys to ordered keyframe lists. The native property keys include `kfPosX`, `kfPosY`, `kfPosZ`, `kfScale`, `kfScaleY`, `kfRotate`, `kfRotateX`, `kfRotateY`, `kfOpacity`, `kfAnchorX`, and `kfAnchorY`.
- `LC9ptsmgBM` is the native keyframe record; it carries a timestamp in milliseconds, a numeric value, interpolation/easing metadata, and optional control data.
- `LoCgoyQK` stores current transform values keyed by layer ID/property.
- `KeyflawPresetEffectsHelper` binds live references to the editor's layer list, selected layer IDs, transform store, keyframe store, expressions/effects, and native apply callback. Its existing snapshot paste path routes changes through the native engine.

This is materially better than guessing at project serialization: there is a real native keyframe store and a native snapshot/apply path. The bridge still needs to establish the active composition coordinate system and safe transaction/undo entry point before writing physics tracks. The current Matter Motion export remains an interchange JSON file until that bridge is complete and verified.


## Run #31 bridge and plugin expansion

- The build now injects a narrow `MatterMotionBridge.bind(Object layers, Object transforms, Object keyframes, Object selectedIds)` call into the main editor Compose path immediately after `KeyflawPresetEffectsHelper.bindEditorLiveRefs`.
- The bridge captures the actual `Lv61bO` layer list, `LoCgoyQK` transform map, `LVUGjXn` keyframe store, and selected-ID state. It does not retain a strong Activity reference.
- `MatterMotionBridge.selectedLayerLabels()` invokes the existing `KeyflawPresetEffectsHelper.getSelectedSheetLayers()` and reads each layer's existing ID/name accessors. The plugin hub displays this live editor selection when available.
- The plugin host now has a persistent Matter Motion enabled toggle, kinematic drag/release, sensors, collision markers, and a simple two-body distance constraint.
- Bake output is now streamed frame-major JSON to a temporary file, with progress, cancellation, free-space checking, and rename-on-success. It avoids accumulating all frame arrays in memory. The output explicitly records `nativeProjectBake: false` and is still interchange data, not a native Keyflaw timeline write.
- The first bridge smali attempt failed because a non-range invoke referenced register v28. Run #31 corrected this by moving the live references into v0/v1/v6/v13 before invoking the bridge. The run completed successfully.

## Package parser correction

- The decoded text manifest omitted `<uses-sdk>`, although `apktool.yml` retained `minSdkVersion: 26` and `targetSdkVersion: 36`.
- The build workflow now inserts the explicit SDK declaration before resource compilation and asserts both SDK values using `aapt dump badging` and the manifest XML tree.
- Run #23 first verified the manifest correction. Run #31 includes the same correction alongside the plugin bridge and expanded plugin build.
- This is static package/manifest verification only. Actual Android PackageManager installation still requires device testing.

## Native keyframe bake implementation (run #46)

- The bridge now invokes Keyflaw's existing `WHNQv.c03f0n(LVUGjXn, LoCgoyQK, String, List<FzZL6>)` import helper. It creates native `fzZL6` samples at 60 Hz and calls the native importer per selected layer.
- The importer creates `LC9ptsmgBM` records for `kfPosX`, `kfPosY`, `kfPosZ`, `kfRotateX`, `kfRotateY`, and `kfRotate`, then updates the current `LoCgoyQK` transform values. The bridge preserves current Z/rotation values in each sample.
- Before writing, the bridge backs up those six property tracks and current transform values. On failure it restores them; after success it offers plugin-level undo. This does not enter Keyflaw's own undo stack and the snapshot is in-memory only.
- The native bake is resource-guarded by estimated heap usage. It has no fixed 3-second/75-frame limit; streaming JSON export remains available for longer bakes.
- Device validation is still required for reflection resolution, timeline visibility, save/reopen persistence, and plugin-level undo. Do not call the native bake production-ready until those tests pass.

## Known implementation gaps (do not overstate completion)

- Composition dimensions and FPS are now read from the live `LlqMEPc2X` object and included in exports. The preview viewport still needs aspect-ratio refinement and on-device coordinate validation.
- Physics boxes are axis-aligned; circle/box collision is still approximated. The current solver is not full Matter.js.
- Polygon/silhouette hitboxes, robust collision filters, full constraints, animator stack, shape studio, complete physics timeline, sensor event outputs, generalized plugin registry and public versioned plugin API remain to be implemented.


## Android 12 compatibility investigation (build #54)

- The user confirmed Android 12 / API 31. Build #53's decoded manifest was verified to contain package `com.ryn.keyflaw.matterae`, minSdk 26 and targetSdk 36; its APK ZIP passed integrity checks and it contains arm64-v8a and armeabi-v7a native libraries. This does not establish PackageManager acceptance.
- Build #54 lowers targetSdk to 31 and restricts APK signing to v1+v2 (v3/v3.1/v4 disabled) to test the Android 12 installation path with fewer newer-platform variables.
- CI's aapt/apksigner checks remain static. Do not mark installation fixed until an Android 12 PackageManager install succeeds. Per-run generated keystores also mean builds cannot update each other; stable updates need a persistent protected signing key.


## Matter Motion procedural animator foundation (2026-12-05)

The plugin body model now supports a deterministic animator bitmask and phase accumulator. Float, Wiggle and Orbit modifiers can be toggled independently on the selected body and combined. They are evaluated in the shared fixed-step simulation used by preview, scrub and bake; body copies preserve animator state, and JSON metadata records the bitmask. This is an initial foundation only: per-animator parameter editing, keyframed parameters, complete MatterAE animator coverage and physical-device parity checks remain outstanding.


## Editor More menu

The active editor exposes an extensible **More** menu in the unused strip below the project toolbar. `MatterMotionBridge.installEditorMoreEntry(Context)` adds the entry once per editor Activity and presents a popup menu. The initial **Plugins** item opens `PluginsActivity` (Matter Motion). Keep future in-editor utility entry points in this menu rather than adding unrelated rows to Settings. The Settings page's previous Plugins shortcut is removed by the APK build patch.


## Matter Motion: real project-layer bridge and adaptive bake

The plugin now reads selectable project layers through `KeyflawPresetEffectsHelper.getSelectableProjectLayers()`, using the live editor references bound at the main composition hook. It reads per-layer IDs, names and transform positions through the native transform store. The UI shows a layer picker and generates preview bodies only for checked project layers; it no longer seeds the view with three prepared demo bodies. Preview graphics are labelled physics handles, not an actual compositor render of layer assets.

Native bake still simulates at 60 Hz, then applies a composition-pixel interpolation-error simplifier across all selected tracks before inserting keys. This avoids writing an identical key every frame on linear/smooth segments while retaining frames where trajectory error exceeds the tolerance. User device testing is required to confirm motion fidelity and keyframe count.

The active editor More popup opens Plugins. The plugin UI is now rounded/pill-based with warm sand and rose accents. The parallel-install launcher uses a custom adaptive icon with the same palette.


## Native project layer rendering and pre-compose-style bake

The native bridge reads model fields from Keyflaw's `KR2XxHdAY` layer objects (ID, name, source, transforms, in/out points and render bounds). It also binds the same mutable root `Lv61bO` collection used by the editor. The preview obtains image/video asset paths; image thumbnails are decoded asynchronously and video layers use a poster frame. Text-layer content is passed to the preview renderer. Unsupported layer source types still need dedicated renderers.

Physics and baking use composition pixels and the composition's FPS. The preview fits the composition frame and anchors the ground to its bottom edge. Every composition frame is baked; there is no keyframe thinning. On success, the selected original layer models are moved under a native GROUP parent using Keyflaw's original group-model factory, so the root timeline displays one collapsed group. Child IDs/tracks are retained; plugin undo restores the old tracks and unwraps the group.


## Build #88: native layer enumeration and composition-space transform

- Bind the exact mutable root layer list from Keyflaw's editor through bindRootLayers and enumerate this list directly; do not use the separate clipboard/effect-sheet selection list as the layer source.
- Map the native model source types into ProjectLayer data (image, video, text, vector/parametric path, solid). Display source artwork where readable. Unsupported sources are neutral dashed collider bounds, never fabricated filled demo rectangles.
- Keyflaw native transform position is the layer origin/anchor translation. Physics bodies use visual centre coordinates. Compute the anchor-to-centre offset using source dimensions, anchor fractions, scale and rotation; apply this offset on preview import, and subtract it when writing native bake positions. This keeps the object centred in its true composition bounds and puts the ground at composition pixel height.
- Preserve full frame sampling at composition FPS and group baked native models under one root Matter Motion group. Do not thin/reduce keys.
- Current duration inference is max visible root layer out-point because the bound composition value here exposes only width/height/FPS. It is not guaranteed to equal the original composition duration; future bridge work should bind the real composition duration.
- Remaining parity gap: collision is still simplified axis-aligned bounds, not MatterAE's exact polygon/concave Matter.js geometry. Kinematic source animation, animated alpha/deform colliders, constraint types, full animator catalogue, Shape Studio and persistence need further implementation and device tests.


## Build #95 implementation snapshot

The Matter Motion bridge now consumes Keyflaw's actual root timeline list and recursively descends into native GROUP/CWUidU child lists. It maps Keyflaw source classes including `U1bO46f` parametric shapes, `sqNQyj4` vector paths, `iiIXfGJZC` solids, image/video and text; scale-store percentage values are normalized before preview sizing. A black comp canvas and anchor-aware composition-pixel coordinate conversion are in place.

Pre-compose uses Keyflaw's Compose-aware `v61bO` mutable lists for parent and child collections, calls Keyflaw's native group factory, then uses the data-class copy method to rename the default `Scene N` to `Matter Motion`. It preserves child layer models and their native keyframe tracks under one group row. Plugin Undo restores original tracks and re-inserts children at their original indices.

Physics currently uses sampled Path contours and a SAT manifold for convex bodies, simple impulse/friction response, axis-aligned composition walls with rotated bounds, gravity X/Y and scale, bounce, dynamic/static friction, air drag, time scale, wind X/Y, a few world presets and collision markers. It is not yet the full Matter.js/poly-decomp engine: concave contours, holes, compound bodies and complex contact manifolds need decomposition/solver work. Kinematic release, complete animator controls, collision filters, constraints, sensor triggers, animated alpha colliders and Shape Studio remain parity gaps.

The active composition's exact duration is not available from the hooked editor object; current UI rounds the largest visible layer out-point up to seconds. Build #95 passed compile, APK signing and resource alignment. Physical Android 12 runtime verification remains pending.


## Build #102: composition preview and authored-pose behavior

- Parametric Keyflaw shapes `U1bO46f` derive width/height from `l5z18uwsb` / `vrK4gU`; vector paths `sqNQyj4` and solids `iiIXfGJZC` use `v1mQyGQ4` / `cXGPd`. The `KR2XxHdAY.fzZ6OQ2f()` bounds object uses width=`fzZ6OQ2f`, height=`v1mQyGQ4`.
- Keyflaw packed fill color longs are decoded by `cUUiVm66.htdfeW(long)`.
- Anchor X/Y are transform-store percentages; convert each to a 0..1 fraction before applying Keyflaw's anchor-relative transform.
- Existing GROUP source `CWUidU.fzZ6OQ2f` stores child IDs. Resolve these IDs against the bound live root layer model collection; do not recurse into them as if they were model objects.
- Preview the full composition. A layer's active toggle is for physics and bake participation only. The preview opens paused, preserving the authored starting positions until Play is pressed. Baking copies only selected/active bodies.
- This remains a native-source reconstruction view, not a full clone of Keyflaw's GPU/render pipeline. Effects, masks, complex blend modes and some media resources may still differ. The existing Scene/GROUP pre-compose procedure is outside this Build #102 correction.
