# Newton 4 — Keyflow native integration

This is an incremental Newton-style physics workspace integrated into the existing Keyflow editor. It is not a rebuilt Keyflow application. The separate Planck.js/Newton Lite page remains an optional fallback; the native workspace is the main implementation.

## Current geometry and bodies

- Keyflow native vector paths are read from known path factories and a bounded reflective path-discovery pass for other shape-source classes.
- Text layers are converted into glyph-outline paths for physics rather than using their text-layer rectangle. When Keyflow exposes a font/typeface value, the outline helper uses it; otherwise it uses Android's sans-serif fallback. Exact font parity still needs device verification.
- Vector paths and alpha silhouettes are rasterized into compound convex collision pieces. Mesh precision is adjustable from 32 to 256 samples, with a maximum of 512 pieces per body. Transparent holes and disconnected opaque regions remain represented.
- The collision engine tests actual polygon pieces with SAT; it is not intended to use a body's rectangular display bounds as the shape collider.
- Newton body properties include body type, density, friction, bounciness, gravity scale, linear/angular damping, initial linear/angular velocity, collision group/mask, fixed rotation, AEmatic tension/damping, sensors/triggermatic behavior, magnetism, waterlike buoyancy, grenade behavior, contact export and teleportable bodies.
- Preview-only body color and hidden-body state are available. Hiding a body in the preview does not disable its physics.
- Solver controls include substeps, time divider and collision tolerance. Existing bake/replace behavior is retained.

## Verification

The CI build checks the Java engine regression suite, including a triangle-vs-rectangle false-positive test, a transparent-hole collision test and opaque-silhouette contact. It compiles the Keyflow bridge and Newton workspace, builds/signs/verifies the parallel-install APK, and packages an incremental source patch.

CI does not verify the Android 12 device's actual Keyflow project font rendering, every custom shape class or performance with dense text meshes. Those still require physical-device testing.

## Newton 4 parity still being implemented

The supplied Newton 4.0 user guide is the feature reference. Outstanding items include full body-specific portal destinations and velocity/rotation policies; a dedicated multi-body Blob joint; complete joint property keyframes and property graph editing; full Actions History and multi-level undo/redo; scene snapshots; .nwt/XML settings import/export and autosave; Samples Browser; multi-path Shapes Separation; gravity capture/inherit-from workflows; full wall settings; Randomizer; preferences; and Apply Result options for composition copy and motion blur.

These are explicit remaining implementation tasks, not controls being claimed as finished.
