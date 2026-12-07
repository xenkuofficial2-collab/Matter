# Keyflow — Newton integration

This repository contains the existing Keyflow application and its recovery/build sources. The active product goal is to integrate a complete Newton-class 2D physics plugin into Keyflow itself.

## Canonical project requirements

- **Target: Newton feature and workflow parity.** Implement the complete Newton feature set, settings, controls, layer workflow, physics behavior, preview and export/bake behavior. A toy demo, renamed solver, reduced feature subset or superficial UI is not acceptable.
- **Do not use Box2D.** Do not substitute Box2D, Planck.js, Matter.js or another off-the-shelf physics engine and call it Newton. Build the required engine behavior as a first-party implementation. Do not claim access to Newton's proprietary source code.
- Keep Newton integrated in the existing Keyflow app. Do not create a separate replacement application or misleading “Newton Lite”, “Newton 4” or MatterAE product.
- Keyflow already has a Puppet Tool. **Do not build another Puppet Tool or Puppet editor.**
- Fix the existing parent/puppet deformation propagation bug: if a parent layer is deformed by Keyflow's Puppet Tool, parent-linked child layers (for example eyes or a mouth) must follow the parent's actual animated mesh deformation as well as its transforms. Preserve child offsets and the child's own animation. Merely copying position/rotation/scale is insufficient.
- Grouping must preserve and continue to use Keyflow's existing Puppet Tool; it is not a request for a new Puppet feature.

## Development and verification rules

- Inspect the current repository and existing Keyflow implementation before changing code.
- Do not mark a feature complete based only on compiling. Report build, automated test, APK inspection, emulator and physical-device verification separately.
- Never claim device installation or runtime behavior without actually testing it.
- Updates must be incremental: provide a ZIP containing only changed/new files, a progress report, remaining work, exact installation/GitHub upload steps, and explicit verified vs. unverified test results.

## Repository structure

- `keyflow-original/`: original/recovered Keyflow material.
- `reconstructed-project/`: active Android build and implementation workspace.
- `recovered-apk/`: recovered APK contents used for inspection and compatibility work.
- `recovery/`: historical reverse-engineering reports. Treat these as evidence about the recovered app, not as current product requirements when they conflict with the canonical requirements above.

## Important distinction

Newton is the product target, not a claim that Motion Boutique's proprietary Newton source code is present in this repository. The implementation must independently deliver Newton-level functionality without Box2D or another substitute engine.