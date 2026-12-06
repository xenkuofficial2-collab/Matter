# Native runtime backend — implementation status

The build now includes an independent Android-native rigid-body backend built from Box2D 2.4.0 and Poly2Tri. It does not require the proprietary Newton SDK and is not Motion Boutique's original Newton binary or source code.

For eligible scenes, the Keyflow PhysicsView simulation session sends body contours to the native backend through JNI. The same session path is used by live preview, frame preview and bake. Vector Path contours are sampled from the original Android Path, nested rings are classified geometrically as outer contours/holes, and Poly2Tri triangulates the result into Box2D fixtures.

The native route currently supports ordinary Dynamic, Static and Kinematic rigid bodies, gravity, velocity, density, friction, restitution, rotation/fixed rotation, damping, collision filters and composition boundary walls. The native route is selected only when the scene is compatible. Scenes using joints, sensors/zones, portals, waterlike, grenade, magnetism, AEmatic/Triggermatic, exported contacts or other unsupported Newton-specific behaviors continue through the existing Java implementation. This fallback is deliberate and avoids silently dropping those behaviors.

The native source and adapter are in `native-newton/`; `.github/patch/native-runtime-batch.py.gz.b64` is the idempotent build-time patch that adds native JNI controls and connects eligible SimulationSession instances. The workflow builds and tests the host C++ core, cross-compiles the Android `arm64-v8a` library, includes it in the APK, and compiles the Java bridge.

This is a functional native physics backend milestone, not complete Newton 4 parity. Exact contour edge cases, alpha-mask-only media, all Keyflow custom shape classes, native joints/sensors/forces, Android 12 runtime behavior and full device interaction remain to be verified or implemented.

---

# Newton 4 — Keyflow native integration

The native Newton workspace extends the existing Keyflow editor. It does not replace or rebuild Keyflow. The separate Planck.js/Newton Lite page remains an optional fallback; the native workspace is the primary implementation target.

## Implemented in the current build

### Bodies and geometry

- The bridge reads Keyflow vector paths through known native path factories and a bounded path-discovery pass for other shape-source models.
- Text is converted to glyph-outline Paths for collision instead of treating the entire text layer as a filled rectangle. The bridge attempts to recover a Typeface from the source model and otherwise uses Android sans-serif. Exact Keyflow font, shaping, multiline metrics and every custom shape class still need device verification.
- Paths and alpha silhouettes are converted to compound convex pieces. The Mesh Precision control raises raster sampling from 32 to 256, with a maximum 512-piece decomposition budget. Transparent holes and disconnected opaque regions are represented.
- Collision response tests the resulting polygon pieces with SAT. Regression coverage includes opaque silhouette contact, transparent holes, and a triangle-vs-rectangle false-positive case.
- Important limitation: the current contour pipeline is raster-mask decomposition into convex cells/parts. It is more shape-aware than a rectangle proxy, but it is not yet Newton's contour triangulator/poly2tri implementation. Dense text, nested contours, self-intersections and high-detail glyphs still need additional precision/performance work.
- Current body controls include the Newton body types, Density, Friction, Bounciness, Mesh Precision, initial linear velocity magnitude/direction, angular velocity, linear/angular damping, gravity scale, AEmatic tension/damping, collision groups/masks, fixed rotation, sensor/triggermatic settings, magnetism, waterlike buoyancy, grenade settings, contact export, preview color and hidden-but-colliding state.
- Layer width, height, scale, rotation and anchor come from the Keyflow layer transform and determine the body's size and placement. The Newton 4 manual does not define a separate “body proportions” setting.
- The body-to-body portal engine now respects the Teleportable flag. Non-teleportable dynamic bodies collide with the portal normally. Current portal controls include a selected destination body, velocity mode/factor and angular-velocity inversion; the full Newton trigger/destination/velocity/rotation option set is still outstanding.

### World, joints and project operations

- Global controls include gravity X/Y, world gravity scale, world presets, wind, solver quality/iterations, substeps, time divider, collision tolerance and composition-edge toggles.
- Available joints include Distance, Spring, Rope, Pin, Pivot, Piston, Wheel, Weld and a multi-body Blob-style soft-joint operation. The Blob operation is not yet Newton's area-preserving Blob solver.
- Sensors, contact export, force/magnetism/waterlike/grenade behaviors and native Keyflow layer binding are present.
- Timeline Bake remains working and writes position/rotation keys to the selected target layers in the chosen time interval. This update does not modify Bake or its separate Bake Undo.
- The plugin can save a plugin-specific compressed .nwt settings file and load that format or the previous plugin JSON settings. The current container uses an NWT4 marker and a compressed JSON payload. It has **not** been verified as compatible with Newton 4.0's proprietary .nwt files or the older Newton XML format.
- Scene Snapshots currently hold up to 12 in-memory scene states (bodies, joints, sensor zones and world settings). They are not yet persisted across closing the plugin.
- Actions History currently keeps up to 40 in-memory scene states and records body-property edits, world settings/presets/reset, settings import, paste/randomizer operations, wall toggles, joint/sensor operations, collision-group changes, body-type changes and viewport body moves. It is not yet a complete history of every possible UI/tool operation and is not persisted across closing the plugin.

## Verification

The latest GitHub Actions run applies the native Newton patch, runs the Java engine self-test, compiles the bridge and plugin UI, rebuilds the parallel-install APK, aligns/signs/verifies it and packages an incremental patch.

The self-test covers the core solver, body types, joints, point-contact tipping, transparent-hole and opaque-silhouette behavior, triangle contour rejection, portals, contacts, forces, sensors and bounds. It also now checks that a non-teleportable body is not moved by a body-to-body portal.

CI does not verify real Android 12 interaction, Keyflow's runtime font object graph, every custom path source, high-detail mesh performance or every editor integration edge case. Those still require physical-device/project testing.

## Remaining Newton 4 parity work

The supplied Newton 4.0 user guide remains the feature specification. Remaining work includes:

- A true contour triangulator for concave paths and multiple holes; broader Keyflow mask/shape-group/text source coverage; and the Shapes Separation dialog for individual bodies versus a compound shape.
- Full Teleportation options: enter/exit trigger mode, per-traveler destination, initial/current destination position, separate linear/angular velocity policies, velocity source and initial/current rotation; plus portal destination-from-traveler versus fixed-body selection.
- Newton-compatible property keyframes, interpolation/loop types, property graphs and joint-property animation/copy-paste.
- A true area-preserving Blob joint; complete joint editing/selection/anchor tools; and remaining joint options matching Newton.
- Gravity capture, Apply-to-layer and Inherit-From workflows.
- Samples Browser, full Preferences, persistent Actions History/Scene Snapshots, autosave/autoload and project-comment identifiers.
- Verified compatibility with the official Newton .nwt and legacy XML settings formats.
- Apply Result options for frame range, copying to a new composition and motion blur.
- Further parity for the original Newton docked workspace on phone/tablet layouts.

These are explicit open tasks; they are not being claimed as complete.
