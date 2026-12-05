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
}
