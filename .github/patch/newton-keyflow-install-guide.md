# Newton for Keyflow — installation and verification

Newton is the single built-in 2D rigid-body simulation workspace inside Keyflow. It does not install a second physics extension.

## Physics runtime

Newton uses the standalone Java rigid-body solver in `keyflow-original/android/MatterMotionEngine.java`. This build does not compile, link, load or package Box2D or a native physics shared library. The same Java solver is used by the live preview and timeline simulation so settings and behaviour do not silently switch between two engines.

The solver implements polygon SAT collision detection, fixed-step integration, linear and angular impulse response, friction, restitution, body damping, sleeping, collision filters, composition bounds, sensors and trigger events. Face-to-face contacts use two clipped support points; vertex contacts remain single-point manifolds. Contact-keyframe export records the actual contact location and normal when enabled on either body.

## Body modes and features

Supported body modes include Dynamic, Static, Kinematic, Dormant, AEmatic, Dead and Triggermatic. Body properties include mass/density, friction, restitution, gravity scale, linear/angular damping, fixed rotation, collision category/mask and preview colour.

Newton joint types include Distance, Spring, Rope, Pin, Pivot, Piston, Wheel and Weld. Blob-style soft links are constructed from spring constraints. Advanced behaviours include magnetism, Float/Wiggle/Orbit animators, Waterlike buoyancy/drag/lift, timed Grenade impulses, sensor zones, trigger activation and teleportation portals.

## Keyflow integration

Keyflow layer sources are converted into path/mesh colliders. Text uses glyph outlines where the source exposes a Typeface; otherwise a fallback font is used. Alpha masks and compound contours preserve transparent holes and detached opaque islands where image geometry is available. Exact rendering of every custom Keyflow effect, font, precomposition and media source still requires device verification.

Saved Follow Parent links are represented as physics Weld constraints during simulation. Linked descendants are carried into timeline export when their parent is selected. Parent/child offsets remain relative to the saved reference pose.

Simulation writes editable position and rotation keyframes to the original Keyflow layers. Settings import/export, snapshots, Actions History and timeline undo are part of the workspace.

## Build and device verification

CI compiles the Java engine and plugin DEX, builds the parallel-install APK, signs it, and verifies that no Box2D runtime or `libkeyflow_newton.so` is packaged. CI tests are not a substitute for on-device verification of Keyflow's renderer transforms, composition scaling, long simulations, export and editor interactions.

This is an independent Newton-compatible implementation integrated into Keyflow, not Motion Boutique's original Newton binary or source.
