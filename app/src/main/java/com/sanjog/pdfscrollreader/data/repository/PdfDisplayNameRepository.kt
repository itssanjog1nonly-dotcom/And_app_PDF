package com.sanjog.pdfscrollreader.data.repository

import android.content.Context
import android.util.Base64

/** Persists app-local PDF names keyed by document URI so future imports retain a rename. */
class PdfDisplayNameRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDisplayName(uri: String, fallback: String): String =
        prefs.getString(nameKey(uri), null)?.takeIf { it.isNotBlank() } ?: fallback

    fun setDisplayName(uri: String, displayName: String) {
        prefs.edit().putString(nameKey(uri), displayName).apply()
    }

    private fun nameKey(uri: String): String =
        KEY_PREFIX + Base64.encodeToString(
            uri.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )

    private companion object {
        const val PREFS_NAME = "pdf_display_names"
        const val KEY_PREFIX = "name_"
    }
}
