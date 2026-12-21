package com.sanjog.pdfscrollreader.data.repository

import android.content.Context
import android.util.Log

/** Updates the saved display name everywhere the app stores a reference to the same PDF URI. */
class PdfRenameRepository(context: Context) {
    private val displayNames = PdfDisplayNameRepository(context)
    private val library = PdfLibraryRepository(context)
    private val setlists = SetlistRepository(context)
    private val recentlyOpened = RecentlyOpenedRepository(context)

    fun rename(uri: String, displayName: String): Boolean {
        val name = displayName.trim()
        if (name.isEmpty()) return false

        return try {
            val libraryUpdated = library.rename(uri, name)
            val setlistsUpdated = setlists.renamePdf(uri, name)
            val recentUpdated = recentlyOpened.renameDisplayName(uri, name)
            val wasRenamed = libraryUpdated || setlistsUpdated || recentUpdated
            if (wasRenamed) displayNames.setDisplayName(uri, name)
            wasRenamed
        } catch (exception: Exception) {
            Log.e(TAG, "Could not rename PDF metadata for $uri", exception)
            false
        }
    }

    private companion object {
        const val TAG = "PdfRenameRepository"
    }
}
