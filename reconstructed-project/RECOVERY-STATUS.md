# Keyflaw 1.6.0 — recovery status

## Confirmed from the APK and decoded analysis

- App label: `Keyflaw`
- Application ID: `com.ryn.keyflaw`
- Version: `1.6.0`, versionCode `42`
- minSdk 26, targetSdk 36, compileSdk 36 (Android 16 / API 36)
- Four DEX files are preserved in `recovered-apk/`.
- Apktool 2.11.1 successfully decoded the manifest, resources, and all four DEX files to smali.
- JADX 1.5.7 emitted a substantial partial Java export but reported 387 individual decompilation errors (exit code 3); the full log and output are retained in the Actions artifact.
- The APK includes LiteRT/MediaPipe native libraries for arm64-v8a and armeabi-v7a, depth/roto TFLite models, sample assets, and Android resources.
- Inspected app-owned code covers effect-suite import/management, Firebase integration, export, playback/timeline, roto, layer styling, fonts, orientation, and UI helpers.

## Important limitations

- The Android project in `reconstructed-project/` is still a recovery scaffold, not the original source project or a functionally equivalent rebuild.
- The JADX Gradle export does not establish the original Gradle wrapper, Android Gradle Plugin, Kotlin plugin, or complete dependency versions.
- The original signing certificate is present in the APK, but its private key is not. A new signing key will not produce update-compatible releases for the original installation.
- No rebuilt APK has yet passed build, install, or runtime testing.

## Evidence and next steps

See [the detailed recovery findings](../recovery/RECOVERY-FINDINGS.md) and [the successful analysis workflow](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47503774803). The Actions artifact is named `keyflaw-1.6.0-recovery-analysis`.

Next: prioritize app-owned JADX failures, inspect corresponding smali, map obfuscated `p000` classes and UI entry points, then reconstruct and test the app incrementally. Keep the original extracted APK files unchanged.
