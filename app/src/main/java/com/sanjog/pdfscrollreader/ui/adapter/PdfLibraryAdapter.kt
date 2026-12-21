package com.sanjog.pdfscrollreader.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sanjog.pdfscrollreader.data.model.PdfLibraryEntry
import com.sanjog.pdfscrollreader.databinding.ItemRecentDocumentBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PdfLibraryAdapter(
    private val onItemClick: (PdfLibraryEntry) -> Unit,
    private val onLongClick: (PdfLibraryEntry) -> Unit,
    private val onOptionsClick: (PdfLibraryEntry) -> Unit
) : ListAdapter<PdfLibraryEntry, PdfLibraryAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemRecentDocumentBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    inner class ViewHolder(private val binding: ItemRecentDocumentBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: PdfLibraryEntry) {
            binding.tvName.text = item.displayName
            val timestamp = item.lastOpenedAt.takeIf { it > 0L } ?: item.addedAt
            val date = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestamp))
            val status = if (item.lastOpenedAt > 0L) "Opened $date" else "Added $date"
            binding.tvInfo.text = if (item.isFavorite) "Favorite - $status" else status
            binding.root.setOnClickListener { onItemClick(item) }
            binding.btnMore.setOnClickListener { onOptionsClick(item) }
            binding.root.setOnLongClickListener {
                onLongClick(item)
                true
            }
        }
    }

    private companion object DiffCallback : DiffUtil.ItemCallback<PdfLibraryEntry>() {
        override fun areItemsTheSame(oldItem: PdfLibraryEntry, newItem: PdfLibraryEntry) = oldItem.uri == newItem.uri
        override fun areContentsTheSame(oldItem: PdfLibraryEntry, newItem: PdfLibraryEntry) = oldItem == newItem
    }
}
