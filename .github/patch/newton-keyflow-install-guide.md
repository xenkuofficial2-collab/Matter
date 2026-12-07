# Newton for Keyflow — requirements and verification

This guide describes the requested product target. It is not proof that a current APK has full Newton parity.

## Product target

Integrate Newton into the existing Keyflow app. Deliver Newton's complete feature set, settings, controls, workflow, physics behavior, preview and export/bake behavior. Do not create a separate app, toy demo, renamed physics sample, or reduced Lite edition.

## Engine constraint

Choose the engine based on measured Newton feature coverage and correctness. The existing independent Java solver is the preferred live route while its regression suite passes and it meets requirements. Box2D is permitted if evidence shows it is necessary for missing Newton behavior or stability; do not add it without a demonstrated need. Do not claim Motion Boutique's proprietary Newton source or binary is present.

## Existing Puppet Tool

Keyflow already has a Puppet Tool. Do not add another Puppet Tool or Puppet editor.

Fix the existing parent-link bug: when a parent image/head is animated or deformed with Keyflow's Puppet Tool, linked child layers such as eyes or mouth must follow the parent's actual time-varying mesh deformation. Preserve the child's local offset and independent animation. Copying only position, rotation and scale does not satisfy this requirement.

## Acceptance criteria

- Complete Newton feature/settings inventory, with each item mapped to implementation and a test.
- Accurate Keyflow source geometry and collision shapes; no silent inaccurate bounding-box substitutions.
- All body, hitbox, world, joint, force, sensor, trigger, animator and timeline controls affect real behavior.
- Preview and export/bake use consistent simulation state and timing.
- Baked animation remains editable in native Keyflow projects.
- Existing Puppet parenting propagates actual mesh deformation to linked descendants.
- Settings, presets, history and undo behave correctly and persist as intended.

## Verification discipline

Report source inspection, automated tests, CI/build, APK inspection, emulator runtime and physical-device runtime separately. A successful build is not proof of physics correctness, full parity, correct parenting, or working export. Re-check the current branch and artifact before giving any status report.