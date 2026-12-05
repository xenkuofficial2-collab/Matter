# MatterAE-inspired plugin for Keyflaw

Status: active implementation, not feature-complete. See the implemented foundation and remaining work below.

## Product goal

Add a first-party plugin to the **existing Keyflaw Android app**. Do not create a replacement application or separate editor shell. Add a persistent Plugins entry to Keyflaw's current navigation and preserve existing app screens and behavior.

The first plugin should deliver the useful MatterAE workflow in a Keyflaw-native form. It must not attempt to run an After Effects CEP extension on Android.

## Reference behavior

Sources:
- https://www.matterae.com/index.html
- https://www.matterae.com/features.html
- https://www.matterae.com/changelog.html

Reference features to map:
1. Import selected layers / all supported layers from the active project.
2. Live 2D physics preview with play, pause, reset, hand-drag, zoom and fit.
3. Per-object modes: Dynamic, Static, Sleeping, Kinematic, Inactive.
4. Collision groups 1–8.
5. Exact-outline, circle, rectangle and convex hitboxes; padding, rounding and simplification.
6. Kinematic objects that follow authored keyframes and release into physics, including collision/sensor-triggered release.
7. Object connections: pins, chains, springs and rigid links.
8. Collision markers for sound/effect timing.
9. Stackable procedural animators (up to eight per object): motion/rotation, float, wiggle, orbit, swarm, return-home, face-motion/look-at, pulse/heartbeat/inflate, force-field, glue, duplicator, cell-split, pop and crumble. Validate each feature against the actual source behavior before implementation.
10. Physics parameter timeline with stopwatches, editable keyframes, easing/hold, scrub and deterministic re-simulation.
11. Shape Studio: rectangle, ellipse, polygon, star, freeform pen, transform/arrange tools, colors and shape emitter.
12. Sensors: invisible trigger zones that wake sleeping objects or start kinematic motion.
13. Bake to native editable keyframes/project data; baked output must survive plugin disable/uninstall.
14. Setup save/load, undo, copy/paste settings, batch edit and layer labels where the Keyflaw host supports them.

## Free-use requirements

- No license activation, subscription, watermark, 3-second/75-frame limit, or paid unlock.
- Preview can run for the full selected duration.
- Bake can run for the full supported project duration, bounded only by actual device memory/performance and safe project limits. If a project is too large, show a clear resource warning rather than an arbitrary paywall.
- No network dependency for core simulation or baking.

## Keyflaw-native compatibility rules

- Inspect the real Keyflaw runtime, data model, navigation and storage before choosing implementation details.
- Build an adapter between Keyflaw project objects and a plugin-owned normalized physics scene. Never assume AE's CompItem, Layer, Property, ExtendScript, CSInterface or CEP APIs exist.
- Use only host capabilities that Keyflaw actually exposes. If a Keyflaw object type cannot be safely animated, mark it unsupported with a clear reason rather than silently corrupting it.
- Baking writes to Keyflaw's own editable project/animation representation. It must not create AE keyframes or a separate incompatible project format.
- Preview and bake must call the same deterministic simulation core, use the same frame rate/time-step policy, and reset all simulation state to the same initial frame before each run.
- Preserve original project data. Bake into a new output/comp/track where the Keyflaw model supports it; use a transaction/undo boundary and avoid mutating source layers unexpectedly.
- Keep physics calculations off the UI thread. Make long bake operations cancellable and report progress.
- Use a versioned, explicit plugin host API. Do not dynamically execute arbitrary downloaded plugin code.

## Proposed architecture (subject to inspection)

- Plugin registry: stable plugin ID, display name, version, minimum host API, description, entry point, capabilities and enabled state.
- Lifecycle: register, enable, initialize, open, settings, pause/resume, dispose.
- MatterAE-inspired plugin modules:
  - UI / interaction layer
  - Keyflaw host adapter
  - normalized scene model
  - deterministic physics core
  - shape extraction / hitbox generation
  - animator stack
  - physics timeline
  - native bake/export adapter
  - serialization / preset storage
- Plugin data stored separately from host app settings, versioned and migratable.
- Plugin Manager should provide details, enable/disable, settings and future first-party module registration.

## Verification gates

Do not call the plugin complete until all are tested:
- Import selected/all supported objects without changing source project data.
- Correct collision response for boxes, circles, polygons and concave outlines (using a documented decomposition strategy).
- All five object modes and collision groups.
- Kinematic playback/release and sensor wake-up.
- Constraints: pin, chain, spring, rigid link.
- Animator stacking and deterministic parameter keyframes.
- Shape Studio creation and emitter behavior.
- Collision markers land on correct frames.
- Preview and bake match at non-integer and common frame rates (23.976, 24, 25, 29.97, 30, 50, 59.94).
- Repeating a bake from the same scene produces identical keyframe output.
- Unlimited duration is not artificially capped; resource failures are handled safely.
- Baked output remains editable with the plugin disabled.
- Existing Keyflaw workflows continue to work and the app does not crash on opening projects with no plugin data.

## Current blocker

The original source project is absent; only compiled APK payload is available. Workflow run #7 now produces a validly signed parallel-install baseline and the next workflow revision uploads decoded smali/resources as a workbench. The actual insertion point and host capabilities must be established from that workbench before implementing UI or plugin code.


## Current implementation status update (2026-12-05)

