# Keyflow recovered-host architecture notes

Inspection target: recovered Keyflow 1.6.0 / versionCode 42. The original Android source project is incomplete; this directory contains recovered host files and reverse-engineering notes.

## Confirmed host integration

- Launcher activity: `com.ryn.keyflaw.MainActivity`.
- The main editor is a Jetpack Compose screen hosted in obfuscated DEX code.
- The native editor entry is injected at the main editor method after the host binds live editor references.
- The existing Puppet renderer and editor are native Keyflow features. Group mesh and parent-follow bridges must preserve that existing tool.
- Effect Suites is a separate existing subsystem and must not be confused with the new general Plugins entry.

## Clean Newton restart

The old experimental Newton/Matter Motion workspace, solver, generic ZIP plugin manager, web-plugin activity and floating More entry have been removed from the clean restart branch.

The new shell consists of:
- `PluginEntryBridge.java`: adds the editor Plugins entry.
- `PluginsActivity.java`: clean plugin list with Newton as the only initial entry and a placeholder landing page.
- `PuppetParentFollowBridge.java` and `PuppetGroupMeshBridge.java`: retained existing Puppet-related work, independent of the removed Newton prototype.

The editor entry currently attaches a native view to the editor content root. Its placement must be inspected on an actual device and refined into the existing toolbar row if safe insertion can be established. Do not claim this is already verified as a native Compose toolbar item.

## Newton source policy

The user will supply Newton files. Inspect those exact files before deciding how to integrate its engine or rebuild its interface. Box2D is permitted if Newton requires it; do not reject it categorically or add it without evidence. Do not claim proprietary Newton source access unless the user supplies it.

## Verification boundary

Compilation and APK structure checks do not prove correct toolbar placement, runtime UI, physics behavior, Puppet deformation, preview or export. Report CI, emulator and physical-device verification separately.
