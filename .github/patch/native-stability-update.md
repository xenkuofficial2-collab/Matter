# Native playback and bake stabilization — December 6, 2026

This incremental pass addresses the reported physics playback crash, slow bake, excessive bounce and an initial UI polish pass.

## Runtime and performance

- Native sessions now cache each body's enabled state. The bridge only calls into JNI when a body actually changes between enabled and disabled; the C++ setter also avoids waking a body when it is already enabled.
- Native step time is clamped and subdivided into bounded fixed slices. The viewport limits catch-up work after a frame stall rather than running an unbounded backlog on the Android UI thread.
- Vector path sampling follows the Mesh Precision value. Failed/non-finite samples are rejected. The C++ body path rejects invalid values, excessive vertices/fixtures and degenerate triangles before sending polygons to Box2D.
- A recoverable Java/JNI failure closes the native world and switches the session to the compatibility solver. This cannot catch a process-level native crash such as SIGSEGV; the geometry validation is intended to prevent malformed input reaching that point.

## Physics tuning

- Native fixture restitution now combines body bounciness with world Bounce, matching the Java solver's world/body material interaction.
- New defaults are less elastic: world Bounce 0.08, body Bounciness 0.55, friction 0.65/0.80, and light air damping. The explicitly named Bouncy Castle preset remains intentionally springy.
- A one-time migration adjusts only old untouched world defaults. Customized world material values are preserved.

## Bake and lifecycle

- Native-session status updates are posted to the UI thread.
- Native worlds created for timeline bake and one-shot frame preview are closed in cleanup paths, including cancellation and exceptions.

## UI scope

The panel spacing, text metrics, control contrast and button proportions received a consistency pass. This is not yet a complete Newton 4 workspace or inspector redesign.

## Verification boundary

The source generator and app integration were applied to a clean reconstructed source workspace. MatterMotionEngineSelfTest passes. The current GitHub Actions run must still validate the native C++ test suite, Java/native bridge compile and APK rebuild. No physical Android 12 playback or bake test has been performed by CI; that device test remains necessary.