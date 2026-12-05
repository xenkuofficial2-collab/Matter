# Keyflaw cache and export architecture

Evidence: successful APK analysis artifact from [workflow run 47504547557](https://github.com/xenkuofficial2-collab/Matter/actions/runs/47504547557). The named Java classes inspected are `ExportCacheManager`, `ExportCodecCompatHelper`, `PreExportAudioHelper`, `PreRenderCacheManager`, and `KeyflawGateManager`. The `purgeDiskCache` behavior below was cross-checked directly against Apktool smali.

## Export result cache

`com.ryn.keyflaw.export.ExportCacheManager` stores reusable MP4 export results under:

```text
<context.getCacheDir()>/export-cache/
  <cache-key>.mp4
  <cache-key>.meta
  last_<short-project-sha256>.ref
```

Verified limits:
- Maximum cache size: 419,430,400 bytes (400 MiB).
- Maximum entries: 5.
- Cache hits are updated by file modification time and the cache enforces an LRU budget.
- Cache key is built from a project fingerprint plus export resolution, frame rate, bitrate mode, and custom bitrate.
- Project dirty-state hashes prevent reuse after edits; successful saves update the remembered snapshot hash.
- Metadata stores output width, height, FPS, title, downgraded status, and audio-dropped status.

This is an app cache directory, not the user's project source. Cache eviction/deletion should not delete project files or original source media.

## Pre-render frame cache

`com.ryn.keyflaw.playback.PreRenderCacheManager` stores disk frame cache under:

```text
<context.getCacheDir()>/keyflaw_prerender_v2/<sanitized-project-key>/
  index_v2.bin
  f_<frame-index>.kfc
```

Verified constants:
- Per-project disk quota: 1,258,291,200 bytes (1.17 GiB).
- Minimum desired free-disk headroom: 314,572,800 bytes (300 MiB).
- If usable space falls below that headroom, the effective quota is reduced, with a 134,217,728-byte (128 MiB) lower bound.
- GPU L1 cache cap: 201,326,592 bytes (192 MiB), with a maximum of 96 frames and minimum of 24 frames in the adaptive policy.
- RAM decoded-frame LRU cap: 58,720,256 bytes (56 MiB), further bounded by one-eighth of the runtime max heap with a 16 MiB floor.
- Hybrid cache frame ceiling: 10,800 frames.
- Two daemon threads are created for disk encoding and two for disk decoding.
- Frame files use a small custom `.kfc` container; constants identify JPEG and DEFLATE-RGBA formats.

The disk quota eviction sorts frame metadata by last-access time and deletes least-recently-used non-empty frame files until usage is at or below 90% of the effective quota. Project keys are shortened SHA-256-derived identifiers.

## Export codec compatibility

`ExportCodecCompatHelper`:
- Enumerates AVC (`video/avc`) and HEVC (`video/hevc`) encoders.
- Ranks encoder candidates and checks supported sizes/capabilities.
- Has surface-input and ByteBuffer-input encoding paths.
- Creates MediaCodec/MediaMuxer sessions, submits frames, signals end-of-stream, and releases resources.
- Contains bitrate/AVC-level calculation, color-format selection, EGL configuration fallback, and exception classification helpers.

The exact runtime selection path and supported device matrix still need tests on Android hardware. Do not assume every codec path works on every device.

## Pre-export audio

`PreExportAudioHelper` cleans old pre-export artifacts, prepares PCM maps, renders/encodes audio segments, muxes audio into pre-export output, and detects whether audio was dropped. Keep this path separate from video encoder compatibility while reconstructing.

## Confirmed startup cache-purge defect

`KeyflawGateManager.initializeAndGate(Activity)` calls `PreRenderCacheManager.purgeDiskCache(activity)` during startup.

The decompiled Java looked suspicious, so the exact smali was checked. In `analysis-output/apktool/smali_classes2/com/ryn/keyflaw/playback/PreRenderCacheManager.smali`, the method begins:

```smali
.method public static purgeDiskCache(Landroid/content/Context;)V
    .locals 3
    if-nez p0, :cond_0
    :try_start_0
    invoke-virtual {p0, ...}->getCacheDir()
    ...
    :cond_0
    return-void
.end method
```

For a normal non-null Activity, `if-nez p0, :cond_0` branches directly to return, so no cache is purged. For null, it attempts to dereference null inside a catch-all and then returns. Therefore the method is a no-op for both inputs in the recovered bytecode. Because the startup caller passes a non-null Activity, the intended cache cleanup does not happen on that path.

This is a confirmed bytecode behavior, but the intended product policy (purge everything at every launch vs. selective cleanup) should be checked before changing it. It may be a latent bug in the shipped APK. Do not silently change cache policy while reconstructing.

## Recovery recommendations

1. Preserve cache paths and key formats so existing app cache data is not mistaken for project data.
2. Add tests for LRU eviction, low-free-space quota adjustment, project dirty-state invalidation, and export cache restoration.
3. Verify whether startup purge was intended to delete all pre-render cache or only stale/obsolete data.
4. If correcting the no-op, make the non-null check explicit, add a test that confirms the cache directory is deleted, and verify that clearing cache does not touch user projects/media.
5. Test MediaCodec surface and ByteBuffer paths on both ABIs and multiple Android versions before claiming export compatibility.

No runtime test or rebuilt-app validation has been performed.
