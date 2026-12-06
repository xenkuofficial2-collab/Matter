# Newton Lite — Keyflaw plugin

This branch adds an offline web-plugin host to the existing Keyflaw parallel app. It does not replace Matter Motion; both remain separate tools in the existing Plugins hub.

## Build and install

1. Build the feature/keyflaw-plugin-host-newton-lite branch using the existing Build parallel-install Keyflaw APK from recovered original workflow.
2. Download the keyflaw-parallel-install-apk artifact and install Keyflaw-Parallel.apk. It uses package ID com.ryn.keyflaw.pluginhost, so it installs beside the original app.
3. Download the newton-lite-plugin artifact ZIP.
4. Open Keyflaw, enter Plugins, choose Install plugin (.zip), and select that ZIP.
5. Open Newton Lite from the Web Plugins section. It runs locally in an offline WebView; the Planck.js library is bundled in the ZIP, so there is no phone-side download step.

## Phase 1 features

- Bodies: dynamic, static and kinematic rectangles; density, friction, restitution, linear/angular damping, gravity scale, sensor and collision groups.
- Joints: distance, spring, pivot and weld, between bodies or pinned to the world.
- World: X/Y gravity, time scale, Earth/Moon/Space/Up presets, walls and floor.
- Preview and bake: simulate at composition frame rate and write native X/Y and rotation keyframes through the existing MatterMotionBridge bake/undo route.

## Permissions

- layers.read: read layer names, dimensions, bounds, timing and selected layer IDs.
- media.read: request a downsampled image preview for a project layer.
- keyframes.write: bake transform tracks and undo the last native bake.

The host stores installed web plugins under the app's private files/plugins/ directory. ZIP traversal is rejected, extraction is bounded, unknown permissions are rejected, and replacing a plugin is rolled back if validation fails.

## Current limits

- Hitboxes in this first plugin phase are rectangles; it does not yet reconstruct alpha-mask or vector contours.
- It supports Planck.js basic distance, spring, pivot and weld joints; advanced Newton body/joint features remain in the native Newton implementation.
- This is a test build. CI compilation and JavaScript smoke tests do not prove correct in-app visual alignment or native keyframe behavior on every project; phone testing is still needed.
