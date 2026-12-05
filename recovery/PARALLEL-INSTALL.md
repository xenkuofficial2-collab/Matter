# Parallel installation and project-data preservation

## New build identity

The reconstructed app is configured with:

- Application ID: `com.ryn.keyflaw.matterae`
- Android namespace: `com.ryn.keyflaw` (intentionally unchanged so recovered source package names remain stable)
- Launcher label: `Keyflaw (Matter AE)`
- Version: `1.6.0`, versionCode `42`

Android identifies installed applications and their private app data by application ID. The new ID is distinct from the original `com.ryn.keyflaw`, so Android can keep both installations side by side. The new installation gets a separate private data directory and does not overwrite the original app's project database, preferences, or cache.

## Important data boundary

The new installation will **not automatically see** files held only inside the original app's private internal storage. Android isolates those directories. To use old projects in the new app, the app needs an explicit export/import path (for example, the Storage Access Framework) or the original app must export/copy the projects to a shared user-selected folder.

This change does not migrate, delete, rename, or modify any original project files.

## Package identity follow-up risks

Changing the application ID is only one part of a parallel-install build. The original APK also contains:
- Firebase configuration registered for `com.ryn.keyflaw`.
- Provider authorities derived from the original ID, including FileProvider, Firebase init, Mobile Ads init, and AndroidX Startup.
- A native signer-identity helper and telemetry that compare the installed signing certificate with the original embedded certificate.

The current scaffold manifest has only a launcher activity, so it has no conflicting provider authorities yet. When the full manifest/components are restored, every app-specific authority and signature permission must be made unique for `com.ryn.keyflaw.matterae`. Firebase registration and native signer telemetry must be checked rather than assumed to work unchanged. Do not remove integrity checks merely to hide a mismatch.

A newly signed APK will not be update-compatible with the original installation because the original private signing key is unavailable. That is separate from side-by-side installation: Android allows the distinct application ID to install alongside the original even with a different signing key.

## Verification status

- Source configuration uses application ID `com.ryn.keyflaw.matterae`.
- Namespace retained as the original package for class compatibility.
- Launcher label changed to distinguish the second installation.
- [Android build workflow run 47506417306](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47506417306) passed all steps: SDK setup, Gradle assemble, package identity verification, and APK artifact upload.
- The built APK's `aapt dump badging` output confirms `com.ryn.keyflaw.matterae`, versionCode 42, versionName 1.6.0, compile SDK 36.
- Debug APK artifact ID: 15926289883; expires December 19, 2026.
- The build is a recovery-shell APK with the new Plugin Center/request screen, **not a restored Keyflaw editor**. Device-level side-by-side installation and real editor/project runtime tests are still pending.
