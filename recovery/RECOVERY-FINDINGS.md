# Keyflaw 1.6.0 — APK recovery findings

**Latest successful evidence source:** GitHub Actions run [47504547557](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47504547557), artifact `keyflaw-1.6.0-recovery-analysis` (artifact ID `15926133418`). It contains JADX output, Apktool output, logs, the decoded manifest, and a reconstructed analysis ZIP. It expires on 2027-01-04 unless downloaded or regenerated.

## Verified package/build identity

| Field | Value | Evidence |
|---|---|---|
| App label | Keyflaw | decoded `res/values/strings.xml` |
| Application ID / manifest package | `com.ryn.keyflaw` | decoded `AndroidManifest.xml`, DEX |
| Version name | `1.6.0` | Apktool metadata and app code |
| Version code | `42` | Apktool metadata and app startup code |
| min SDK | `26` | Apktool metadata |
| target SDK | `36` | Apktool metadata |
| compile SDK | `36` (Android 16 / API 36) | decoded manifest metadata and generated Gradle export |

The scaffold was previously wrong on compile SDK (35), target SDK (35), and version code (1). Its one-activity manifest was a placeholder, not the original manifest. The Gradle export does **not** establish the original Android Gradle Plugin, Kotlin plugin, wrapper, or dependency versions; its generated dependency block is incomplete and must not be treated as authoritative.

## Parallel-install identity change

The recovery scaffold now targets application ID `com.ryn.keyflaw.matterae` while retaining namespace `com.ryn.keyflaw` so recovered class and resource package references remain stable. Its launcher label is `Keyflaw (Matter AE)`. This allows Android to install the rebuilt package beside the original `com.ryn.keyflaw` without replacing the original app or its private data. The new installation will not automatically read the original app's private internal project directory; a user-driven SAF export/import path is needed for project transfer. See [PARALLEL-INSTALL.md](PARALLEL-INSTALL.md). A clean parallel-package debug APK now builds successfully in GitHub Actions (run [47507165378](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47507165378)); actual side-by-side device installation remains untested. The full restored manifest must also use unique provider authorities, and Firebase/native signer telemetry needs separate validation.

## Manifest and Android integration

The decoded original manifest declares these app permissions (plus AndroidX/Google-generated declarations):

- `WRITE_EXTERNAL_STORAGE`, `READ_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`
- `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`
- `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`
- Google advertising ID / ad-services permissions and Play Billing permission
- A signature-protected dynamic-receiver permission under `com.ryn.keyflaw`

The launcher is `com.ryn.keyflaw.MainActivity`, exported, portrait, and `singleTask`. It accepts incoming content/file intents for Keyflaw formats including `.kf`, `.kfpreset`, `.kfpack`, and `.kfplug` (plus generic content/octet-stream handlers). A non-exported AndroidX FileProvider uses authority `com.ryn.keyflaw.fileprovider`.

The manifest also declares Google Mobile Ads components, Play Billing proxy activities (billing client metadata version 9.1.0), Firebase initialization/component discovery, AndroidX Startup, WorkManager services/receivers, Room invalidation service, Google data transport, and ProfileInstaller. These are packaged dependencies/components, not evidence that every feature is actively used.

The manifest requests optional NPU/native-library support, including OpenCL and vendor neural-processing libraries. The optional declarations do not mean those vendor libraries are bundled.

## Packaged native code and assets

Apktool successfully decoded the APK and copied the original assets and native libraries. The APK contains seven native libraries for each of `arm64-v8a` and `armeabi-v7a`, including LiteRT, MediaPipe Tasks JNI, and `libkeyflow_identity.so`.

Notable model assets:
- `assets/depth/depth_fast.tflite`
- `assets/depth/depth_model.tflite`
- `assets/roto/magic_touch.tflite`

It also includes MiDaS-related license/notice files, sample images, and baseline profile files. The two depth models and roto model are preserved in the analysis artifact and original extracted APK entries. See [NATIVE-AND-MODEL-ANALYSIS.md](NATIVE-AND-MODEL-ANALYSIS.md) for code paths, JNI exports, ELF metadata, model hashes, and remaining unknowns.

See [JADX error triage](JADX-ERROR-TRIAGE.md) for the 181 affected Java files (174 obfuscated app classes, 7 third-party classes), the 233 inline error markers, category breakdown, and prioritized smali recovery list.

