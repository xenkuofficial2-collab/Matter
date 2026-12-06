# MatterAE + Newton — Keyflaw Plugin Host

This parallel-install app keeps the original MatterAE / Matter Motion workflow and adds the expanded Newton physics controls in the same native engine workspace. The Plugins hub labels the shared native entry **MatterAE + Newton**. The optional Planck.js web plugin remains separate under Experimental Web Plugins.

## Install

1. Install **Keyflaw Plugin Host** from the latest successful build.
2. Open the app and enter the Keyflaw editor.
3. Open **More → Plugins**.
4. Choose **Open MatterAE / Newton** to open the native physics workspace.

The parallel app uses package ID `com.ryn.keyflaw.pluginhost`. If an earlier Plugin Host test build is installed, Android may require that older Plugin Host package to be uninstalled first because each CI build uses a new signing key. Do not uninstall the original Keyflaw app or a separate Claude test APK.

## Native workspace

The native screen has five tabbed work areas—**Bodies**, **Motion**, **Joints**, **Global**, and **Export**—with a central composition viewport. This is a mobile adaptation of Newton's workspace, not a pixel-identical recreation of the desktop dock layout.

Implemented controls include Newton body roles (dynamic, static, kinematic, dormant, AEmatic, dead and triggermatic), density/friction/restitution, gravity and damping, fixed rotation, collision groups and masks, sensors, contact export, silhouette/convex colliders, forces, magnetism, water-like buoyancy, grenade behavior, teleportable bodies and portals. Joint tools include distance, spring, rope, pin, pivot, piston, wheel, weld and blob-style constraints, with motor and supported linear/angular limits. Global controls include gravity and solver parameters. Export bakes position and rotation keys to selected project layers.

**Bake / replace motion** allows a second bake without manual Undo. A successful bake replaces keys in its time range for its target layers. The one-step Undo restores the state immediately before the latest successful bake.

## InputStream fix

The web-plugin ZIP installer no longer closes the caller-owned Android document stream internally. The activity owns and closes the stream once. Newton settings import reads the complete stream before UTF-8 decoding, with a 2 MB size limit and a clearer error message if Android cannot open the selected document.

## Remaining Newton 4 gaps

This is an expanded native implementation, not yet full Newton 4 parity. The Samples Browser, scene snapshot management, a complete Actions History/undo stack, the Separate Shapes workflow, keyframe animation of physics parameters, preferences/autosave behavior, and New Composition/Motion Blur export options remain incomplete. Blob constraints are an approximation rather than Newton's exact Blob joint.

CI verified source extraction, JavaScript plugin smoke test, native engine regression test, Android Java compilation, APK packaging, launcher metadata and APK signature. Android 12 runtime behavior, visual parity, complex project playback and real bake/undo on your device still need device verification.
