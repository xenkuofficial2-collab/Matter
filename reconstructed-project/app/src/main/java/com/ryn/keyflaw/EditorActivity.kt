package com.ryn.keyflaw

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.widget.FrameLayout
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.ryn.keyflaw.editor.EditorLayer
import com.ryn.keyflaw.editor.EditorProject
import com.ryn.keyflaw.editor.Interpolation
import com.ryn.keyflaw.editor.KeyFlowAnchor
import com.ryn.keyflaw.editor.KeyFlowCurve
import com.ryn.keyflaw.editor.KeyFlowDistribution
import com.ryn.keyflaw.editor.KeyFlowEffect
import com.ryn.keyflaw.editor.KeyFlowOptions
import com.ryn.keyflaw.editor.KeyFlowScope
import com.ryn.keyflaw.editor.KeyFlowPreset
import com.ryn.keyflaw.editor.KeyFlowPresetCatalog
import com.ryn.keyflaw.editor.KeyFlowPreferences
import com.ryn.keyflaw.editor.KeyFlowPreferencesCodec
import com.ryn.keyflaw.editor.KeyFlowPreferencesStore
import com.ryn.keyflaw.editor.KeyframeAddress
import com.ryn.keyflaw.editor.Keyframe
import com.ryn.keyflaw.editor.LayerKind
import com.ryn.keyflaw.editor.ProjectFileStore
import com.ryn.keyflaw.editor.ProjectHistory
import com.ryn.keyflaw.editor.PropertyTrack
import com.ryn.keyflaw.editor.Transform
import com.ryn.keyflaw.editor.Vec2
import java.io.File
import java.util.UUID

/**
 * First native editor milestone: functional shape/text layers, transforms,
 * selection, visibility, timeline scrubbing, transform keyframes, native KeyFlow timing, undo/redo and save.
 * Unsupported advanced operations are intentionally not represented as working.
 */
