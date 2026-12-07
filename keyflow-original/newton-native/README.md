# Newton native runtime for Keyflow

This is a clean-room Android port layer based on the supplied Newton 4.0.76 user guide. The supplied Windows .aex is not loaded or copied: it is a PE32+ Windows After Effects plugin, not an Android library. The ZIP did not include the Newton C++ project or its PDB, so this code does not claim to reproduce the original binary internally.

## Engine baseline

The guide explicitly states Newton uses part of Box2D and documents a 100-pixels-per-meter scale. The Android runtime pins upstream Box2D v2.4.2 at commit 411acc32eb6d4f2e96fc70ddbdf01fe5f9b16230, the final 2.x release. This is an API-compatibility baseline for the classic b2Body/b2Fixture/joint API visible in the supplied binary; the exact Box2D revision used by Newton 4.0.76 is not verifiable from the archive.

## Port architecture

- C++ simulation world, built as libkeyflaw_newton.so for Android through the NDK.
- JNI facade in com.ryn.keyflaw.plugins.newton.NewtonNative.
- SI simulation units: pixels are converted with pixelsPerMeter (Newton guide default: 100 px/m). The native world uses positive Y upward; the Keyflow adapter must perform the screen/composition Y conversion at its boundary.
- Body types: static, kinematic, dynamic, dormant, AEmatic, dead, and triggermatic.
- Joint types: distance, piston/prismatic, pivot/revolute, weld, spring, wheel, and Blob (looped soft-distance joints plus area-preserving forces).
- Collision groups, per-body gravity/damping/fixed rotation, sensor and contact event capture are represented in the native API.
- Magnetism, waterlike buoyancy/drag/lift, grenade impulses, and teleport settings are exposed as native body/world properties. Those advanced behaviors still require feature-specific validation; this baseline must not be described as full Newton parity yet.

## Build

The repo workflow checks out the pinned Box2D source, compiles host regression tests, then compiles the JNI library for the APK ABIs. Box2D's own testbed, docs, and unit tests are disabled for the embedded build.

## Newton parity remaining

The guide describes a complete multi-panel workspace (preview, body table, joints table, Gravity/Solver, property inspector, graph/keyframes, history, samples/settings, and Apply Result). The next port layer must add this as a native Keyflow Plugins section and bind it to the real editor layers/timeline. Shape contour extraction, convex decomposition, property keyframes, snapshot/settings serialization, contact keyframe export, and actual Keyflow composition import/export are not complete in this engine baseline.
