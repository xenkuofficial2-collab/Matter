# Keyflow source workspace

This directory contains the recovered Keyflow Android host/plugin integration used to build the Newton plugin.

## Scope

- `android/PluginsActivity.java` — Newton workspace UI and Keyflow plugin entry points.
- `android/MatterMotionEngine.java` — legacy-named physics implementation currently being replaced by the independent Newton runtime.
- `android/MatterMotionBridge.java` — Keyflow layer/renderer integration bridge.
- `android/PuppetParentFollowBridge.java` and `PuppetGroupMeshBridge.java` — Keyflow Puppet integration and regression coverage.
- `android/PluginRegistry.java`, `HostApi.java`, and `PluginWebActivity.java` — host plugin integration.

MatterAE extension sources and its host script are intentionally excluded. This workspace is retained only because it contains the recovered Keyflow host code required to build and integrate Newton.
