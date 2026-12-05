# Plugin compatibility roadmap

This file keeps the current native KeyFlow work separate from the next plugin candidate.

## Active work: native KeyFlow-style keyframe distribution

Reference: merihynbst/KeyFlow on GitHub, an After Effects ScriptUI panel for non-linear keyframe timing and distribution.

Keyflaw is not an After Effects scripting host. It does not execute JSX, CEP panels, or After Effects plug-ins. The supported approach is to implement compatible editing behavior directly against Keyflaw's native project model:

- Native left/right power-curve distribution over the selected layer's scalar property tracks.
- Keyframe values and interpolation modes remain unchanged.
- A drag previews from one immutable starting snapshot, rather than repeatedly transforming already-transformed times.
- Releasing the slider creates one native undo entry.
- Integer-frame collisions are resolved monotonically so tracks keep unique, ordered keyframes.
- X/Y position, X/Y scale, rotation, and opacity can be captured as transform tracks in the reconstructed editor.

This is a native reimplementation of the useful KeyFlow workflow, not execution or a binary-compatible port of the After Effects panel. The default UI follows the original layout: centered KeyFlow title, L/R slider, and status text. Timeline rows are split by property, and markers address an individual property/frame pair. A null selection means all keys; explicit selections operate only on the chosen property keys. A drag previews from a frozen immutable snapshot, the slider is retained after release, and each completed gesture is a single undo entry.

Implemented native controls:
- Original power-curve mapping, plus Cubic, Sine, Smoothstep and Linear curve modes
- Range-edge, center and playhead anchors
- Standard anchored distribution, Ripple window redistribution and Cascade offsets
- Live normalized curve preview
- Reverse selected keyframe values with temporal Ease In/Out mirroring
- Built-in and custom presets with JSON settings persistence
- Transform-key capture/edit at the playhead, retaining existing key interpolation when updating an existing key
- Ordered frame quantization, locked-layer checks, finite key values, unique track names and composition frame-range validation

The original KeyFlow README labels multiple curves, anchors, curve preview, presets, reverse, ripple and cascade as future enhancements; those are native additions here rather than claims about the original MVP. The native editor currently exposes X/Y, Scale X/Y, Rotation and Opacity transform tracks. It is not yet equivalent to After Effects' recursive arbitrary-property keyframe access or AE's native keyframe-easing/graph editor.

## Deferred candidate: Newton 4.0 for Windows

The user supplied Newton 4 0 Win.zip on 2026-12-05. Its readme describes installation by copying the Newton folder into Adobe After Effects' Support Files/Plug-ins directory. The archive contains the Newton 4.0 documentation and a Newton.aex plug-in binary.

The bundled guide describes a 2D rigid-body simulator with body properties, gravity and solver settings, joints (distance, piston, pivot, weld, spring, wheel and blob), keyframe animation, preview, and export of the simulation as ordinary After Effects keyframes.

Status:
- Archive structure and user guide inspected.
- Plug-in binary was not executed, installed, decompiled, or copied into the Android app.
- No Newton code or binary has been integrated.
- Keep this as a later native-feature candidate; a Windows After Effects .aex is not an Android plug-in and cannot simply be loaded by Keyflaw.

Possible future approach:
1. Map the guide's features to the existing native editor/plugin model.
2. Prioritize body types, world/solver controls, joints, and transform-keyframe export.
3. Implement native equivalents and preserve project undo/save behavior.
4. Keep the original Newton binary out of the app unless redistribution and platform compatibility are explicitly established.


## Native transform-key editing

The editor evaluates X/Y position, X/Y scale, rotation and opacity tracks at the current playhead. Transform-panel edits insert or update a key at that frame when the property already has an animation track; properties without a track continue to update their base transform. Adding transform keys captures the evaluated pose at the playhead. The transform controls refresh after timeline scrubbing so the displayed values match the current frame.


## Deep audit corrections

- Native KeyFlow selection is property-addressed (`property + frame`), preventing a selected Position key from inadvertently selecting Opacity at the same time
- The original slider's applied amount stays visible after release; a drag continues to calculate against the same source snapshot until an unrelated edit or selection change closes that session
- Existing interpolation is retained when editing a key at the current playhead
- Keyframe values must be finite, layer property-track names unique, and project keys constrained to the active composition frame range
- Android CI now queues updates on the same branch rather than cancelling the previous active run


## Follow-up deep-audit pass

The Android KeyFlow panel now follows the upstream ScriptUI composition more closely: centered title, left/right slider row, and one centered status line. The options entry remains available as a small gear control so native-only extras do not crowd the original panel surface.

Native improvements in this pass:
- Exact HOLD boundary evaluation now switches to the next key's value on that key's exact frame.
- Non-finite transform values are rejected before they enter project state.
- KeyFlow can run on the selected layer or all unlocked layers; locked layers are always skipped in the multi-layer scope.
- The phone editor content is vertically scrollable so the lower timeline and transform controls remain reachable on short screens.
- Position, Scale X, Scale Y, Rotation, and Opacity remain separately editable; Scale X and Scale Y no longer overwrite one another.
- Property rows support editing the numeric value at the playhead, adding a key at the playhead, deleting explicitly selected keys, and creating/removing custom numeric property tracks.
- Tapping a timeline track seeks the playhead; tapping close to a marker also toggles that property key's selection.
- Layer up/down actions now match the reverse order used by the visible layer list.

The upstream repository's own MVP has one slider and status text; curves, anchors, live graph preview, presets, reverse, ripple and cascade remain native extensions, not upstream MVP controls. Full AE recursive property access, AE key-selection state, and JSX/CEP hosting are outside this Android project model.
