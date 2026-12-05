# Keyflaw dependency inventory from APK metadata

Evidence: Apktool/JADX artifact from [workflow run 47504547557](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47504547557), especially `analysis-output/apktool/unknown/*.properties`, decoded manifest, and JADX package tree. This separates exact embedded version strings from package-based inference.

## Exact version strings found in packaged metadata

The versions below are read directly from the named `.properties` files. Artifact/client labels are exact; verify Maven group/artifact coordinates before writing Gradle declarations.

| Artifact/client label | Version | Evidence file |
|---|---:|---|
| ai-delivery | 0.1.1-alpha01 | `ai-delivery.properties` |
| asset-delivery | 2.3.0 | `asset-delivery.properties` |
| billing | 9.1.0 | `billing.properties` |
| core-common | 2.0.4 | `core-common.properties` |
| firebase-encoders-proto | 16.0.0 | `firebase-encoders-proto.properties` |
| firebase-encoders | 17.0.0 | `firebase-encoders.properties` |
| firebase-measurement-connector | 20.0.1 | `firebase-measurement-connector.properties` |
| hsdp | 2.0.1 | `hsdp.properties` |
| play-services-ads-api | 25.5.0 | `play-services-ads-api.properties` |
| play-services-ads-identifier | 18.0.0 | `play-services-ads-identifier.properties` |
| play-services-ads | 25.5.0 | `play-services-ads.properties` |
| play-services-appset | 16.0.1 | `play-services-appset.properties` |
| play-services-base | 18.5.0 | `play-services-base.properties` |
| play-services-basement | 18.9.0 | `play-services-basement.properties` |
| play-services-location | 19.0.0 | `play-services-location.properties` |
| play-services-measurement-base | 20.1.2 | `play-services-measurement-base.properties` |
| play-services-measurement-sdk-api | 20.1.2 | `play-services-measurement-sdk-api.properties` |
| play-services-places-placereport | 17.0.0 | `play-services-places-placereport.properties` |
| play-services-tasks | 18.4.0 | `play-services-tasks.properties` |
| user-messaging-platform | 4.0.0 | `user-messaging-platform.properties` |

These are embedded metadata strings, not a complete dependency graph. They do not prove every direct Gradle dependency or transitive dependency.

## Package families present in the DEX export

- AndroidX Compose (109 generated Java files), WorkManager, AppCompat, Core, Lifecycle, Room, Startup, DataStore, ProfileInstaller, WebKit, and related AndroidX packages.
- Google MediaPipe (213 generated Java files), Google AI Edge LiteRT (19), Google Play Services/Ads (66 under `com/google/android`), Firebase (17), protobuf, and Play Billing.
- TensorFlow Lite Java wrappers.
- Mozilla Rhino JavaScript engine (410 generated Java files).
- App-owned code under `com.ryn.keyflaw`, plus a separate native identity helper under `com.angkin.keyflow.nativeverify`.

These are generated Java source counts, not dependency artifact counts.

## Manifest/runtime evidence

The original manifest includes Google Mobile Ads initialization and components, Play Billing proxy activities and version metadata 9.1.0, Firebase component discovery/initialization, AndroidX Startup, WorkManager, Room invalidation, and Google data transport components.

The APK bundles MediaPipe Tasks JNI, LiteRT, TensorFlow Lite Java classes, and ML models. Those are runtime evidence but do not provide the full Gradle coordinates.

## Generated Gradle export — candidate only

JADX `--export-gradle` produced:
- Root build file with Android Gradle Plugin classpath `com.android.tools.build:gradle:8.10.1`.
- App module with `com.android.application`, compileSdk 36, minSdk 26, targetSdk 36, versionCode 42, versionName 1.6.0, Java source/target 1.8, and `buildConfig = false`.
- Empty/TODO dependency block and no Gradle wrapper files.

Treat AGP 8.10.1 as a JADX-generated candidate, not proof of the original project's exact plugin version. The export cannot build the app by itself.

## Next build reconstruction steps

1. Verify Maven coordinates for the 20 versioned metadata entries.
2. Identify versions for Firebase products, Compose runtime/UI/compiler, Kotlin/coroutines, MediaPipe, LiteRT, Rhino, and native packaging.
3. Separate direct dependencies from transitive runtime libraries.
4. Reconstruct root/plugin/module configuration without inventing missing versions.
5. Run a clean CI compile and resolve missing symbols/resources without removing major app features.

No Gradle build from the recovered project has succeeded yet.
