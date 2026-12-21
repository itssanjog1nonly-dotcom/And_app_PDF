package com.sanjog.pdfscrollreader.ui.fragment.pdfviewer

import android.util.Log
import androidx.pdf.view.PdfView

/** Keeps AndroidX's native tile requests moving after a completed pinch or drag. */
internal class PdfPlaybackTiles {
    companion object {
        private val scrollRange = runCatching {
            PdfView::class.java.getDeclaredMethod("computeVerticalScrollRange").apply { isAccessible = true }
        }.getOrNull()

        fun range(view: PdfView): Int = try {
            scrollRange?.invoke(view) as? Int ?: view.height
        } catch (_: ReflectiveOperationException) {
            view.height
        }
    }

    private var nextRefreshMs = 0L
    private var unavailable = false

    // In alpha17, GestureTracker.matches still sees the last ZOOM/DRAG after IDLE.
    // PdfView then skips this step of onViewportChanged until page membership changes.
    private val updateVisibility by lazy {
        PdfView::class.java.getDeclaredMethod("maybeUpdatePageVisibility").apply {
            isAccessible = true
        }
    }

    fun onScroll(view: PdfView, now: Long) {
        if (now < nextRefreshMs) return
        nextRefreshMs = now + 50
        refresh(view)
    }

    fun refresh(view: PdfView) {
        if (unavailable || !view.isAttachedToWindow || view.gestureState != PdfView.GESTURE_STATE_IDLE) return
        try {
            updateVisibility.invoke(view)
        } catch (error: Exception) {
            // A library update must not prevent playback if its internal API changes.
            unavailable = true
            Log.w("PdfPlaybackTiles", "Native tile refresh unavailable; using default rendering", error)
        }
    }
}
