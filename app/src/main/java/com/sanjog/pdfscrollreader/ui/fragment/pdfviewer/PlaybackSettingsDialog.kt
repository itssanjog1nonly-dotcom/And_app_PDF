package com.sanjog.pdfscrollreader.ui.fragment.pdfviewer

import android.content.Context
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.sanjog.pdfscrollreader.R

/** Edits a score's duration and the portion to hold still before the first scroll. */
internal object PlaybackSettingsDialog {
    const val MAX_LEAD_IN = 5

    fun show(context: Context, duration: Int, leadIn: Int, save: (Int, Int) -> Unit) {
        val padding = (context.resources.displayMetrics.density * 16).toInt()
        val form = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(padding, 0, padding, padding)
        }
        val minutes = NumberPicker(context).apply {
            maxValue = 60
            value = duration / 60
            wrapSelectorWheel = false
            contentDescription = context.getString(R.string.minutes)
        }
        val seconds = NumberPicker(context).apply {
            maxValue = 59
            value = duration % 60
            contentDescription = context.getString(R.string.seconds)
        }
        form.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER
            addView(minutes)
            addView(TextView(context).apply { text = " : "; textSize = 24f })
            addView(seconds)
        })
        val choices = (0..MAX_LEAD_IN).map {
            if (it == 0) context.getString(R.string.lead_in_off)
            else context.getString(R.string.lead_in_seconds, it)
        }
        val delay = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, choices)
            setSelection(leadIn)
            minimumHeight = 3 * padding
        }
        form.addView(delay)
        form.addView(TextView(context).apply { setText(R.string.lead_in_hint) })
        AlertDialog.Builder(context)
            .setTitle(R.string.song_duration)
            .setView(form)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                form.clearFocus()
                save((minutes.value * 60 + seconds.value).coerceIn(10, 3600), delay.selectedItemPosition)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
