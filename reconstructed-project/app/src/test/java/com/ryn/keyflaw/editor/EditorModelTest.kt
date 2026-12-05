package com.ryn.keyflaw.editor

import org.junit.Assert.*
import org.junit.Test

class EditorModelTest {
    @Test fun transformClampsUnsafeValuesAndNormalizesRotation() {
        val value = Transform(scale = Vec2(-4f, 2000f), rotation = -30f, opacity = 2f).normalized()
        assertEquals(0.001f, value.scale.x, 0.00001f)
        assertEquals(1000f, value.scale.y, 0.0001f)
        assertEquals(330f, value.rotation, 0.0001f)
        assertEquals(1f, value.opacity, 0.0001f)
    }

    @Test fun interpolationRespectsHoldAndEasing() {
        val linear = PropertyTrack("x", listOf(Keyframe(0, 0f), Keyframe(10, 100f)))
        assertEquals(50f, linear.valueAt(5f, -1f), 0.001f)
        val hold = PropertyTrack("x", listOf(
            Keyframe(0, 10f, Interpolation.HOLD), Keyframe(10, 90f)
        ))
        assertEquals(10f, hold.valueAt(9f, -1f), 0.001f)
        val easeIn = PropertyTrack("x", listOf(
            Keyframe(0, 0f, Interpolation.EASE_IN), Keyframe(10, 100f)
        ))
        assertEquals(25f, easeIn.valueAt(5f, -1f), 0.001f)
    }

    @Test fun upsertReplacesFrameAndKeepsOrder() {
        val track = PropertyTrack("opacity", listOf(Keyframe(0, 0f), Keyframe(10, 1f)))
            .upsert(Keyframe(0, 0.5f))
            .upsert(Keyframe(5, 0.75f))
        assertEquals(listOf(0, 5, 10), track.keyframes.map { it.frame })
        assertEquals(0.5f, track.keyframes.first().value, 0.001f)
    }

    @Test fun historyUndoRedoAndNewEditClearsRedo() {
        val first = EditorProject()
        val history = ProjectHistory(first, limit = 3)
        val second = first.withLayer(EditorLayer(name = "Shape", kind = LayerKind.SHAPE))
        history.commit(second)
        assertTrue(history.canUndo)
        assertEquals(first, history.undo())
        assertTrue(history.canRedo)
        assertEquals(second, history.redo())
        history.undo()
        history.commit(first.copy(name = "New project"))
        assertFalse(history.canRedo)
        assertEquals("New project", history.current.name)
    }

    @Test fun historyHonorsBoundedUndoStack() {
        val history = ProjectHistory(EditorProject(), limit = 2)
        history.commit(history.current.copy(name = "A"))
        history.commit(history.current.copy(name = "B"))
        history.commit(history.current.copy(name = "C"))
        history.undo()
        history.undo()
        assertEquals("A", history.current.name)
        assertFalse(history.canUndo)
    }

    @Test fun layersCanBeReorderedAndLockedLayersCannotBeTransformed() {
        val a = EditorLayer(id = "a", name = "A", kind = LayerKind.SHAPE)
        val b = EditorLayer(id = "b", name = "B", kind = LayerKind.TEXT, locked = true)
        val project = EditorProject(layers = listOf(a, b))
        assertEquals(listOf("b", "a"), project.moveLayer("b", 0).layers.map { it.id })
        assertEquals(b.transform, project.updateLayer("b", Transform(position = Vec2(9f, 9f))).layers[1].transform)
    }

    @Test fun transformAtReadsAnimatedPropertyTracks() {
        val layer = EditorLayer(
            name = "Animated",
            kind = LayerKind.SHAPE,
            transform = Transform(position = Vec2(2f, 3f), rotation = 5f, opacity = 0.8f),
            tracks = listOf(
                PropertyTrack("positionX", listOf(Keyframe(0, 0f), Keyframe(20, 20f))),
                PropertyTrack("rotation", listOf(Keyframe(0, 10f), Keyframe(20, 50f))),
                PropertyTrack("opacity", listOf(Keyframe(0, 0f), Keyframe(20, 1f)))
            )
        )
        val atMiddle = layer.transformAt(10f)
        assertEquals(10f, atMiddle.position.x, 0.001f)
        assertEquals(3f, atMiddle.position.y, 0.001f)
        assertEquals(30f, atMiddle.rotation, 0.001f)
        assertEquals(0.5f, atMiddle.opacity, 0.001f)
    }

