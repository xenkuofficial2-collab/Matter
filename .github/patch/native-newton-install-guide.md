# Newton for Keyflow — integration and verification notes

Newton is the single built-in 2D physics workspace inside Keyflow. It does not require installing a second “Lite” extension. The previous bundled Planck.js duplicate is no longer packaged or auto-installed.

## Workspace

The phone UI uses six separate areas: **VIEW**, **BODIES**, **BODY PROPS**, **JOINTS**, **WORLD** and **EXPORT**. VIEW shows the composition preview, while BODIES manages project layers. BODY PROPS edits the selected body's hitbox and physical properties. JOINTS and WORLD expose constraint and global solver controls. EXPORT applies standard editable position and rotation keyframes to the selected original layers.

## Geometry

The project bridge discovers supported Keyflow vector paths and text source models. Where a model exposes a native path, that path is preferred. Text fallback uses glyph outlines and attempts to recover a Typeface from the source model; if no Typeface is exposed it falls back to Android sans-serif. Exact typography, shaping, multiline metrics, unusual text effects and every custom shape source still need device verification.

Preview and collider conversion preserve source aspect ratio. Contours are sampled into convex pieces; nested path rings and glyph counters are retained by the filled-path triangulation pipeline. Image/media sources without vector geometry may use alpha-mask tracing. Mesh Precision trades contour detail for setup cost and fixture count.

Keyflow Position is the animated anchor-point location. Newton converts it to the visual centre once, using the scaled and rotated anchor offset. That keeps an object's preview position consistent with its source transform for centred and corner anchors.

## Native solver

The independent Android-native backend uses Box2D 2.4.0 and Poly2Tri through JNI. Eligible ordinary rigid-body scenes can use Dynamic, Static and Kinematic bodies, gravity, signed gravity scale, initial velocity, density, friction, restitution, damping, fixed rotation, collision filters and composition boundaries.

The Box2D solver is not the proprietary Newton engine. Advanced Newton-specific scene behavior and settings outside Box2D's model use the Java compatibility solver. In particular, non-default static-friction threshold, sleep threshold, collision tolerance and point-contact roughness are routed to compatibility mode rather than silently ignored. The UI displays the active solver route.

## Performance and lifecycle

Native preview and timeline export use bounded fixed substeps and one bulk JNI step/state-snapshot call per frame. Native session cleanup runs on close, cancellation and failure paths. Global material settings recreate the live native session so the next preview uses the new material values.

## Verification

CI builds and runs the C++ native tests, Java physics regression suite, Android JNI integration and APK signing/verification. CI cannot validate the actual Keyflow canvas transform, every font, editor interactions, long preview sessions, Android 12 memory pressure or device playback. Those still require testing on the target phone.

This is an independent Newton-style implementation, not the original Newton source code or binary.