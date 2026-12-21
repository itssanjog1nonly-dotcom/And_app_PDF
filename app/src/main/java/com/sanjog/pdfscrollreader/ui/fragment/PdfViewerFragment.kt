package com.sanjog.pdfscrollreader.ui.fragment

import android.graphics.PointF
import android.graphics.RectF
import android.os.SystemClock
import android.util.Log
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.os.BundleCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.pdf.view.PdfView
import android.os.Build
import android.os.ext.SdkExtensions
import com.sanjog.pdfscrollreader.R
import com.sanjog.pdfscrollreader.databinding.FragmentPdfViewerBinding
import com.sanjog.pdfscrollreader.data.repository.RecentlyOpenedRepository
import com.sanjog.pdfscrollreader.util.SaftUtil
import android.util.SparseArray
import com.sanjog.pdfscrollreader.ui.view.*
import com.sanjog.pdfscrollreader.ui.fragment.pdfviewer.*
import kotlinx.coroutines.launch

class PdfViewerFragment : Fragment() {

    private var _binding: FragmentPdfViewerBinding? = null
    private val binding get() = _binding!!

    private var pdfUri: Uri? = null
    private var pdfScrollableView: PdfView? = null
    
    private val currentPageLocations = SparseArray<RectF>()
    private var currentZoom = 1.0f
    private var viewportChangedListener: PdfView.OnViewportChangedListener? = null
    private var gestureStateChangedListener: PdfView.OnGestureStateChangedListener? = null

    private lateinit var annotationSync: AnnotationSyncManager
    private lateinit var autoScrollManager: AutoScrollManager
    private lateinit var exportManager: PdfExportManager
    private lateinit var toolbarHelper: PdfViewerToolbarHelper


    private lateinit var toolSettings: AnnotationToolSettings
    enum class ViewerMode { READER, ANNOTATION }
    private var viewerMode: ViewerMode = ViewerMode.READER
    private var selectionOverlayController: AnnotationSelectionOverlayController? = null

