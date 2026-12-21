package com.sanjog.pdfscrollreader.ui.fragment

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.fragment.app.Fragment
import com.sanjog.pdfscrollreader.databinding.FragmentFilePickerBinding
import com.sanjog.pdfscrollreader.ui.MainActivity
import com.sanjog.pdfscrollreader.ui.adapter.PdfLibraryAdapter
import com.sanjog.pdfscrollreader.data.model.RecentlyOpenedEntry
import com.sanjog.pdfscrollreader.data.model.PdfLibraryEntry
import com.sanjog.pdfscrollreader.data.model.SetlistEntry
import com.sanjog.pdfscrollreader.data.repository.PdfLibraryRepository
import com.sanjog.pdfscrollreader.data.repository.PdfRenameRepository
import com.sanjog.pdfscrollreader.data.repository.RecentlyOpenedRepository
import com.sanjog.pdfscrollreader.data.repository.SetlistRepository
import com.sanjog.pdfscrollreader.util.SaftUtil
import androidx.recyclerview.widget.LinearLayoutManager

class FilePickerFragment : Fragment() {

    private var _binding: FragmentFilePickerBinding? = null
    private val binding get() = _binding!!
    
    private lateinit var libraryAdapter: PdfLibraryAdapter
    private lateinit var libraryRepository: PdfLibraryRepository
    private lateinit var recentRepository: RecentlyOpenedRepository
    private var libraryEntries: List<PdfLibraryEntry> = emptyList()
    private var searchQuery = ""
    private var sortOrder = LibrarySort.RECENT_ACTIVITY

    private enum class LibrarySort(val label: String) {
        RECENT_ACTIVITY("Recent activity"),
        NAME_ASCENDING("Name A-Z"),
        NAME_DESCENDING("Name Z-A"),
        RECENTLY_ADDED("Recently added"),
        FAVORITES_FIRST("Favorites first")
    }

    interface FilePickerListener {
        fun onPdfSelected(uri: Uri, allowTemporaryAccess: Boolean)
    }

    private var listener: FilePickerListener? = null

