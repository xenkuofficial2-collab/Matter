# Keyflow recovered-host architecture notes

Inspection target: recovered Keyflow 1.6.0 / versionCode 42. The original Android source project is incomplete; this directory contains recovered host files and reverse-engineering notes.

## Confirmed host integration

- Launcher activity: `com.ryn.keyflaw.MainActivity`.
- The main editor is a Jetpack Compose screen hosted in obfuscated DEX code.
- The existing Puppet renderer and editor are native Keyflow features.
- The existing parent-follow bridge is hooked into the per-frame renderer transform builder, where Keyflow supplies the layer list and composition transform map.
- Effect Suites is a separate existing subsystem and must not be confused with the future general Plugins section.

## Existing Puppet linking correction

The parent-child relationship is stored in the layer's `VcEHm` parent-ID field. The bridge evaluates the parent's actual Puppet mesh at the current composition time and samples the mesh deformation at the child's attachment point.

The critical coordinate conversion is:
1. Child and parent transforms are composition-space transforms.
2. Convert the child pivot into the parent's local source-mesh coordinates by subtracting the parent world position and undoing parent rotation and non-uniform scale.
3. Add the parent's source-space anchor to locate the attachment point in the parent mesh.
4. Transform sampled mesh displacement back into composition space.
5. Conjugate the sampled deformation Jacobian through the parent transform before applying child rotation and scale.

The regression suite covers rotated/scaled parent transforms and world-space deformation conversion. CI source tests have passed; APK/device verification is pending.

## Clean Newton restart

The old experimental Newton/Matter Motion workspace, solver, Newton Lite sidecar, generic ZIP plugin manager, web-plugin activity, placeholder Newton screen and floating More/Plugins button have been removed from this restart branch.

The user will supply Newton source files. Inspect those exact files before deciding how to integrate its engine or rebuild its interface. Box2D is permitted if Newton requires it; do not reject it categorically or add it without evidence.

Newton must be exposed through a proper Plugins section in Keyflow's existing editor toolbar. Do not use a floating overlay or repurposed More menu. The toolbar insertion is not yet implemented.

## Verification boundary

Compilation and APK structure checks do not prove correct toolbar placement, runtime UI, physics behavior, Puppet deformation, preview or export. Report CI, emulator and physical-device verification separately.
