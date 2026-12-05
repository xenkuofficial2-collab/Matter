package com.ryn.keyflaw.editor

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Native Keyflaw editor data model. This is deliberately independent of Adobe
 * CEP/ExtendScript; the editor owns its project format and capabilities.
 */
data class Vec2(val x: Float = 0f, val y: Float = 0f)

data class Transform(
    val position: Vec2 = Vec2(),
    val scale: Vec2 = Vec2(1f, 1f),
    val rotation: Float = 0f,
    val opacity: Float = 1f,
    val anchor: Vec2 = Vec2()
) {
    fun normalized(): Transform {
        require(
            position.x.isFinite() && position.y.isFinite() &&
                scale.x.isFinite() && scale.y.isFinite() &&
                rotation.isFinite() && opacity.isFinite() &&
                anchor.x.isFinite() && anchor.y.isFinite()
        ) { "Transform values must be finite." }
        return copy(
            scale = Vec2(scale.x.coerceIn(0.001f, 1000f), scale.y.coerceIn(0.001f, 1000f)),
            rotation = rotation.normalizedDegrees(),
            opacity = opacity.coerceIn(0f, 1f)
        )
    }

    companion object {
        private fun Float.normalizedDegrees(): Float {
            val value = this % 360f
            return if (value < 0f) value + 360f else value
        }
    }
}

enum class LayerKind { SHAPE, TEXT, IMAGE, GROUP }

data class Keyframe(
    val frame: Int,
    val value: Float,
    val interpolation: Interpolation = Interpolation.LINEAR
) {
    init {
        require(frame >= 0) { "Keyframe frame cannot be negative" }
        require(value.isFinite()) { "Keyframe value must be finite." }
    }
}

enum class Interpolation { HOLD, LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT }

data class PropertyTrack(val property: String, val keyframes: List<Keyframe>) {
    init {
        require(property.isNotBlank()) { "Track property is required" }
        require(keyframes.zipWithNext().all { (a, b) -> a.frame < b.frame }) {
            "Keyframes must be sorted and have unique frame numbers"
        }
    }

    fun valueAt(frame: Float, fallback: Float): Float {
        if (keyframes.isEmpty()) return fallback
        if (!frame.isFinite()) return fallback
        // A keyframe's exact time must expose its own value. In particular, a
        // HOLD segment ends immediately before the next keyframe, not on it.
        keyframes.firstOrNull { frame == it.frame.toFloat() }?.let { return it.value }
        if (frame < keyframes.first().frame) return keyframes.first().value
        if (frame > keyframes.last().frame) return keyframes.last().value
        val rightIndex = keyframes.indexOfFirst { it.frame > frame }
        if (rightIndex <= 0) return keyframes.first().value
        val left = keyframes[rightIndex - 1]
        val right = keyframes[rightIndex]
        if (left.interpolation == Interpolation.HOLD) return left.value
        val raw = ((frame - left.frame) / (right.frame - left.frame)).coerceIn(0f, 1f)
        val t = when (left.interpolation) {
            Interpolation.HOLD -> 0f
            Interpolation.LINEAR -> raw
            Interpolation.EASE_IN -> raw * raw
            Interpolation.EASE_OUT -> 1f - (1f - raw) * (1f - raw)
            Interpolation.EASE_IN_OUT -> raw * raw * (3f - 2f * raw)
        }
        return left.value + (right.value - left.value) * t
    }

    fun upsert(keyframe: Keyframe): PropertyTrack = copy(
        keyframes = (keyframes.filterNot { it.frame == keyframe.frame } + keyframe)
            .sortedBy { it.frame }
    )
}

