package com.ryn.keyflaw.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyFlowDistributionTest {
    private fun layer(vararg tracks: PropertyTrack): EditorLayer =
        EditorLayer(id = "layer-1", name = "Test", kind = LayerKind.SHAPE, tracks = tracks.toList())

    private fun addresses(property: String, vararg frames: Int): Set<KeyframeAddress> =
        frames.map { KeyframeAddress(property, it) }.toSet()

    @Test
    fun powerCurveMatchesOriginalKeyFlowMapping() {
        val original = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 1f), Keyframe(20, 2f), Keyframe(30, 3f), Keyframe(40, 4f)
        )))
        val result = KeyFlowDistribution.apply(original, 50, 60)
        assertEquals(listOf(0, 1, 7, 19, 40), result.tracks.single().keyframes.map { it.frame })
    }

    @Test
    fun negativePowerCurveMirrorsTheOriginalMapping() {
        val original = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 1f), Keyframe(20, 2f), Keyframe(30, 3f), Keyframe(40, 4f)
        )))
        val result = KeyFlowDistribution.apply(original, -50, 60)
        assertEquals(listOf(0, 21, 33, 39, 40), result.tracks.single().keyframes.map { it.frame })
    }

    @Test
    fun onlyExplicitlySelectedPropertyKeysMove() {
        val original = layer(
            PropertyTrack("positionX", listOf(Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f))),
            PropertyTrack("opacity", listOf(Keyframe(0, 0f), Keyframe(10, 0.5f), Keyframe(20, 1f)))
        )
        val result = KeyFlowDistribution.apply(original, 50, 60, addresses("positionX", 0, 10, 20))
        assertEquals(listOf(0, 4, 20), result.tracks.first { it.property == "positionX" }.keyframes.map { it.frame })
        assertEquals(listOf(0, 10, 20), result.tracks.first { it.property == "opacity" }.keyframes.map { it.frame })
    }

    @Test
    fun unselectedKeysRemainFixedAnchorsInStandardMode() {
        val original = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f),
            Keyframe(30, 30f), Keyframe(40, 40f)
        )))
        val result = KeyFlowDistribution.apply(original, 50, 60, addresses("x", 0, 10, 30, 40))
        assertEquals(listOf(0, 1, 20, 21, 40), result.tracks.single().keyframes.map { it.frame })
    }

    @Test
    fun rippleMovesUnselectedKeysInsideSelectedTimeWindow() {
        val original = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(15, 15f),
            Keyframe(20, 20f), Keyframe(25, 25f), Keyframe(30, 30f), Keyframe(40, 40f)
        )))
        val options = KeyFlowOptions(effect = KeyFlowEffect.RIPPLE)
        val result = KeyFlowDistribution.apply(original, 50, 60, addresses("x", 10, 20, 30), options)
        assertEquals(listOf(0, 10, 11, 14, 20, 30, 40), result.tracks.single().keyframes.map { it.frame })
        assertEquals(listOf(0f, 10f, 15f, 20f, 25f, 30f, 40f), result.tracks.single().keyframes.map { it.value })
    }

    @Test
    fun cascadeStaggersInteriorSelectedKeysWithoutBreakingOrder() {
        val original = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f), Keyframe(30, 30f), Keyframe(40, 40f)
        )))
        val options = KeyFlowOptions(effect = KeyFlowEffect.CASCADE, cascadeFrames = 4)
        val result = KeyFlowDistribution.apply(original, 50, 60, options = options)
        val frames = result.tracks.single().keyframes.map { it.frame }
        assertEquals(listOf(0, 4, 11, 22, 40), frames)
        assertTrue(frames.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun centerAnchorCompressesBothSidesTowardTheCenter() {
        val original = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f), Keyframe(30, 30f), Keyframe(40, 40f)
        )))
        val result = KeyFlowDistribution.apply(
            original, 50, 60, options = KeyFlowOptions(anchor = KeyFlowAnchor.CENTER)
        )
        assertEquals(listOf(0, 16, 20, 24, 40), result.tracks.single().keyframes.map { it.frame })
    }

    @Test
    fun playheadAnchorKeepsThePlayheadTimeFixed() {
        val original = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f), Keyframe(30, 30f), Keyframe(40, 40f)
        )))
        val result = KeyFlowDistribution.apply(
            original, 50, 60, options = KeyFlowOptions(anchor = KeyFlowAnchor.PLAYHEAD), playheadFrame = 10
        )
        assertEquals(listOf(0, 10, 12, 21, 40), result.tracks.single().keyframes.map { it.frame })
    }

    @Test
    fun reverseOperationReversesValuesAndMirrorsTemporalEasing() {
        val original = layer(PropertyTrack("x", listOf(
            Keyframe(0, 1f, Interpolation.EASE_IN),
            Keyframe(10, 2f, Interpolation.LINEAR),
            Keyframe(20, 3f, Interpolation.EASE_OUT)
        )))
        val result = KeyFlowDistribution.reverseValues(original)
        val keys = result.tracks.single().keyframes
        assertEquals(listOf(3f, 2f, 1f), keys.map { it.value })
        assertEquals(listOf(Interpolation.EASE_IN, Interpolation.LINEAR, Interpolation.EASE_OUT), keys.map { it.interpolation })
        assertEquals(listOf(0, 10, 20), keys.map { it.frame })
    }

    @Test
    fun allCurvesAreMonotonicAndStayInsideTheNormalizedRange() {
        KeyFlowCurve.values().forEach { curve ->
            val samples = (0..100).map { KeyFlowDistribution.mapNormalized(it / 100.0, 65, curve) }
            assertTrue(samples.all { it in 0.0..1.0 })
            assertTrue(samples.zipWithNext().all { (a, b) -> a <= b + 1e-10 })
            assertEquals(0.0, samples.first(), 1e-8)
            assertEquals(1.0, samples.last(), 1e-8)
        }
    }

    @Test
    fun emptySelectionAndTwoSelectedTimesAreNoOps() {
        val original = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f)
        )))
        assertEquals(original, KeyFlowDistribution.apply(original, 80, 60, emptySet()))
        assertEquals(original, KeyFlowDistribution.apply(original, 80, 60, addresses("x", 0, 20)))
    }

    @Test
    fun lockedLayersAndZeroAmountAreNoOps() {
        val original = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f)
        )))
        val locked = original.copy(locked = true)
        assertEquals(locked, KeyFlowDistribution.apply(locked, 50, 60))
        assertEquals(original, KeyFlowDistribution.apply(original, 0, 60))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidFrameRangeIsRejected() {
        val original = layer(PropertyTrack("x", listOf(Keyframe(0, 0f), Keyframe(60, 60f))))
        KeyFlowDistribution.apply(original, 50, 60)
    }

    @Test
    fun redistributionReturnsAnImmutableUpdatedLayer() {
        val original = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f), Keyframe(30, 30f)
        )))
        val result = KeyFlowDistribution.apply(original, -60, 60)
        assertNotSame(original, result)
        assertEquals(listOf(0, 20, 29, 30), result.tracks.single().keyframes.map { it.frame })
    }

    @Test
    fun selectedLayerScopeDoesNotChangeOtherLayers() {
        val first = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f),
            Keyframe(30, 30f), Keyframe(40, 40f)
        ))).copy(id = "first")
        val second = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f),
            Keyframe(30, 30f), Keyframe(40, 40f)
        ))).copy(id = "second")
        val project = EditorProject(
            composition = Composition(durationFrames = 60),
            layers = listOf(first, second),
            selectedLayerId = "first"
        )
        val result = KeyFlowDistribution.applyToProject(
            project, 50, "first", options = KeyFlowOptions(scope = KeyFlowScope.SELECTED_LAYER)
        )
        assertEquals(listOf(0, 1, 7, 19, 40), result.layers[0].tracks.single().keyframes.map { it.frame })
        assertEquals(second, result.layers[1])
    }

    @Test
    fun allUnlockedLayerScopeSkipsLockedLayers() {
        val unlockedA = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f),
            Keyframe(30, 30f), Keyframe(40, 40f)
        ))).copy(id = "a")
        val unlockedB = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f),
            Keyframe(30, 30f), Keyframe(40, 40f)
        ))).copy(id = "b")
        val locked = layer(PropertyTrack("x", listOf(
            Keyframe(0, 0f), Keyframe(10, 10f), Keyframe(20, 20f),
            Keyframe(30, 30f), Keyframe(40, 40f)
        ))).copy(id = "locked", locked = true)
        val project = EditorProject(
            composition = Composition(durationFrames = 60),
            layers = listOf(unlockedA, unlockedB, locked),
            selectedLayerId = "a"
        )
        val result = KeyFlowDistribution.applyToProject(
            project, 50, "a", options = KeyFlowOptions(scope = KeyFlowScope.ALL_UNLOCKED_LAYERS)
        )
        val expectedFrames = listOf(0, 1, 7, 19, 40)
        assertEquals(expectedFrames, result.layers[0].tracks.single().keyframes.map { it.frame })
        assertEquals(expectedFrames, result.layers[1].tracks.single().keyframes.map { it.frame })
        assertEquals(locked, result.layers[2])
    }
}
