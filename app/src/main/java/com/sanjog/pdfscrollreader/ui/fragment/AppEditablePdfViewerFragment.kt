package com.sanjog.pdfscrollreader.ui.fragment

import android.util.Log
import android.os.Build
import androidx.annotation.RequiresExtension
import androidx.pdf.PdfDocument
import com.sanjog.pdfscrollreader.ui.fragment.pdfviewer.PdfPlaybackTiles
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfWriteHandle
import androidx.pdf.ink.EditablePdfViewerFragment
import androidx.pdf.view.PdfView

/**
 * A custom subclass of EditablePdfViewerFragment to expose lifecycle callbacks
 * for saving and applying edits.
 */
@RequiresExtension(extension = Build.VERSION_CODES.S, version = 18)
class AppEditablePdfViewerFragment : EditablePdfViewerFragment() {

    companion object {
        private const val ARG_DOCUMENT_URI = "document_uri"

        fun newInstance(uri: android.net.Uri): AppEditablePdfViewerFragment {
            return AppEditablePdfViewerFragment().apply {
                arguments = android.os.Bundle().apply {
                    putParcelable(ARG_DOCUMENT_URI, uri)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            val uri = androidx.core.os.BundleCompat.getParcelable(it, ARG_DOCUMENT_URI, android.net.Uri::class.java)
            if (uri != null) {
                documentUri = uri
            }
        }
    }

    interface Listener {
        fun onApplyEditsSuccess(handle: PdfWriteHandle)
        fun onApplyEditsFailed(throwable: Throwable)
        fun onDocumentLoaded()
        fun onDocumentLoadFailed(throwable: Throwable)
        fun onPdfViewCreated(pdfView: PdfView)
    }

    var listener: Listener? = null
    var currentPdfView: PdfView? = null
        private set

    @OptIn(ExperimentalPdfApi::class)
    override fun onPdfViewCreated(pdfView: PdfView) {
        super.onPdfViewCreated(pdfView)
        currentPdfView = pdfView
        listener?.onPdfViewCreated(pdfView)
    }

    val pageCount: Int
        get() = currentPdfView?.pdfDocument?.pageCount ?: 0

    fun getPageBounds(pageIndex: Int): android.graphics.RectF? {
        return currentPdfView?.let { view ->
            try {
                // Trying to get the page locations via reflection if possible
                val method = view.javaClass.getMethod("getPageLocation", Int::class.java)
                method.invoke(view, pageIndex) as? android.graphics.RectF
            } catch (e: Exception) {
                null
            }
        }
    }

    fun getPdfScrollRange(): Int = currentPdfView?.let(PdfPlaybackTiles::range) ?: 0

    override fun onApplyEditsSuccess(handle: PdfWriteHandle) {
        Log.d("AppEditablePdfFragment", "onApplyEditsSuccess")
        listener?.onApplyEditsSuccess(handle)
        super.onApplyEditsSuccess(handle)
    }

    override fun onApplyEditsFailed(throwable: Throwable) {
        Log.e("AppEditablePdfFragment", "onApplyEditsFailed", throwable)
        listener?.onApplyEditsFailed(throwable)
        super.onApplyEditsFailed(throwable)
    }

    override fun onLoadDocumentSuccess(document: PdfDocument) {
        super.onLoadDocumentSuccess(document)
        listener?.onDocumentLoaded()
    }

    override fun onLoadDocumentError(error: Throwable) {
        super.onLoadDocumentError(error)
        Log.e("AppEditablePdfFragment", "PDF document load failed", error)
        listener?.onDocumentLoadFailed(error)
    }

    override fun onDestroyView() {
        listener = null
        currentPdfView = null
        super.onDestroyView()
    }
}
