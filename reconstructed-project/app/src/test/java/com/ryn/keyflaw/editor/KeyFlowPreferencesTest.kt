package com.ryn.keyflaw.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyFlowPreferencesTest {
    @Test
    fun preferencesRoundTripWithCustomPresets() {
        val value = KeyFlowPreferences(
            amount = -72,
            options = KeyFlowOptions(
                curve = KeyFlowCurve.SINE,
                anchor = KeyFlowAnchor.PLAYHEAD,
                effect = KeyFlowEffect.CASCADE,
                cascadeFrames = 8,
                scope = KeyFlowScope.ALL_UNLOCKED_LAYERS
            ),
            customPresets = listOf(
                KeyFlowPreset(
                    "My timing",
                    42,
                    KeyFlowOptions(curve = KeyFlowCurve.CUBIC, anchor = KeyFlowAnchor.CENTER)
                )
            )
        )
        assertEquals(value, KeyFlowPreferencesCodec.decode(KeyFlowPreferencesCodec.encode(value)))
    }

    @Test
    fun unknownSettingsFallBackToSafeDefaults() {
        val decoded = KeyFlowPreferencesCodec.decode(
            """{"schemaVersion":1,"amount":900,"options":{"curve":"UNKNOWN","anchor":"UNKNOWN","effect":"UNKNOWN","cascadeFrames":99}}"""
        )
        assertEquals(100, decoded.amount)
        assertEquals(KeyFlowCurve.POWER, decoded.options.curve)
        assertEquals(KeyFlowAnchor.RANGE_EDGES, decoded.options.anchor)
        assertEquals(KeyFlowEffect.STANDARD, decoded.options.effect)
        assertEquals(24, decoded.options.cascadeFrames)
        assertEquals(KeyFlowScope.SELECTED_LAYER, decoded.options.scope)
    }

    @Test
    fun customPresetNamesAreCaseInsensitiveAndCanBeRemoved() {
        var prefs = KeyFlowPreferences()
        prefs = KeyFlowPreferencesCodec.savePreset(prefs, KeyFlowPreset("Glow", 55, KeyFlowOptions()))
        prefs = KeyFlowPreferencesCodec.savePreset(prefs, KeyFlowPreset("glow", -55, KeyFlowOptions(curve = KeyFlowCurve.SINE)))
        assertEquals(1, prefs.customPresets.size)
        assertEquals("glow", prefs.customPresets.single().name)
        prefs = KeyFlowPreferencesCodec.removePreset(prefs, "glow")
        assertTrue(prefs.customPresets.isEmpty())
    }
}
