# Newton for Keyflow — integration and verification notes

Newton is the single built-in 2D physics workspace inside Keyflow. It does not require installing a second “Lite” extension. The previous bundled Planck.js duplicate is no longer packaged or auto-installed.

## Workspace

The phone UI uses six separate areas: **VIEW**, **BODIES**, **BODY PROPS**, **JOINTS**, **WORLD** and **EXPORT**. VIEW shows the composition preview, while BODIES manages project layers. BODY PROPS edits the selected body's hitbox and physical properties. JOINTS and WORLD expose constraint and global solver controls. EXPORT applies standard editable position and rotation keyframes to the selected original layers.

## Geometry

The project bridge discovers supported Keyflow vector paths and text source models. Where a model exposes a native path, that path is preferred. Text fallback uses glyph outlines and attempts to recover a Typeface from the source model; if no Typeface is exposed it falls back to Android sans-serif. Exact typography, shaping, multiline metrics, unusual text effects and every custom shape source still need device verification.

Preview and collider conversion preserve source aspect ratio. Contours are sampled into convex pieces; nested path rings and glyph counters are retained by the filled-path triangulation pipeline. Image/media sources without vector geometry may use alpha-mask tracing. Mesh Precision trades contour detail for setup cost and fixture count.

Keyflow Position is the animated anchor-point location. Newton converts it to the visual centre once, using the scaled and rotated anchor offset. That keeps an object's preview position consistent with its source transform for centred and corner anchors.

## Solver replacement status

The checked-in native runtime still wraps Box2D 2.4.0. That is a legacy implementation, not Newton, and it does not satisfy the requested no-Box2D architecture. It is being replaced with a standalone solver; do not treat the current native backend or its compatibility routing as final Newton parity. The replacement must implement the same documented Newton controls directly rather than silently routing unsupported settings through a second physics engine.

## Performance and lifecycle

Native preview and timeline export use bounded fixed substeps and one bulk JNI step/state-snapshot call per frame. Native session cleanup runs on close, cancellation and failure paths. Global material settings recreate the live native session so the next preview uses the new material values.

## Verification

CI builds and runs the C++ native tests, Java physics regression suite, Android JNI integration and APK signing/verification. CI cannot validate the actual Keyflow canvas transform, every font, editor interactions, long preview sessions, Android 12 memory pressure or device playback. Those still require testing on the target phone.

This is an independent Newton-style implementation, not the original Newton source code or binary.