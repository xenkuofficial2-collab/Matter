package com.ryn.keyflaw.plugins;

/** Pure bitrate policy shared by both Keyflow video encoder entry points. */
public final class ExportQualityPolicy {
    private static final long MAX_BITRATE = 100_000_000L;
    private static final long MIN_BITRATE = 1_000_000L;
    private static final double HIGH_QUALITY_BITS_PER_PIXEL_FRAME = 0.40d;

    private ExportQualityPolicy() {}

    /**
     * Returns the requested bitrate unchanged when disabled. When enabled, raises
     * the request to a resolution/frame-rate-aware floor and never lowers an
     * explicit higher custom bitrate. Codec-specific limits are applied later by
     * MediaCodec's VideoCapabilities.
     */
    public static int apply(int width, int height, int fps, int requested, boolean enabled) {
        if (!enabled || width <= 0 || height <= 0 || fps <= 0) {
            return requested;
        }
        long pixels = (long) width * (long) height;
        double estimate = pixels * (double) fps * HIGH_QUALITY_BITS_PER_PIXEL_FRAME;
        if (Double.isNaN(estimate) || estimate <= 0.0d) {
            return requested;
        }
        long target = Math.round(estimate);
        target = Math.max(MIN_BITRATE, Math.min(MAX_BITRATE, target));
        long chosen = Math.max((long) Math.max(0, requested), target);
        return (int) Math.min(MAX_BITRATE, chosen);
    }
}
