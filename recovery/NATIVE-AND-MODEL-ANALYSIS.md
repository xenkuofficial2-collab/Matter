# Keyflaw native/JNI and ML model findings

Evidence is from the successful Apktool/JADX artifact produced by [workflow run 47503774803](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47503774803), plus local ELF inspection of the exact decoded native libraries. This is a preliminary trace, not a full native reverse-engineering report.

## Model-to-code mapping

| Asset | Size | Verified code path | What the code proves |
|---|---:|---|---|
| `assets/depth/depth_fast.tflite` | 33,507,904 bytes | `p000.g1vWm` enum → `p000.EE7SpvzkG` → `p000.vCrlD9LT` | Mode named REALTIME; model input dimensions 256×256; LiteRT `CompiledModel`; GPU attempt and CPU construction path |
| `assets/depth/depth_model.tflite` | 27,733,680 bytes | same | Mode named DETAILED; model input dimensions 518×518; LiteRT `CompiledModel`; GPU precision FP32 option is enabled for this mode |
| `assets/roto/magic_touch.tflite` | 6,227,884 bytes | `p000.pJrjL` | Loaded from assets into MediaPipe `InteractiveSegmenter`; confidence masks enabled, category mask disabled; returned mask values are converted/resampled to requested output dimensions |

### Depth pipeline details

- `g1vWm` declares REALTIME as `depth/depth_fast.tflite` at 256×256 and DETAILED as `depth/depth_model.tflite` at 518×518.
- `EE7SpvzkG` constructs LiteRT `CompiledModel` with a GPU accelerator first. If that path fails or fails its output sanity check, a CPU model is created with a bounded worker count derived from available processors.
- `vCrlD9LT` creates model input/output tensor buffers, scales/resizes source bitmaps, normalizes RGB channels using ImageNet-style means (0.485, 0.456, 0.406) and standard deviations (0.229, 0.224, 0.225), writes the float input, invokes the compiled model, and reads the float output.
- The REALTIME and DETAILED modes use different input memory layouts according to the enum flags. Preserve those flags when reconstructing the inference path.

The exact output tensor dimensions/semantics have not yet been decoded from the FlatBuffer schema. Do not assume the output is a particular depth unit or metric scale.

### Roto/segmentation pipeline

`p000.pJrjL` opens `roto/magic_touch.tflite`, builds a MediaPipe `InteractiveSegmenter`, enables confidence masks and disables category masks, runs segmentation on an `MPImage` and region of interest, extracts the final confidence mask as float data, and resamples it if the caller requested different dimensions.

The embedded TFLite strings identify MediaPipe `ImageSegmenter` metadata, an image input, a `segmentation_masks` output, and a source model name `point2mask_objects_512x512_2023_04_18`. This supports the segmentation use case, but exact tensor layout and class labels still need proper FlatBuffer metadata parsing.

## App-owned native identity helper

The APK contains `com.angkin.keyflow.nativeverify.NativeIdentity` (note: this Java namespace differs from the app ID `com.ryn.keyflaw`). The class calls `System.loadLibrary("keyflow_identity")` and exposes native methods:
- `nativeSelfTest()` — Java wrapper checks for return value 19270.
- `nativeSignerSha256(String apkPath)`
- `nativeSignerKek(String apkPath)`
- A native `nativeFileSize(String apkPath)` export is present in the shared library, although JADX's Java class view did not show the declaration.

The Java wrapper passes `context.getApplicationInfo().sourceDir` to signer-related functions. Call sites in obfuscated `p000.cmkpLu` and `p000.qaJrQv` use the helper during integrity/identity-related checks and telemetry. Do not remove or stub this code when rebuilding until the full gate/check behavior is understood.

## ELF facts from readelf

| Library | ABI | ELF / Android build floor | JNI exports |
|---|---|---|---:|
| `libkeyflow_identity.so` | arm64-v8a | ELF64 AArch64; Android 27; NDK r28c | 4 |
| `libkeyflow_identity.so` | armeabi-v7a | ELF32 ARM EABI5; Android 26; NDK r27 | 4 distinct (symbols appear in both dynamic and full symbol tables) |
| `libLiteRt.so` | arm64-v8a | ELF64 AArch64; Android 24; NDK r29 | 53 |
| `libLiteRt.so` | armeabi-v7a | ELF32 ARM EABI5; Android 24; NDK r29 | 53 |
| `libmediapipe_tasks_jni.so` | arm64-v8a | ELF64 AArch64; Android 28; NDK r29 | 92 |
| `libmediapipe_tasks_jni.so` | armeabi-v7a | ELF32 ARM EABI5; Android 28; NDK r29 | 92 |

The Android build floors shown by ELF metadata are native-library build metadata, not a replacement for the app's verified minSdk 26. The arm64 identity library is 330,440 bytes and stripped; the armeabi-v7a identity library is only 4,652 bytes and not stripped. Both expose the four same JNI function names, but the large size difference deserves a parity/implementation check before claiming equivalent security behavior.

## SHA-256 fingerprints

| File | SHA-256 |
|---|---|
| `depth_fast.tflite` | `bec9bce704789e504ec306196fcb0aabe90fd25c2b9d7db382339741950890ca` |
| `depth_model.tflite` | `f74509422e4a9270a354b249a9193abdd4903354be63701262238a7f4b869611` |
| `magic_touch.tflite` | `e24338a717c1b7ad8d159666677ef400babb7f33b8ad60c4d96db4ecf694cd25` |
| `arm64-v8a/libkeyflow_identity.so` | `67551e8ea6feae2b7267ec64108aacd9c242059e454c6f4c8e0bd039011ec071` |
| `armeabi-v7a/libkeyflow_identity.so` | `a27419c0cabff40b0b891edaa6c90497e6433a6a519651c1729ee2cd0cdf4e3b` |

## Remaining unknowns

- FlatBuffer tensor names, shapes, quantization, and output interpretation for all three models.
- Whether the armv7 identity library intentionally implements the same security checks as arm64.
- Complete app-owned load/call sites for every native library; LiteRT and MediaPipe have many library-owned JNI exports.
- Whether the GPU-to-CPU fallback is exercised on real devices and what failure modes are expected.

Do not close the native/ML issue until model metadata and ABI parity are independently checked.
