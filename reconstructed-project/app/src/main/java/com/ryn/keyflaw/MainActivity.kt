package com.ryn.keyflaw

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

/**
 * Temporary recovery-shell entry point.
 *
 * The original Keyflaw editor UI is still being reconstructed. This shell
 * exposes the requested Plugin Center without pretending that the original
 * editor or MatterAE runtime has already been restored.
 */
class MainActivity : Activity() {
    private val horizontalPadding = 22

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
    }

    private fun showHome() {
        val root = verticalLayout()
        root.setPadding(dp(horizontalPadding), dp(36), dp(horizontalPadding), dp(24))
        root.addView(label("KEYFLAW", 13f, Color.rgb(65, 105, 225), true))
        root.addView(label("Recovery build", 28f, Color.WHITE, true).apply {
            setPadding(0, dp(12), 0, dp(8))
        })
        root.addView(label(
            "The original editor is being reconstructed. Your original Keyflaw installation and its project data remain separate.",
            15f, Color.LTGRAY, false
        ))
        root.addView(actionButton("Open Editor") { startActivity(Intent(this, EditorActivity::class.java)) }, spacedParams(0, 16))
        root.addView(actionButton("Open Plugin Center") { showPluginCenter() }, spacedParams(0, 10))
        root.addView(label(
            "Plugin Center is the first new recovery-shell feature. MatterAE is listed as the first compatibility target; it is not yet runnable here.",
            13f, Color.GRAY, false
        ), spacedParams(0, 16))
        setContentView(root)
    }

    private fun showPluginCenter() {
        val content = verticalLayout()
        content.setPadding(dp(horizontalPadding), dp(24), dp(horizontalPadding), dp(32))
        content.addView(actionButton("← Back") { showHome() })
        content.addView(label("Plugin Center", 27f, Color.WHITE, true), spacedParams(0, 18))
        content.addView(label(
            "This is for real application extensions, not shader/effect-suite packs. The manager is being designed around separate plugin adapters so future formats can be added without rewriting the whole app.",
            14f, Color.LTGRAY, false
        ), spacedParams(0, 8))

        content.addView(sectionTitle("First compatibility target"), spacedParams(0, 24))
        val matterCard = verticalLayout()
        matterCard.setPadding(dp(16), dp(14), dp(16), dp(14))
        matterCard.setBackgroundColor(Color.rgb(35, 39, 50))
        matterCard.addView(label("MatterAE 2.1.2", 19f, Color.WHITE, true))
        matterCard.addView(label("Adobe CEP / ZXP extension", 13f, Color.rgb(150, 175, 255), true), spacedParams(0, 5))
        matterCard.addView(label(
            "First target · Compatibility work planned\nOriginal panel UI, JavaScript physics engine, and host operations must be connected through an Android adapter. A .zxp cannot be installed or executed directly by Android.",
            13f, Color.LTGRAY, false
        ), spacedParams(0, 9))
        content.addView(matterCard, spacedParams(0, 8))

        content.addView(sectionTitle("Request another plugin"), spacedParams(0, 26))
        content.addView(label("Plugin name", 13f, Color.LTGRAY, true), spacedParams(0, 8))
        val nameInput = editField("e.g. Plugin name")
        content.addView(nameInput, spacedParams(0, 6))

        content.addView(label("Plugin format", 13f, Color.LTGRAY, true), spacedParams(0, 14))
        val formats = listOf("Adobe CEP / ZXP", "Web / HTML / JavaScript", "Native Android", "Other / Not sure")
        val formatPicker = Spinner(this)
        formatPicker.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, formats)
        content.addView(formatPicker, spacedParams(0, 4))

        content.addView(label("What should it do?", 13f, Color.LTGRAY, true), spacedParams(0, 14))
        val detailsInput = editField("Describe the plugin and the features you want supported").apply {
            minLines = 3
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        content.addView(detailsInput, spacedParams(0, 6))

        val requestList = verticalLayout()
        content.addView(actionButton("Save plugin request") {
            val pluginName = nameInput.text.toString().trim()
            val details = detailsInput.text.toString().trim()
            if (pluginName.isBlank()) {
                nameInput.error = "Enter a plugin name"
                return@actionButton
            }
            if (pluginName.length > 100 || details.length > 2000) {
                Toast.makeText(this, "Name or description is too long", Toast.LENGTH_SHORT).show()
                return@actionButton
            }
            val request = PluginRequest(
                name = pluginName,
                format = formatPicker.selectedItem.toString(),
                details = details,
                createdAt = System.currentTimeMillis()
            )
            when (PluginRequestStore.add(this, request)) {
                AddRequestResult.ADDED -> {
                    nameInput.text.clear()
                    detailsInput.text.clear()
                    Toast.makeText(this, "Request saved on this device", Toast.LENGTH_SHORT).show()
                    renderRequests(requestList)
                }
                AddRequestResult.DUPLICATE ->
                    Toast.makeText(this, "That request is already saved", Toast.LENGTH_SHORT).show()
            }
        }, spacedParams(0, 18))

        content.addView(sectionTitle("Your saved requests"), spacedParams(0, 28))
        content.addView(requestList, spacedParams(0, 8))
        renderRequests(requestList)
        content.addView(actionButton("Share saved requests") {
            val requests = PluginRequestStore.getAll(this)
            if (requests.isEmpty()) {
                Toast.makeText(this, "There are no saved requests to share", Toast.LENGTH_SHORT).show()
            } else {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Keyflaw plugin support requests")
                    putExtra(Intent.EXTRA_TEXT, PluginRequestStore.exportText(this@MainActivity))
                }
                startActivity(Intent.createChooser(shareIntent, "Share plugin requests"))
            }
        }, spacedParams(0, 12))

        content.addView(label(
            "Requests are stored locally on this installation only. Nothing is uploaded or sent automatically.",
            12f, Color.GRAY, false
        ), spacedParams(0, 22))

        val scroll = ScrollView(this).apply { isFillViewport = true }
        scroll.addView(content)
        setContentView(scroll)
    }

    private fun renderRequests(container: LinearLayout) {
        container.removeAllViews()
        val requests = PluginRequestStore.getAll(this)
        if (requests.isEmpty()) {
            container.addView(label("No requests saved yet.", 13f, Color.GRAY, false))
            return
        }
        requests.asReversed().forEach { request ->
            val card = verticalLayout()
            card.setPadding(dp(12), dp(10), dp(12), dp(10))
            card.setBackgroundColor(Color.rgb(35, 39, 50))
            card.addView(label(request.name, 15f, Color.WHITE, true))
            card.addView(label(request.format, 12f, Color.rgb(150, 175, 255), true), spacedParams(0, 4))
            if (request.details.isNotBlank()) {
                card.addView(label(request.details, 13f, Color.LTGRAY, false), spacedParams(0, 5))
            }
            container.addView(card, spacedParams(0, 8))
        }
    }

    private fun verticalLayout() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setLineSpacing(dp(2).toFloat(), 1.12f)
        }

    private fun sectionTitle(value: String) =
        label(value, 17f, Color.WHITE, true)

    private fun editField(hintText: String) = EditText(this).apply {
        hint = hintText
        textSize = 14f
        setTextColor(Color.WHITE)
        setHintTextColor(Color.GRAY)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        setBackgroundColor(Color.rgb(42, 46, 58))
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }

    private fun actionButton(title: String, action: () -> Unit) =
        Button(this).apply {
            text = title
            isAllCaps = false
            setOnClickListener { action() }
        }

    private fun spacedParams(top: Int, bottom: Int) =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

