# Newton Lite — bundled Keyflaw plugin

Newton Lite is included in the Keyflaw Plugin Host APK and is installed automatically the first time you open the Plugins screen. No separate ZIP import is required.

The standalone ZIP is also published as a backup/manual-install package.

## Phase 1 features

- Bodies: dynamic, static and kinematic rectangles; density, friction, restitution, linear/angular damping, gravity scale, sensors and collision groups.
- Joints: distance, spring, pivot and weld, between bodies or pinned to the world.
- World: X/Y gravity, time scale, Earth/Moon/Space/Up presets, walls and floor.
- Preview and bake: simulate at composition frame rate and write native X/Y and rotation keyframes through MatterMotionBridge.

## Permissions

- layers.read — read layer names, dimensions, bounds, timing and selected layer IDs.
- media.read — request a downsampled image preview for a project layer.
- keyframes.write — bake transform tracks and undo the last native bake.

The host stores installed web plugins under the app's private files/plugins/ directory. ZIP traversal is rejected, extraction is bounded, unknown permissions are rejected, and replacing a plugin is rolled back if validation fails.

## Current limits

Hitboxes in this first plugin phase are rectangles; alpha-mask and vector contours are not yet supported. Advanced Newton body and joint features remain in the native Newton implementation. CI compilation and JavaScript smoke tests do not prove correct on-device visual alignment or native keyframe behavior on every project.
