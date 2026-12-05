# Keyflaw project storage and safe transfer

Evidence: JADX export of app-owned project/archive code, including `p000/nYCVSJ`, `p000/Vl1FG7`, and `p000/i9dFQmc`. The important project format was cross-checked in the decoded Java; decompilation of some unrelated obfuscated methods remains imperfect.

## Original app's private project index

The application reads and writes its project list at:

```text
<context.getFilesDir()>/projects.json
```

This is private app-internal storage. A second Android package ID receives a different sandbox and therefore a different `filesDir`. The new app cannot simply point at the original app's private `projects.json` or its media files. This is normal Android app isolation.

## Exported project archive

The export path creates a ZIP project package under the app cache's `packages/` directory. The observed archive entries include:

```text
manifest.json
project.json
fonts/                  # zero or more font files
thumbnail.jpg           # optional
media/                  # media files referenced by the project
```

The exporter serializes a project manifest and project JSON, packages referenced fonts, includes a thumbnail when available, and copies media into the archive. The project archive is distinct from the private `projects.json` index.

The importer stages a selected archive into an internal temporary file named `.import_<UUID>.kf`, reads `manifest.json` and `project.json`, and rejects project format values above 1. It also rejects archives with more than 4096 ZIP entries and checks available storage with a 256 MiB free-space reserve before extraction. The importer remaps selected model-rig asset names to generated UUIDs while extracting. These details are useful compatibility constraints, but they are not a complete formal specification of every archive entry.

## Safe way to move a project to the parallel installation

1. Keep the original Keyflaw installation untouched.
2. Use the original app's own project export/share function to create a `.kf` project archive.
3. In the parallel installation, use Android's Storage Access Framework to let the user select that exported archive.
4. Import into the new app's own private storage, preserving the original archive as a read-only source.
5. Verify the project list, media, fonts, thumbnail, layer references, and save/reopen behavior.
6. Only after validation should the user choose whether to keep or delete their exported transfer copy.

Do not attempt to read another app's private data directory, do not request broad storage permissions as a workaround, and do not move/delete original project files automatically.

## Recovery implementation requirements

- Restore the original project importer/exporter semantics from smali plus the Java export.
- Add SAF `ACTION_OPEN_DOCUMENT` for project archives and `ACTION_CREATE_DOCUMENT` for export.
- Copy selected content URIs into a bounded staging file before parsing.
- Validate ZIP entry count, names, normalized paths, declared and actual uncompressed sizes, compression ratios, and free disk headroom.
- Import transactionally: stage, validate, write, update project index last, and roll back temporary files on failure.
- Preserve font/media naming and UUID remapping behavior.
- Add a round-trip fixture test: export -> import into a clean app data directory -> open -> save -> close/reopen -> verify all referenced assets.

## Status

The format and storage boundary are identified, but a working SAF transfer flow has not yet been added to the reconstruction scaffold. The user should not install the current scaffold expecting it to open projects from the original app automatically.
