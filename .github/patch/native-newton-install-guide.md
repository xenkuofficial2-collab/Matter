# Newton 4 — Keyflow native integration

The native Newton workspace extends the existing Keyflow editor. It does not replace or rebuild Keyflow. The separate Planck.js/Newton Lite page remains an optional fallback; this work targets the native Newton 4-style workspace.

## Geometry and body properties

- Custom Keyflow vector/shape sources are first read through the known native path factories, then through a bounded search for embedded Path data on other shape-source models.
- Text layers are converted into glyph-outline paths for collision instead of using the whole text layer rectangle. The helper attempts to use a Typeface exposed by the source model and falls back to Android sans-serif when the native font cannot be recovered. Exact font metrics and text wrapping still need physical-device verification.
- Vector paths and alpha silhouettes are converted into compound convex collision pieces. The Mesh Precision control raises the raster sampling detail from 32 to 256, and the decomposition piece budget is bounded at 512. Transparent holes and detached regions remain represented.
- The solver tests the convex polygon pieces with SAT. A triangle regression explicitly checks that a body inside the triangle's bounding rectangle but outside its actual contour does not collide.
- The current path/alpha mesh is still raster-mask decomposition into convex rectangles. It is more shape-aware than a rectangular proxy, but is not yet Newton's poly2tri contour triangulation. Very intricate glyphs or multiple nested contours can still need performance and precision work.
- Newton body properties already present in this integration include Density, Friction, Bounciness, Mesh Precision, initial velocity magnitude/direction, angular velocity, linear/angular damping, gravity scale, body types, collision groups/masks, fixed rotation, AEmatic controls, sensors/triggermatic behavior, magnetism, waterlike buoyancy, grenade behavior, contact export, teleportable bodies and preview-only Hidden/Color options.
- Layer width, height, scale, rotation and anchor come from the Keyflow layer transform and determine the shape's dimensions and placement. The Newton 4 manual does not define a separate “body proportions” property.
- Existing working bake/replace behavior is preserved; this batch does not change the bake path.

## Verification

The native engine self-test compiles and passes locally. It includes the existing transparent-hole and opaque-contact checks plus the new triangle-versus-bounding-rectangle regression. The GitHub Actions workflow also applies the new source patch, compiles the native bridge/workspace, runs the engine test, builds and signs the parallel-install APK, verifies it and packages an incremental source patch.

CI does not verify Android 12 rendering of every Keyflow font/custom source class or the performance of high-detail text meshes. Those require physical-device testing.

## Remaining Newton 4 parity work

The supplied Newton 4.0 guide remains the feature specification. Remaining areas include a true contour triangulator for complex concave/multi-hole paths; full Blob-joint area preservation; joint property keyframing/graphs; complete Actions History with multi-level undo/redo; scene snapshots; .nwt/XML settings load/save and autosave; Samples Browser; multi-shape layer separation; gravity capture/inherit/apply workflows; full composition-wall settings; Randomizer; preferences; and Apply Result options such as copying to a new composition and motion blur.

These are open implementation tasks, not features being claimed as complete.
