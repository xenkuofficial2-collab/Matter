# Keyflow — clean Newton restart

This repository contains recovered Keyflow application material and the build workflow used to produce a parallel-install APK.

## Current direction

The previous experimental Newton/Matter Motion plugin implementation and its generated workspace have been removed from this restart branch. Do not restore or reuse that UI, engine, plugin installer, or its patch archive.

The new integration shell contains:
- A native Plugins entry in the Keyflow editor chrome.
- A clean Plugins screen with Newton as the only built-in entry.
- A minimal Newton landing screen awaiting the actual Newton source files from the user.

The Newton engine and full interface are intentionally not implemented in this shell. The user will supply the Newton files; inspect those exact files before choosing architecture or adapting their engine.

## Engine decision

The goal is Newton itself, with its real features, settings, controls, workflow, simulation, preview and export behavior. Box2D is allowed if Newton requires it or if engineering evidence shows it is the right dependency. Do not reject Box2D categorically, and do not add it merely as a cosmetic substitute. Do not claim access to Motion Boutique's proprietary source unless the user supplies it.

## Existing Keyflow Puppet Tool

Keyflow already has a Puppet Tool. Do not create a second Puppet editor. Its existing parent/child deformation bug remains a separate task: linked child layers such as eyes and mouth must follow the parent's actual animated Puppet mesh deformation while preserving local offsets and child animation.

## Delivery and verification

- Keep changes incremental and preserve the recovered Keyflow app.
- Supply small ZIP patches containing only changed/new files, not the full application.
- Report completed work, remaining work, exact GitHub/install steps, and verified vs. unverified tests.
- Separate source checks, automated tests, CI/APK verification, emulator testing and physical-device testing.
- Never claim that a successful build proves the UI or physics work on a device.

## Repository areas

- `keyflow-original/`: recovered host notes and native bridge sources.
- `reconstructed-project/`: reconstructed Android project workspace.
- `recovered-apk/`: recovered APK entries used by the build.
- `recovery/`: historical reverse-engineering evidence, not current product requirements.