    companion object {
        private const val ARG_URI = "pdf_uri"
        fun newInstance(uri: Uri, setlistId: String? = null, entryId: String? = null): PdfViewerFragment {
            return PdfViewerFragment().apply {
                arguments = Bundle().apply {
                    putParcelable(ARG_URI, uri)
                    putString("setlist_id", setlistId)
                    putString("entry_id", entryId)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            pdfUri = BundleCompat.getParcelable(it, ARG_URI, Uri::class.java)
        }
        annotationSync = AnnotationSyncManager(requireContext())
        exportManager = PdfExportManager(this) { binding.inkCanvasView }
    }

    private val exportPdfLauncher = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        exportManager.handleExportResult(uri, pdfUri)
    }

    fun triggerExport() {
        exportManager.triggerExport(exportPdfLauncher, pdfUri)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPdfViewerBinding.inflate(inflater, container, false)
        autoScrollManager = AutoScrollManager(requireContext(), binding, pdfUri?.toString(), this) { isPlaying ->
            updateFabIcon(isPlaying)
        }
        toolbarHelper = PdfViewerToolbarHelper(binding, 
            onToolSelected = { setActiveTool(it) },
            onUndo = { binding.inkCanvasView.undo() },
            onRedo = { binding.inkCanvasView.redo() },
            onClearAll = { binding.inkCanvasView.clearAll() },
            onDeleteSelection = { binding.inkCanvasView.deleteSelected() }
        )
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        val uri = pdfUri ?: run {
            Toast.makeText(requireContext(), "Error: No PDF file selected", Toast.LENGTH_SHORT).show()
            parentFragmentManager.popBackStack()
            return
        }

        toolbarHelper.setupToolbar()
        setupAnnotationButton()
        setupSelectionActionOverlay()
        setupAutoScrollControls()
        binding.btnExitAnnotation.setOnClickListener { exitAnnotationMode() }

        val fragment = when {
            SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 18 ->
                AppEditablePdfViewerFragment.newInstance(uri).apply {
                    listener = object : AppEditablePdfViewerFragment.Listener {
                        override fun onApplyEditsSuccess(handle: androidx.pdf.PdfWriteHandle) {}
                        override fun onApplyEditsFailed(throwable: Throwable) {}
                        override fun onDocumentLoaded() = restoreLastPosition()
                        override fun onDocumentLoadFailed(throwable: Throwable) = reportLoadFailure(throwable)
                        override fun onPdfViewCreated(pdfView: PdfView) = setupPdfView(pdfView)
                    }
                }
            SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13 ->
                AppReaderPdfViewerFragment().apply {
                    arguments = Bundle().apply { putParcelable(ARG_URI, uri) }
                    onViewReady = ::setupPdfView
                    onLoaded = ::restoreLastPosition
                    onFailure = ::reportLoadFailure
                }
            else -> {
                Toast.makeText(requireContext(), R.string.pdf_update_required, Toast.LENGTH_LONG).show()
                requireActivity().onBackPressedDispatcher.onBackPressed()
                return
            }
        }
        childFragmentManager.beginTransaction().replace(R.id.pdf_viewer_container, fragment).commit()

        binding.inkCanvasView.onChangeListener = object : OnChangeListener {
            override fun onChange() {
                val currentStrokes = binding.inkCanvasView.getStrokes().toList()
                val currentShapes = binding.inkCanvasView.getShapes().toList()
                annotationSync.saveAnnotations(pdfUri, currentStrokes, currentShapes)
            }
        }
        binding.inkCanvasView.onHistoryChangedListener = { canUndo, canRedo ->
            binding.btnUndo.isEnabled = canUndo
            binding.btnUndo.alpha = if (canUndo) 1.0f else 0.3f
            binding.btnRedo.isEnabled = canRedo
            binding.btnRedo.alpha = if (canRedo) 1.0f else 0.3f
        }
        binding.inkCanvasView.onHistoryChangedListener?.invoke(false, false)
        binding.inkCanvasView.onDrawingStateChangedListener = { isDrawing -> autoScrollManager.isDrawing = isDrawing }
        
        toolSettings = AnnotationToolSettings(binding)
    }

    private fun reportLoadFailure(error: Throwable) {
        Log.e("PdfViewerFragment", "Unable to load selected PDF", error)
        autoScrollManager.stopAutoScroll(refreshPdf = false)
        _binding?.apply {
            fabAutoScroll.isEnabled = false
            btnAnnotate.visibility = View.GONE
            Toast.makeText(root.context, R.string.error_loading_pdf, Toast.LENGTH_LONG).show()
        }
    }

    private fun setupPdfView(pdfView: PdfView) {
        pdfScrollableView = pdfView
        
        autoScrollManager.setPdfView(pdfView)
        autoScrollManager.setPdfViewerFragment(this)
        
        viewportChangedListener = object : PdfView.OnViewportChangedListener {
            override fun onViewportChanged(firstVisiblePage: Int, visiblePagesCount: Int, pageLocations: SparseArray<RectF>, zoomLevel: Float) {
                currentZoom = zoomLevel
                currentPageLocations.clear()
                for (i in 0 until pageLocations.size()) {
                    // AndroidX recycles these RectFs after dispatch.
                    currentPageLocations.put(pageLocations.keyAt(i), RectF(pageLocations.valueAt(i)))
                }
                binding.inkCanvasView.setZoom(currentZoom)
                if (binding.inkCanvasView.hasSelection()) refreshSelectionActions(true)
            }
        }
        pdfView.addOnViewportChangedListener(viewportChangedListener!!)

        gestureStateChangedListener = object : PdfView.OnGestureStateChangedListener {
            override fun onGestureStateChanged(newState: Int) {
                autoScrollManager.lastUserInteractionTime = SystemClock.uptimeMillis()
                autoScrollManager.isUserTouching = newState != PdfView.GESTURE_STATE_IDLE
            }
        }
        pdfView.addOnGestureStateChangedListener(gestureStateChangedListener!!)

        setupPageDelegate()
        annotationSync.loadAnnotations(pdfUri, binding.inkCanvasView)
        val supportsInk = com.sanjog.pdfscrollreader.ui.util.InputCapabilityUtils.shouldEnableAnnotationUi(requireContext())
        binding.btnAnnotate.visibility = if (supportsInk) View.VISIBLE else View.GONE
    }

    private fun setupAutoScrollControls() {
        binding.fabAutoScroll.setOnClickListener { autoScrollManager.toggleAutoScroll() }
        binding.btnTimeMinus.setOnClickListener { autoScrollManager.handleTimeMinus() }
        binding.btnTimePlus.setOnClickListener { autoScrollManager.handleTimePlus() }
        binding.tvDurationDisplay.setOnClickListener { autoScrollManager.showDurationPickerDialog {} }
    }

    private fun updateFabIcon(isPlaying: Boolean) {
        binding.fabAutoScroll.setImageResource(if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
        binding.fabAutoScroll.contentDescription = getString(if (isPlaying) R.string.pause_scroll else R.string.play_scroll)
    }

    // AndroidX returns the maximum scroll offset (content minus viewport) at current zoom.
    fun getEstimatedTotalDistance(): Float = pdfScrollableView?.let { PdfPlaybackTiles.range(it).toFloat() } ?: 0f

    fun isLastPageVisible(): Boolean {
        val count = pdfScrollableView?.pdfDocument?.pageCount ?: 0
        return count > 0 && currentPageLocations.indexOfKey(count - 1) >= 0
    }

    private fun setupPageDelegate() {
        binding.inkCanvasView.setPageDelegate(object : PageDelegate {
            override fun getVisiblePageIndices(): List<Int> = (0 until currentPageLocations.size()).map { currentPageLocations.keyAt(it) }
            override fun getPageBounds(pageIndex: Int): RectF? = currentPageLocations.get(pageIndex)
            override fun getPageIndexAtPoint(x: Float, y: Float): Int {
                for (i in 0 until currentPageLocations.size()) {
                    val pageIndex = currentPageLocations.keyAt(i)
                    if (currentPageLocations.valueAt(i).contains(x, y)) return pageIndex
                }
                return -1
            }
            override fun normalizePoint(pageIndex: Int, x: Float, y: Float): PointF {
                val bounds = currentPageLocations.get(pageIndex) ?: return PointF(x, y)
                return PointF((x - bounds.left) / bounds.width(), (y - bounds.top) / bounds.height())
            }
            override fun projectPoint(pageIndex: Int, normX: Float, normY: Float): PointF {
                val bounds = currentPageLocations.get(pageIndex) ?: return PointF(-1000f, -1000f)
                return PointF(bounds.left + normX * bounds.width(), bounds.top + normY * bounds.height())
            }
        })
    }

    private fun savePosition() {
        val uri = pdfUri ?: return
        val pdfView = pdfScrollableView ?: return
        val appContext = requireContext().applicationContext
        if (!SaftUtil.hasPersistedReadPermission(appContext, uri)) return
        val scrollY = pdfView.scrollY
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                RecentlyOpenedRepository(appContext).recordVisit(uri, scrollY)
            } catch (exception: Exception) {
                Log.w("PdfViewerFragment", "Could not save PDF resume position", exception)
            }
        }
    }

