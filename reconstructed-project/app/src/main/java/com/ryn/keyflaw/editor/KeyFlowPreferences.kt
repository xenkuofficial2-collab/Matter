package com.ryn.keyflaw.editor

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class KeyFlowPreset(
    val name: String,
    val amount: Int,
    val options: KeyFlowOptions
) {
    init {
        require(name.isNotBlank())
        require(amount in -100..100)
    }
}

data class KeyFlowPreferences(
    val amount: Int = 0,
    val options: KeyFlowOptions = KeyFlowOptions(),
    val customPresets: List<KeyFlowPreset> = emptyList()
) {
    init { require(amount in -100..100) }
}

object KeyFlowPresetCatalog {
    val builtIn: List<KeyFlowPreset> = listOf(
        KeyFlowPreset("Classic", 55, KeyFlowOptions()),
        KeyFlowPreset("Soft sine", 40, KeyFlowOptions(curve = KeyFlowCurve.SINE)),
        KeyFlowPreset("Center pull", 65, KeyFlowOptions(anchor = KeyFlowAnchor.CENTER)),
        KeyFlowPreset("Playhead anchor", 55, KeyFlowOptions(anchor = KeyFlowAnchor.PLAYHEAD)),
        KeyFlowPreset("Ripple range", 55, KeyFlowOptions(effect = KeyFlowEffect.RIPPLE)),
        KeyFlowPreset("Cascade", 60, KeyFlowOptions(curve = KeyFlowCurve.SMOOTHSTEP, effect = KeyFlowEffect.CASCADE, cascadeFrames = 5))
    )
}

object KeyFlowPreferencesCodec {
    private const val CURRENT_VERSION = 1

    fun encode(preferences: KeyFlowPreferences): String = JSONObject().apply {
        put("schemaVersion", CURRENT_VERSION)
        put("amount", preferences.amount)
        put("options", encodeOptions(preferences.options))
        put("customPresets", JSONArray().apply {
            preferences.customPresets.forEach { put(encodePreset(it)) }
        })
    }.toString()

    fun decode(json: String): KeyFlowPreferences {
        val root = JSONObject(json)
        val version = root.optInt("schemaVersion", 1)
        require(version in 1..CURRENT_VERSION) { "Unsupported KeyFlow settings version." }
        val options = decodeOptions(root.optJSONObject("options") ?: JSONObject())
        val presetsJson = root.optJSONArray("customPresets") ?: JSONArray()
        val presets = (0 until presetsJson.length()).mapNotNull { index ->
            runCatching { decodePreset(presetsJson.getJSONObject(index)) }.getOrNull()
        }.distinctBy { it.name.lowercase() }.take(24)
        return KeyFlowPreferences(
            amount = root.optInt("amount", 0).coerceIn(-100, 100),
            options = options,
            customPresets = presets
        )
    }

    fun savePreset(preferences: KeyFlowPreferences, preset: KeyFlowPreset): KeyFlowPreferences {
        val updated = preferences.customPresets.filterNot { it.name.equals(preset.name, ignoreCase = true) } + preset
        return preferences.copy(customPresets = updated.takeLast(24))
    }

    fun removePreset(preferences: KeyFlowPreferences, name: String): KeyFlowPreferences =
        preferences.copy(customPresets = preferences.customPresets.filterNot { it.name == name })

    private fun encodeOptions(options: KeyFlowOptions) = JSONObject().apply {
        put("curve", options.curve.name)
        put("anchor", options.anchor.name)
        put("effect", options.effect.name)
        put("cascadeFrames", options.cascadeFrames)
        put("scope", options.scope.name)
    }

    private fun decodeOptions(json: JSONObject) = KeyFlowOptions(
        curve = enumOrDefault(json.optString("curve"), KeyFlowCurve.POWER),
        anchor = enumOrDefault(json.optString("anchor"), KeyFlowAnchor.RANGE_EDGES),
        effect = enumOrDefault(json.optString("effect"), KeyFlowEffect.STANDARD),
        cascadeFrames = json.optInt("cascadeFrames", 3).coerceIn(0, 24),
        scope = enumOrDefault(json.optString("scope"), KeyFlowScope.SELECTED_LAYER)
    )

    private fun encodePreset(preset: KeyFlowPreset) = JSONObject().apply {
        put("name", preset.name)
        put("amount", preset.amount)
        put("options", encodeOptions(preset.options))
    }

    private fun decodePreset(json: JSONObject): KeyFlowPreset = KeyFlowPreset(
        name = json.optString("name").trim(),
        amount = json.optInt("amount", 0).coerceIn(-100, 100),
        options = decodeOptions(json.optJSONObject("options") ?: JSONObject())
    )

    private inline fun <reified T : Enum<T>> enumOrDefault(value: String, fallback: T): T =
        runCatching { enumValueOf<T>(value) }.getOrDefault(fallback)
}

/** Atomic app-private preferences storage for KeyFlow options and user presets. */
object KeyFlowPreferencesStore {
    fun load(file: File): KeyFlowPreferences {
        if (!file.exists()) return KeyFlowPreferences()
        return KeyFlowPreferencesCodec.decode(file.readText(Charsets.UTF_8))
    }

    fun save(file: File, preferences: KeyFlowPreferences) {
        val parent = file.absoluteFile.parentFile
            ?: throw IllegalArgumentException("KeyFlow settings file has no parent directory.")
        if (!parent.exists() && !parent.mkdirs()) throw IllegalStateException("Cannot create KeyFlow settings directory.")
        val temporary = File(parent, file.name + ".tmp")
        try {
            FileOutputStream(temporary).use { output ->
                output.write(KeyFlowPreferencesCodec.encode(preferences).toByteArray(Charsets.UTF_8))
                output.flush()
                output.fd.sync()
            }
            try {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }
}
