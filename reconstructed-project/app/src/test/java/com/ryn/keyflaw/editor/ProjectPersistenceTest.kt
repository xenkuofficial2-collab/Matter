package com.ryn.keyflaw.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class ProjectPersistenceTest {
    private fun fixture(): EditorProject {
        val opacity = PropertyTrack("opacity", listOf(
            Keyframe(0, 0.25f, Interpolation.EASE_IN_OUT),
            Keyframe(24, 0.9f, Interpolation.LINEAR)
        ))
        val title = EditorLayer(
            id = "title-layer", name = "Opening title", kind = LayerKind.TEXT,
            transform = Transform(
                position = Vec2(120f, -40f), scale = Vec2(1.25f, 1.25f),
                rotation = 12f, opacity = 0.9f, anchor = Vec2(4f, 8f)
            ),
            tracks = listOf(opacity), text = "Hello Keyflaw", fillArgb = 0xFFABCDEF
        )
        return EditorProject(
            id = "project-fixture", name = "Persistence fixture",
            composition = Composition(1280, 720, 60, 240, 0xFF20242E),
            layers = listOf(title), selectedLayerId = title.id, playheadFrame = 18
        )
    }

    @Test fun codecRoundTripPreservesCompositionLayersTransformsAndTracks() {
        val expected = fixture()
        val actual = ProjectCodec.decode(ProjectCodec.encode(expected))
        assertEquals(expected, actual)
    }

    @Test fun codecRejectsProjectsFromAnUnknownFutureSchema() {
        val future = ProjectCodec.encode(fixture()).replace("\\\"schemaVersion\\\":1", "\\\"schemaVersion\\\":999")
        try {
            ProjectCodec.decode(future)
            throw AssertionError("Future schema should not be accepted")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("newer editor"))
        }
    }

    @Test fun fileStoreReplacesAndReopensProjectWithoutLeavingTempFile() {
        val directory = Files.createTempDirectory("keyflaw-project-test").toFile()
        try {
            val file = directory.resolve("project.json")
            val first = fixture()
            ProjectFileStore.save(file, first)
            assertEquals(first, ProjectFileStore.load(file))
            val second = first.copy(name = "Saved revision", playheadFrame = 30)
            ProjectFileStore.save(file, second)
            assertEquals(second, ProjectFileStore.load(file))
            assertFalse(directory.resolve("project.json.tmp").exists())
        } finally {
            directory.deleteRecursively()
        }
    }
}