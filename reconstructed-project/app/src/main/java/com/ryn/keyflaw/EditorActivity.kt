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
 * selection, visibility, timeline scrubbing, opacity keyframes, undo/redo and save.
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
                    setOnClickListener { selectedId = layer.id; refreshEditor() }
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
            addView(smallButton("＋ Keyframe") { addOpacityKeyframe() })
            addView(label("Opacity track · linear / hold / easing", 11f, muted, false).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), 0, 0, 0)
            })
        })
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
    private fun addOpacityKeyframe() {
        val layer = selectedLayer() ?: return
        val existing = layer.tracks.firstOrNull { it.property == "opacity" }
            ?: PropertyTrack("opacity", emptyList())
        val track = existing.upsert(Keyframe(playhead, layer.transform.opacity, Interpolation.EASE_IN_OUT))
        updateLayer(layer.id) { current ->
            current.copy(tracks = current.tracks.filterNot { it.property == "opacity" } + track)
        }
        Toast.makeText(this, "Opacity keyframe added at frame $playhead", Toast.LENGTH_SHORT).show()
    }

    private fun commit(next: EditorProject) {
        project = next
        history.commit(next)
        refreshPreview()
    }

    private fun applyHistoryState() {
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
        if (::history.isInitialized) saveProject(showToast = false)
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
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val centerY = height / 2f
            markerPaint.color = 0xFF465064.toInt()
            markerPaint.strokeWidth = dp(2).toFloat()
            canvas.drawLine(0f, centerY, width.toFloat(), centerY, markerPaint)
            val last = (project.composition.durationFrames - 1).coerceAtLeast(1)
            val track = selectedLayer()?.tracks?.firstOrNull { it.property == "opacity" }
            markerPaint.color = accent
            track?.keyframes?.forEach { keyframe ->
                val x = width * (keyframe.frame.toFloat() / last)
                canvas.drawCircle(x, centerY, dp(4).toFloat(), markerPaint)
            }
            markerPaint.color = text
            val playheadX = width * (playhead.toFloat() / last)
            canvas.drawLine(playheadX, 0f, playheadX, height.toFloat(), markerPaint)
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
                val centerX = left + cw / 2f + t.position.x * scale
                val centerY = top + ch / 2f + t.position.y * scale
                val save = canvas.save()
                canvas.rotate(t.rotation, centerX, centerY)
                val animatedOpacity = layer.tracks.firstOrNull { it.property == "opacity" }
                    ?.valueAt(playhead.toFloat(), t.opacity) ?: t.opacity
                val alpha = (animatedOpacity.coerceIn(0f, 1f) * 255).toInt()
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
