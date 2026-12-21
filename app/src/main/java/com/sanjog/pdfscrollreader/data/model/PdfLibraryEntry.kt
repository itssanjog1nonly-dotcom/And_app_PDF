package com.sanjog.pdfscrollreader.data.model

data class PdfLibraryEntry(
    val uri: String,
    val displayName: String,
    val addedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0L,
    val isFavorite: Boolean = false
)
