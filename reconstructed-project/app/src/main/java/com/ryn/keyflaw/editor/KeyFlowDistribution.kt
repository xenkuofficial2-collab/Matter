package com.ryn.keyflaw.editor

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Native KeyFlow-style keyframe timing distribution.
 *
 * This works on the editor's own immutable project model. It does not load,
 * interpret, or execute an After Effects JSX/CEP panel.
 */
object KeyFlowDistribution {
    /**
     * Redistribute every key on [layer] using the original frame positions.
     *
     * Positive values use KeyFlow's right-labelled power curve (t^p);
     * negative values use its mirrored left-labelled curve (1 - (1-t)^p).
     * Keyframe values and interpolation modes are preserved.
     *
     * Frame positions are integral in the native editor, so quantization is
     * made strictly monotonic per property track to avoid duplicate keys.
     */
    fun apply(layer: EditorLayer, sliderValue: Int, durationFrames: Int): EditorLayer {
        require(sliderValue in -100..100) { "KeyFlow amount must be between -100 and 100." }
        require(durationFrames >= 1) { "Composition duration must be positive." }

        if (layer.locked || sliderValue == 0) return layer

        val allFrames = layer.tracks.flatMap { track -> track.keyframes.map { it.frame } }
        if (allFrames.size < 2) return layer
        require(allFrames.all { it in 0 until durationFrames }) {
            "A keyframe lies outside the composition duration."
        }

        val firstFrame = allFrames.minOrNull() ?: return layer
        val lastFrame = allFrames.maxOrNull() ?: return layer
        val span = lastFrame - firstFrame
        if (span <= 0) return layer

        val strength = abs(sliderValue) / 100.0
        val exponent = 1.0 + strength * 3.0

        fun mapFrame(frame: Int): Double {
            val t = (frame - firstFrame).toDouble() / span.toDouble()
            val curved = if (sliderValue > 0) {
                t.pow(exponent)
            } else {
                1.0 - (1.0 - t).pow(exponent)
            }
            return firstFrame + curved * span
        }

        val tracks = layer.tracks.map { track ->
            if (track.keyframes.isEmpty()) {
                track
            } else {
                val desired = track.keyframes.map { mapFrame(it.frame) }
                val allocated = allocateStrictFrames(desired, firstFrame, lastFrame)
                track.copy(
                    keyframes = track.keyframes.mapIndexed { index, keyframe ->
                        keyframe.copy(frame = allocated[index])
                    }
                )
            }
        }
        return layer.copy(tracks = tracks)
    }

    /**
     * Map floating-point times back to integer frames while retaining order.
     * When several compressed keys round to the same frame, later keys are
     * moved to the nearest available frame without changing their ordering.
     */
    private fun allocateStrictFrames(
        desiredFrames: List<Double>,
        firstFrame: Int,
        lastFrame: Int
    ): List<Int> {
        if (desiredFrames.isEmpty()) return emptyList()
        if (desiredFrames.size == 1) {
            return listOf(desiredFrames.single().roundToInt().coerceIn(firstFrame, lastFrame))
        }

        require(lastFrame - firstFrame + 1 >= desiredFrames.size) {
            "There are more keys on a track than distinct frames in its time range."
        }

        val result = ArrayList<Int>(desiredFrames.size)
        var previous = firstFrame - 1
        desiredFrames.forEachIndexed { index, desired ->
            val lower = maxOf(firstFrame, previous + 1)
            val upper = lastFrame - (desiredFrames.size - index - 1)
            val frame = desired.roundToInt().coerceIn(lower, upper)
            result += frame
            previous = frame
        }
        return result
    }
}