    @Test fun editingTransformAtPlayheadUpdatesAnimatedTracksAndBaseValues() {
        val layer = EditorLayer(
            name = "Animated",
            kind = LayerKind.SHAPE,
            transform = Transform(position = Vec2(2f, 3f), opacity = 0.8f),
            tracks = listOf(
                PropertyTrack("positionX", listOf(
                    Keyframe(0, 0f, Interpolation.EASE_IN),
                    Keyframe(20, 20f, Interpolation.EASE_OUT)
                ))
            )
        )
        val current = layer.transformAt(10f)
        val edited = layer.updateTransformAt(10, current.copy(position = Vec2(14f, 9f), opacity = 0.3f))
        val xTrack = edited.tracks.single { it.property == "positionX" }
        assertEquals(listOf(0, 10, 20), xTrack.keyframes.map { it.frame })
        assertEquals(listOf(0f, 14f, 20f), xTrack.keyframes.map { it.value })
        assertEquals(Interpolation.EASE_IN, xTrack.keyframes.first().interpolation)
        assertEquals(Interpolation.EASE_IN_OUT, xTrack.keyframes[1].interpolation)
        assertEquals(Interpolation.EASE_OUT, xTrack.keyframes.last().interpolation)
        assertEquals(2f, edited.transform.position.x, 0.001f) // animated property's base value is preserved
        assertEquals(9f, edited.transform.position.y, 0.001f) // unanimated property updates its base value
        assertEquals(0.3f, edited.transform.opacity, 0.001f)
        assertEquals(14f, edited.transformAt(10f).position.x, 0.001f)
        assertEquals(9f, edited.transformAt(10f).position.y, 0.001f)
        assertEquals(0.3f, edited.transformAt(10f).opacity, 0.001f)
    }

    @Test fun lockedLayerCannotReceivePlayheadTransformEdits() {
        val locked = EditorLayer(name = "Locked", kind = LayerKind.SHAPE, locked = true)
        assertEquals(locked, locked.updateTransformAt(10, Transform(position = Vec2(20f, 30f))))
    }


    @Test fun editingAnExistingKeyframePreservesItsOriginalInterpolation() {
        val layer = EditorLayer(
            name = "Ease",
            kind = LayerKind.SHAPE,
            tracks = listOf(PropertyTrack("positionX", listOf(
                Keyframe(0, 0f, Interpolation.EASE_IN),
                Keyframe(10, 10f, Interpolation.HOLD),
                Keyframe(20, 20f, Interpolation.EASE_OUT)
            )))
        )
        val edited = layer.updateTransformAt(10, layer.transformAt(10f).copy(position = Vec2(75f, 0f)))
        val frames = edited.tracks.single().keyframes
        assertEquals(75f, frames[1].value, 0.001f)
        assertEquals(Interpolation.HOLD, frames[1].interpolation)
        assertEquals(Interpolation.EASE_IN, frames[0].interpolation)
        assertEquals(Interpolation.EASE_OUT, frames[2].interpolation)
    }

    @Test(expected = IllegalArgumentException::class)
    fun editorProjectRejectsKeyframesOutsideCompositionDuration() {
        val layer = EditorLayer(
            name = "Out of range",
            kind = LayerKind.SHAPE,
            tracks = listOf(PropertyTrack("opacity", listOf(Keyframe(0, 0f), Keyframe(300, 1f))))
        )
        EditorProject(composition = Composition(durationFrames = 300), layers = listOf(layer))
    }

    @Test(expected = IllegalArgumentException::class)
    fun editorLayerRejectsDuplicatePropertyTracks() {
        EditorLayer(
            name = "Duplicate",
            kind = LayerKind.SHAPE,
            tracks = listOf(PropertyTrack("opacity", emptyList()), PropertyTrack("opacity", emptyList()))
        )
    }


    @Test
    fun holdInterpolationSwitchesToNextValueAtTheExactKeyframe() {
        val track = PropertyTrack("opacity", listOf(
            Keyframe(0, 0.2f, Interpolation.HOLD),
            Keyframe(10, 0.8f, Interpolation.LINEAR)
        ))
        assertEquals(0.2f, track.valueAt(9.999f, 0f), 0.001f)
        assertEquals(0.8f, track.valueAt(10f, 0f), 0.001f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonFiniteTransformValuesAreRejected() {
        Transform(position = Vec2(Float.NaN, 0f)).normalized()
    }

    @Test
    fun aTrackDoesNotAffectFramesBeforeItsFirstKey() {
        val track = PropertyTrack("positionX", listOf(
            Keyframe(12, 120f, Interpolation.EASE_IN),
            Keyframe(24, 240f, Interpolation.LINEAR)
        ))
        assertEquals(7f, track.valueAt(0f, 7f), 0.001f)
        assertEquals(7f, track.valueAt(11.99f, 7f), 0.001f)
        assertEquals(120f, track.valueAt(12f, 7f), 0.001f)
        assertEquals(150f, track.valueAt(18f, 7f), 0.001f)
        assertEquals(240f, track.valueAt(24f, 7f), 0.001f)
    }

}