    private fun restoreLastPosition() {
        val uri = pdfUri ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val position = RecentlyOpenedRepository(requireContext()).getLastPosition(uri)
            if (position > 0) pdfScrollableView?.scrollTo(0, position)
        }
    }

    private fun setupAnnotationButton() {
        binding.btnAnnotate.setOnClickListener { if (viewerMode == ViewerMode.READER) enterAnnotationMode() else exitAnnotationMode() }
    }

    private fun enterAnnotationMode() {
        viewerMode = ViewerMode.ANNOTATION
        binding.inkCanvasView.setEditingEnabled(true)
        binding.annotationToolbarContainer.visibility = View.VISIBLE
        setActiveTool(ToolType.PEN)
        binding.btnAnnotate.setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
        autoScrollManager.stopAutoScroll()
        binding.fabAutoScroll.isEnabled = false
        binding.fabAutoScroll.alpha = 0.5f
        updateNoDrawRegions()
    }

    private fun exitAnnotationMode() {
        viewerMode = ViewerMode.READER
        binding.inkCanvasView.setEditingEnabled(false)
        binding.annotationToolbarContainer.visibility = View.GONE
        binding.btnAnnotate.setImageResource(android.R.drawable.ic_menu_edit)
        binding.fabAutoScroll.apply { isEnabled = true; alpha = 1f }
        toolbarHelper.resetToolVisuals()
        updateNoDrawRegions()
        refreshSelectionActions(false)
    }

    private fun updateNoDrawRegions() {
        val regions = mutableListOf<android.graphics.Rect>()
        listOf(binding.controlsContainer).forEach {
            if (it.visibility == View.VISIBLE) {
                val rect = android.graphics.Rect()
                it.getGlobalVisibleRect(rect)
                regions.add(rect)
            }
        }
        binding.inkCanvasView.setNoDrawRegions(regions)
    }

    private fun setupSelectionActionOverlay() {
        selectionOverlayController = AnnotationSelectionOverlayController(binding.root as ViewGroup, binding.selectionActionOverlay, binding.annotationToolbarContainer, binding.controlsContainer)
        binding.btnSelectionDuplicate.setOnClickListener { binding.inkCanvasView.duplicateSelected() }
        binding.btnSelectionDeleteFloating.setOnClickListener { binding.inkCanvasView.deleteSelected() }
        binding.inkCanvasView.onSelectionChangedListener = { hasSelection -> refreshSelectionActions(hasSelection) }
    }

    private fun refreshSelectionActions(hasSelection: Boolean) {
        if (hasSelection) selectionOverlayController?.show(binding.inkCanvasView.getSelectionBounds()) else selectionOverlayController?.hide()
    }

    private fun setActiveTool(tool: ToolType) {
        toolSettings.setActiveTool(tool)
        toolbarHelper.updateToolVisuals(tool)
    }

    override fun onPause() {
        super.onPause()
        autoScrollManager.stopAutoScroll(refreshPdf = false)
        savePosition()
        // Committed edits are saved by onChange. Never overwrite them with a stale pause snapshot.
    }

    override fun onDestroyView() {
        super.onDestroyView()
        autoScrollManager.onDestroy()
        viewerMode = ViewerMode.READER
        pdfScrollableView?.let { view ->
            viewportChangedListener?.let { view.removeOnViewportChangedListener(it) }
            gestureStateChangedListener?.let { view.removeOnGestureStateChangedListener(it) }
        }
        pdfScrollableView = null
        selectionOverlayController = null
        currentPageLocations.clear()
        viewportChangedListener = null
        gestureStateChangedListener = null
        _binding = null
    }
}
