package com.sanjog.pdfscrollreader.ui.fragment

import android.widget.PopupMenu
import com.google.android.material.button.MaterialButton
import com.sanjog.pdfscrollreader.data.model.SetlistEntry

/** Controls setlist display sorting while preserving the persisted manual performance order. */
class SetlistSortController(
    private val button: MaterialButton,
    private val onOrderChanged: () -> Unit
) {
    enum class Order(val label: String) {
        MANUAL("Manual"),
        NAME_ASCENDING("Name A-Z"),
        NAME_DESCENDING("Name Z-A"),
        DURATION_SHORTEST("Duration: shortest"),
        DURATION_LONGEST("Duration: longest")
    }

    var currentOrder: Order = Order.MANUAL
        private set

    val allowsManualReorder: Boolean
        get() = currentOrder == Order.MANUAL

    init {
        updateButton()
        button.setOnClickListener { showOptions() }
    }

    fun sort(entries: List<SetlistEntry>): List<SetlistEntry> = when (currentOrder) {
        Order.MANUAL -> entries.sortedBy { it.orderIndex }
        Order.NAME_ASCENDING -> entries.sortedWith(
            compareBy<SetlistEntry> { it.displayName.trim().lowercase() }.thenBy { it.orderIndex }
        )
        Order.NAME_DESCENDING -> entries.sortedWith(
            compareByDescending<SetlistEntry> { it.displayName.trim().lowercase() }.thenBy { it.orderIndex }
        )
        Order.DURATION_SHORTEST -> entries.sortedWith(
            compareBy<SetlistEntry> { it.durationMinutes <= 0 }
                .thenBy { it.durationMinutes.takeIf { minutes -> minutes > 0 } ?: Int.MAX_VALUE }
                .thenBy { it.orderIndex }
        )
        Order.DURATION_LONGEST -> entries.sortedWith(
            compareBy<SetlistEntry> { it.durationMinutes <= 0 }
                .thenByDescending { it.durationMinutes }
                .thenBy { it.orderIndex }
        )
    }

    private fun showOptions() {
        val popup = PopupMenu(button.context, button)
        Order.values().forEachIndexed { index, order ->
            popup.menu.add(0, index, index, order.label)
        }
        popup.setOnMenuItemClickListener { item ->
            currentOrder = Order.values().getOrElse(item.itemId) { Order.MANUAL }
            updateButton()
            onOrderChanged()
            true
        }
        popup.show()
    }

    private fun updateButton() {
        button.text = "Sort: ${currentOrder.label}"
    }
}
