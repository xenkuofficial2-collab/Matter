# Native runtime stabilization — 2026-12-06

This incremental patch keeps the Box2D/Poly2Tri backend on Keyflow's existing simulation path and corrects the native session generator.

## Included runtime changes

- Avoid redundant enabled-state calls that wake sleeping bodies.
- Bound preview catch-up work and native substep counts.
- Use Mesh Precision for contour sampling and reject non-finite, excessive or degenerate mesh input before native fixture creation.
- Combine body restitution with the global Bounce setting and lower the default material bounce while retaining the intentionally springy preset.
- Dispatch native status updates on the UI thread and close native worlds created for frame preview and bake in cleanup paths.
- Add an idempotent generator-side declaration for the native enabled-state cache, with a hard check that exactly one declaration exists.

## Workspace layout

The compact phone workspace now separates the layer list from the inspector:
- **BODIES** — layer/body selection and playback controls.
- **BODY PROPS** — selected-body properties, geometry and motion settings.
- **JOINTS** — joint tools and properties.
- **WORLD** — global simulation controls.
- **BAKE** — output and timeline bake controls.

This avoids cramming layer management and the full body inspector into one long page. The existing wide docked workspace continues to use the corresponding panels.

## Verification status

Clean-source patch generation passed. The generated output contains exactly one native enabled-state cache declaration, and the updated tab mapping plus separate Body Props page were checked in the generated source.

The prior CI run passed native C++ compilation and the Java physics regression suite but failed the app Java compile because the generated session referenced a missing enabled-state cache field. The generator now explicitly inserts and validates that field. The next workflow must still prove the full Java/native app compile, APK signing and verification.

CI does not test real Android 12 playback, long bake duration, memory pressure, or editor interactions on-device. Do not treat these as verified until the APK is exercised on the phone.

## Bake and preview throughput pass

The native route now batches simulation stepping and state transfer:
- Java computes the same bounded substep count as before, then passes it with the cached native body IDs through one JNI call.
- Native C++ executes each solver substep and packs all requested position, rotation, linear/angular velocity and awake states into one float array.
- Java updates its cached body references from that array. It no longer allocates one seven-float array and crosses JNI once per body for every frame.
- The ID-to-body order is created once per simulation session and is cleared on close/failure.

This reduces JNI transition and allocation overhead as body count and bake frame count grow. The change does not skip output frames, reduce solver iterations or change requested substep quality. Actual bake-time improvement still needs a phone-side benchmark with a representative project.
