package com.ryn.keyflaw.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class InterpolationTest {
    @Test fun endpointsAndOutOfRangeFramesAreStable() {
        val track = PropertyTrack("rotation", listOf(Keyframe(5, 20f), Keyframe(15, 120f)))
        assertEquals(0f, track.valueAt(-100f, 0f), 0.001f) // pre-first-key uses the property base value
        assertEquals(20f, track.valueAt(5f, 0f), 0.001f)
        assertEquals(120f, track.valueAt(100f, 0f), 0.001f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateOrUnsortedFramesAreRejected() {
        PropertyTrack("x", listOf(Keyframe(5, 1f), Keyframe(5, 2f)))
    }
}
