# Newton — Keyflow integration

Newton is the requested physics plugin integrated into the existing Keyflow application. It is not a separate app, a “Newton Lite” plugin, MatterAE/Matter Motion, or a renamed physics demo.

## Non-negotiable engine requirement

**Box2D must not be used.** Do not route scenes through Box2D, Planck.js, Matter.js or another off-the-shelf substitute engine. The implementation target is a first-party engine delivering Newton's complete feature set and behavior. Do not claim to possess Newton's proprietary source code.

## Feature and quality requirement

The finished integration must provide Newton's full feature set, settings, controls and workflow—not just a basic rigid-body preview. UI controls must be connected to real behavior, and preview and export/bake must agree. Every feature must be tested before being described as working.

## Existing Keyflow Puppet Tool

Keyflow already has a Puppet Tool. Do not add another Puppet Tool/editor. Fix the existing parent-link behavior so child layers (such as eyes or a mouth) follow the parent's actual animated Puppet mesh deformation, not just ordinary transforms. Preserve child local offsets and independent animation.

## Status honesty

This document is a requirements statement, not proof that Newton parity is complete. Check the current branch, build and runtime tests before describing what is implemented.