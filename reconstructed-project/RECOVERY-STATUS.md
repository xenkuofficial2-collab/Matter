# Keyflaw 1.6.0 — recovery status

## Confirmed from the uploaded APK

- Application ID found in DEX strings: `com.ryn.keyflaw`
- Version string found in DEX strings: `1.6.0`
- Four DEX files are present (`classes.dex` through `classes4.dex`).
- The APK bundles depth-estimation and roto ML models, native libraries for
  both `arm64-v8a` and `armeabi-v7a`, sample images, and Android resources.
- Main application implementation appears to use Kotlin/AndroidX Compose;
  package/class symbols include `com.angkin.keyflow`.

## Not yet recovered

- Original Kotlin/Java source and project module structure
- Exact Gradle wrapper/plugin/dependency versions
- Original manifest in decoded XML form and all build-time generated files
- Original signing private key (cannot be recovered from an APK)

## Important

This directory is a compilable *placeholder scaffold*, not a recreation of the
original app. Building it will produce a placeholder app, not Keyflaw. The
extracted DEX and resources are retained in `../recovered-apk/` for further
analysis/decompilation. Do not publish a replacement release from this scaffold.
