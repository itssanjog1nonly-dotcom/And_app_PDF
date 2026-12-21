package com.sanjog.pdfscrollreader.ui.fragment

import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.widget.EditText
import androidx.appcompat.app.AlertDialog

/** Shows a validated, app-local rename dialog while preserving the PDF extension. */
object PdfRenameDialog {
    fun show(context: Context, currentName: String, onRename: (String) -> Unit) {
        val initialName = currentName.removePdfExtension()
        val input = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            filters = arrayOf(InputFilter.LengthFilter(MAX_NAME_LENGTH))
            setSingleLine(true)
            setText(initialName)
            setSelection(0, text.length)
        }
        val dialog = AlertDialog.Builder(context)
            .setTitle("Rename PDF")
            .setMessage("This changes the name in PdfScrollReader only; the original file is unchanged.")
            .setView(input)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val typedName = input.text.toString().trim()
                if (typedName.isEmpty()) {
                    input.error = "Enter a name"
                    return@setOnClickListener
                }

                val displayName = if (typedName.endsWith(PDF_EXTENSION, ignoreCase = true)) {
                    typedName
                } else {
                    "$typedName$PDF_EXTENSION"
                }
                onRename(displayName)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun String.removePdfExtension(): String =
        if (endsWith(PDF_EXTENSION, ignoreCase = true)) dropLast(PDF_EXTENSION.length) else this

    private const val PDF_EXTENSION = ".pdf"
    private const val MAX_NAME_LENGTH = 200
}
