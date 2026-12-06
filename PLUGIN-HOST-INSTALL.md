# Newton Lite — Keyflaw plugin host

This branch adds an offline Newton Lite web plugin alongside the existing native Matter Motion workspace.

## Install

1. Download and install the **Keyflaw Plugin Host** APK from the latest successful build.
2. Open the app and enter the editor.
3. Open **More → Plugins**.
4. Newton Lite is installed automatically from the APK and appears in the **Web Plugins** section. No separate ZIP import is required.
5. Open Newton Lite. Its Planck.js runtime is bundled locally; the plugin does not need internet access.

The separate Newton Lite ZIP remains available as a standalone backup/manual-install package.

## What is included

- Existing Matter Motion workspace and native bake/undo route.
- Newton Lite: dynamic/static/kinematic rectangle bodies, basic joints, gravity/time-scale/world bounds, and position/rotation keyframe baking.
- Offline WebView host with restricted local plugin origin and validated plugin packages.

## Important limits

Newton Lite phase 1 uses rectangle colliders and basic distance, spring, pivot, and weld joints. It is not a complete Newton 4 recreation. Native Newton-specific controls remain in the Matter Motion layer inspector.

A successful CI build proves compilation, packaging, signing, and automated smoke tests. It does not replace testing on your Android 12 device or verifying visual alignment and a real project bake.