data class EditorLayer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val kind: LayerKind,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val transform: Transform = Transform(),
    val tracks: List<PropertyTrack> = emptyList(),
    val text: String = "",
    val fillArgb: Long = 0xFF6688FF
) {
    init {
        require(name.isNotBlank()) { "Layer name is required" }
        require(tracks.map { it.property }.distinct().size == tracks.size) {
            "A layer cannot contain duplicate property tracks."
        }
    }

    /** Evaluate transform values at a timeline frame using base values as fallbacks. */
    fun transformAt(frame: Float): Transform {
        fun value(property: String, fallback: Float): Float =
            tracks.firstOrNull { it.property == property }?.valueAt(frame, fallback) ?: fallback

        return transform.copy(
            position = Vec2(
                value("positionX", transform.position.x),
                value("positionY", transform.position.y)
            ),
            scale = Vec2(
                value("scaleX", transform.scale.x),
                value("scaleY", transform.scale.y)
            ),
            rotation = value("rotation", transform.rotation),
            opacity = value("opacity", transform.opacity)
        )
    }

    /** Edit at the playhead: existing animated properties receive a key; other properties update their base value. */
    fun updateTransformAt(frame: Int, requested: Transform): EditorLayer {
        require(frame >= 0) { "Transform edit frame cannot be negative" }
        if (locked) return this

        val before = transformAt(frame.toFloat())
        val next = requested.normalized()
        val values = listOf(
            Triple("positionX", before.position.x, next.position.x),
            Triple("positionY", before.position.y, next.position.y),
            Triple("scaleX", before.scale.x, next.scale.x),
            Triple("scaleY", before.scale.y, next.scale.y),
            Triple("rotation", before.rotation, next.rotation),
            Triple("opacity", before.opacity, next.opacity)
        )
        val updatedTracks = tracks.toMutableList()
        values.forEach { (property, oldValue, newValue) ->
            if (oldValue != newValue) {
                val index = updatedTracks.indexOfFirst { it.property == property }
                if (index >= 0) {
                    val existingTrack = updatedTracks[index]
                    val originalEase = existingTrack.keyframes.firstOrNull { it.frame == frame }?.interpolation
                        ?: Interpolation.EASE_IN_OUT
                    updatedTracks[index] = existingTrack.upsert(Keyframe(frame, newValue, originalEase))
                }
            }
        }
        // Keep pre-animation base values intact for properties that already have tracks.
        // Unanimated properties continue to use the edited transform as their base value.
        fun hasTrack(property: String): Boolean = tracks.any { it.property == property }
        val updatedBase = transform.copy(
            position = Vec2(
                if (hasTrack("positionX")) transform.position.x else next.position.x,
                if (hasTrack("positionY")) transform.position.y else next.position.y
            ),
            scale = Vec2(
                if (hasTrack("scaleX")) transform.scale.x else next.scale.x,
                if (hasTrack("scaleY")) transform.scale.y else next.scale.y
            ),
            rotation = if (hasTrack("rotation")) transform.rotation else next.rotation,
            opacity = if (hasTrack("opacity")) transform.opacity else next.opacity,
            anchor = next.anchor
        )
        return copy(transform = updatedBase, tracks = updatedTracks)
    }
}

data class Composition(
    val width: Int = 1920,
    val height: Int = 1080,
    val frameRate: Int = 30,
    val durationFrames: Int = 300,
    val backgroundArgb: Long = 0xFF171923
) {
    init {
        require(width in 1..16384 && height in 1..16384)
        require(frameRate in 1..240)
        require(durationFrames in 1..1_000_000)
    }
}

data class EditorProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Untitled Project",
    val composition: Composition = Composition(),
    val layers: List<EditorLayer> = emptyList(),
    val selectedLayerId: String? = null,
    val playheadFrame: Int = 0,
    val schemaVersion: Int = CURRENT_SCHEMA
) {
    init {
        require(name.isNotBlank())
        require(layers.map { it.id }.distinct().size == layers.size) { "Layer IDs must be unique" }
        require(playheadFrame in 0 until composition.durationFrames)
        require(layers.all { layer ->
            layer.tracks.all { track -> track.keyframes.all { it.frame in 0 until composition.durationFrames } }
        }) { "A keyframe lies outside the composition duration." }
        require(schemaVersion in 1..CURRENT_SCHEMA)
    }

    fun withLayer(layer: EditorLayer): EditorProject =
        copy(layers = layers + layer, selectedLayerId = layer.id)

    fun updateLayer(id: String, transform: Transform): EditorProject =
        copy(layers = layers.map { if (it.id == id && !it.locked) it.copy(transform = transform.normalized()) else it })

    fun moveLayer(id: String, destination: Int): EditorProject {
        val source = layers.indexOfFirst { it.id == id }
        if (source < 0) return this
        val mutable = layers.toMutableList()
        val layer = mutable.removeAt(source)
        mutable.add(destination.coerceIn(0, mutable.size), layer)
        return copy(layers = mutable)
    }

    companion object { const val CURRENT_SCHEMA = 1 }
}

/** Bounded command history; edits are immutable snapshots so undo cannot mutate prior state. */
class ProjectHistory(initial: EditorProject, private val limit: Int = 100) {
    private val undoStack = ArrayDeque<EditorProject>()
    private val redoStack = ArrayDeque<EditorProject>()
    var current: EditorProject = initial
        private set

    init { require(limit >= 1) }

    fun commit(next: EditorProject) {
        if (next == current) return
        undoStack.addLast(current)
        while (undoStack.size > limit) undoStack.removeFirst()
        current = next
        redoStack.clear()
    }

    fun undo(): EditorProject {
        if (undoStack.isEmpty()) return current
        redoStack.addLast(current)
        current = undoStack.removeLast()
        return current
    }

    fun redo(): EditorProject {
        if (redoStack.isEmpty()) return current
        undoStack.addLast(current)
        current = redoStack.removeLast()
        return current
    }

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
}

/** Versioned JSON codec. Unknown future versions are rejected rather than silently discarded. */
object ProjectCodec {
    fun encode(project: EditorProject): String = JSONObject().apply {
        put("schemaVersion", EditorProject.CURRENT_SCHEMA)
        put("id", project.id)
        put("name", project.name)
        put("composition", JSONObject().apply {
            put("width", project.composition.width)
            put("height", project.composition.height)
            put("frameRate", project.composition.frameRate)
            put("durationFrames", project.composition.durationFrames)
            put("backgroundArgb", project.composition.backgroundArgb)
        })
        put("selectedLayerId", project.selectedLayerId)
        put("playheadFrame", project.playheadFrame)
        put("layers", JSONArray().apply { project.layers.forEach { put(encodeLayer(it)) } })
    }.toString()

