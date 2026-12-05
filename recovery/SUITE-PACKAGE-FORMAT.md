# Keyflaw effect-suite package format and import path

Evidence: JADX export from the successful [recovery run 47504547557](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47504547557), especially the app-owned classes under `com.ryn.keyflaw.effects.loader`. The generated Java for these named classes had no inline JADX error markers, but this remains a decompiled view; use matching smali when changing behavior.

## Package structure

The parser expects an installed suite directory containing:

```text
<suite-root>/
  suite.json
  effects/
    <effect-folder>/
      effect.json
      shader.glsl              # optional if one or more pass shaders are supplied
      <shader-pass-files>      # files referenced by effect.json "passes"
```

### suite.json fields

Required:
- `id`
- `name`

Optional:
- `author` (default: `Community Creator`)
- `version` (default: `1.0.0`)
- `description`
- `effects`: array of effect-folder names under `effects/`. If omitted, the parser scans subdirectories under `effects/`.

### effect.json fields

Required:
- `id`
- `name`

Optional:
- `category` (default: `Custom`)
- `usesNativeMotionBlur` (default false)
- `expandBounds` (default 0)
- `colors`: array with `r`, `g`, `b` keys and optional `label` (default `Color`)
- `parameters`: array of objects with required `key`; optional `label`, `default`, `min`, `max`, `step`, `type`, `options`, and `group`
- `passes`: array of shader file names or objects with `shader`, `scale` (default 1), `prevPass` (optional), and `floatTarget` (default false)

The parser loads a root `shader.glsl` if present. It also reads pass shader files named in the `passes` array and creates the corresponding multi-pass shader specs. An effect is accepted by the importer only if it has a non-empty root shader or at least one non-empty pass shader.

## Import lifecycle

1. `SuiteManager.handleIncomingIntent` checks the incoming URI with `isSuitePackageUri`; accepted incoming package suffixes are `.kfpack` and `.kfplug`, or a ZIP containing `suite.json` within the first 64 entries.
2. The incoming URI is copied to a temporary file.
3. `SuiteImporter.peekSuiteId` reads `suite.json` from the ZIP to obtain the suite ID.
4. The archive is extracted into a temporary `.staging_<sanitized-id>_<timestamp>` directory.
5. The importer rejects entry names containing `..` or starting with `/`, then parses the extracted directory.
6. A valid suite must contain at least one parsed effect under `effects/`; the effect must have a root shader or pass shader.
7. The staged directory is moved/copied into the installed suite directory under a sanitized suite ID.
8. `SuiteManager` replaces any in-memory suite with the same ID, unregisters the previous suite, then registers the imported suite and updates the UI status.

The manager also scans installed suites at startup and auto-discovers package files in common Download/Telegram/Documents locations. The auto-discovery scan checks `.kfpack` and `.kf` files and uses the embedded suite ID to avoid importing an already-installed suite. Do not assume every `.kf` file is an effect suite; the incoming-intent package classifier specifically checks `.kfpack` / `.kfplug` or ZIP contents.

## Important code observations / limitations

- `SuiteImporter.testCompileShader(String, StringBuilder)` currently returns `true` unconditionally in the decompiled source. The import path calls it, but this method does not perform a shader compile check in the recovered code view. Do not claim shader validation occurs here.
- The extraction code checks for `..` and leading `/` in ZIP entry names. No explicit total uncompressed-size, per-entry-size, or entry-count limit was observed in `extractAndValidate`; the URI classifier only scans at most 64 entries when checking for `suite.json`.
- The importer uses a staging directory and attempts a rename, then falls back to recursive copy. It deletes an existing target directory for the same sanitized ID before moving the new suite.
- The parser catches broad exceptions and returns null, so malformed package diagnostics can be generic.
- The exact external contract for legacy `.kf` files and `.kfplug` variants is not fully established by this suite parser alone.

## Recovery implications

- Preserve the JSON field names/defaults above when rebuilding suite import.
- Add tests for nested directory layout, missing files, invalid JSON, duplicate IDs, shader pass ordering, and archive path/size limits.
- Verify how the app stores suite folders and whether other code consumes `.kfplug` and legacy `.kf` formats before implementing those formats.
- Do not change the import/security behavior based only on JADX output; compare the corresponding smali first.