The first plugin is implemented as a native Keyflaw-integrated MatterAE-inspired **Matter Motion** module, not an Adobe CEP runtime. The current build includes a physics preview, body modes, collision groups, basic sensors/markers/constraint, streamed physics JSON export, and an experimental native Keyflaw position/rotation keyframe bake with plugin-level rollback. Native bake visibility, save/reopen persistence and undo still require device validation. Remaining MatterAE goals include polygon/silhouette hitboxes, full animator stack, Shape Studio, richer constraints, sensor event outputs, full physics timeline, and a generalized versioned plugin lifecycle. No Lite duration cap, license gate or watermark is intended. Continue this plugin work after package installation is resolved; do not drop it.


## Implemented animator foundation (2026-12-05)

Matter Motion now includes three independently toggleable, stackable procedural motion layers on a selected body: Float, Wiggle and Orbit. They share the deterministic 60 Hz simulation path, so preview and bake use the same motion modifiers. Animator state is included in body snapshots and interchange metadata. This does not yet satisfy the complete animator-stack goal: editable parameters, parameter keyframes, ordering/priority controls, additional MatterAE animator types and device validation remain required.


## Implemented first-party foundation (2026-12-05)

This is an evolving implementation, not yet feature-complete. The following are present in the current source:
- In-editor More popup entry that opens the native plugin hub.
- Rounded Matter Motion UI with live project layer discovery/selection and a labelled physics-handle preview (not yet a full compositor view of original layer artwork).
- Deterministic 60 Hz 2D simulation, dynamic/static/sleeping/kinematic/inactive modes, collision groups, sensors, distance link, and Float/Wiggle/Orbit procedural modifiers.
- Native X/Y/rotation keyframe bake with plugin-level rollback, now using interpolation-error-based smart key reduction after full-rate simulation.
- Streamed JSON interchange export retained as an advanced/legacy path.

Still not complete: actual visual rendering of layer assets in the plugin viewport, polygon/silhouette hitboxes, robust collisions/constraints, kinematic release from authored motion, full animator catalogue and parameters, editable physics-parameter timelines, Shape Studio, event sensors, zoom/fit, project-persistent undo, and full save/reopen/device validation. Do not describe the plugin as complete until those items are implemented and tested.


## Build 84/85 integration status

- Correct native Keyflaw layer model field access and root timeline binding; image/video source path thumbnails and text source are connected to the live preview.
- Preview and simulation use composition pixel coordinates with an aspect-fit composition frame and a ground plane at the real composition bottom.
- Baking preserves every frame at the composition FPS. Selected original models are moved under a single Keyflaw GROUP parent after native transform tracks are written; plugin undo restores tracks and ungroups the children.
- This remains an incremental native implementation, not complete MatterAE 2.1.2 equivalence. Full layer compositor rendering, alpha/polygon hitboxes, Matter.js collision behavior, richer joints, animator/keyframe parameter tracks, kinematic release and event systems remain unfinished.


## Updated implementation status after Build #88 (2026-12-05)

Implemented in the current Android source:
- Direct enumeration of Keyflaw's actual root timeline model collection and selection of real layer models; no hard-coded demo bodies.
- Native source metadata for still image, video, text, vector paths and solid sources. Preview decodes artwork where available and shows a dashed collider outline for unsupported or unreadable sources.
- Composition-space origin/anchor correction: convert Keyflaw native transform origin to preview visual centre using anchor, size, scale and rotation; convert back to native origin on bake.
- Composition-proportional preview sizing and ground at exact composition bottom.
- Bake every composition-FPS sample without reducing keyframes; move selected native models under a collapsed Keyflaw group so root timeline shows one group row and children/keys are seen when entering the group.
- Default duration is inferred from maximum root layer out-point; a true composition-duration source is still needed.

Not feature complete: physics collision is currently simplified axis-aligned bounds rather than MatterAE's full Matter.js shape/concave decomposition; no full kinematic source-track following/release, animated alpha/deform colliders, complete animator stack, full joints/constraints, Shape Studio, or durable project setup management. On-device validation remains mandatory.


## Build #95 implementation status

Implemented: real root layer enumeration and group traversal; native shape/image/video/text/solid source metadata; Keyflaw-generated parametric/vector paths; percentage-normalized scale values; black composition canvas; aspect-ratio preview; anchor-aware native/visual transform conversion; real Keyflaw GROUP pre-compose using Compose-aware child collections; group rename to Matter Motion; per-frame bake without keyframe reduction; compact rounded UI with layer refresh; polygon SAT for sampled convex paths; gravity X/Y/scale, bounce, friction/static friction, air resistance, time scale, wind X/Y, simple world presets and collision markers.

Not yet MatterAE-equivalent: exact Matter.js/poly-decomp collision/decomposition for concave shapes and holes, compound contact solving, full shape/hitbox controls, complete animator catalogue and keyframed parameters, kinematic source-follow/release, animated alpha colliders, constraints/joints, sensor event graph, Shape Studio and reliable project-persistent presets/undo. The user has not yet confirmed the runtime result on the Android 12 device; build success only confirms compile/sign/resource alignment. Duration is inferred from layer out-points and rounded to seconds because the hooked editor reference does not expose true comp duration.


## Build #102 source-preview correction

- Parametric Circle/Rectangle-style shapes now read native dimensions from `U1bO46f.l5z18uwsb` and `U1bO46f.vrK4gU` before requesting Keyflaw's generated Path. Vector path and solid dimensions, model-bounds fallback ordering and packed fill-color conversion are corrected.
- Existing group children are resolved by child layer ID from `CWUidU.fzZ6OQ2f` against the live root timeline list.
- All composition layers remain visible in the plugin preview; toggles decide physics/bake participation only. The preview starts paused at source-authored positions, and the user explicitly presses Play to simulate.
- Not yet equivalent to Keyflaw's native preview: complex effects, blend modes, masks and special media rendering are not fully composited. Build #102 did not change the existing Scene/GROUP pre-compose code. Device confirmation is still required.
