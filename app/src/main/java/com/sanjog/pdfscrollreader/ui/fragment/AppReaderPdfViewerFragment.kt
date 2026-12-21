package com.sanjog.pdfscrollreader.ui.fragment

import android.os.Build
import android.os.Bundle
import android.net.Uri
import androidx.core.os.BundleCompat
import androidx.annotation.RequiresExtension
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfDocument
import androidx.pdf.view.PdfView

/** Native reader for S extensions 13-17, before the editable viewer became available. */
@RequiresExtension(extension = Build.VERSION_CODES.S, version = 13)
class AppReaderPdfViewerFragment : androidx.pdf.viewer.fragment.PdfViewerFragment() {
    var onViewReady: ((PdfView) -> Unit)? = null
    var onLoaded: (() -> Unit)? = null
    var onFailure: ((Throwable) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        documentUri = BundleCompat.getParcelable(requireArguments(), "pdf_uri", Uri::class.java)
    }

    @OptIn(ExperimentalPdfApi::class)
    override fun onPdfViewCreated(pdfView: PdfView) {
        super.onPdfViewCreated(pdfView)
        onViewReady?.invoke(pdfView)
    }

    override fun onLoadDocumentSuccess(document: PdfDocument) {
        super.onLoadDocumentSuccess(document)
        onLoaded?.invoke()
    }

    override fun onLoadDocumentError(error: Throwable) {
        super.onLoadDocumentError(error)
        onFailure?.invoke(error)
    }

    override fun onDestroyView() {
        onViewReady = null
        onLoaded = null
        onFailure = null
        super.onDestroyView()
    }
}