    private val openPdfLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val hasPersistentAccess = SaftUtil.ensurePersistedReadPermission(requireContext(), it)
            listener?.onPdfSelected(it, allowTemporaryAccess = !hasPersistentAccess)
        }
    }

    private val importPdfsLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@registerForActivityResult

        var imported = 0
        var duplicates = 0
        var failed = 0
        uris.forEach { uri ->
            try {
                if (!SaftUtil.ensurePersistedReadPermission(requireContext(), uri)) {
                    failed++
                } else if (libraryRepository.addImported(uri)) {
                    imported++
                } else {
                    duplicates++
                }
            } catch (_: Exception) {
                failed++
            }
        }
        loadLibrary()

        val message = buildString {
            append("Imported $imported PDF${if (imported == 1) "" else "s"}")
            if (duplicates > 0) append("; $duplicates already in library")
            if (failed > 0) append("; $failed could not be imported")
        }
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        if (context is FilePickerListener) {
            listener = context
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFilePickerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        recentRepository = RecentlyOpenedRepository(requireContext())
        libraryRepository = PdfLibraryRepository(requireContext())
        setupLibraryRecyclerView()
        
        binding.btnOpenFile.setOnClickListener {
            openPdfLauncher.launch(arrayOf("application/pdf"))
        }
        binding.btnImportMultiple.setOnClickListener {
            importPdfsLauncher.launch(arrayOf("application/pdf"))
        }
        binding.btnLibrarySort.setOnClickListener { showSortOptions() }
        binding.btnMySetlists.setOnClickListener {
            (requireActivity() as? MainActivity)?.showSetlists()
        }

        binding.etLibrarySearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString().orEmpty()
                renderLibrary()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        loadLibrary()
    }

    private fun setupLibraryRecyclerView() {
        libraryAdapter = PdfLibraryAdapter(
            onItemClick = { entry ->
                val uri = Uri.parse(entry.uri)
                listener?.onPdfSelected(uri, allowTemporaryAccess = false)
            },
            onLongClick = ::showLibraryItemOptions,
            onOptionsClick = ::showLibraryItemOptions
        )
        binding.rvRecentlyOpened.layoutManager = LinearLayoutManager(requireContext())
        binding.rvRecentlyOpened.adapter = libraryAdapter
    }

    private fun showSortOptions() {
        val popup = PopupMenu(requireContext(), binding.btnLibrarySort)
        LibrarySort.values().forEachIndexed { index, option ->
            popup.menu.add(0, index, index, option.label)
        }
        popup.setOnMenuItemClickListener { item: MenuItem ->
            sortOrder = LibrarySort.values().getOrElse(item.itemId) { LibrarySort.RECENT_ACTIVITY }
            binding.btnLibrarySort.text = sortOrder.label
            renderLibrary()
            true
        }
        popup.show()
    }

    private fun showLibraryItemOptions(entry: PdfLibraryEntry) {
        val favoriteLabel = if (entry.isFavorite) "Remove from Favorites" else "Add to Favorites"
        val options = arrayOf("Open", "Rename", "Add to Setlist...", favoriteLabel, "Remove from Library")
        AlertDialog.Builder(requireContext())
            .setTitle(entry.displayName)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        val uri = Uri.parse(entry.uri)
                        listener?.onPdfSelected(uri, allowTemporaryAccess = false)
                    }
                    1 -> showRenamePdfDialog(entry)
                    2 -> showAddToSetlistDialog(entry)
                    3 -> {
                        val isFavorite = libraryRepository.toggleFavorite(entry.uri)
                        Toast.makeText(
                            requireContext(),
                            if (isFavorite) "Added to Favorites" else "Removed from Favorites",
                            Toast.LENGTH_SHORT
                        ).show()
                        loadLibrary()
                    }
                    4 -> confirmRemoveFromLibrary(entry)
                }
            }
            .show()
    }

    private fun showRenamePdfDialog(entry: PdfLibraryEntry) {
        PdfRenameDialog.show(requireContext(), entry.displayName) { newName ->
            if (PdfRenameRepository(requireContext()).rename(entry.uri, newName)) {
                loadLibrary()
                Toast.makeText(requireContext(), "PDF renamed", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "Could not rename this PDF", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun confirmRemoveFromLibrary(entry: PdfLibraryEntry) {
        AlertDialog.Builder(requireContext())
            .setTitle("Remove from Library?")
            .setMessage("This removes the PDF from this app's library only. The original file and annotations are not deleted.")
            .setPositiveButton("Remove") { _, _ ->
                libraryRepository.remove(entry.uri)
                loadLibrary()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddToSetlistDialog(entry: PdfLibraryEntry) {
        val repo = SetlistRepository(requireContext())
        val setlists = repo.getAll()
        if (setlists.isEmpty()) {
            Toast.makeText(requireContext(), "No setlists yet. Create one first!", Toast.LENGTH_SHORT).show()
            return
        }
        val names = setlists.map { it.name }.toTypedArray()
        AlertDialog.Builder(requireContext())
            .setTitle("Add to Setlist")
            .setItems(names) { _, which ->
                val target = setlists[which]
                val uri = entry.uri
                // Duplicate check
                if (target.entries.any { it.pdfUri == uri }) {
                    Toast.makeText(requireContext(), "Already in ${target.name}", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                val newEntry = SetlistEntry(
                    pdfUri = uri,
                    displayName = entry.displayName,
                    orderIndex = target.entries.size
                )
                repo.addEntry(target.id, newEntry)
                Toast.makeText(requireContext(), "Added to ${target.name}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun loadLibrary() {
        libraryRepository.migrateRecentEntries(recentRepository.getAll())
        libraryEntries = libraryRepository.getAll()
        renderLibrary()
    }

    private fun renderLibrary() {
        if (!::libraryAdapter.isInitialized) return
        val query = searchQuery.trim()
        val filtered = libraryEntries
            .filter { query.isEmpty() || it.displayName.contains(query, ignoreCase = true) }
            .let { entries ->
                when (sortOrder) {
                    LibrarySort.RECENT_ACTIVITY -> entries.sortedWith(
                        compareByDescending<PdfLibraryEntry> { maxOf(it.lastOpenedAt, it.addedAt) }
                            .thenBy { it.displayName.lowercase() }
                    )
                    LibrarySort.NAME_ASCENDING -> entries.sortedBy { it.displayName.lowercase() }
                    LibrarySort.NAME_DESCENDING -> entries.sortedByDescending { it.displayName.lowercase() }
                    LibrarySort.RECENTLY_ADDED -> entries.sortedByDescending { it.addedAt }
                    LibrarySort.FAVORITES_FIRST -> entries.sortedWith(
                        compareByDescending<PdfLibraryEntry> { it.isFavorite }
                            .thenByDescending { maxOf(it.lastOpenedAt, it.addedAt) }
                    )
                }
            }
        libraryAdapter.submitList(filtered)
        binding.rvRecentlyOpened.visibility = if (filtered.isNotEmpty()) View.VISIBLE else View.GONE
        binding.etLibrarySearch.visibility = if (libraryEntries.isNotEmpty()) View.VISIBLE else View.GONE
        val hasLibraryEntries = libraryEntries.isNotEmpty()
        binding.tvRecentlyOpenedLabel.text = when {
            query.isNotEmpty() && filtered.isEmpty() -> "No matching PDFs"
            query.isNotEmpty() -> "Search Results"
            else -> "Your PDF Library"
        }
        binding.cardPickerHero.visibility = if (hasLibraryEntries) View.GONE else View.VISIBLE
        binding.tvPickerTitle.visibility = if (hasLibraryEntries) View.GONE else View.VISIBLE
        binding.tvPickerSubtitle.visibility = if (hasLibraryEntries) View.GONE else View.VISIBLE

        val panelParams = binding.layoutPickerContent.layoutParams as ConstraintLayout.LayoutParams
        panelParams.topToTop = ConstraintLayout.LayoutParams.PARENT_ID
        panelParams.bottomToBottom = if (hasLibraryEntries) {
            ConstraintLayout.LayoutParams.UNSET
        } else {
            ConstraintLayout.LayoutParams.PARENT_ID
        }
        panelParams.topMargin = if (hasLibraryEntries) (16 * resources.displayMetrics.density).toInt() else 0
        binding.layoutPickerContent.layoutParams = panelParams
    }

    override fun onResume() {
        super.onResume()
        if (::libraryRepository.isInitialized) loadLibrary()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
    }
}
