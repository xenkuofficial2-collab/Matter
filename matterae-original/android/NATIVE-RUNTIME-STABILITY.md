# Newton runtime, geometry and workspace status — 2026-12-06

Newton is a single built-in Keyflow physics workspace. The old bundled Planck.js “Newton Lite” web extension is removed; it is no longer installed, shown or published as a second product. Existing unrelated user-installed tools are left alone.

## Workspace

The phone navigation is split into six separate pages:
- **VIEW** — composition preview and hitbox overlay
- **BODIES** — project layer/body list and playback controls
- **BODY PROPS** — selected body's collider, material, motion and Newton-specific properties
- **JOINTS** — joints and constraints
- **WORLD** — global gravity, friction, bounce, solver and boundary settings
- **EXPORT** — apply/undo standard editable position and rotation keyframes

The viewport is not a second plugin. It is the preview for this one Newton workspace.

## Shape and placement corrections

- Source paths are fitted without forcing their aspect ratio to the layer's rectangular bounds. Preview paths and contour collision use a uniform scale.
- Text contours are force-closed before polygon sampling. Counters in glyphs continue through the fill-path pipeline. The bridge no longer generates the same text fallback outline twice.
- Keyflow Position is treated as the layer anchor-point position. The plugin now converts from that anchor to the rendered visual centre once; it does not add the anchor's pixel offset a second time. The rotated anchor offset is updated as the body rotates.
- Native contour inputs still pass finite-value, vertex-count, triangle and fixture guards before Box2D is used.

## Settings

- Bounce, friction, air resistance and global gravity-scale changes now invalidate the cached live world. Box2D material values are recreated before the next preview step.
- Per-body gravity scale remains signed, so a negative value can oppose the world gravity vector.
- Settings not represented by Box2D's solver—separate static-friction threshold, custom sleep threshold, collision tolerance and point-contact roughness—route the scene to the compatibility solver rather than being silently ignored.
- The UI reports whether the current scene is using the native contour solver or the compatibility solver.

## Preview and timeline export throughput

- Native preview and timeline simulation use a bounded number of fixed substeps.
- A bulk JNI call advances the requested substeps and returns all body states in one snapshot instead of making one state call per body.
- The native body-ID order is cached for a simulation session and cleared with that session.

## Verification boundary

The native C++ tests and Android source/APK build must pass in GitHub Actions before a release is accepted. These checks do not prove exact source rendering, every Keyflow text font, every custom shape class, runtime performance, Android 12 stability or feature parity with Motion Boutique's Newton. Those items still require device-level checks and targeted implementation.

This is an independent SDK-free Newton-style backend using Box2D and Poly2Tri. It is not Motion Boutique's proprietary Newton source or binary.