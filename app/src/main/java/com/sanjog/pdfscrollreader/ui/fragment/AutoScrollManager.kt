package com.sanjog.pdfscrollreader.ui.fragment

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.sanjog.pdfscrollreader.R
import androidx.pdf.view.PdfView
import com.sanjog.pdfscrollreader.ui.fragment.pdfviewer.PlaybackClock
import com.sanjog.pdfscrollreader.ui.fragment.pdfviewer.PlaybackSettingsDialog
import com.sanjog.pdfscrollreader.databinding.FragmentPdfViewerBinding
import com.sanjog.pdfscrollreader.ui.fragment.pdfviewer.PdfPlaybackTiles
import com.sanjog.pdfscrollreader.util.Constants

class AutoScrollManager(
    private val context: Context,
    binding: FragmentPdfViewerBinding,
    private val pdfUriString: String?,
    private var pdfViewerFragment: PdfViewerFragment? = null,
    private val onIsPlayingChanged: (Boolean) -> Unit
) {
    var durationSeconds: Int = (Constants.DEFAULT_SCROLL_DURATION_MS / 1000L).toInt()
    private val scrollHandler = Handler(Looper.getMainLooper())
    private var scrollRunnable: Runnable? = null
    private var _binding: FragmentPdfViewerBinding? = binding
    private val settings = context.getSharedPreferences("pdf_scroll_settings", Context.MODE_PRIVATE)
    private var leadInSeconds = 3
    private var hasStarted = false
    private var displayedCount = -1
    private var targetPdfView: PdfView? = null
    private val tiles = PdfPlaybackTiles()

    var isPlaying = false
        private set(value) {
            field = value
            onIsPlayingChanged(value)
        }

    var isDrawing = false
    var isUserTouching = false
    var lastUserInteractionTime = 0L
    private val USER_SCROLL_COOLDOWN_MS = 700L

    init {
        if (pdfUriString != null) {
            durationSeconds = settings.getInt("${pdfUriString}_duration", durationSeconds).coerceIn(10, 3600)
            leadInSeconds = settings.getInt("${pdfUriString}_lead_in", leadInSeconds)
                .coerceIn(0, PlaybackSettingsDialog.MAX_LEAD_IN)
        }
        binding.tvDurationDisplay.contentDescription = context.getString(R.string.scroll_settings)
        binding.tvLengthLabel.setOnClickListener { showDurationPickerDialog {} }
        updateDurationDisplay()
    }

    fun setPdfViewerFragment(fragment: PdfViewerFragment) {
        this.pdfViewerFragment = fragment
    }

    fun setPdfView(pdfView: PdfView?) {
        this.targetPdfView = pdfView
    }

    fun onDestroy() {
        stopAutoScroll(refreshPdf = false)
        _binding = null
        targetPdfView = null
    }

    fun toggleAutoScroll() {
        if (isPlaying) stopAutoScroll()
        else startAutoScroll()
    }

    fun startAutoScroll() {
        val pdfView = targetPdfView ?: return
        if (isPlaying || !pdfView.isAttachedToWindow || pdfView.height == 0 || pdfView.pdfDocument == null) return

        val clock = PlaybackClock(leadInSeconds, resume = hasStarted && pdfView.scrollY > 0)
        if (!isUserTouching) lastUserInteractionTime = 0L
        isPlaying = true
        _binding?.root?.keepScreenOn = true
        showCountdown(clock.countdown)
        tiles.refresh(pdfView)

        scrollRunnable = object : Runnable {
            private var lastFrameTime = SystemClock.uptimeMillis()
            private var stalledSince: Long? = null

            override fun run() {
                if (!isPlaying || scrollRunnable !== this) return
                if (!pdfView.isAttachedToWindow || pdfView !== targetPdfView) {
                    stopAutoScroll(refreshPdf = false)
                    return
                }
                try {
                    val now = SystemClock.uptimeMillis()
                    val delta = now - lastFrameTime
                    lastFrameTime = now
                    val paused = isUserTouching || isDrawing ||
                        now - lastUserInteractionTime < USER_SCROLL_COOLDOWN_MS
                    if (paused) {
                        stalledSince = null
                    } else {
                        val distance = pdfViewerFragment?.getEstimatedTotalDistance()
                            ?: PdfPlaybackTiles.range(pdfView).toFloat()
                        val step = clock.step(delta, distance, durationSeconds)
                        showCountdown(clock.countdown)
                        if (step > 0) {
                            val start = pdfView.scrollY
                            pdfView.scrollBy(0, step)
                            if (pdfView.scrollY != start) {
                                hasStarted = true
                                stalledSince = null
                                tiles.onScroll(pdfView, now)
                                if (pdfView.scrollY >= distance.toInt() && pdfViewerFragment?.isLastPageVisible() == true) {
                                    stopAutoScroll()
                                    return
                                }
                            } else if (pdfViewerFragment?.isLastPageVisible() == true) {
                                stopAutoScroll()
                                return
                            } else if (stalledSince == null) {
                                stalledSince = now
                                tiles.refresh(pdfView)
                            }
                        } else if (distance <= 0f && stalledSince == null) {
                            stalledSince = now
                        }
                        // Give pending page metadata a chance to arrive, never inject a fling.
                        if (now - (stalledSince ?: now) >= 1500) {
                            stopAutoScroll()
                            return
                        }
                    }
                    scrollHandler.postDelayed(this, 16)
                } catch (e: Exception) {
                    android.util.Log.e("AutoScrollManager", "Scroll failed", e)
                    stopAutoScroll()
                }
            }
        }
        scrollHandler.post(scrollRunnable!!)
    }

    private fun showCountdown(count: Int) {
        if (displayedCount == count) return
        displayedCount = count
        _binding?.tvLengthLabel?.text = if (count == 0) context.getString(R.string.scroll_length)
            else context.getString(R.string.scroll_countdown, count)
    }
    fun stopAutoScroll(refreshPdf: Boolean = true) {
        val wasPlaying = isPlaying
        isPlaying = false
        _binding?.root?.keepScreenOn = false
        showCountdown(0)
        scrollRunnable?.let { scrollHandler.removeCallbacks(it) }
        scrollRunnable = null

        if (wasPlaying && refreshPdf) refreshPdfViewport()
    }

    fun refreshPdfViewportAfterZoom() {
        refreshPdfViewport()
    }

    private fun refreshPdfViewport() {
        targetPdfView?.let(tiles::refresh)
    }

    fun handleTimeMinus() {
        durationSeconds = (durationSeconds - 5).coerceAtLeast(10)
        saveDurationSetting()
        updateDurationDisplay()
    }

    fun handleTimePlus() {
        durationSeconds = (durationSeconds + 5).coerceAtMost(3600)
        saveDurationSetting()
        updateDurationDisplay()
    }

    fun showDurationPickerDialog(onDurationSet: () -> Unit) {
        if (isPlaying) stopAutoScroll()
        PlaybackSettingsDialog.show(context, durationSeconds, leadInSeconds) { duration, delay ->
            durationSeconds = duration
            leadInSeconds = delay
            saveDurationSetting()
            updateDurationDisplay()
            onDurationSet()
        }
    }

    private fun saveDurationSetting() {
        val uri = pdfUriString ?: return
        settings.edit()
            .putInt("${uri}_duration", durationSeconds)
            .putInt("${uri}_lead_in", leadInSeconds)
            .apply()
    }

    private fun updateDurationDisplay() {
        _binding?.tvDurationDisplay?.text = String.format(java.util.Locale.ROOT, "%02d:%02d", durationSeconds / 60, durationSeconds % 60)
    }
}
