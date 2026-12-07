package com.ryn.keyflaw.plugins;

/** Small JVM regression test for the bitrate policy; no Android runtime required. */
public final class ExportQualityPolicySelfTest {
    private static void expect(String name, int expected, int actual) {
        if (expected != actual) {
            throw new AssertionError(name + ": expected " + expected + ", got " + actual);
        }
        System.out.println("PASS " + name + " = " + actual);
    }

    public static void main(String[] args) {
        expect("disabled is unchanged", 279_120,
                ExportQualityPolicy.apply(1280, 720, 30, 279_120, false));
        expect("720p30 quality floor", 11_059_200,
                ExportQualityPolicy.apply(1280, 720, 30, 279_120, true));
        expect("1080p30 quality floor", 24_883_200,
                ExportQualityPolicy.apply(1920, 1080, 30, 279_120, true));
        expect("1080p60 quality floor", 49_766_400,
                ExportQualityPolicy.apply(1920, 1080, 60, 1_000_000, true));
        expect("higher custom bitrate is preserved", 65_000_000,
                ExportQualityPolicy.apply(1920, 1080, 30, 65_000_000, true));
        expect("4K60 request is safely capped", 100_000_000,
                ExportQualityPolicy.apply(3840, 2160, 60, 1_000_000, true));
        expect("invalid dimensions do not invent a bitrate", 900_000,
                ExportQualityPolicy.apply(0, 720, 30, 900_000, true));
    }
}
