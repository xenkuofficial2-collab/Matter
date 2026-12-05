package com.ryn.keyflaw.editor

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

enum class KeyFlowCurve { POWER, CUBIC, SINE, SMOOTHSTEP, LINEAR }
enum class KeyFlowAnchor { RANGE_EDGES, CENTER, PLAYHEAD }
enum class KeyFlowEffect { STANDARD, RIPPLE, CASCADE }
enum class KeyFlowScope { SELECTED_LAYER, ALL_UNLOCKED_LAYERS }

data class KeyframeAddress(val property: String, val frame: Int) {
    init {
        require(property.isNotBlank()) { "Keyframe property is required." }
        require(frame >= 0) { "Keyframe frame cannot be negative." }
    }
}

data class KeyFlowOptions(
    val curve: KeyFlowCurve = KeyFlowCurve.POWER,
    val anchor: KeyFlowAnchor = KeyFlowAnchor.RANGE_EDGES,
    val effect: KeyFlowEffect = KeyFlowEffect.STANDARD,
    val cascadeFrames: Int = 3,
    val scope: KeyFlowScope = KeyFlowScope.SELECTED_LAYER
) {
    init { require(cascadeFrames in 0..24) { "Cascade offset must be between 0 and 24 frames." } }
}

/**
 * Native KeyFlow timing engine.
 *
 * A null selection means all keys on the supplied layer. A non-null selection
 * identifies individual property/time pairs, not merely shared frame numbers.
 * The engine is immutable: each preview is calculated from the same caller-
 * supplied source layer, so repeatedly moving the slider never compounds.
 */
