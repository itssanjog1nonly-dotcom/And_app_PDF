package com.sanjog.pdfscrollreader.ui.fragment.pdfviewer

/** Splits active song time between the opening count-in and duration-based scrolling. */
internal class PlaybackClock(
    private val leadInSeconds: Int,
    resume: Boolean
) {
    private var remainingMs = if (resume) 0L else leadInSeconds * 1000L
    private var fractionalPixels = 0.0

    val countdown: Int get() = ((remainingMs + 999) / 1000).toInt()

    fun step(elapsedMs: Long, distancePx: Float, songSeconds: Int): Int {
        if (elapsedMs <= 0 || distancePx <= 0) return 0
        val held = minOf(remainingMs, elapsedMs)
        remainingMs -= held
        val movingMs = (songSeconds - leadInSeconds).coerceAtLeast(1) * 1000L
        fractionalPixels += distancePx.toDouble() * (elapsedMs - held) / movingMs
        val pixels = fractionalPixels.toInt()
        fractionalPixels -= pixels
        return pixels
    }
}
