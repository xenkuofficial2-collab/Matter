# Keyflow — Newton clean restart handoff

Last updated: 2026-12-07

## Read this first

The user rejected the previous experimental Newton/Matter Motion plugin interface and implementation and explicitly requested a clean restart. The old plugin workspace, engine, generic web-plugin installer, floating More entry and stale patch/document payloads are being removed. Do not restore them or describe them as the Newton product.

## Exact product request

Build **Newton inside the existing Keyflow application**. The user will provide Newton files separately. Inspect those exact files first; do not invent a replacement architecture or continue the old experimental engine before reviewing them.

Newton must ultimately include its actual feature set, settings, controls, workflow, physics behavior, preview and export. Do not ship a toy demo or cosmetic Newton-branded simulation.

**Engine choice:** Box2D is permitted if Newton requires it. The user did not prohibit Box2D. Choose the engine based on the supplied Newton files and evidence; do not categorically exclude Box2D and do not add it without a reason. Do not claim to possess Motion Boutique's proprietary source unless it is supplied.

## New integration shell

- Remove the old floating **More** pill and the repurposed More-menu route.
- Add a native Plugins entry in the editor toolbar/chrome.
- The Plugins screen should contain Newton as the only built-in entry initially.
- Remove the old experimental Newton workspace, Matter Motion engine, Newton Lite sidecar, generic ZIP/web plugin installer and related UI.
- The new Newton landing page is only a clean placeholder until the user's source files arrive. It is not the finished Newton interface.
- The current editor-entry implementation is a native view attached to the editor content root. Verify its exact placement on device and refine it into the actual toolbar row if the recovered host permits safe insertion.

## Existing Puppet Tool

Keyflow already has a Puppet Tool. Do not build a new Puppet Tool or editor. A separate known bug remains: when a parent image/head is deformed by the existing Puppet Tool, linked children such as eyes and mouth remain frozen. Fix inheritance of the parent's actual animated mesh deformation, preserving child-local offsets and independent child animation. Test tweened motion and nested parent chains. Preserve the existing Group/Puppet work.

## Verification requirements

Report separately:
1. Source/static checks.
2. Java/Puppet regression tests.
3. GitHub Actions and APK build.
4. APK structure and signature verification.
5. Emulator installation/runtime.
6. Physical-device installation/runtime.

A green CI build does not prove the new toolbar entry is correctly placed or that Newton physics works.

## Delivery requirements

Every update must include a small incremental ZIP containing only changed/new files, a clear progress report, remaining work, exact installation/GitHub upload instructions, and verified vs. unverified test results. Do not send the whole application.

## Current branch

- Repository: https://github.com/xenkuofficial2-collab/Matter
- Clean restart branch: `work/newton-clean-restart`
- Default branch: `main`
- Do not merge into `main` until the user has reviewed the rebuilt integration and supplied Newton sources.