class EditorActivity : Activity() {
    private val bg = 0xFF10131B.toInt()
    private val panel = 0xFF1A1F2B.toInt()
    private val panelRaised = 0xFF242B3A.toInt()
    private val accent = 0xFF8A9BFF.toInt()
    private val text = 0xFFF1F3FA.toInt()
    private val muted = 0xFF9AA4B8.toInt()
    private val projectFile by lazy { File(filesDir, "editor-project-v1.json") }
    private val keyFlowPreferencesFile by lazy { File(filesDir, "keyflow-settings-v1.json") }
    private lateinit var history: ProjectHistory
    private lateinit var root: LinearLayout
    private lateinit var preview: PreviewView
    private var project = EditorProject()
    private var selectedId: String? = null
    private var playhead = 0
    private var isPlaying = false
    private lateinit var frameCounter: TextView
    private lateinit var timelineSeekBar: SeekBar
    private lateinit var playButton: Button
    private lateinit var keyframeTracksContainer: LinearLayout
    private lateinit var keyFlowStatus: TextView
    private lateinit var keyFlowSlider: SeekBar
    private var keyFlowAmount: Int = 0
    private var keyFlowSelection: Set<KeyframeAddress>? = null
    private var activeProperty: String? = null
    private var keyFlowSessionBase: EditorProject? = null
    private var keyFlowSessionSelection: Set<KeyframeAddress>? = null
    private var keyFlowPreferences: KeyFlowPreferences = KeyFlowPreferences()
    private val playbackHandler = Handler(Looper.getMainLooper())
    private val playbackTick = object : Runnable {
        override fun run() {
            if (!isPlaying) return
            val lastFrame = project.composition.durationFrames - 1
            if (playhead >= lastFrame) { stopPlayback(); return }
            playhead += 1
            project = project.copy(playheadFrame = playhead)
            if (::timelineSeekBar.isInitialized) timelineSeekBar.progress = playhead
            if (::frameCounter.isInitialized) frameCounter.text = "Frame $playhead / $lastFrame"
            refreshPreview()
            playbackHandler.postDelayed(this, (1000L / project.composition.frameRate).coerceAtLeast(1L))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        project = runCatching { if (projectFile.exists()) ProjectFileStore.load(projectFile) else EditorProject() }
            .getOrElse { Toast.makeText(this, "Could not open last project: ${it.message}", Toast.LENGTH_LONG).show(); EditorProject() }
        selectedId = project.selectedLayerId ?: project.layers.lastOrNull()?.id
        keyFlowPreferences = runCatching { KeyFlowPreferencesStore.load(keyFlowPreferencesFile) }.getOrElse { KeyFlowPreferences() }
        keyFlowAmount = 0
        keyFlowPreferences = keyFlowPreferences.copy(amount = 0)
        playhead = project.playheadFrame
        history = ProjectHistory(project)
        buildEditor()
    }

    private fun buildEditor() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        root.addView(topBar())
        root.addView(heading("COMPOSITION"))
        preview = PreviewView().apply { setBackgroundColor(0xFF090B10.toInt()) }
        root.addView(preview, LinearLayout.LayoutParams(-1, dp(220)).apply {
            topMargin = dp(8); bottomMargin = dp(10)
        })
        root.addView(heading("LAYERS"))
        root.addView(layerToolbar())
        val layersScroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(panel)
        }
        layersScroll.addView(layerList())
        root.addView(layersScroll, LinearLayout.LayoutParams(-1, dp(132)).apply {
            topMargin = dp(6); bottomMargin = dp(10)
        })
        root.addView(heading("TIMELINE"))
        root.addView(timelinePanel())
        root.addView(keyFlowPanel())
        root.addView(heading("TRANSFORM"))
        root.addView(transformPanel())
        val page = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(root, FrameLayout.LayoutParams(-1, -2))
        }
        setContentView(page)
        refreshPreview()
    }

    private fun topBar(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(label("KEYFLAW", 15f, accent, true), LinearLayout.LayoutParams(0, -2, 1f))
        addView(smallButton("Undo") { history.undo().also { applyHistoryState() } })
        addView(smallButton("Redo") { history.redo().also { applyHistoryState() } })
        addView(smallButton("Save") { saveProject() })
    }

    private fun layerToolbar() = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        addView(LinearLayout(this@EditorActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(smallButton("+ Shape") { addLayer(LayerKind.SHAPE) })
            addView(smallButton("+ Text") { addLayer(LayerKind.TEXT) })
            addView(smallButton("Duplicate") { duplicateSelected() })
            addView(smallButton("Edit Text") { editSelectedText() })
            addView(smallButton("Delete") { deleteSelected() })
        })
    }

    private fun layerList(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(8), dp(6), dp(8), dp(6))
        if (project.layers.isEmpty()) {
            addView(label("No layers yet. Add a shape or text layer above.", 13f, muted, false))
        }
        project.layers.asReversed().forEach { layer ->
            val row = LinearLayout(this@EditorActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(6), dp(4), dp(6))
                setBackgroundColor(if (layer.id == selectedId) panelRaised else panel)
                addView(smallButton(if (layer.visible) "◉" else "○") {
                    updateLayer(layer.id) { it.copy(visible = !it.visible) }
                })
                val nameView = label(layer.name, 13f, if (layer.id == selectedId) text else muted, layer.id == selectedId).apply {
                    setPadding(dp(8), dp(8), dp(4), dp(8))
                    setOnClickListener {
                        if (selectedId != layer.id) {
                            selectedId = layer.id
                            keyFlowSelection = null
                            clearKeyFlowSession()
                            refreshEditor()
                        }
                    }
                    setOnLongClickListener { renameLayer(layer); true }
                }
                addView(nameView, LinearLayout.LayoutParams(0, -2, 1f))
                addView(smallButton("↑") { reorderLayer(layer.id, 1) })
                addView(smallButton("↓") { reorderLayer(layer.id, -1) })
                addView(smallButton(if (layer.locked) "Unlock" else "Lock") {
                    updateLayer(layer.id) { it.copy(locked = !it.locked) }
                })
            }
            addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })
        }
    }

    private fun timelinePanel() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        setBackgroundColor(panel)
        frameCounter = label("Frame $playhead / ${project.composition.durationFrames - 1}", 12f, muted, true)
        addView(frameCounter)
        val scrubber = SeekBar(this@EditorActivity).apply {
            max = project.composition.durationFrames - 1
            progress = playhead
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) {
                        playhead = value
                        frameCounter.text = "Frame $playhead / ${project.composition.durationFrames - 1}"
                        refreshPreview()
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) { stopPlayback() }
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    project = project.copy(playheadFrame = playhead)
                    refreshEditor()
                }
            })
        }
        timelineSeekBar = scrubber
        addView(scrubber)
        val rowsScroll = ScrollView(this@EditorActivity).apply { isFillViewport = true; setBackgroundColor(panelRaised) }
        keyframeTracksContainer = LinearLayout(this@EditorActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        rowsScroll.addView(keyframeTracksContainer)
        addView(rowsScroll, LinearLayout.LayoutParams(-1, dp(180)))
        refreshKeyframeTrackRows()
        addView(LinearLayout(this@EditorActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            playButton = smallButton("Play") { togglePlayback() }
            addView(playButton)
            addView(smallButton("＋ Transform Keys") { addTransformKeyframes() })
            addView(smallButton("＋ Property") { addCustomPropertyTrack() })
        })
        addView(HorizontalScrollView(this@EditorActivity).apply {
            isHorizontalScrollBarEnabled = false
            addView(LinearLayout(this@EditorActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(smallButton("＋ Key") { addKeyframeToActiveProperty() })
                addView(smallButton("Delete keys") { deleteSelectedKeyframes() })
                addView(label("Tap marker to select/seek; tap name to edit value", 9f, muted, false).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(4), 0, 0, 0)
                })
            })
        })
    }

    /** Android layout matching upstream KeyFlow: centered title, L/slider/R row, status line. */
    private fun keyFlowPanel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        background = GradientDrawable().apply {
            setColor(panel)
            cornerRadius = dp(8).toFloat()
            setStroke(dp(1), 0xFF353D50.toInt())
        }
        addView(FrameLayout(this@EditorActivity).apply {
            addView(label("KeyFlow", 15f, text, true).apply {
                gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
            }, FrameLayout.LayoutParams(-1, dp(28), Gravity.CENTER))
            addView(label("⚙", 15f, muted, true).apply {
                gravity = Gravity.CENTER
                contentDescription = "KeyFlow options"
                setPadding(dp(8), 0, dp(4), 0)
                setOnClickListener { showKeyFlowOptionsDialog() }
            }, FrameLayout.LayoutParams(dp(36), dp(28), Gravity.END or Gravity.CENTER_VERTICAL))
        }, LinearLayout.LayoutParams(-1, dp(28)))
        addView(LinearLayout(this@EditorActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(label("L", 12f, muted, true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(dp(20), dp(34)).apply { marginEnd = dp(8) })
            keyFlowSlider = SeekBar(this@EditorActivity).apply {
                max = 200
                progress = 100 + keyFlowAmount
                splitTrack = false
                contentDescription = "KeyFlow timing distribution from left to right"
                progressTintList = android.content.res.ColorStateList.valueOf(accent)
                thumbTintList = android.content.res.ColorStateList.valueOf(accent)
                progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0xFF465064.toInt())
                setPadding(dp(4), 0, dp(4), 0)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        keyFlowAmount = value - 100
                        if (keyFlowSessionBase == null) beginKeyFlowSession()
                        applyKeyFlowPreview(keyFlowAmount)
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) { beginKeyFlowSession() }
                    override fun onStopTrackingTouch(seekBar: SeekBar?) { finishKeyFlowGesture() }
                })
            }
            addView(keyFlowSlider, LinearLayout.LayoutParams(0, dp(34), 1f))
            addView(label("R", 12f, muted, true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(dp(20), dp(34)).apply { marginStart = dp(8) })
        }, LinearLayout.LayoutParams(-1, dp(36)).apply {
            topMargin = dp(6)
            bottomMargin = dp(4)
        })
        keyFlowStatus = label(keyFlowReadyStatus(), 11f, muted, false).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(dp(2), dp(4), dp(2), dp(2))
        }
        addView(keyFlowStatus, LinearLayout.LayoutParams(-1, dp(24)))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(6)
            bottomMargin = dp(8)
        }
    }

    private fun keyFlowAvailableKeys(layer: EditorLayer?): Set<KeyframeAddress> =
        layer?.tracks?.flatMap { track -> track.keyframes.map { KeyframeAddress(track.property, it.frame) } }?.toSet().orEmpty()

    private fun keyFlowTargets(layer: EditorLayer?): Set<KeyframeAddress> {
        val available = keyFlowAvailableKeys(layer)
        return keyFlowSelection?.intersect(available) ?: available
    }

    private fun keyFlowScopedLayers(layers: List<EditorLayer> = project.layers): List<EditorLayer> =
        when (keyFlowPreferences.options.scope) {
            KeyFlowScope.SELECTED_LAYER -> layers.filter { it.id == selectedId }
            KeyFlowScope.ALL_UNLOCKED_LAYERS -> layers.filterNot { it.locked }
        }

    private fun keyFlowScopeTargetCount(): Int {
        val available = keyFlowScopedLayers().flatMap { keyFlowAvailableKeys(it) }.toSet()
        val targets = keyFlowSelection?.let { available.intersect(it) } ?: available
        return targets.map { it.frame }.distinct().size
    }

    private fun keyFlowReadyStatus(): String {
        val layer = selectedLayer() ?: return "Ready. Select keyframes to begin."
        val scoped = keyFlowScopedLayers()
        if (scoped.isEmpty()) return "No unlocked layers are available."
        if (keyFlowPreferences.options.scope == KeyFlowScope.SELECTED_LAYER && layer.locked) {
            return "Selected layer is locked."
        }
        val count = keyFlowScopeTargetCount()
        val scopeText = if (keyFlowPreferences.options.scope == KeyFlowScope.ALL_UNLOCKED_LAYERS) "all unlocked layers" else layer.name
        return when {
            count == 0 -> "Ready. Select keyframes to begin."
            count < 3 -> "Select at least three keyframe times."
            else -> "Ready on " + scopeText + ". Drag to redistribute."
        }
    }

    private fun updateKeyFlowStatus(message: String? = null) {
        if (::keyFlowStatus.isInitialized) keyFlowStatus.text = message ?: keyFlowReadyStatus()
        if (::keyframeTracksContainer.isInitialized) keyframeTracksContainer.invalidate()
    }

    private fun beginKeyFlowSession(): Boolean {
        val layer = selectedLayer() ?: run { updateKeyFlowStatus("Select a layer first."); return false }
        if (keyFlowPreferences.options.scope == KeyFlowScope.SELECTED_LAYER && layer.locked) {
            updateKeyFlowStatus("Unlock this layer before changing keyframes.")
            return false
        }
        if (keyFlowScopedLayers().isEmpty()) {
            updateKeyFlowStatus("No unlocked layers are available.")
            return false
        }
        if (keyFlowScopeTargetCount() < 3) {
            updateKeyFlowStatus("Select at least three keyframe times.")
            return false
        }
        if (keyFlowSessionBase == null) {
            keyFlowSessionBase = project
            keyFlowSessionSelection = keyFlowSelection?.toSet()
        }
        return true
    }

    private fun clearKeyFlowSession() {
        keyFlowSessionBase = null
        keyFlowSessionSelection = null
    }

    private fun remapKeyFlowSelection(old: EditorLayer, new: EditorLayer, selected: Set<KeyframeAddress>): Set<KeyframeAddress> {
        val moved = linkedSetOf<KeyframeAddress>()
        old.tracks.forEachIndexed { i, track ->
            val next = new.tracks.getOrNull(i) ?: return@forEachIndexed
            track.keyframes.zip(next.keyframes).forEach { (a, b) ->
                if (KeyframeAddress(track.property, a.frame) in selected) moved += KeyframeAddress(next.property, b.frame)
            }
        }
        return moved
    }

    private fun applyKeyFlowPreview(amount: Int) {
        val base = keyFlowSessionBase ?: return
        val id = selectedId ?: return
        val oldLayer = base.layers.firstOrNull { it.id == id } ?: return
        val updatedProject = runCatching {
            KeyFlowDistribution.applyToProject(
                base, amount, id, keyFlowSessionSelection, keyFlowPreferences.options, playhead
            )
        }.getOrElse {
            project = base.copy(playheadFrame = playhead)
            updateKeyFlowStatus("KeyFlow could not apply: " + (it.message ?: "invalid selection"))
            refreshPreview()
            return
        }
        project = updatedProject
        val newLayer = project.layers.firstOrNull { it.id == id } ?: oldLayer
        if (keyFlowSessionSelection != null) {
            keyFlowSelection = remapKeyFlowSelection(oldLayer, newLayer, keyFlowSessionSelection!!)
        }
        updateKeyFlowStatus(if (amount == 0) "Compression: 0% (Original spacing)"
            else "Compression: " + kotlin.math.abs(amount) + "% toward " + (if (amount > 0) "Right" else "Left"))
        refreshPreview()
    }

    private fun finishKeyFlowGesture() {
        if (keyFlowSessionBase == null) return
        if (project != history.current) history.commit(project)
        saveKeyFlowPreferences()
        updateKeyFlowStatus(if (keyFlowAmount == 0) "Original keyframe spacing restored."
            else "Keyframes redistributed. Press Undo to restore.")
    }

    private fun applyCurrentKeyFlow() {
        if (beginKeyFlowSession()) {
            applyKeyFlowPreview(keyFlowAmount)
            finishKeyFlowGesture()
        }
    }

    private fun resetKeyFlow() {
        val base = keyFlowSessionBase ?: run { updateKeyFlowStatus("There is no active adjustment to reset."); return }
        project = project.copy(layers = base.layers, playheadFrame = playhead)
        if (project != history.current) history.commit(project)
        keyFlowSelection = keyFlowSessionSelection
        clearKeyFlowSession()
        keyFlowAmount = 0
        keyFlowPreferences = keyFlowPreferences.copy(amount = 0)
        keyFlowSlider.progress = 100
        saveKeyFlowPreferences()
        refreshPreview()
        updateKeyFlowStatus("Original keyframe spacing restored.")
    }

    private fun reverseSelectedKeyframes() {
        val layer = selectedLayer() ?: return
        if (layer.locked) { updateKeyFlowStatus("Unlock this layer before reversing keys."); return }
        val reversed = KeyFlowDistribution.reverseValues(layer, keyFlowSelection)
        if (reversed == layer) { updateKeyFlowStatus("Select two or more keys on a property track."); return }
        clearKeyFlowSession()
        commit(project.copy(layers = project.layers.map { if (it.id == layer.id) reversed else it }))
        refreshEditor()
        updateKeyFlowStatus("Selected keyframe values reversed. Press Undo to restore.")
    }

    private fun selectAllKeyframes() {
        keyFlowSelection = null
        clearKeyFlowSession()
        updateKeyFlowStatus()
    }

    private fun clearKeyframeSelection() {
        keyFlowSelection = emptySet()
        clearKeyFlowSession()
        updateKeyFlowStatus("No keyframes selected.")
    }

    private fun saveKeyFlowPreferences(): Result<Unit> {
        keyFlowPreferences = keyFlowPreferences.copy(amount = keyFlowAmount)
        return runCatching { KeyFlowPreferencesStore.save(keyFlowPreferencesFile, keyFlowPreferences) }
            .onFailure { Toast.makeText(this, "Could not save KeyFlow settings: ${it.message}", Toast.LENGTH_LONG).show() }
    }

    private fun updateKeyFlowOptions(options: KeyFlowOptions) {
        if (options == keyFlowPreferences.options) return
        keyFlowPreferences = keyFlowPreferences.copy(options = options, amount = keyFlowAmount)
        saveKeyFlowPreferences()
        if (keyFlowSessionBase != null && keyFlowAmount != 0) {
            applyKeyFlowPreview(keyFlowAmount)
            finishKeyFlowGesture()
        } else {
            refreshPreview()
            updateKeyFlowStatus()
        }
    }

    private fun showKeyFlowOptionsDialog() {
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(10))
            setBackgroundColor(panel)
        }
        val curve = KeyFlowCurvePreview().apply { setBackgroundColor(panelRaised) }
        body.addView(label("LIVE CURVE PREVIEW", 10f, muted, true))
        body.addView(curve, LinearLayout.LayoutParams(-1, dp(76)))
        body.addView(keyFlowSpinner("Curve", listOf("Power", "Cubic", "Sine", "Smoothstep", "Linear"),
            KeyFlowCurve.values().indexOf(keyFlowPreferences.options.curve)) {
            updateKeyFlowOptions(keyFlowPreferences.options.copy(curve = KeyFlowCurve.values()[it]))
            curve.invalidate()
        })
        body.addView(keyFlowSpinner("Anchor", listOf("Range edges", "Center", "Playhead"),
            KeyFlowAnchor.values().indexOf(keyFlowPreferences.options.anchor)) {
            updateKeyFlowOptions(keyFlowPreferences.options.copy(anchor = KeyFlowAnchor.values()[it]))
            curve.invalidate()
        })
        body.addView(keyFlowSpinner("Effect", listOf("Standard", "Ripple", "Cascade"),
            KeyFlowEffect.values().indexOf(keyFlowPreferences.options.effect)) {
            updateKeyFlowOptions(keyFlowPreferences.options.copy(effect = KeyFlowEffect.values()[it]))
            curve.invalidate()
        })
        body.addView(keyFlowSpinner("Scope", listOf("Selected layer", "All unlocked layers"),
            KeyFlowScope.values().indexOf(keyFlowPreferences.options.scope)) {
            updateKeyFlowOptions(keyFlowPreferences.options.copy(scope = KeyFlowScope.values()[it]))
        })
        val cascade = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(label("Cascade", 11f, muted, true), LinearLayout.LayoutParams(dp(64), -2))
            val value = label("${keyFlowPreferences.options.cascadeFrames}f", 11f, text, true)
            addView(SeekBar(this@EditorActivity).apply {
                max = 24
                progress = keyFlowPreferences.options.cascadeFrames
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, v: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        value.text = "${v}f"
                        if (keyFlowSessionBase == null) beginKeyFlowSession()
                        keyFlowPreferences = keyFlowPreferences.copy(options = keyFlowPreferences.options.copy(cascadeFrames = v))
                        saveKeyFlowPreferences()
                        if (keyFlowSessionBase != null && keyFlowAmount != 0) applyKeyFlowPreview(keyFlowAmount)
                        curve.invalidate()
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) { beginKeyFlowSession() }
                    override fun onStopTrackingTouch(seekBar: SeekBar?) { finishKeyFlowGesture() }
                })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(value, LinearLayout.LayoutParams(dp(30), -2))
        }
        body.addView(cascade)
        body.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(smallButton("Load preset") { showKeyFlowPresetPicker() })
            addView(smallButton("Save preset") { showSaveKeyFlowPresetDialog() })
            addView(smallButton("Delete preset") { showDeleteKeyFlowPresetDialog() })
        })
        body.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(smallButton("All keys") { selectAllKeyframes() })
            addView(smallButton("Clear") { clearKeyframeSelection() })
            addView(smallButton("Reverse") { reverseSelectedKeyframes() })
        })
        body.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(smallButton("Apply") { applyCurrentKeyFlow() })
            addView(smallButton("Reset") { resetKeyFlow() })
        })
        AlertDialog.Builder(this).setTitle("KeyFlow options")
            .setView(ScrollView(this).apply { addView(body) })
            .setPositiveButton("Done", null).show()
    }

    private fun keyFlowSpinner(title: String, entries: List<String>, chosen: Int, onPick: (Int) -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(label(title, 12f, muted, true), LinearLayout.LayoutParams(dp(76), -2))
            val spinner = Spinner(this@EditorActivity)
            spinner.adapter = ArrayAdapter(this@EditorActivity, android.R.layout.simple_spinner_item, entries).apply {
                setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            spinner.setSelection(chosen.coerceIn(0, entries.lastIndex), false)
            var currentSelection = chosen
            spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (position != currentSelection) {
                        currentSelection = position
                        onPick(position)
                    }
                }
            }
            addView(spinner, LinearLayout.LayoutParams(0, dp(44), 1f))
        }

    private fun showKeyFlowPresetPicker() {
        val presets = KeyFlowPresetCatalog.builtIn + keyFlowPreferences.customPresets
        AlertDialog.Builder(this).setTitle("Load preset")
            .setItems(presets.map { it.name }.toTypedArray()) { _, i ->
                val preset = presets[i]
                keyFlowPreferences = keyFlowPreferences.copy(options = preset.options)
                keyFlowAmount = preset.amount
                keyFlowSlider.progress = keyFlowAmount + 100
                saveKeyFlowPreferences()
                if (beginKeyFlowSession()) {
                    applyKeyFlowPreview(keyFlowAmount)
                    finishKeyFlowGesture()
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showSaveKeyFlowPresetDialog() {
        val input = EditText(this).apply { hint = "Preset name"; setSingleLine(true) }
        AlertDialog.Builder(this).setTitle("Save preset").setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isBlank()) {
                    updateKeyFlowStatus("Enter a preset name.")
                    return@setPositiveButton
                }
                keyFlowPreferences = KeyFlowPreferencesCodec.savePreset(
                    keyFlowPreferences, KeyFlowPreset(name, keyFlowAmount, keyFlowPreferences.options)
                )
                saveKeyFlowPreferences()
                updateKeyFlowStatus("Preset '$name' saved.")
            }.show()
    }

    private fun showDeleteKeyFlowPresetDialog() {
        val presets = keyFlowPreferences.customPresets
        if (presets.isEmpty()) {
            updateKeyFlowStatus("No custom presets to delete.")
            return
        }
        AlertDialog.Builder(this).setTitle("Delete preset")
            .setItems(presets.map { it.name }.toTypedArray()) { _, i ->
                val name = presets[i].name
                keyFlowPreferences = KeyFlowPreferencesCodec.removePreset(keyFlowPreferences, name)
                saveKeyFlowPreferences()
                updateKeyFlowStatus("Preset '$name' deleted.")
            }.setNegativeButton("Cancel", null).show()
    }

    private fun refreshKeyframeTrackRows() {
        if (!::keyframeTracksContainer.isInitialized) return
        keyframeTracksContainer.removeAllViews()
        val layer = selectedLayer()
        if (layer == null || layer.tracks.isEmpty()) {
            keyframeTracksContainer.addView(label("No animated property tracks yet.", 10f, muted, false))
            return
        }
        layer.tracks.forEach { track ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val propertyName = label(track.property, 10f, muted, true).apply {
                    isClickable = true
                    contentDescription = "Edit " + track.property + " value at frame " + playhead
                    setOnClickListener {
                        activeProperty = track.property
                        editPropertyKeyAtPlayhead(track.property)
                    }
                    setOnLongClickListener {
                        deletePropertyTrack(track.property)
                        true
                    }
                }
                addView(propertyName, LinearLayout.LayoutParams(dp(76), dp(28)))
                addView(PropertyKeyStrip(track.property), LinearLayout.LayoutParams(0, dp(28), 1f))
            }
            keyframeTracksContainer.addView(row, LinearLayout.LayoutParams(-1, dp(30)))
        }
        if (activeProperty == null || layer.tracks.none { it.property == activeProperty }) {
            activeProperty = layer.tracks.firstOrNull()?.property
        }
    }

    private fun addCustomPropertyTrack() {
        val layer = selectedLayer() ?: return
        if (layer.locked) {
            Toast.makeText(this, "Unlock this layer before adding a property.", Toast.LENGTH_SHORT).show()
            return
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(4))
        }
        val nameInput = EditText(this).apply {
            hint = "Property name"
            setSingleLine(true)
        }
        val valueInput = EditText(this).apply {
            hint = "Initial numeric value"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
            setSingleLine(true)
        }
        body.addView(nameInput)
        body.addView(valueInput)
        AlertDialog.Builder(this).setTitle("Add numeric property")
            .setView(body)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Add") { _, _ ->
                val name = nameInput.text.toString().trim()
                val value = valueInput.text.toString().trim().toFloatOrNull()
                if (name.isBlank() || layer.tracks.any { it.property.equals(name, true) }) {
                    Toast.makeText(this, "Enter a unique property name.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (value == null || !value.isFinite()) {
                    Toast.makeText(this, "Enter a finite numeric value.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val track = PropertyTrack(name, listOf(Keyframe(playhead, value, Interpolation.EASE_IN_OUT)))
                activeProperty = name
                commit(project.copy(layers = project.layers.map {
                    if (it.id == layer.id) it.copy(tracks = it.tracks + track) else it
                }))
                keyFlowSelection = setOf(KeyframeAddress(name, playhead))
                refreshEditor()
            }.show()
    }

    private fun editPropertyKeyAtPlayhead(property: String) {
        val layer = selectedLayer() ?: return
        if (layer.locked) {
            Toast.makeText(this, "Unlock this layer before editing keys.", Toast.LENGTH_SHORT).show()
            return
        }
        val track = layer.tracks.firstOrNull { it.property == property } ?: return
        val existing = track.keyframes.firstOrNull { it.frame == playhead }
        val initial = existing?.value ?: track.valueAt(playhead.toFloat(), 0f)
        val input = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
            setText(initial.toString())
            setSelection(text.length)
            setSingleLine(true)
        }
        AlertDialog.Builder(this).setTitle(property + " · frame " + playhead)
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Apply") { _, _ ->
                val value = input.text.toString().trim().toFloatOrNull()
                if (value == null || !value.isFinite()) {
                    Toast.makeText(this, "Enter a finite numeric value.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val currentLayer = selectedLayer() ?: return@setPositiveButton
                val currentTrack = currentLayer.tracks.firstOrNull { it.property == property } ?: return@setPositiveButton
                val currentKey = currentTrack.keyframes.firstOrNull { it.frame == playhead }
                val updatedTrack = currentTrack.upsert(
                    Keyframe(playhead, value, currentKey?.interpolation ?: Interpolation.EASE_IN_OUT)
                )
                activeProperty = property
                commit(project.copy(layers = project.layers.map { candidate ->
                    if (candidate.id == currentLayer.id) candidate.copy(tracks = candidate.tracks.map {
                        if (it.property == property) updatedTrack else it
                    }) else candidate
                }))
                keyFlowSelection = setOf(KeyframeAddress(property, playhead))
                refreshEditor()
            }.show()
    }

    private fun addKeyframeToActiveProperty() {
        val property = activeProperty ?: run {
            updateKeyFlowStatus("Select a property track first.")
            return
        }
        val layer = selectedLayer() ?: return
        if (layer.locked) {
            updateKeyFlowStatus("Unlock this layer before adding keys.")
            return
        }
        val track = layer.tracks.firstOrNull { it.property == property } ?: return
        if (track.keyframes.any { it.frame == playhead }) {
            updateKeyFlowStatus(property + " already has a key at frame " + playhead + ".")
            return
        }
        val value = track.valueAt(playhead.toFloat(), 0f)
        val updatedTrack = track.upsert(Keyframe(playhead, value, Interpolation.EASE_IN_OUT))
        commit(project.copy(layers = project.layers.map { candidate ->
            if (candidate.id == layer.id) candidate.copy(tracks = candidate.tracks.map {
                if (it.property == property) updatedTrack else it
            }) else candidate
        }))
        keyFlowSelection = setOf(KeyframeAddress(property, playhead))
        refreshEditor()
    }

    private fun deleteSelectedKeyframes() {
        val selected = keyFlowSelection ?: run {
            updateKeyFlowStatus("Choose specific markers before deleting keys.")
            return
        }
        if (selected.isEmpty()) {
            updateKeyFlowStatus("No keyframes are selected.")
            return
        }
        val layer = selectedLayer() ?: return
        if (layer.locked) {
            updateKeyFlowStatus("Unlock this layer before deleting keys.")
            return
        }
        val remainingTracks = layer.tracks.mapNotNull { track ->
            val remaining = track.keyframes.filterNot {
                KeyframeAddress(track.property, it.frame) in selected
            }
            if (remaining.isEmpty()) null else track.copy(keyframes = remaining)
        }
        if (remainingTracks == layer.tracks) return
        activeProperty = remainingTracks.firstOrNull()?.property
        commit(project.copy(layers = project.layers.map {
            if (it.id == layer.id) it.copy(tracks = remainingTracks) else it
        }))
        keyFlowSelection = emptySet()
        refreshEditor()
        updateKeyFlowStatus("Selected keyframes deleted. Press Undo to restore.")
    }

    private fun deletePropertyTrack(property: String) {
        val layer = selectedLayer() ?: return
        if (layer.locked) return
        AlertDialog.Builder(this).setTitle("Delete property track")
            .setMessage("Delete the " + property + " track and all of its keys?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                val currentLayer = selectedLayer() ?: return@setPositiveButton
                commit(project.copy(layers = project.layers.map {
                    if (it.id == currentLayer.id) it.copy(tracks = it.tracks.filterNot { t -> t.property == property }) else it
                }))
                if (activeProperty == property) activeProperty = selectedLayer()?.tracks?.firstOrNull()?.property
                keyFlowSelection = emptySet()
                refreshEditor()
            }.show()
    }

    private fun transformPanel() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        setBackgroundColor(panel)
        val layer = selectedLayer()
        if (layer == null) {
            addView(label("Select a layer to edit its transform.", 12f, muted, false))
            return@apply
        }
        if (layer.locked) {
            addView(label("This layer is locked. Unlock it in the layer list to edit its transform.", 12f, muted, false))
            return@apply
        }
        val displayed = layer.transformAt(playhead.toFloat())
        addSliderRow(this, "X", -500, 500, displayed.position.x.toInt()) { value ->
            val current = selectedLayer()?.transformAt(playhead.toFloat()) ?: displayed
            changeSelectedTransform(current.copy(position = current.position.copy(x = value.toFloat())))
        }
        addSliderRow(this, "Y", -500, 500, displayed.position.y.toInt()) { value ->
            val current = selectedLayer()?.transformAt(playhead.toFloat()) ?: displayed
            changeSelectedTransform(current.copy(position = current.position.copy(y = value.toFloat())))
        }
        addSliderRow(this, "Rotation", 0, 360, displayed.rotation.toInt()) { value ->
            val current = selectedLayer()?.transformAt(playhead.toFloat()) ?: displayed
            changeSelectedTransform(current.copy(rotation = value.toFloat()))
        }
        addSliderRow(this, "Scale X", 1, 500, (displayed.scale.x * 100).toInt().coerceIn(1, 500)) { value ->
            val current = selectedLayer()?.transformAt(playhead.toFloat()) ?: displayed
            changeSelectedTransform(current.copy(scale = current.scale.copy(x = value / 100f)))
        }
        addSliderRow(this, "Scale Y", 1, 500, (displayed.scale.y * 100).toInt().coerceIn(1, 500)) { value ->
            val current = selectedLayer()?.transformAt(playhead.toFloat()) ?: displayed
            changeSelectedTransform(current.copy(scale = current.scale.copy(y = value / 100f)))
        }
        addSliderRow(this, "Opacity", 0, 100, (displayed.opacity * 100).toInt()) { value ->
            val current = selectedLayer()?.transformAt(playhead.toFloat()) ?: displayed
            changeSelectedTransform(current.copy(opacity = value / 100f))
        }
    }

    private fun addSliderRow(container: LinearLayout, title: String, min: Int, max: Int, initial: Int, onChange: (Int) -> Unit) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(label(title, 12f, muted, true), LinearLayout.LayoutParams(dp(64), -2))
        val slider = SeekBar(this).apply {
            this.max = max - min
            progress = (initial - min).coerceIn(0, this.max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) onChange(value + min)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) { clearKeyFlowSession() }
                override fun onStopTrackingTouch(seekBar: SeekBar?) { history.commit(project) }
            })
        }
        row.addView(slider, LinearLayout.LayoutParams(0, -2, 1f))
        container.addView(row)
    }

    private fun addLayer(kind: LayerKind) {
        val index = project.layers.count { it.kind == kind } + 1
        val layer = EditorLayer(
            name = if (kind == LayerKind.TEXT) "Text $index" else "Shape $index",
            kind = kind, text = if (kind == LayerKind.TEXT) "Your text" else ""
        )
        commit(project.withLayer(layer))
        selectedId = layer.id
        refreshEditor()
    }

    private fun renameLayer(layer: EditorLayer) {
        val input = EditText(this).apply {
            setText(layer.name)
            setSelection(layer.name.length)
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }
        AlertDialog.Builder(this)
            .setTitle("Rename layer")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Rename") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotBlank()) updateLayer(layer.id) { it.copy(name = name) }
            }
            .show()
    }

    private fun reorderLayer(id: String, offset: Int) {
        val index = project.layers.indexOfFirst { it.id == id }
        if (index < 0) return
        commit(project.moveLayer(id, index + offset))
        refreshEditor()
    }
    private fun editSelectedText() {
        val layer = selectedLayer()
        if (layer == null || layer.kind != LayerKind.TEXT) {
            Toast.makeText(this, "Select a text layer first", Toast.LENGTH_SHORT).show()
            return
        }
        if (layer.locked) {
            Toast.makeText(this, "Unlock this layer before editing its text", Toast.LENGTH_SHORT).show()
            return
        }
        val input = EditText(this).apply {
            setText(layer.text)
            setSelection(layer.text.length)
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }
        AlertDialog.Builder(this)
            .setTitle("Edit text layer")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Apply") { _, _ ->
                val value = input.text.toString()
                updateLayer(layer.id) { it.copy(text = value) }
            }
            .show()
    }
    private fun duplicateSelected() {
        val selected = selectedLayer() ?: return
        val index = project.layers.indexOfFirst { it.id == selected.id }
        val duplicate = selected.copy(id = UUID.randomUUID().toString(), name = selected.name + " copy")
        val layers = project.layers.toMutableList().apply { add(index + 1, duplicate) }
        commit(project.copy(layers = layers, selectedLayerId = duplicate.id))
        selectedId = duplicate.id
        refreshEditor()
    }
    private fun deleteSelected() {
        val id = selectedId ?: return
        commit(project.copy(layers = project.layers.filterNot { it.id == id }, selectedLayerId = null))
        selectedId = project.layers.lastOrNull()?.id
        refreshEditor()
    }

    private fun updateLayer(id: String, update: (EditorLayer) -> EditorLayer) {
        val next = project.copy(layers = project.layers.map { if (it.id == id) update(it) else it })
        commit(next)
        refreshEditor()
    }

    private fun changeSelectedTransform(transform: Transform) {
        clearKeyFlowSession()
        val id = selectedId ?: return
        val layer = selectedLayer() ?: return
        if (layer.locked) return
        val updated = layer.updateTransformAt(playhead, transform)
        project = project.copy(layers = project.layers.map { if (it.id == id) updated else it })
        refreshPreview()
    }

    private fun togglePlayback() {
        if (isPlaying) stopPlayback() else {
            if (playhead >= project.composition.durationFrames - 1) playhead = 0
            isPlaying = true
            if (::playButton.isInitialized) playButton.text = "Pause"
            playbackHandler.post(playbackTick)
        }
    }

    private fun stopPlayback() {
        isPlaying = false
        playbackHandler.removeCallbacks(playbackTick)
        if (::playButton.isInitialized) playButton.text = "Play"
    }

    override fun onDestroy() {
        stopPlayback()
        super.onDestroy()
    }
    private fun addTransformKeyframes() {
        val layer = selectedLayer() ?: return
        if (layer.locked) {
            Toast.makeText(this, "Unlock this layer before adding keyframes", Toast.LENGTH_SHORT).show()
            return
        }
        val t = layer.transformAt(playhead.toFloat())
        val values = listOf(
            "positionX" to t.position.x,
            "positionY" to t.position.y,
            "scaleX" to t.scale.x,
            "scaleY" to t.scale.y,
            "rotation" to t.rotation,
            "opacity" to t.opacity
        )
        val tracks = layer.tracks.toMutableList()
        values.forEach { (property, value) ->
            val index = tracks.indexOfFirst { it.property == property }
            val current = if (index >= 0) tracks[index] else PropertyTrack(property, emptyList())
            val ease = current.keyframes.firstOrNull { it.frame == playhead }?.interpolation ?: Interpolation.EASE_IN_OUT
            val updated = current.upsert(Keyframe(playhead, value, ease))
            if (index >= 0) tracks[index] = updated else tracks += updated
        }
        val updatedLayer = layer.copy(tracks = tracks)
        keyFlowSelection = null
        commit(project.copy(layers = project.layers.map { if (it.id == layer.id) updatedLayer else it }))
        refreshEditor()
        Toast.makeText(this, "Transform keys added at frame $playhead", Toast.LENGTH_SHORT).show()
    }

    private fun commit(next: EditorProject) {
        clearKeyFlowSession()
        project = next
        history.commit(next)
        refreshPreview()
    }

    private fun applyHistoryState() {
        clearKeyFlowSession()
        keyFlowSelection = null
        project = history.current
        selectedId = project.selectedLayerId ?: project.layers.lastOrNull()?.id
        playhead = project.playheadFrame
        refreshEditor()
    }

    private fun saveProject(showToast: Boolean = true) {
        project = project.copy(selectedLayerId = selectedId, playheadFrame = playhead)
        val projectSave = runCatching { ProjectFileStore.save(projectFile, project) }
        val preferencesSave = saveKeyFlowPreferences()
        projectSave.onFailure {
            if (showToast) Toast.makeText(this, "Project save failed: ${it.message}", Toast.LENGTH_LONG).show()
        }
        if (showToast && projectSave.isSuccess && preferencesSave.isSuccess) {
            Toast.makeText(this, "Project saved", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onPause() {
        if (::history.isInitialized) {
            finishKeyFlowGesture()
            if (project != history.current) history.commit(project)
            saveProject(showToast = false)
        }
        super.onPause()
    }
    private fun selectedLayer() = project.layers.firstOrNull { it.id == selectedId }

    private fun refreshEditor() {
        val previousScrollY = (root.parent as? ScrollView)?.scrollY ?: 0
        root.removeAllViews()
        buildEditor()
        root.post {
            (root.parent as? ScrollView)?.scrollTo(0, previousScrollY)
        }
    }

    private fun refreshPreview() {
        if (::preview.isInitialized) preview.invalidate()
        if (::keyframeTracksContainer.isInitialized) keyframeTracksContainer.invalidate()
    }

    private fun heading(value: String) = label(value, 10f, muted, true).apply {
        letterSpacing = 0.12f
        setPadding(0, dp(8), 0, dp(2))
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean) =
        TextView(this).apply {
            text = value; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

    private fun smallButton(value: String, action: () -> Unit) = Button(this).apply {
        text = value; textSize = 11f; isAllCaps = false
        setTextColor(this@EditorActivity.text)
        minHeight = dp(36); minimumHeight = dp(36)
        elevation = 0f
        setPadding(dp(10), 0, dp(10), 0)
        background = GradientDrawable().apply {
            setColor(panelRaised)
            cornerRadius = dp(10).toFloat()
            setStroke(dp(1), 0xFF353D50.toInt())
        }
        layoutParams = LinearLayout.LayoutParams(-2, dp(36)).apply {
            marginEnd = dp(6)
            bottomMargin = dp(3)
        }
        setOnClickListener { action() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private inner class PropertyKeyStrip(private val property: String) : View(this@EditorActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        init {
            isClickable = true
            contentDescription = "$property keyframe markers. Tap a marker to select this property key."
        }
        private fun frames() = selectedLayer()?.tracks?.firstOrNull { it.property == property }?.keyframes?.map { it.frame }.orEmpty()
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val mid = height / 2f
            val inset = dp(5).toFloat()
            val usable = (width - inset * 2).coerceAtLeast(1f)
            paint.color = 0xFF465064.toInt()
            paint.strokeWidth = dp(2).toFloat()
            canvas.drawLine(inset, mid, width - inset, mid, paint)
            val last = (project.composition.durationFrames - 1).coerceAtLeast(1)
            frames().forEach { frame ->
                val address = KeyframeAddress(property, frame)
                val selected = keyFlowSelection?.let { address in it } ?: true
                paint.color = if (selected) accent else muted
                val x = inset + usable * frame / last
                canvas.drawCircle(x, mid, dp(if (selected) 4 else 3).toFloat(), paint)
            }
            paint.color = text
            val x = inset + usable * playhead / last
            canvas.drawLine(x, 0f, x, height.toFloat(), paint)
        }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> return true
                MotionEvent.ACTION_UP -> {
                    if (width <= 0) return true
                    val inset = dp(5).toFloat()
                    val usable = (width - inset * 2).coerceAtLeast(1f)
                    val last = (project.composition.durationFrames - 1).coerceAtLeast(1)
                    val touchedFrame = (((event.x - inset) / usable) * last).toInt().coerceIn(0, last)
                    val nearest = frames().minByOrNull {
                        kotlin.math.abs(inset + usable * it / last - event.x)
                    }
                    val hit = nearest?.takeIf {
                        kotlin.math.abs(inset + usable * it / last - event.x) <= dp(20)
                    }
                    activeProperty = property
                    playhead = hit ?: touchedFrame
                    project = project.copy(playheadFrame = playhead)
                    if (::timelineSeekBar.isInitialized) timelineSeekBar.progress = playhead
                    if (::frameCounter.isInitialized) {
                        frameCounter.text = "Frame " + playhead + " / " + (project.composition.durationFrames - 1)
                    }
                    if (hit != null) {
                        val address = KeyframeAddress(property, hit)
                        val active = keyFlowSelection ?: emptySet()
                        keyFlowSelection = if (address in active) active - address else active + address
                        clearKeyFlowSession()
                    }
                    updateKeyFlowStatus()
                    performClick()
                    refreshEditor()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> return true
            }
            return true
        }
        override fun performClick(): Boolean { super.performClick(); return true }
    }

    private inner class KeyFlowCurvePreview : View(this@EditorActivity) {
        private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF465064.toInt(); strokeWidth = dp(1).toFloat() }
        private val curve = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent; strokeWidth = dp(2).toFloat(); style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val inset = dp(8).toFloat()
            val w = (width - inset * 2).coerceAtLeast(1f)
            val h = (height - inset * 2).coerceAtLeast(1f)
            canvas.drawLine(inset, inset + h, inset + w, inset, grid)
            val path = Path()
            for (n in 0..80) {
                val t = n / 80.0
                val v = KeyFlowDistribution.mapNormalized(t, keyFlowAmount, keyFlowPreferences.options.curve)
                val x = inset + w * t.toFloat()
                val y = inset + h * (1f - v.toFloat())
                if (n == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, curve)
        }
    }

    private inner class PreviewView : View(this@EditorActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawColor(0xFF090B10.toInt())
            val comp = project.composition
            val scale = minOf(width.toFloat() / comp.width, height.toFloat() / comp.height).coerceAtLeast(0f)
            val cw = comp.width * scale
            val ch = comp.height * scale
            val left = (width - cw) / 2f
            val top = (height - ch) / 2f
            paint.color = comp.backgroundArgb.toInt()
            canvas.drawRect(left, top, left + cw, top + ch, paint)
            project.layers.filter { it.visible }.forEach { layer ->
                val t = layer.transformAt(playhead.toFloat())
                val centerX = left + cw / 2f + t.position.x * scale
                val centerY = top + ch / 2f + t.position.y * scale
                val save = canvas.save()
                canvas.rotate(t.rotation, centerX, centerY)
                val alpha = (t.opacity.coerceIn(0f, 1f) * 255).toInt()
                paint.color = layer.fillArgb.toInt()
                paint.alpha = alpha
                val rect = RectF(
                    centerX - 180f * scale * t.scale.x,
                    centerY - 100f * scale * t.scale.y,
                    centerX + 180f * scale * t.scale.x,
                    centerY + 100f * scale * t.scale.y
                )
                if (layer.kind == LayerKind.TEXT) {
                    paint.textSize = 64f * scale * t.scale.y
                    canvas.drawText(layer.text, rect.left, centerY + paint.textSize / 3f, paint)
                } else {
                    canvas.drawRoundRect(rect, 18f * scale, 18f * scale, paint)
                }
                if (layer.id == selectedId) {
                    paint.color = accent; paint.alpha = 255; paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(2).toFloat()
                    canvas.drawRect(rect, paint); paint.style = Paint.Style.FILL
                }
                canvas.restoreToCount(save)
            }
        }
    }
}
