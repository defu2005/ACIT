package org.acit

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowInsets
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val backends by lazy { PlaybackBackends(applicationContext, worker, main) }
    private var selected: Uri? = null
    private var playback: Playback? = null
    private var generation = 0L
    private var paused = false
    private var activeOutput: Pair<Int, Int>? = null
    private lateinit var preview: ImageView
    private lateinit var detail: TextView
    private lateinit var diagnostics: TextView
    private lateinit var sourceLabel: TextView
    private lateinit var playbackSettings: List<View>
    private lateinit var mediaSettings: List<View>
    private lateinit var mode: Spinner
    private lateinit var resolution: Spinner
    private lateinit var frameRate: Spinner
    private lateinit var loop: CheckBox
    private lateinit var rotation: Spinner
    private lateinit var mirror: CheckBox
    private lateinit var crop: CheckBox
    private lateinit var start: Button
    private lateinit var pause: Button
    private lateinit var stop: Button
    private lateinit var applyOutput: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val spacing = dp(16)
            setPadding(spacing, spacing, spacing, spacing)
        }
        val scroll = ScrollView(this).apply {
            addView(column)
            setOnApplyWindowInsetsListener { view, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val padding = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    view.setPadding(padding.left, padding.top, padding.right, padding.bottom)
                } else {
                    @Suppress("DEPRECATION")
                    view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                        insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        setContentView(scroll)
        column.addView(TextView(this).apply { text = "ACIT"; textSize = 28f })
        mode = spinner(PlaybackBackend.entries).apply { contentDescription = "Backend" }
        detail = TextView(this)
        sourceLabel = TextView(this)
        val picker = button("Choose image or video") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
            }
            @Suppress("DEPRECATION")
            startActivityForResult(intent, OPEN_MEDIA)
        }
        val synthetic = button("Use test pattern") {
            selected = null
            refresh()
        }
        resolution = spinner(listOf("320 × 180", "640 × 360", "1280 × 720"))
        frameRate = spinner(listOf("15 FPS", "24 FPS", "30 FPS"))
        resolution.contentDescription = "Resolution"
        frameRate.contentDescription = "Target frame rate"
        loop = CheckBox(this).apply { text = "Loop video" }
        rotation = spinner(listOf("0°", "90° clockwise", "180°", "270° clockwise")).apply {
            contentDescription = "Rotation"
        }
        mirror = CheckBox(this).apply { text = "Mirror horizontally" }
        crop = CheckBox(this).apply { text = "Crop to fill" }
        start = button("Start") { startPlayback() }
        pause = button("Pause") {
            paused = !paused
            playback?.setPaused(paused)
            pause.text = if (paused) "Resume" else "Pause"
            if (paused) diagnostics.text = "Paused"
        }
        stop = button("Stop") { stopPlayback("Stopped") }
        applyOutput = button("Restart with output settings") {
            if (playback != null && activeOutput != selectedOutput()) {
                stopPlayback("Restarting with new output settings")
                startPlayback(restarting = true)
            }
        }.apply { minimumHeight = dp(48) }
        diagnostics = TextView(this).apply { text = "Idle" }
        preview = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(240))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.BLACK)
            contentDescription = "Test frame preview"
        }
        mediaSettings = listOf(picker, synthetic, loop)
        playbackSettings = listOf(rotation, mirror, crop)
        listOf(mode, detail, sourceLabel, picker, synthetic, resolution, frameRate, applyOutput, loop, rotation, mirror, crop,
            start, pause, stop, preview, diagnostics).forEach { column.addView(it) }
        restoreSettings(savedInstanceState)
        val settingsListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?,
                position: Int, id: Long) = refresh()
        }
        listOf(mode, resolution, frameRate).forEach { it.onItemSelectedListener = settingsListener }
        refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("source_uri", selected?.toString())
        outState.putInt("backend", mode.selectedItemPosition)
        outState.putInt("resolution", resolution.selectedItemPosition)
        outState.putInt("frame_rate", frameRate.selectedItemPosition)
        outState.putInt("rotation", rotation.selectedItemPosition)
        outState.putBoolean("loop", loop.isChecked)
        outState.putBoolean("mirror", mirror.isChecked)
        outState.putBoolean("crop", crop.isChecked)
    }

    private fun restoreSettings(state: Bundle?) {
        selected = state?.getString("source_uri")?.let(Uri::parse)
        val defaultBackend = PlaybackBackend.FRAMES.ordinal
        mode.setSelection(state?.getInt("backend", defaultBackend) ?: defaultBackend)
        resolution.setSelection(state?.getInt("resolution", 1) ?: 1)
        frameRate.setSelection(state?.getInt("frame_rate", 2) ?: 2)
        rotation.setSelection(state?.getInt("rotation", 0) ?: 0)
        loop.isChecked = state?.getBoolean("loop") == true
        mirror.isChecked = state?.getBoolean("mirror") == true
        crop.isChecked = state?.getBoolean("crop") == true
    }

    private fun refresh() {
        val current = mode.selectedItem as? PlaybackBackend ?: return
        val availability = backends.availability(current)
        val idle = playback == null
        val editable = idle && availability.canStart
        val localMedia = current == PlaybackBackend.FRAMES
        mode.isEnabled = idle
        resolution.isEnabled = availability.canStart
        frameRate.isEnabled = availability.canStart
        playbackSettings.forEach { it.isEnabled = editable }
        mediaSettings.forEach { it.isEnabled = editable && localMedia }
        detail.text = availability.detail
        sourceLabel.visibility = if (availability.canStart) View.VISIBLE else View.GONE
        sourceLabel.text = if (localMedia && selected != null) "Source: selected media"
            else "Source: synthetic color bars"
        start.isEnabled = editable
        applyOutput.visibility = if (idle) View.GONE else View.VISIBLE
        applyOutput.isEnabled = !idle && activeOutput != selectedOutput()
        pause.isEnabled = !idle
        stop.isEnabled = !idle
        pause.text = if (paused) "Resume" else "Pause"
    }

    private fun selectedOutput(): Pair<Int, Int> =
        listOf(320, 640, 1280)[resolution.selectedItemPosition.coerceAtLeast(0)] to
            listOf(15, 24, 30)[frameRate.selectedItemPosition.coerceAtLeast(0)]

    private fun startPlayback(restarting: Boolean = false) {
        val current = mode.selectedItem as? PlaybackBackend ?: return
        if (!backends.availability(current).canStart || playback != null) return
        val token = ++generation
        val (width, fps) = selectedOutput()
        val config = PlaybackConfig(selected, width, width * 9 / 16,
            fps, loop.isChecked,
            quarterTurns = rotation.selectedItemPosition, mirror = mirror.isChecked, fill = crop.isChecked)
        activeOutput = width to fps
        diagnostics.text = if (restarting) "Restarting with new output settings" else "Opening source"
        playback = backends.start(current, config, { bitmap, message ->
            if (generation == token && !paused) {
                preview.setImageBitmap(bitmap)
                diagnostics.text = message
            } else {
                bitmap.recycle()
            }
        }, { message ->
            if (generation == token) stopPlayback(message)
        })
        refresh()
    }

    private fun stopPlayback(message: String) {
        generation++
        playback?.stop()
        playback = null
        activeOutput = null
        paused = false
        preview.setImageDrawable(null)
        diagnostics.text = message
        refresh()
    }

    @Deprecated("Matches the platform Activity result callback used by the picker.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == OPEN_MEDIA && resultCode == RESULT_OK) {
            selected = data?.data
            refresh()
        }
    }

    override fun onStop() {
        super.onStop()
        if (playback != null) stopPlayback("Stopped when ACIT moved to the background")
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun button(label: String, action: () -> Unit) =
        Button(this).apply { text = label; setOnClickListener { action() } }

    private fun <T> spinner(items: List<T>) = Spinner(this).apply {
        adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, items)
    }

    private fun dp(value: Int) = (resources.displayMetrics.density * value).toInt()

    private companion object {
        const val OPEN_MEDIA = 100
    }
}
