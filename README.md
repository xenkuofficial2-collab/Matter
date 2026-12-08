# Keyflow — Newton clean restart

Last progress update: 2026-12-08 — Group Puppet now retains defensive render-frame layer/transform snapshots so GC cannot clear collection references between preview and pin placement. Regression checks added; APK/device verification remains pending.

This branch preserves the recovered Keyflow application while correcting the existing Puppet parent-child deformation path. The previous experimental Newton/Matter Motion plugin implementation and the later floating placeholder Plugins UI have been removed.

## Current work order

1. Correct existing Keyflow Puppet physics/parent-child linking so linked children inherit the parent's evaluated Puppet mesh deformation.
2. Verify the Puppet behavior in the rebuilt APK and on an Android device.
3. Inspect the Newton source files supplied by the user.
4. Integrate Newton itself, including its actual engine, full feature set, settings, controls, preview, simulation and export.
5. Add Newton under a proper native Plugins section in the existing editor toolbar. Do not add a floating More/Plugins button or generic ZIP plugin installer.

## Engine decision

Box2D is allowed if Newton requires it or if engineering evidence supports it. Do not reject it categorically, and do not add it as a cosmetic substitute. Do not claim access to Motion Boutique's proprietary source unless the user supplies it.

## Existing Puppet Tool

Keyflow already has a Puppet Tool. Do not create a second Puppet editor. Linked children such as eyes, mouth and accessories must follow the parent's actual animated Puppet mesh deformation, preserving local offsets and independent child animation. Group Puppet functionality must remain intact.

## Delivery and verification

- Keep changes incremental and preserve the existing project.
- Supply small ZIP patches containing only changed/new files, not the full application.
- Report completed work, remaining work, exact GitHub/install steps, and verified vs. unverified tests.
- Separate source checks, automated tests, CI/APK verification, emulator testing and physical-device testing.
- A green CI build does not prove the UI or physics work on a device.

## Repository areas

- `keyflow-original/`: recovered host notes and native bridge sources.
- `reconstructed-project/`: reconstructed Android project workspace.
- `recovered-apk/`: recovered APK entries used by the build.
- `recovery/`: historical reverse-engineering evidence, not current product requirements.


## Latest Group Puppet correction

The recovered GL layer renderer now has a Group raster path that renders ordered child layers into the same off-screen Puppet target, including nested Groups with recursion protection. CI and real overlapping-layer behavior must pass before this is considered complete.


## Whole-layer Puppet Link (in progress)

A native layer picker and persistent source-to-target link store have been added inside the existing Puppet inspector. Linked targets are routed through the source's composite Puppet mesh and Sway render. CI and on-device behavior are pending; this is not yet considered complete.
