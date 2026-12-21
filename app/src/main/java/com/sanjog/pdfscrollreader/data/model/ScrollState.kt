// FILE: app/src/main/java/com/sanjog/pdfscrollreader/data/model/ScrollState.kt
package com.sanjog.pdfscrollreader.data.model

import com.sanjog.pdfscrollreader.util.Constants

data class ScrollState(
    val isAutoScrollEnabled: Boolean,
    val scrollPositionPx: Float,
    val scrollDurationMs: Long = Constants.DEFAULT_SCROLL_DURATION_MS,
    val isLoopEnabled: Boolean,
    val lastUserInteractionTime: Long = System.currentTimeMillis(),
    val zoomLevel: Float = 1.0f
)
