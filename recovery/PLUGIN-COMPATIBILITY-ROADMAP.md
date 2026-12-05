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

This is a native feature inspired by KeyFlow's documented workflow, not execution or a binary-compatible port of the After Effects panel. Timeline markers can be tapped to select key times; when no explicit selection is active, all keys on the selected unlocked layer are targeted. Unselected keys remain fixed anchors during distribution. Selection is currently time-based across the selected layer's supported scalar property tracks, not individual property-specific key handles.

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
