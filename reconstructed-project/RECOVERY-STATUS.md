# Historical Keyflaw 1.6.0 recovery findings

**ARCHIVAL NOTE:** This file records the original APK recovery investigation. It is not the current project status or product specification. Do not use its old “next steps” as instructions for current development.

The active product target is Newton integrated into the existing Keyflow app. See the root `PROJECT-HANDOFF.md` for current requirements:
- Full Newton feature/settings/workflow parity.
- No Box2D or substitute third-party physics engine.
- Keyflow already has a Puppet Tool; do not create another.
- Fix parent-linked child layers so they follow the parent's actual animated Puppet mesh deformation while retaining local offsets and child animation.
- Incremental patches and honest verified/unverified reporting.

## Historical APK recovery facts

- Original app label: Keyflaw.
- Original application ID: `com.ryn.keyflaw`.
- Original version: `1.6.0`, versionCode `42`.
- Original APK included four DEX files and compiled Android resources, assets and native libraries.
- Apktool decoded the manifest, resources and DEX files to smali.
- JADX produced a partial Java export with numerous decompilation errors.
- The original APK signing certificate is present, but its private key is not recoverable.
- The recovered Android project is not a perfect reconstruction of the original source project.

See the linked files under `recovery/` for detailed historical reverse-engineering evidence. Those reports should not override the current Newton requirements.