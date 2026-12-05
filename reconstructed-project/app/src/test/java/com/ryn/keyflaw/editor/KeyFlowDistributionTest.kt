package com.ryn.keyflaw.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyFlowDistributionTest {
    private fun makeLayer(vararg tracks: PropertyTrack): EditorLayer =
        EditorLayer(id = "layer-1", name = "Test", kind = LayerKind.SHAPE, tracks = tracks.toList())

    @Test
    fun zeroRestoresTheOriginalSnapshot() {
        val original = makeLayer(
            PropertyTrack("opacity", listOf(Keyframe(0, 0.2f), Keyframe(10, 0.8f)))
        )
        assertEquals(original, KeyFlowDistribution.apply(original, 0, 60))
    }

    @Test
    fun positiveAmountUsesTheRightLabelledPowerCurve() {
        val original = makeLayer(
            PropertyTrack("positionX", listOf(0, 10, 20, 30, 40).mapIndexed { i, f ->
                Keyframe(f, i.toFloat())
            })
        )
        val result = KeyFlowDistribution.apply(original, 50, 60)
        assertEquals(listOf(0, 1, 7, 19, 40), result.tracks.single().keyframes.map { it.frame })
    }

    @Test
    fun negativeAmountUsesTheMirroredPowerCurve() {
        val original = makeLayer(
            PropertyTrack("positionX", listOf(0, 10, 20, 30, 40).mapIndexed { i, f ->
                Keyframe(f, i.toFloat())
            })
        )
        val result = KeyFlowDistribution.apply(original, -50, 60)
        assertEquals(listOf(0, 21, 33, 39, 40), result.tracks.single().keyframes.map { it.frame })
    }

    @Test
    fun allPropertiesShareOneTimeMappingAndKeepTheirPayload() {
        val original = makeLayer(
            PropertyTrack("positionX", listOf(
                Keyframe(0, 12f, Interpolation.EASE_IN),
                Keyframe(20, 42f, Interpolation.HOLD),
                Keyframe(40, 72f, Interpolation.EASE_OUT)
            )),
            PropertyTrack("opacity", listOf(
                Keyframe(0, 0.1f), Keyframe(20, 0.5f), Keyframe(40, 1f)
            ))
        )
        val result = KeyFlowDistribution.apply(original, 50, 60)
        val position = result.tracks.first { it.property == "positionX" }.keyframes
        val opacity = result.tracks.first { it.property == "opacity" }.keyframes
        assertEquals(position.map { it.frame }, opacity.map { it.frame })
        assertEquals(listOf(Interpolation.EASE_IN, Interpolation.HOLD, Interpolation.EASE_OUT),
            position.map { it.interpolation })
        assertEquals(listOf(12f, 42f, 72f), position.map { it.value })
        assertEquals(listOf(0, 7, 40), position.map { it.frame })
    }

    @Test
    fun selectedKeysMoveButUnselectedKeysRemainFixedAnchors() {
        val original = makeLayer(
            PropertyTrack("positionX", listOf(
                Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f),
                Keyframe(30, 30f), Keyframe(40, 40f)
            ))
        )
        val result = KeyFlowDistribution.apply(original, 50, 60, setOf(0, 10, 30, 40))
        val keys = result.tracks.single().keyframes
        assertEquals(listOf(0, 1, 20, 21, 40), keys.map { it.frame })
        assertEquals(20, keys[2].frame)
        assertEquals(listOf(0f, 10f, 20f, 30f, 40f), keys.map { it.value })
    }

    @Test
    fun explicitEmptySelectionDoesNothing() {
        val original = makeLayer(
            PropertyTrack("opacity", listOf(Keyframe(0, 0f), Keyframe(10, 0.5f), Keyframe(30, 1f)))
        )
        assertEquals(original, KeyFlowDistribution.apply(original, 100, 60, emptySet()))
    }

    @Test
    fun quantizationNeverCreatesDuplicateOrReorderedKeys() {
        val original = makeLayer(
            PropertyTrack("rotation", listOf(
                Keyframe(0, 0f), Keyframe(1, 90f), Keyframe(2, 180f),
                Keyframe(3, 270f), Keyframe(20, 360f)
            ))
        )
        val result = KeyFlowDistribution.apply(original, 100, 30)
        val frames = result.tracks.single().keyframes.map { it.frame }
        assertEquals(frames.size, frames.distinct().size)
        assertTrue(frames.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun singleSelectedTimeAndLockedLayerAreLeftUntouched() {
        val original = makeLayer(
            PropertyTrack("positionX", listOf(Keyframe(5, 10f), Keyframe(10, 20f)))
        )
        assertEquals(original, KeyFlowDistribution.apply(original, 100, 60, setOf(5)))

        val locked = makeLayer(
            PropertyTrack("opacity", listOf(Keyframe(0, 0f), Keyframe(20, 1f)))
        ).copy(locked = true)
        assertEquals(locked, KeyFlowDistribution.apply(locked, -100, 60))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsKeyframesOutsideTheComposition() {
        val original = makeLayer(
            PropertyTrack("opacity", listOf(Keyframe(0, 0f), Keyframe(60, 1f)))
        )
        KeyFlowDistribution.apply(original, 80, 60)
    }

    @Test
    fun resultIsAnImmutableNewLayerWhenTimingChanges() {
        val original = makeLayer(
            PropertyTrack("opacity", listOf(Keyframe(0, 0f), Keyframe(10, 0.5f), Keyframe(30, 1f)))
        )
        val result = KeyFlowDistribution.apply(original, -60, 60)
        assertNotSame(original, result)
        assertEquals(listOf(0, 20, 30), result.tracks.single().keyframes.map { it.frame })
    }

    @Test
    fun twoSelectedEndpointsHaveNoInteriorSpacingToRedistribute() {
        val original = makeLayer(
            PropertyTrack("positionX", listOf(Keyframe(0, 0f), Keyframe(40, 40f)))
        )
        assertEquals(original, KeyFlowDistribution.apply(original, 100, 60))
        assertEquals(original, KeyFlowDistribution.apply(original, -100, 60, setOf(0, 40)))
    }

}
