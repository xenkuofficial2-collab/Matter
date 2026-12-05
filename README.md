# Keyflaw 1.6.0 recovery workspace

This repository is being initialized from the surviving APK because the original source project was lost.

- `reconstructed-project/`: Android Gradle placeholder scaffold. It is **not** the recovered original application and does not recreate Keyflaw's functionality yet.
- `recovered-apk/`: extracted APK contents (DEX bytecode, compiled resources, native libraries, and assets) for reverse engineering.
- `upload-to-github.bat`: Windows uploader for the recovery folders.

The original APK's application ID is `com.ryn.keyflaw`; version string found in the DEX is `1.6.0`.

A compiled APK cannot be converted perfectly back into the original Kotlin/Java source. The DEX files and resources are preserved so we can continue decompilation and rebuild the project incrementally. The original signing private key cannot be recovered from the APK.