## Code recovery and architecture map

The workflow reconstructed an analysis ZIP from the tracked APK entries and verified it with `unzip -t`. JADX 1.5.7 processed approximately 7,162 DEX classes and emitted a substantial partial Java project, but exited with code 3 after reporting **387 individual decompilation errors**. Its output includes 11,001 Java source files in total; 62 are in the app-owned `com.ryn.keyflaw` namespace. The rest are primarily Android/framework and third-party classes. A large `p000` namespace is obfuscated app code, so the 62 named classes are not the whole application.

Apktool 2.11.1 independently decoded all four DEX files to smali; the output contains 12,845 smali files across `smali` and `smali_classes2` through `smali_classes4`. This is a usable fallback for classes JADX could not reconstruct. Neither output is original source code.

App-owned class names and inspected code establish these functional areas:
- Entry/startup and app lifecycle: `MainActivity`, `KeyflowMainBase`
- Effect/plugin suite import, discovery, parsing, registration, management, and deletion: `effects/loader/*`
- Firebase authentication/profile, Firestore, remote config, gating, analytics, and crash reporting: `firebase/*`
- Export/cache/codec/audio preparation: `export/*`
- Playback timeline, frame stepping, scrubbing, motion blur, and pre-render cache: `playback/*`
- Roto controls and helpers: `roto/*`
- Layer styling, fonts, orientation, clipboard/presets, and UI helpers

A separate native identity helper lives in `com.angkin.keyflow.nativeverify`, distinct from the manifest package. Inspected `MainActivity.onCreate` initializes orientation, the Keyflaw gate, suite manager, incoming suite import, build metadata, and crash logging. `SuiteManager` scans installed suites and handles imported `.kfpack` / `.kfplug` archives. This is evidence of a creative-editing/effects application architecture; it is not yet a complete reconstruction of all screens or business logic.

## Signing evidence

The decoded APK contains the original `META-INF/KEYFLAW.RSA` certificate container and signature metadata. A public signing certificate can be extracted and fingerprinted, but the APK does not contain the private signing key. Therefore the original private key cannot be recovered from this artifact. A newly signed rebuild will not be update-compatible with the installed original unless the original signing key is obtained elsewhere.

## Tool results

- JADX: version 1.5.7; exit code 3; 387 decompilation errors retained in `analysis-output/jadx.log`.
- Apktool: version 2.11.1; decode succeeded; decoded manifest exists.
- Reconstructed analysis input: ZIP integrity test passed.
- Artifact upload: succeeded; 310,702,550 bytes; SHA-256 `b41acfce1096bcdc68dd70fb6d48e454554ad1528e2468ca5f6d9ceea7345674`.
- Workflow run: [47504547557](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47504547557) completed successfully. The workflow's source-output check no longer emits the earlier broken-pipe warning.
- A successful workflow means the pipeline and artifact upload completed; it does **not** mean JADX had zero errors or that the app has been rebuilt/tested.

See [DEPENDENCY-INVENTORY.md](DEPENDENCY-INVENTORY.md) and [SUITE-PACKAGE-FORMAT.md](SUITE-PACKAGE-FORMAT.md) for dependency version evidence and the effect-suite archive schema/import lifecycle for 20 exact version strings recovered from packaged metadata and the candidate-only JADX Gradle configuration.

See [CACHE-AND-EXPORT-ARCHITECTURE.md](CACHE-AND-EXPORT-ARCHITECTURE.md) for export/prerender cache limits, codec paths, and a bytecode-confirmed startup cache-purge no-op that needs a policy decision.

## Next recovery work

1. Triage the 387 JADX failures against Apktool smali and prioritize app-owned classes and classes referenced by `MainActivity`.
2. Map the obfuscated `p000` classes back to call sites, Compose/UI entry points, storage, export, and plugin lifecycle.
3. Recover the exact Gradle dependency graph and native JNI boundaries.
4. Replace the placeholder app implementation incrementally, preserving original assets and package identity.
5. Establish a reproducible Gradle build from verified dependencies; then build, install, and test on a device/emulator.
6. Keep the original APK and its extracted DEX/resources unchanged throughout.

The recovery scaffold now has a successful CI debug build and a first native editor foundation. This is not a rebuild of the original app: original feature parity, SAF `.kf` transfer, and physical-device/emulator runtime tests remain outstanding.
