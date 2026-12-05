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
