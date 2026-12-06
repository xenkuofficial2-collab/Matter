# Native runtime stabilization — 2026-12-06

This patch keeps the native Box2D/Poly2Tri backend on the existing Keyflow simulation path and hardens the build-time Java generator.

## Included changes

- Prevent redundant enable calls from waking settled Box2D bodies.
- Bound per-frame catch-up and native substep counts to avoid unbounded preview stalls.
- Make collider contour sampling follow Mesh Precision and reject invalid or excessive mesh input before native fixture creation.
- Combine per-body restitution with the global Bounce setting; reduce the default material bounce while preserving intentional high-bounce presets.
- Dispatch native status updates through the UI thread and close one-shot/bake native sessions on cleanup paths.
- Add a generator-side idempotent declaration check for the native enabled-state cache before writing the final SimulationSession source.

## Verification status

The generator was applied to a clean source workspace and the enabled-state declaration count was verified as exactly one. The prior CI run passed the native C++ build and engine regression tests but failed the Android Java compile because the generated session referenced a missing enabled-state cache field. This update addresses that exact compile failure.

The next CI build must pass the Android Java/native integration compile and signed APK checks before the APK is considered ready. Real Android 12 playback, long bake, app-memory behaviour and editor UI interactions still require device testing.
