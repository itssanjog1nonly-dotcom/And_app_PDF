package com.sanjog.pdfscrollreader.data.repository

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.sanjog.pdfscrollreader.data.model.PdfLibraryEntry
import com.sanjog.pdfscrollreader.data.model.RecentlyOpenedEntry
import com.sanjog.pdfscrollreader.util.toDisplayName

/** Persists the user's PDF library independently from the bounded recent-position history. */
class PdfLibraryRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val displayNames = PdfDisplayNameRepository(appContext)
    private val gson = Gson()
    private val listType = object : TypeToken<MutableList<PdfLibraryEntry>>() {}.type

    fun getAll(): List<PdfLibraryEntry> = readAll()

    fun addImported(uri: Uri): Boolean {
        val entries = readAll()
        if (entries.any { it.uri == uri.toString() }) return false

        entries.add(
            0,
            PdfLibraryEntry(
                uri.toString(),
                displayNames.getDisplayName(uri.toString(), uri.toDisplayName(appContext))
            )
        )
        writeAll(entries)
        return true
    }

    fun recordOpened(uri: Uri) {
        val entries = readAll()
        val uriString = uri.toString()
        val now = System.currentTimeMillis()
        val index = entries.indexOfFirst { it.uri == uriString }
        if (index >= 0) {
            entries[index] = entries[index].copy(lastOpenedAt = now)
        } else {
            val name = displayNames.getDisplayName(uriString, uri.toDisplayName(appContext))
            entries.add(0, PdfLibraryEntry(uriString, name, now, now))
        }
        writeAll(entries)
    }

    fun toggleFavorite(uri: String): Boolean {
        val entries = readAll()
        val index = entries.indexOfFirst { it.uri == uri }
        if (index < 0) return false
        val updated = !entries[index].isFavorite
        entries[index] = entries[index].copy(isFavorite = updated)
        writeAll(entries)
        return updated
    }

    fun rename(uri: String, displayName: String): Boolean {
        val name = displayName.trim()
        if (name.isEmpty()) return false

        val entries = readAll()
        val index = entries.indexOfFirst { it.uri == uri }
        if (index < 0) return false
        if (entries[index].displayName != name) {
            entries[index] = entries[index].copy(displayName = name)
            writeAll(entries)
        }
        return true
    }

    /** Removes only the app's library reference; the original document is never deleted. */
    fun remove(uri: String) {
        writeAll(readAll().filterNot { it.uri == uri }.toMutableList())
    }

    fun migrateRecentEntries(entries: List<RecentlyOpenedEntry>) {
        if (prefs.getBoolean(KEY_LEGACY_MIGRATED, false)) return

        val library = readAll()
        val knownUris = library.mapTo(mutableSetOf()) { it.uri }
        entries.forEach { recent ->
            if (knownUris.add(recent.uri)) {
                val addedAt = recent.lastOpened.takeIf { it > 0L } ?: System.currentTimeMillis()
                library.add(
                    PdfLibraryEntry(
                        uri = recent.uri,
                        displayName = displayNames.getDisplayName(recent.uri, recent.displayName),
                        addedAt = addedAt,
                        lastOpenedAt = recent.lastOpened
                    )
                )
            }
        }
        writeAll(library)
        prefs.edit().putBoolean(KEY_LEGACY_MIGRATED, true).apply()
    }

    private fun readAll(): MutableList<PdfLibraryEntry> {
        val json = prefs.getString(KEY_ENTRIES, null) ?: return mutableListOf()
        return try {
            gson.fromJson<MutableList<PdfLibraryEntry>>(json, listType) ?: mutableListOf()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    private fun writeAll(entries: List<PdfLibraryEntry>) {
        prefs.edit().putString(KEY_ENTRIES, gson.toJson(entries)).apply()
    }

    private companion object {
        const val PREFS_NAME = "pdf_library"
        const val KEY_ENTRIES = "entries"
        const val KEY_LEGACY_MIGRATED = "legacy_recent_entries_migrated"
    }
}
