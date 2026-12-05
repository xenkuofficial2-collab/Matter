package com.ryn.keyflaw

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.ryn.keyflaw.editor.EditorLayer
import com.ryn.keyflaw.editor.EditorProject
import com.ryn.keyflaw.editor.Interpolation
import com.ryn.keyflaw.editor.KeyFlowDistribution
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
    private lateinit var history: ProjectHistory
    private lateinit var root: LinearLayout
    private lateinit var preview: PreviewView
    private var project = EditorProject()
    private var selectedId: String? = null
    private var playhead = 0
    private var pendingTransform: Transform? = null
    private var isPlaying = false
    private lateinit var frameCounter: TextView
    private lateinit var timelineSeekBar: SeekBar
    private lateinit var playButton: Button
    private lateinit var keyframeStrip: KeyframeStrip
    private lateinit var keyFlowStatus: TextView
    private lateinit var keyFlowSlider: SeekBar
    private var keyFlowBaseProject: EditorProject? = null
    private var keyFlowAmount: Int = 0
    // null = all keys, empty = none, otherwise the explicitly selected times.
    private var keyFlowSelectedFrames: Set<Int>? = null
    private var keyFlowGestureSelectedFrames: Set<Int>? = null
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
        root.addView(preview, LinearLayout.LayoutParams(-1, 0, 1.25f).apply {
            topMargin = dp(8); bottomMargin = dp(10)
        })
        root.addView(heading("LAYERS"))
        root.addView(layerToolbar())
        val layersScroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(panel)
        }
        layersScroll.addView(layerList())
        root.addView(layersScroll, LinearLayout.LayoutParams(-1, 0, 0.85f).apply {
            topMargin = dp(6); bottomMargin = dp(10)
        })
        root.addView(heading("TIMELINE"))
        root.addView(timelinePanel())
        root.addView(heading("KEYFLOW"))
        root.addView(keyFlowPanel())
        root.addView(heading("TRANSFORM"))
        root.addView(transformPanel())
        setContentView(root)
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

    private fun layerToolbar() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(smallButton("+ Shape") { addLayer(LayerKind.SHAPE) })
        addView(smallButton("+ Text") { addLayer(LayerKind.TEXT) })
        addView(smallButton("Duplicate") { duplicateSelected() })
        addView(smallButton("Edit Text") { editSelectedText() })
        addView(smallButton("Delete") { deleteSelected() })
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
                            keyFlowSelectedFrames = null
                            refreshEditor()
                        }
                    }
                    setOnLongClickListener { renameLayer(layer); true }
                }
                addView(nameView, LinearLayout.LayoutParams(0, -2, 1f))
                addView(smallButton("↑") { reorderLayer(layer.id, -1) })
                addView(smallButton("↓") { reorderLayer(layer.id, 1) })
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
                    refreshPreview()
                }
            })
        }
        timelineSeekBar = scrubber
        addView(scrubber)
        keyframeStrip = KeyframeStrip()
        addView(keyframeStrip, LinearLayout.LayoutParams(-1, dp(30)))
        addView(LinearLayout(this@EditorActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            playButton = smallButton("Play") { togglePlayback() }
            addView(playButton)
            addView(smallButton("＋ Transform Keys") { addTransformKeyframes() })
            addView(label("X/Y · Scale · Rotation · Opacity", 11f, muted, false).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), 0, 0, 0)
            })
        })
    }

    private fun keyFlowPanel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        setBackgroundColor(panel)
        addView(label("Keyframe timing distribution", 12f, text, true))
        addView(label("Tap timeline markers to select times. All keys are targeted by default.", 10f, muted, false))

        val sliderRow = LinearLayout(this@EditorActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(label("L", 12f, muted, true))
            keyFlowSlider = SeekBar(this@EditorActivity).apply {
                max = 200
                progress = 100
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                        if (fromUser) applyKeyFlowPreview(value - 100)
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) {
                        stopPlayback()
                        val layer = selectedLayer()
                        val frames = layer?.tracks?.flatMap { it.keyframes }?.map { it.frame }?.distinct().orEmpty()
                        val targets = keyFlowSelectedFrames?.intersect(frames.toSet()) ?: frames.toSet()
                        keyFlowGestureSelectedFrames = keyFlowSelectedFrames?.toSet()
                        keyFlowBaseProject = if (layer != null && !layer.locked && targets.size >= 2) project else null
                        keyFlowStatus.text = keyFlowInitialStatus(layer)
                    }
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {
                        finishKeyFlowGesture()
                    }
                })
            }
            addView(keyFlowSlider, LinearLayout.LayoutParams(0, -2, 1f))
            addView(label("R", 12f, muted, true))
        }
        addView(sliderRow)
        addView(LinearLayout(this@EditorActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(smallButton("All keys") {
                keyFlowSelectedFrames = null
                updateKeyFlowStatus()
                refreshPreview()
            })
            addView(smallButton("Clear selection") {
                keyFlowSelectedFrames = emptySet()
                updateKeyFlowStatus()
                refreshPreview()
            })
        })
        keyFlowStatus = label(keyFlowInitialStatus(selectedLayer()), 10f, muted, false)
        addView(keyFlowStatus)
    }

    private fun keyFlowInitialStatus(layer: EditorLayer?): String {
        if (layer == null) return "Select a layer."
        if (layer.locked) return "Unlock this layer to edit its keys."
        val allFrames = layer.tracks.flatMap { it.keyframes }.map { it.frame }.distinct()
        if (allFrames.isEmpty()) return "Add transform keys to begin."
        val selectedCount = when (val selected = keyFlowSelectedFrames) {
            null -> allFrames.size
            else -> allFrames.count { it in selected }
        }
        return when {
            selectedCount == 0 -> "No keys selected. Use All keys or tap markers."
            selectedCount == 1 -> "1 key time selected. Select at least one more."
            keyFlowSelectedFrames == null -> "All ${allFrames.size} key times targeted."
            else -> "${selectedCount} key times selected."
        }
    }

    private fun updateKeyFlowStatus() {
        if (::keyFlowStatus.isInitialized) keyFlowStatus.text = keyFlowInitialStatus(selectedLayer())
    }

    private fun mappedSelection(original: EditorLayer, changed: EditorLayer, selected: Set<Int>): Set<Int> {
        val moved = linkedSetOf<Int>()
        original.tracks.forEachIndexed { index, oldTrack ->
            val newTrack = changed.tracks.getOrNull(index) ?: return@forEachIndexed
            oldTrack.keyframes.zip(newTrack.keyframes).forEach { (oldKey, newKey) ->
                if (oldKey.frame in selected) moved += newKey.frame
            }
        }
        return moved
    }

    private fun applyKeyFlowPreview(amount: Int) {
        val base = keyFlowBaseProject ?: return
        val id = selectedId ?: return
        val originalLayer = base.layers.firstOrNull { it.id == id } ?: return
        val changedLayer = runCatching {
            KeyFlowDistribution.apply(
                originalLayer,
                amount,
                base.composition.durationFrames,
                keyFlowGestureSelectedFrames
            )
        }.getOrElse {
            project = base
            keyFlowStatus.text = "Could not distribute: ${it.message ?: "invalid keyframe range"}"
            refreshPreview()
            return
        }
        project = base.copy(layers = base.layers.map { if (it.id == id) changedLayer else it })
        if (keyFlowGestureSelectedFrames != null) {
            keyFlowSelectedFrames = mappedSelection(originalLayer, changedLayer, keyFlowGestureSelectedFrames!!)
        }
        keyFlowAmount = amount
        keyFlowStatus.text = when {
            amount == 0 -> "0% · Original spacing"
            else -> "${kotlin.math.abs(amount)}% · ${if (amount > 0) "right" else "left"} distribution preview"
        }
        refreshPreview()
    }

    private fun finishKeyFlowGesture() {
        val base = keyFlowBaseProject ?: return
        if (project != base) {
            history.commit(project)
            keyFlowStatus.text = "${kotlin.math.abs(keyFlowAmount)}% applied · Undo once to restore"
        } else {
            keyFlowStatus.text = keyFlowInitialStatus(selectedLayer())
        }
        keyFlowBaseProject = null
        keyFlowGestureSelectedFrames = null
        keyFlowAmount = 0
        if (::keyFlowSlider.isInitialized) keyFlowSlider.progress = 100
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
        addSliderRow(this, "X", -500, 500, layer.transform.position.x.toInt()) { value ->
            changeSelectedTransform((selectedLayer()?.transform ?: layer.transform).copy(position = (selectedLayer()?.transform ?: layer.transform).position.copy(x = value.toFloat())))
        }
        addSliderRow(this, "Y", -500, 500, layer.transform.position.y.toInt()) { value ->
            changeSelectedTransform((selectedLayer()?.transform ?: layer.transform).copy(position = (selectedLayer()?.transform ?: layer.transform).position.copy(y = value.toFloat())))
        }
        addSliderRow(this, "Rotation", 0, 360, layer.transform.rotation.toInt()) { value ->
            changeSelectedTransform((selectedLayer()?.transform ?: layer.transform).copy(rotation = value.toFloat()))
        }
        addSliderRow(this, "Scale", 25, 300, (layer.transform.scale.x * 100).toInt().coerceIn(25, 300)) { value ->
            val scale = value / 100f
            changeSelectedTransform((selectedLayer()?.transform ?: layer.transform).copy(scale = Vec2(scale, scale)))
        }
        addSliderRow(this, "Opacity", 0, 100, (layer.transform.opacity * 100).toInt()) { value ->
            changeSelectedTransform((selectedLayer()?.transform ?: layer.transform).copy(opacity = value / 100f))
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
                override fun onStartTrackingTouch(seekBar: SeekBar?) { pendingTransform = selectedLayer()?.transform }
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    pendingTransform = null
                    history.commit(project)
                }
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
        val id = selectedId ?: return
        project = project.updateLayer(id, transform)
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
        val t = layer.transform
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
            val updated = current.upsert(Keyframe(playhead, value, Interpolation.EASE_IN_OUT))
            if (index >= 0) tracks[index] = updated else tracks += updated
        }
        val updatedLayer = layer.copy(tracks = tracks)
        keyFlowSelectedFrames = null
        commit(project.copy(layers = project.layers.map { if (it.id == layer.id) updatedLayer else it }))
        refreshEditor()
        Toast.makeText(this, "Transform keys added at frame $playhead", Toast.LENGTH_SHORT).show()
    }

    private fun commit(next: EditorProject) {
        project = next
        history.commit(next)
        refreshPreview()
    }

    private fun applyHistoryState() {
        keyFlowBaseProject = null
        keyFlowGestureSelectedFrames = null
        keyFlowSelectedFrames = null
        project = history.current
        selectedId = project.selectedLayerId ?: project.layers.lastOrNull()?.id
        playhead = project.playheadFrame
        refreshEditor()
    }

    private fun saveProject(showToast: Boolean = true) {
        project = project.copy(selectedLayerId = selectedId, playheadFrame = playhead)
        runCatching { ProjectFileStore.save(projectFile, project) }
            .onSuccess { if (showToast) Toast.makeText(this, "Project saved", Toast.LENGTH_SHORT).show() }
            .onFailure { if (showToast) Toast.makeText(this, "Save failed: ${it.message}", Toast.LENGTH_LONG).show() }
    }

    override fun onPause() {
        if (::history.isInitialized) {
            finishKeyFlowGesture()
            saveProject(showToast = false)
        }
        super.onPause()
    }
    private fun selectedLayer() = project.layers.firstOrNull { it.id == selectedId }

    private fun refreshEditor() {
        root.removeAllViews()
        buildEditor()
    }

    private fun refreshPreview() {
        if (::preview.isInitialized) preview.invalidate()
        if (::keyframeStrip.isInitialized) keyframeStrip.invalidate()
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

    private inner class KeyframeStrip : View(this@EditorActivity) {
        private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        init {
            isClickable = true
            contentDescription = "Timeline keyframe markers. Tap a marker to select its time."
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val centerY = height / 2f
            markerPaint.color = 0xFF465064.toInt()
            markerPaint.strokeWidth = dp(2).toFloat()
            canvas.drawLine(0f, centerY, width.toFloat(), centerY, markerPaint)

            val last = (project.composition.durationFrames - 1).coerceAtLeast(1)
            val frames = selectedLayer()?.tracks?.flatMap { it.keyframes }
                ?.map { it.frame }?.distinct().orEmpty()
            frames.forEach { frame ->
                val selected = keyFlowSelectedFrames?.let { frame in it } ?: true
                markerPaint.color = if (selected) accent else muted
                val x = width * (frame.toFloat() / last)
                canvas.drawCircle(x, centerY, dp(if (selected) 4 else 3).toFloat(), markerPaint)
            }

            markerPaint.color = text
            val playheadX = width * (playhead.toFloat() / last)
            canvas.drawLine(playheadX, 0f, playheadX, height.toFloat(), markerPaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> return true
                MotionEvent.ACTION_UP -> {
                    if (width <= 0) return true
                    val last = (project.composition.durationFrames - 1).coerceAtLeast(1)
                    val frames = selectedLayer()?.tracks?.flatMap { it.keyframes }
                        ?.map { it.frame }?.distinct().orEmpty()
                    val nearest = frames.minByOrNull { frame ->
                        kotlin.math.abs(width * (frame.toFloat() / last) - event.x)
                    }
                    if (nearest != null) {
                        val markerX = width * (nearest.toFloat() / last)
                        if (kotlin.math.abs(markerX - event.x) <= dp(22).toFloat()) {
                            keyFlowSelectedFrames = when (val selected = keyFlowSelectedFrames) {
                                null -> setOf(nearest)
                                else -> if (nearest in selected) selected - nearest else selected + nearest
                            }
                            updateKeyFlowStatus()
                            refreshPreview()
                            performClick()
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> return true
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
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
                val t = layer.transform
                fun animated(property: String, fallback: Float): Float =
                    layer.tracks.firstOrNull { it.property == property }
                        ?.valueAt(playhead.toFloat(), fallback) ?: fallback
                val positionX = animated("positionX", t.position.x)
                val positionY = animated("positionY", t.position.y)
                val scaleX = animated("scaleX", t.scale.x)
                val scaleY = animated("scaleY", t.scale.y)
                val rotation = animated("rotation", t.rotation)
                val animatedOpacity = animated("opacity", t.opacity)
                val centerX = left + cw / 2f + positionX * scale
                val centerY = top + ch / 2f + positionY * scale
                val save = canvas.save()
                canvas.rotate(rotation, centerX, centerY)
                val alpha = (animatedOpacity.coerceIn(0f, 1f) * 255).toInt()
                paint.color = layer.fillArgb.toInt()
                paint.alpha = alpha
                val rect = RectF(
                    centerX - 180f * scale * scaleX,
                    centerY - 100f * scale * scaleY,
                    centerX + 180f * scale * scaleX,
                    centerY + 100f * scale * scaleY
                )
                if (layer.kind == LayerKind.TEXT) {
                    paint.textSize = 64f * scale * scaleY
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
