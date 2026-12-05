# MatterAE 2.1.2 compatibility map

This report records a feature/API inventory from the user-provided MatterAE 2.1.2 CEP package and readable host-script source retained in the user's Library. It intentionally does not copy the proprietary panel or host-script implementation into this public repository.

## Extension identity

| Field | Value |
|---|---|
| Format | Adobe CEP extension, distributed as ZXP |
| Bundle ID | `com.ablebaker.matterae` |
| Panel extension ID | `com.ablebaker.matterae.panel` |
| Version | `2.1.2` |
| Host target | After Effects, AEFT 17.0+ |
| CEP runtime | CSXS 9.0 |
| Panel entry | `panel/index.html` |
| Host script entry | `jsx/hostscript.jsxbin` |
| UI type | Dockable CEP panel |

The original package includes HTML/CSS/JavaScript, Matter.js, CEP's `CSInterface.js`, panel assets, compiled ExtendScript, and licensing/signature metadata.

## Host-script surface inventory

The readable host script contains 161 function declarations. They fall into these functional groups:

| Group | Representative operations | Adapter priority |
|---|---|---|
| Boot and diagnostics | host readiness, scripting-security status, filesystem self-test, diagnostics | P0 |
| License and preferences | read/save/clear MatterAE license, educational key validation, update-dismissed state, custom world presets | Preserve existing entitlement behavior |
| Composition/layer read | active composition metadata, selected/all layer physics data, layer lists, project compositions | P1 |
| Geometry extraction | shape paths, mask paths, Bezier flattening, stroke expansion, coordinate transforms | P1 |
| Physics animation data | animated layer values, shape tracks, sampled/kinematic data | P1 |
| Alpha support | alpha-adapter layers, begin/render/end alpha frame sequence, cleanup, traced-shape transforms | P2 |
| Main bake | apply simulation data to a new composition, preserve offsets/rotation and layer identity | P1 after preview |
| Constraints and studio | collision markers, constraints, joints, line/path generation, studio shape and particle layers | P2 |
| Shape/text conversion | parametric shape to Bezier, repeater expansion, split shape paths, convert text to shapes | P3 |
| Persistence | save/load/list MatterAE projects and custom presets | P2 |
| Project utilities | import from other compositions, label changes, layer lookup | P3 |

These are source-derived functional groups, not a claim that every function is required for the first Android release.

## CEP calls the panel expects

The original panel uses the CEP bridge model:
- Construct `CSInterface`.
- Call `evalScript(script, callback)` and receive callback results.
- Resolve the extension directory and user-data directory through `getSystemPath`.
- Check the `matterAE_diag` host readiness function.
- Load the JSX host script in the original After Effects host.
- Read/write/delete larger JSON payloads through `window.cep.fs`, then pass a scoped temporary path to host functions.
- Preserve asynchronous callback behavior and surface empty/error results rather than silently treating them as success.

Android has no native CEP runtime and no After Effects scripting host. A WebView can render HTML/JS, but that alone does not make CEP or ExtendScript available.

## Required Android host-adapter boundary

The generic plugin runtime should own:
- package parsing and identity,
- versioned plugin registry,
- isolated package storage,
- panel lifecycle,
- WebView origin/resource resolution,
- generic CEP compatibility shims,
- permission/capability enforcement,
- diagnostics and error reporting.

A MatterAE-specific adapter should own only the supported host operations, for example:
- query active Keyflaw project/composition metadata,
- enumerate selected and supported layers,
- convert supported layer transforms and vector paths into MatterAE's expected DTOs,
- run simulation preview without mutating the project,
- bake supported position/rotation tracks through Keyflaw's real project/keyframe APIs,
- group edits for undo and preserve project data.

Do not create a fake After Effects object model. Do not route arbitrary JSX strings to unrestricted code execution. Use an explicit allowlist of supported host functions and return a clear unsupported-capability error for everything else.

## Geometry and bake invariants to test

The host source includes Bezier path flattening, mask/shape extraction, stroke-width expansion, coordinate transforms, repeater handling, and shape/text conversion. It also contains layer offsets and rotation-aware bake behavior. A correct adapter must preserve:
- comp-space versus layer-space coordinates,
- shape and mask transforms,
- stroke-expanded collider bounds,
- layer origin/anchor offsets,
- initial rotation and rotated offset during bake,
- time/frame sampling and frame rate,
- preview isolation (no project/keyframe writes),
- undo grouping and save/reopen persistence.

The exact DTO should be captured from the original panel's JavaScript boundary before implementation; do not infer it from host function names alone.

## Suggested implementation sequence

1. Parse and validate the actual CEP manifest and import the user-owned package into an app-private sandbox.
2. Load the original `panel/index.html` with a stable virtual origin and verify every local CSS/JS/font/image request.
3. Implement the small CEP surface needed for panel startup: host environment, extension/user-data paths, callback-compatible `evalScript`, scoped file operations, and diagnostics.
4. Add the first real host operation: active project/composition metadata and layer enumeration.
5. Implement supported transform/shape DTOs and compare them with original-source fixtures.
6. Add a non-destructive physics preview.
7. Add bake only after the project's real keyframe and undo model is recovered and tested.
8. Expand alpha rendering, constraints, studio shapes, conversion tools, and other host operations as separate tested capabilities.

## Important boundaries

- The compiled `hostscript.jsxbin` is not a general-purpose Android runtime. It cannot be assumed executable outside After Effects.
- Keep proprietary MatterAE source and original package binaries out of this public repository unless redistribution is explicitly authorized. The app can support user-selected local import of a package the user is authorized to use.
- Preserve licensing and entitlement checks. Do not fabricate successful license responses or bypass paid/educational restrictions.
- The current Keyflaw recovery scaffold still lacks the reconstructed project/layer/keyframe model. Therefore a MatterAE host adapter cannot yet perform real composition reads or baking. The generic Plugin Center and local request capture are an early foundation, not completed MatterAE compatibility.
