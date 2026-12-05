# Keyflaw 1.6.0 recovery workspace

This repository is being initialized from the surviving APK because the original source project was lost.

- `reconstructed-project/`: parallel-install Android recovery build. It now contains an early native editor foundation, but it is **not** a functionally complete restoration of the original Keyflaw app.
- `recovered-apk/`: extracted APK contents (DEX bytecode, compiled resources, native libraries, and assets) for reverse engineering.
- `upload-to-github.bat`: Windows uploader for the recovery folders.

The original APK's application ID is `com.ryn.keyflaw`; version string found in the DEX is `1.6.0`.

A compiled APK cannot be converted perfectly back into the original Kotlin/Java source. The DEX files and resources are preserved so we can continue decompilation and rebuild the project incrementally. The original signing private key cannot be recovered from the APK.

## Recovery reports

- [Verified APK recovery findings](recovery/RECOVERY-FINDINGS.md)
- [JADX failure triage](recovery/JADX-ERROR-TRIAGE.md)
- [Dependency metadata inventory](recovery/DEPENDENCY-INVENTORY.md)
- [Native/JNI and ML model analysis](recovery/NATIVE-AND-MODEL-ANALYSIS.md)
- [Effect-suite package format and import lifecycle](recovery/SUITE-PACKAGE-FORMAT.md)
- [Cache and export architecture](recovery/CACHE-AND-EXPORT-ARCHITECTURE.md)
- [Parallel installation and project-data preservation](recovery/PARALLEL-INSTALL.md)

- [MatterAE CEP compatibility map](recovery/MATTERAE-API-MAP.md)
- [Project format and safe transfer](recovery/PROJECT-FORMAT-AND-TRANSFER.md)
- [Plugin compatibility roadmap: KeyFlow and deferred Newton](recovery/PLUGIN-COMPATIBILITY-ROADMAP.md)

## Plugin support

The recovery build includes a local Plugin Center and request form. Requests are saved locally and can be shared through Android's share sheet. MatterAE 2.1.2 is the first requested reference. We are taking the lower-risk route of building a native Keyflaw editor with similar useful motion-design workflows rather than trying to execute the Adobe CEP/ZXP or emulate After Effects. See [issue #8](https://github.com/xenkuofficial2-collab/Matter/issues/8) and [issue #10](https://github.com/xenkuofficial2-collab/Matter/issues/10).

The latest successful decompilation/resource-decoding workflow is [run 47504547557](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47504547557). Its analysis artifact is retained for 30 days.



KeyFlow-style native keyframe distribution is being developed on `feature/native-keyflow-support`. Timeline markers can be selected and distribution edits stay in the native project model with one undo step; the editor does not execute an After Effects ScriptUI/JSX panel. Newton 4.0 is recorded as a deferred candidate in the plugin compatibility roadmap; its supplied Windows `.aex` is not an Android-loadable plug-in.

## Native editor progress

The current editor milestone includes a composition preview, shape/text layers, selection, visibility, lock, rename, reorder, delete, text editing, X/Y/scale/rotation/opacity controls, timeline scrubbing, opacity keyframes, undo/redo, and local project save/load. Project data has a versioned JSON model, interpolation/easing, bounded history, and atomic file replacement. JVM model tests and Android build/package identity passed in [workflow run #13](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47507165378). No physical-device or emulator test has been performed yet. The editor is a foundation, not a finished MatterAE-equivalent or complete Keyflaw restoration.