object KeyFlowDistribution {
    fun apply(
        layer: EditorLayer,
        sliderValue: Int,
        durationFrames: Int,
        selectedKeys: Set<KeyframeAddress>? = null,
        options: KeyFlowOptions = KeyFlowOptions(),
        playheadFrame: Int = 0
    ): EditorLayer {
        require(sliderValue in -100..100) { "KeyFlow amount must be between -100 and 100." }
        require(durationFrames >= 1) { "Composition duration must be positive." }
        require(playheadFrame >= 0) { "Playhead frame cannot be negative." }
        if (layer.locked || sliderValue == 0) return layer

        val existingAddresses = layer.tracks.flatMap { track ->
            track.keyframes.map { KeyframeAddress(track.property, it.frame) }
        }.toSet()
        require(existingAddresses.all { it.frame in 0 until durationFrames }) {
            "A keyframe lies outside the composition duration."
        }

        val targets = (selectedKeys ?: existingAddresses).intersect(existingAddresses)
        if (targets.isEmpty()) return layer
        val selectedTimes = targets.map { it.frame }.distinct().sorted()
        // Both endpoints of a two-key range are anchors; there is no interior
        // spacing to change. Keeping this a no-op avoids a misleading success.
        if (selectedTimes.size < 3) return layer

        val firstFrame = selectedTimes.first()
        val lastFrame = selectedTimes.last()
        if (firstFrame == lastFrame) return layer

        val pivot = when (options.anchor) {
            KeyFlowAnchor.RANGE_EDGES -> null
            KeyFlowAnchor.CENTER -> (firstFrame + lastFrame) / 2.0
            KeyFlowAnchor.PLAYHEAD -> playheadFrame.toDouble().coerceIn(firstFrame.toDouble(), lastFrame.toDouble())
        }

        fun mapFrame(frame: Int): Double {
            if (pivot == null) {
                val t = (frame - firstFrame).toDouble() / (lastFrame - firstFrame).toDouble()
                return firstFrame + mapNormalized(t, sliderValue, options.curve) * (lastFrame - firstFrame)
            }
            val distanceToEdge = if (frame < pivot) pivot - firstFrame else lastFrame - pivot
            if (distanceToEdge <= 0.0) return pivot
            val sideSign = if (frame < pivot) -1.0 else 1.0
            val normalizedDistance = (abs(frame - pivot) / distanceToEdge).coerceIn(0.0, 1.0)
            val mappedDistance = mapNormalized(normalizedDistance, sliderValue, options.curve) * distanceToEdge
            return pivot + sideSign * mappedDistance
        }

        val redistributedTracks = layer.tracks.map { track ->
            val keys = track.keyframes
            if (keys.isEmpty()) return@map track

            val selectedIndices = keys.indices.filter { index ->
                KeyframeAddress(track.property, keys[index].frame) in targets
            }
            if (selectedIndices.isEmpty()) return@map track

            when (options.effect) {
                KeyFlowEffect.RIPPLE -> {
                    // Ripple retimes every key in the selected time window on
                    // any touched property track. Keys outside that window stay fixed.
                    val runStart = keys.indexOfFirst { it.frame >= firstFrame }.let { if (it < 0) return@map track else it }
                    val runEnd = keys.indexOfLast { it.frame <= lastFrame } + 1
                    if (runEnd <= runStart) {
                        track
                    } else {
                        val lower = if (runStart > 0) keys[runStart - 1].frame + 1 else 0
                        val upper = if (runEnd < keys.size) keys[runEnd].frame - 1 else durationFrames - 1
                        val desired = (runStart until runEnd).map { index -> mapFrame(keys[index].frame) }
                        val allocated = allocateStrictFrames(desired, lower, upper)
                        val result = keys.toMutableList()
                        for (offset in allocated.indices) {
                            val keyIndex = runStart + offset
                            result[keyIndex] = keys[keyIndex].copy(frame = allocated[offset])
                        }
                        track.copy(keyframes = result)
                    }
                }
                KeyFlowEffect.STANDARD, KeyFlowEffect.CASCADE -> {
                    val result = keys.toMutableList()
                    val selectedRank = selectedTimes.withIndex().associate { it.value to it.index }
                    var index = 0
                    while (index < keys.size) {
                        if (KeyframeAddress(track.property, keys[index].frame) !in targets) {
                            index++
                            continue
                        }
                        val runStart = index
                        while (index < keys.size && KeyframeAddress(track.property, keys[index].frame) in targets) index++
                        val runEnd = index

                        val lowerBound = if (runStart > 0) keys[runStart - 1].frame + 1 else 0
                        val upperBound = if (runEnd < keys.size) keys[runEnd].frame - 1 else durationFrames - 1
                        val desired = (runStart until runEnd).map { keyIndex ->
                            val originalFrame = keys[keyIndex].frame
                            var mapped = mapFrame(originalFrame)
                            if (options.effect == KeyFlowEffect.CASCADE && options.cascadeFrames > 0) {
                                val rank = selectedRank[originalFrame] ?: 0
                                val normalizedRank = rank.toDouble() / (selectedTimes.size - 1).coerceAtLeast(1)
                                // Smoothly stagger interior keys while keeping the range endpoints stable.
                                val wave = sin(PI * normalizedRank)
                                val direction = if (sliderValue > 0) 1.0 else -1.0
                                mapped += direction * options.cascadeFrames * wave
                            }
                            mapped
                        }
                        val allocated = allocateStrictFrames(desired, lowerBound, upperBound)
                        for (offset in allocated.indices) {
                            val keyIndex = runStart + offset
                            result[keyIndex] = keys[keyIndex].copy(frame = allocated[offset])
                        }
                    }
                    track.copy(keyframes = result)
                }
            }
        }
        return layer.copy(tracks = redistributedTracks)
    }

