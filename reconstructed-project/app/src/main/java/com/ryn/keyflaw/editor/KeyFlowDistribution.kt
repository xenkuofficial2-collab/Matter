package com.ryn.keyflaw.editor

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Native KeyFlow-style keyframe timing distribution.
 *
 * This works on the editor's immutable project model. It does not load,
 * interpret, or execute an After Effects JSX/CEP panel.
 */
object KeyFlowDistribution {
    /**
     * Redistribute selected key times on [layer].
     *
     * A null selectedFrames value means all key times. An empty set means no keys.
     * With a non-empty set, unselected keys are fixed anchors. Easing, values,
     * and property identity are preserved.
     *
     * All selected times share one curve based on the selected range. Per
     * track, selected runs are constrained between neighbouring fixed keys.
     * This prevents a compressed key from crossing an unselected anchor.
     */
    fun apply(
        layer: EditorLayer,
        sliderValue: Int,
        durationFrames: Int,
        selectedFrames: Set<Int>? = null
    ): EditorLayer {
        require(sliderValue in -100..100) { "KeyFlow amount must be between -100 and 100." }
        require(durationFrames >= 1) { "Composition duration must be positive." }

        if (layer.locked || sliderValue == 0) return layer

        val allFrames = layer.tracks.flatMap { track -> track.keyframes.map { it.frame } }
        if (allFrames.isEmpty()) return layer
        require(allFrames.all { it in 0 until durationFrames }) {
            "A keyframe lies outside the composition duration."
        }

        val allFrameSet = allFrames.toSet()
        val targets = (selectedFrames ?: allFrameSet).intersect(allFrameSet)
        if (targets.isEmpty()) return layer
        val selectedTimes = targets.sorted()
        if (selectedTimes.size < 2) return layer

        val firstFrame = selectedTimes.first()
        val lastFrame = selectedTimes.last()
        val span = lastFrame - firstFrame
        if (span <= 0) return layer

        val strength = abs(sliderValue) / 100.0
        val exponent = 1.0 + strength * 3.0

        fun mapFrame(frame: Int): Double {
            val t = (frame - firstFrame).toDouble() / span.toDouble()
            val curved = if (sliderValue > 0) t.pow(exponent) else 1.0 - (1.0 - t).pow(exponent)
            return firstFrame + curved * span
        }

        val redistributedTracks = layer.tracks.map { track ->
            val keys = track.keyframes
            if (keys.isEmpty()) {
                track
            } else {
                val result = keys.toMutableList()
                var index = 0
                while (index < keys.size) {
                    if (keys[index].frame !in targets) {
                        index++
                        continue
                    }

                    val runStart = index
                    while (index < keys.size && keys[index].frame in targets) index++
                    val runEnd = index

                    // Keep every unselected key fixed and allocate selected keys
                    // only inside the free interval between those fixed anchors.
                    val lowerBound = if (runStart > 0) keys[runStart - 1].frame + 1 else 0
                    val upperBound = if (runEnd < keys.size) keys[runEnd].frame - 1 else durationFrames - 1

                    val desired = (runStart until runEnd).map { mapFrame(keys[it].frame) }
                    val allocated = allocateStrictFrames(desired, lowerBound, upperBound)
                    for (offset in allocated.indices) {
                        val keyIndex = runStart + offset
                        result[keyIndex] = keys[keyIndex].copy(frame = allocated[offset])
                    }
                }
                track.copy(keyframes = result)
            }
        }
        return layer.copy(tracks = redistributedTracks)
    }

    /**
     * Quantize desired times to unique frames inside a bounded interval.
     * Keys remain strictly increasing and fixed anchors are never crossed.
     */
    private fun allocateStrictFrames(
        desiredFrames: List<Double>,
        lowerBound: Int,
        upperBound: Int
    ): List<Int> {
        if (desiredFrames.isEmpty()) return emptyList()
        require(upperBound - lowerBound + 1 >= desiredFrames.size) {
            "The selected keys cannot fit between the unselected anchor keys."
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
}