private data class PluginRequest(
    val name: String,
    val format: String,
    val details: String,
    val createdAt: Long
)

private enum class AddRequestResult { ADDED, DUPLICATE }

/** Local-only request store. It does not download or execute plugin code. */
private object PluginRequestStore {
    private const val PREFS = "plugin_center_requests"
    private const val KEY_REQUESTS = "requests_v1"

    fun getAll(context: Context): List<PluginRequest> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_REQUESTS, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val name = item.optString("name").trim()
                    if (name.isNotEmpty()) {
                        add(
                            PluginRequest(
                                name = name,
                                format = item.optString("format", "Other / Not sure"),
                                details = item.optString("details"),
                                createdAt = item.optLong("createdAt")
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun add(context: Context, request: PluginRequest): AddRequestResult {
        val existing = getAll(context)
        if (existing.any {
            it.name.equals(request.name, ignoreCase = true) &&
                it.format == request.format
        }) return AddRequestResult.DUPLICATE

        val array = JSONArray()
        (existing + request).forEach { item ->
            array.put(
                JSONObject()
                    .put("name", item.name)
                    .put("format", item.format)
                    .put("details", item.details)
                    .put("createdAt", item.createdAt)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REQUESTS, array.toString())
            .apply()
        return AddRequestResult.ADDED
    }

    fun exportText(context: Context): String {
        return getAll(context).joinToString(separator = "\n\n") { request ->
            buildString {
                append("Plugin: ").append(request.name).append('\n')
                append("Format: ").append(request.format).append('\n')
                append("Requested features: ").append(request.details.ifBlank { "Not specified" })
            }
        }
    }
}
