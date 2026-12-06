# Native Newton workspace — Keyflaw Plugin Host

This parallel-install app contains the expanded **native Newton workspace** and the original Keyflaw editor. The old four-tab Planck.js Newton Lite page remains as an experimental, separate web plugin; it is not the main Newton workspace.

## Install

1. Install **Keyflaw Plugin Host** from the latest successful build.
2. Open the app and enter the Keyflaw editor.
3. Open **More → Plugins**.
4. Choose **Open Newton**. The workspace opens inside the existing editor connection.

The app uses package ID `com.ryn.keyflaw.pluginhost`, so it installs beside the original Keyflaw package. If a previous Plugin Host test build is installed, Android may require that older Plugin Host build to be uninstalled first because each CI build uses a new signing key. Do not uninstall the original Keyflaw app or a separate Claude test app.

## Native workspace

The native screen has five docked work areas: **Bodies**, **Motion**, **Joints**, **Global**, and **Export**, with a central composition viewport.

Implemented native controls include Newton body roles (dynamic, static, kinematic, dormant, AEmatic, dead and triggermatic), body gravity and damping, fixed rotation, collision groups and masks, sensors, contact export, forces, magnetism, water-like buoyancy, grenade behavior, teleportable bodies and portals. Joint tools include distance, spring, rope, pin, pivot, piston, wheel, weld and blob-style constraints, with motor and supported linear/angular limits. Global controls include gravity and solver parameters. The viewport supports the simulation/edit workflow and timeline baking.

**Bake / replace motion** now permits a second bake without manually undoing the first. A new successful bake replaces position/rotation keys within its time range for its target layers. The one-step Undo restores the project state immediately before the latest successful bake.

## InputStream fix

The web-plugin ZIP installer no longer closes the caller-owned Android document stream internally. The activity owns and closes the stream once. Newton settings import reads the complete stream before UTF-8 decoding, with a 2 MB size limit and a clearer error message if Android cannot open the selected document.

## Remaining Newton 4 gaps

This is an expanded native implementation, not yet a verified full Newton 4 clone. The following documented areas remain incomplete or approximated: the Samples Browser; complete Actions History/undo stack; scene snapshot management; Separate Shapes workflow; keyframe animation of physics parameters; New Composition and Motion Blur export options; and exact Blob joint behavior (the current implementation is an approximation).

CI verified compilation, the native engine regression test, plugin JavaScript smoke test, APK packaging, launcher metadata and APK signature. Android 12 runtime behavior, visual parity, complex project playback and real bake/undo on your device still need device verification.