    fun decode(json: String): EditorProject {
        val root = JSONObject(json)
        val version = root.optInt("schemaVersion", 1)
        require(version <= EditorProject.CURRENT_SCHEMA) { "Project was created by a newer editor" }
        require(version >= 1) { "Unsupported project version" }
        val c = root.getJSONObject("composition")
        val composition = Composition(
            width = c.getInt("width"), height = c.getInt("height"),
            frameRate = c.getInt("frameRate"), durationFrames = c.getInt("durationFrames"),
            backgroundArgb = c.optLong("backgroundArgb", 0xFF171923)
        )
        val layersJson = root.optJSONArray("layers") ?: JSONArray()
        val layers = (0 until layersJson.length()).map { decodeLayer(layersJson.getJSONObject(it)) }
        val playhead = root.optInt("playheadFrame", 0).coerceIn(0, composition.durationFrames - 1)
        return EditorProject(
            id = root.optString("id", UUID.randomUUID().toString()),
            name = root.optString("name", "Untitled Project").ifBlank { "Untitled Project" },
            composition = composition, layers = layers,
            selectedLayerId = root.optString("selectedLayerId").takeIf { it.isNotBlank() && layers.any { l -> l.id == it } },
            playheadFrame = playhead, schemaVersion = version
        )
    }

    private fun encodeLayer(layer: EditorLayer) = JSONObject().apply {
        put("id", layer.id); put("name", layer.name); put("kind", layer.kind.name)
        put("visible", layer.visible); put("locked", layer.locked); put("text", layer.text)
        put("fillArgb", layer.fillArgb)
        put("transform", JSONObject().apply {
            put("x", layer.transform.position.x); put("y", layer.transform.position.y)
            put("scaleX", layer.transform.scale.x); put("scaleY", layer.transform.scale.y)
            put("rotation", layer.transform.rotation); put("opacity", layer.transform.opacity)
            put("anchorX", layer.transform.anchor.x); put("anchorY", layer.transform.anchor.y)
        })
        put("tracks", JSONArray().apply { layer.tracks.forEach { track ->
            put(JSONObject().apply {
                put("property", track.property)
                put("keyframes", JSONArray().apply { track.keyframes.forEach { frame ->
                    put(JSONObject().put("frame", frame.frame).put("value", frame.value).put("interpolation", frame.interpolation.name))
                } })
            })
        } })
    }

    private fun decodeLayer(o: JSONObject): EditorLayer {
        val t = o.optJSONObject("transform") ?: JSONObject()
        val tracksJson = o.optJSONArray("tracks") ?: JSONArray()
        val tracks = (0 until tracksJson.length()).map { i ->
            val track = tracksJson.getJSONObject(i)
            val frames = track.optJSONArray("keyframes") ?: JSONArray()
            PropertyTrack(track.getString("property"), (0 until frames.length()).map { j ->
                val f = frames.getJSONObject(j)
                Keyframe(f.getInt("frame"), f.getDouble("value").toFloat(),
                    runCatching { Interpolation.valueOf(f.optString("interpolation", "LINEAR")) }.getOrDefault(Interpolation.LINEAR))
            })
        }
        return EditorLayer(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            name = o.optString("name", "Layer").ifBlank { "Layer" },
            kind = runCatching { LayerKind.valueOf(o.optString("kind", "SHAPE")) }.getOrDefault(LayerKind.SHAPE),
            visible = o.optBoolean("visible", true), locked = o.optBoolean("locked", false),
            transform = Transform(
                position = Vec2(t.optDouble("x", 0.0).toFloat(), t.optDouble("y", 0.0).toFloat()),
                scale = Vec2(t.optDouble("scaleX", 1.0).toFloat(), t.optDouble("scaleY", 1.0).toFloat()),
                rotation = t.optDouble("rotation", 0.0).toFloat(),
                opacity = t.optDouble("opacity", 1.0).toFloat(),
                anchor = Vec2(t.optDouble("anchorX", 0.0).toFloat(), t.optDouble("anchorY", 0.0).toFloat())
            ).normalized(),
            tracks = tracks, text = o.optString("text"), fillArgb = o.optLong("fillArgb", 0xFF6688FF)
        )
    }
}

/** Atomic save: write and fsync a sibling temp file, then replace the destination. */
object ProjectFileStore {
    fun save(destination: File, project: EditorProject) {
        val parent = destination.absoluteFile.parentFile
            ?: throw IllegalArgumentException("Project destination has no parent directory")
        if (!parent.exists() && !parent.mkdirs()) throw IllegalStateException("Cannot create project directory")
        val temp = File(parent, destination.name + ".tmp")
        try {
            FileOutputStream(temp).use { fileStream ->
                fileStream.write(ProjectCodec.encode(project).toByteArray(Charsets.UTF_8))
                fileStream.flush()
                fileStream.fd.sync()
            }
            try {
                Files.move(temp.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    fun load(source: File): EditorProject = ProjectCodec.decode(source.readText(Charsets.UTF_8))
}
