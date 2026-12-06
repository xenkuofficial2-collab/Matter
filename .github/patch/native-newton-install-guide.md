# MatterAE + Newton — Keyflaw Plugin Host

This parallel-install build keeps the original MatterAE / Matter Motion workflow and adds expanded Newton physics controls in the same native engine workspace. It extends the recovered Keyflaw editor rather than replacing it. The optional Planck.js web plugin remains separate under Experimental Web Plugins.

## Install and open

1. Install Keyflaw Plugin Host from the latest successful keyflaw-parallel-install-apk workflow artifact.
2. Open the Keyflaw editor and load a project.
3. Open More → Plugins and choose Open MatterAE / Newton.

The parallel app uses package ID com.ryn.keyflaw.pluginhost. CI currently generates a signing key per run, so a later APK may not update-install over a previous Plugin Host build signed with a different key. Back up project data before replacing an older test build. Do not uninstall the original Keyflaw app.

## Native workspace layout

The native screen has five work areas—Bodies, Motion, Joints, Global and Export—with a central composition viewport. On wide layouts (720 dp or wider), the work areas stay docked around the viewport: Bodies and Global on the left, Viewport and Motion in the centre, and Joints and Export on the right. Narrow portrait phones retain a compact panel bar so the same controls remain usable on a phone.

The preview reads live Keyflaw composition layers and renders source artwork/geometry when available. Layers not selected for simulation remain static collision blockers; the explicit Inactive body mode removes a layer from simulation and collision. Physics starts paused so authored placements can be checked before pressing Play.

## Implemented native foundation

- Deterministic fixed-step physics shared by preview, seeking and bake.
- Dynamic, static, kinematic, dormant, AEmatic, dead and triggermatic body roles.
- Density/friction/restitution, gravity and damping, fixed rotation, collision groups and masks, sensors, contact export, forces, magnetism, buoyancy, grenade behavior, teleportable bodies, portals and solver controls.
- Circle/box and sampled vector/alpha-mask collision geometry with compound convex pieces, rotation-aware contacts, friction and angular response.
- Distance, spring, rope, pin, pivot, piston, wheel, weld and approximate blob-style joints, with supported motors and linear/angular limits.
- Float, Wiggle and Orbit procedural animator foundations.
- Native Keyflaw position/rotation keyframe bake and one-step plugin undo.
- Newton settings import/export, plugin registry and optional offline Newton Lite fallback.

## Bake / replace behavior

You do not need to Undo a previous bake before baking another target. Each successful bake writes only to its selected target layer IDs and replaces X/Y/rotation keys inside the new bake's time range; other layers and keys outside that range are retained. Undo restores the project state immediately before the latest successful bake. A failed later bake rolls back its partial writes and retains the preceding successful bake's Undo snapshot when the same project remains active. This is a one-step plugin undo, not yet a complete integration with Keyflaw's Actions History.

## Remaining Newton 4 parity work

The Samples Browser, scene snapshot management, a complete Actions History/undo stack, Separate Shapes workflow, keyframe animation of physics parameters, preferences/autosave behavior, New Composition and Motion Blur export options, exact Blob-joint behavior, deeper concave/compound collision parity and full Keyflaw compositor parity for all effects/masks/blend modes remain incomplete. The alpha-mask/vector collision path is silhouette-aware but uses sampled/convex pieces; it is not claimed to be bit-for-bit identical to MatterAE's geometry solver.

## Verification limits

The GitHub Actions workflow extracts the existing Newton source bundle, applies the incremental workspace/collision regression patch, compiles the native engine and Android host, runs native-engine and web-plugin smoke tests, rebuilds/signs the APK and packages a small incremental patch. CI success does not replace installing and testing on the Android 12 phone. Visual parity, project save/reopen, complex collisions, repeated multi-target baking and on-device undo still require physical-device confirmation.
