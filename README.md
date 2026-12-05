# Keyflaw 1.6.0 recovery workspace

This repository is being initialized from the surviving APK because the original source project was lost.

- `reconstructed-project/`: Android Gradle placeholder scaffold. It is **not** the recovered original application and does not recreate Keyflaw's functionality yet.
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

## Plugin support

The recovery shell includes a local Plugin Center and request form. Requests are saved locally and can be shared through Android's share sheet. MatterAE 2.1.2 is the first compatibility target. See [issue #8](https://github.com/xenkuofficial2-collab/Matter/issues/8) for the generic plugin runtime, CEP compatibility layer, and MatterAE adapter acceptance criteria. The original `.zxp` cannot execute directly on Android; actual host compatibility is still under development.

The latest successful decompilation/resource-decoding workflow is [run 47504547557](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47504547557). Its analysis artifact is retained for 30 days.