    /**
     * Apply KeyFlow to the active layer or every unlocked layer in one
     * immutable project snapshot. Explicit property/frame selections are
     * matched on every in-scope layer; a null selection means all keys.
     */
    fun applyToProject(
        project: EditorProject,
        sliderValue: Int,
        selectedLayerId: String?,
        selectedKeys: Set<KeyframeAddress>? = null,
        options: KeyFlowOptions = KeyFlowOptions(),
        playheadFrame: Int = project.playheadFrame
    ): EditorProject {
        val duration = project.composition.durationFrames
        val activeIds = when (options.scope) {
            KeyFlowScope.SELECTED_LAYER -> setOfNotNull(selectedLayerId)
            KeyFlowScope.ALL_UNLOCKED_LAYERS -> project.layers.filterNot { it.locked }.map { it.id }.toSet()
        }
        val updatedLayers = project.layers.map { layer ->
            if (layer.id !in activeIds) layer
            else apply(layer, sliderValue, duration, selectedKeys, options, playheadFrame)
        }
        return project.copy(
            layers = updatedLayers,
            playheadFrame = playheadFrame.coerceIn(0, duration - 1)
        )
    }

    /**
     * Reverse selected animation values while leaving their timeline slots in
     * place. Temporal ease direction is mirrored with the reversed values.
     */
    fun reverseValues(
        layer: EditorLayer,
        selectedKeys: Set<KeyframeAddress>? = null
    ): EditorLayer {
        if (layer.locked) return layer
        val all = layer.tracks.flatMap { track ->
            track.keyframes.map { KeyframeAddress(track.property, it.frame) }
        }.toSet()
        val targets = (selectedKeys ?: all).intersect(all)
        if (targets.isEmpty()) return layer

        val tracks = layer.tracks.map { track ->
            val indices = track.keyframes.indices.filter { index ->
                KeyframeAddress(track.property, track.keyframes[index].frame) in targets
            }
            if (indices.size < 2) {
                track
            } else {
                val reversed = indices.map { track.keyframes[it] }.reversed()
                val result = track.keyframes.toMutableList()
                indices.forEachIndexed { offset, keyIndex ->
                    val source = reversed[offset]
                    result[keyIndex] = result[keyIndex].copy(
                        value = source.value,
                        interpolation = source.interpolation.reversedForPlayback()
                    )
                }
                track.copy(keyframes = result)
            }
        }
        return layer.copy(tracks = tracks)
    }

    /** The exact normalized curve used by the power/sine/smooth/linear modes. */
    fun mapNormalized(value: Double, sliderValue: Int, curve: KeyFlowCurve): Double {
        val t = value.coerceIn(0.0, 1.0)
        if (sliderValue == 0 || curve == KeyFlowCurve.LINEAR) return t
        val strength = abs(sliderValue) / 100.0

        fun forward(x: Double): Double = when (curve) {
            KeyFlowCurve.POWER -> x.pow(1.0 + 3.0 * strength)
            KeyFlowCurve.CUBIC -> x.pow(1.0 + 2.0 * strength)
            KeyFlowCurve.SINE -> x + (1.0 - cos(x * PI / 2.0) - x) * strength
            KeyFlowCurve.SMOOTHSTEP -> x + (x * x * (3.0 - 2.0 * x) - x) * strength
            KeyFlowCurve.LINEAR -> x
        }

        return if (sliderValue > 0) forward(t) else 1.0 - forward(1.0 - t)
    }

    private fun allocateStrictFrames(
        desiredFrames: List<Double>,
        lowerBound: Int,
        upperBound: Int
    ): List<Int> {
        if (desiredFrames.isEmpty()) return emptyList()
        require(upperBound - lowerBound + 1 >= desiredFrames.size) {
            "There are not enough free frames between the fixed keyframe anchors."
        }
        val result = ArrayList<Int>(desiredFrames.size)
        var previous = lowerBound - 1
        desiredFrames.forEachIndexed { index, desired ->
            val lower = maxOf(lowerBound, previous + 1)
            val upper = upperBound - (desiredFrames.size - index - 1)
            val frame = desired.roundToInt().coerceIn(lower, upper)
            result += frame
            previous = frame
        }
        return result
    }

    private fun Interpolation.reversedForPlayback(): Interpolation = when (this) {
        Interpolation.EASE_IN -> Interpolation.EASE_OUT
        Interpolation.EASE_OUT -> Interpolation.EASE_IN
        else -> this
    }
}
