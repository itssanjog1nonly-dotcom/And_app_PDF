package com.sanjog.pdfscrollreader

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.pdf.view.PdfView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sanjog.pdfscrollreader.data.repository.AnnotationRepository
import com.sanjog.pdfscrollreader.ui.MainActivity
import com.sanjog.pdfscrollreader.ui.fragment.AppEditablePdfViewerFragment
import com.sanjog.pdfscrollreader.ui.fragment.PdfViewerFragment
import com.sanjog.pdfscrollreader.ui.view.InkCanvasView
import com.sanjog.pdfscrollreader.ui.view.ShapeType
import com.sanjog.pdfscrollreader.ui.util.InputCapabilityUtils
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the actual PDF viewer and playback controls using a private, disposable score. */
@RunWith(AndroidJUnit4::class)
@SuppressLint("RestrictedApi")
class PdfPlaybackTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var pdf: PdfView
    private lateinit var root: View

    private fun withScore(duration: Int = 24, test: (reopen: () -> Unit) -> Unit) {
        check(!context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            "Unlock the tablet before running the PDF rendering tests."
        }
        assumeTrue(android.os.ext.SdkExtensions.getExtensionVersion(android.os.Build.VERSION_CODES.S) >= 18)
        val file = File.createTempFile("playback", ".pdf", context.cacheDir)
        val uri = Uri.fromFile(file)
        val prefs = context.getSharedPreferences("pdf_scroll_settings", 0)
        try {
            val doc = PdfDocument()
            try {
                val paint = Paint().apply { textSize = 10f }
                repeat(2) { index ->
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(600, 800, index + 1).create())
                    // Repeated vertical edges allow pixel comparisons regardless of scroll offset.
                    for (x in 0 until 300 step 8) {
                        page.canvas.drawRect(x.toFloat(), 0f, x + 2f, 800f, paint)
                    }
                    for (y in 12 until 800 step 18) {
                        page.canvas.drawText("C   G   Am   F   /   Verse ${index + 1}", 305f, y.toFloat(), paint)
                    }
                    doc.finishPage(page)
                }
                file.outputStream().use { doc.writeTo(it) }
            } finally {
                doc.close()
            }
            prefs.edit().putInt("${uri}_duration", duration).commit()
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                fun open() {
                    scenario.onActivity {
                        val viewer = PdfViewerFragment.newInstance(uri)
                        it.supportFragmentManager.beginTransaction()
                            .replace(R.id.fragment_container, viewer).commitNow()
                        viewer.childFragmentManager.executePendingTransactions()
                        root = viewer.requireView()
                        val child = viewer.childFragmentManager.findFragmentById(R.id.pdf_viewer_container)
                        pdf = checkNotNull((child as AppEditablePdfViewerFragment).currentPdfView)
                    }
                    await("PDF ready") { pdf.pdfDocument != null && pdf.width > 0 && pdf.arePagesFullyRendered() }
                }
                open()
                test(::open)
            }
        } finally {
            prefs.edit().remove("${uri}_duration").remove("${uri}_lead_in").apply()
            AnnotationRepository(context).delete(uri.toString().hashCode().toString())
            file.delete()
        }
    }

    private fun ui(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun await(label: String, timeout: Long = 10000, condition: () -> Boolean) {
        val start = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - start < timeout) {
            var ready = false
            ui { ready = condition() }
            if (ready) return
            SystemClock.sleep(40)
        }
        throw AssertionError("Timeout: $label")
    }

    private fun pinch() {
        val down = SystemClock.uptimeMillis()
        val initial = pdf.zoom
        fun send(action: Int, count: Int, span: Float) {
            ui {
                val props = Array(count) { MotionEvent.PointerProperties().apply {
                    id = it
                    toolType = MotionEvent.TOOL_TYPE_FINGER
                } }
                val coords = Array(count) { MotionEvent.PointerCoords().apply {
                    x = pdf.width * (0.5f + if (it == 0) -span else span)
                    y = pdf.height * 0.5f
                    pressure = 1f
                } }
                val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, count,
                    props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
                try { pdf.dispatchTouchEvent(event) } finally { event.recycle() }
            }
            SystemClock.sleep(18)
        }
        send(MotionEvent.ACTION_DOWN, 1, 0.1f)
        send(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, 0.1f)
        repeat(12) { send(MotionEvent.ACTION_MOVE, 2, 0.125f + it * 0.025f) }
        send(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, 0.4f)
        send(MotionEvent.ACTION_UP, 1, 0.4f)
        await("pinch settled") {
            pdf.zoom > initial * 1.5f && pdf.gestureState == PdfView.GESTURE_STATE_IDLE &&
                pdf.arePagesFullyRendered()
        }
        SystemClock.sleep(250)
    }

    private fun toggle() = root.findViewById<View>(R.id.fab_auto_scroll).performClick()

    private fun edgeContrast(): Int {
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            val y = bitmap.height * 4 / 5
            val row = IntArray(bitmap.width)
            bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
            return (row.size / 4 until row.size / 2).maxOf {
                abs((row[it] and 255) - (row[it - 1] and 255))
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun pinchThenPlayLoadsNewTiles() = withScore {
        pinch()
        val before = edgeContrast()
        var start = 0
        ui {
            start = pdf.scrollY
            toggle()
        }
        await("one viewport of new content", 16000) { pdf.scrollY - start > pdf.height + 850 }
        val after = edgeContrast()
        ui {
            Log.i("PlaybackTest", "zoom=${pdf.zoom} y=$start -> ${pdf.scrollY} full=${pdf.arePagesFullyRendered()} edge=$before -> $after")
        }
        await("newly visible high-resolution tiles during playback", 1800) { pdf.arePagesFullyRendered() }
        assertTrue("Insufficient initial contrast: $before", before > 100)
        assertTrue("New content blurry: $before -> $after", after >= before * 0.65)
        await("next page", 16000) { pdf.firstVisiblePage == 1 }
        val pageTwo = pdf.scrollY
        await("new second page tiles") { pdf.scrollY - pageTwo > 1100 && pdf.arePagesFullyRendered() }
        val second = edgeContrast()
        ui {
            Log.i("PlaybackTest", "page=2 y=${pdf.scrollY} edge=$second")
            toggle()
        }
        assertTrue("Second page blurry: $second", second >= before * 0.65)
        await("sharp paused viewport") { pdf.arePagesFullyRendered() }
    }

    @Test fun countInCancelResumeAndEnd() = withScore(duration = 10) {
        val first = pdf.scrollY
        ui {
            toggle()
            assertTrue(root.keepScreenOn)
            assertEquals(context.getString(R.string.scroll_countdown, 3),
                root.findViewById<TextView>(R.id.tv_length_label).text.toString())
            toggle()
            assertTrue(!root.keepScreenOn)
        }
        SystemClock.sleep(3200)
        assertEquals(first, pdf.scrollY)
        val start = SystemClock.elapsedRealtime()
        ui { toggle() }
        SystemClock.sleep(2750)
        assertEquals(first, pdf.scrollY)
        await("first scroll step", 1000) { pdf.scrollY > first }
        var paused = 0
        ui {
            toggle()
            paused = pdf.scrollY
        }
        SystemClock.sleep(400)
        ui {
            assertEquals(paused, pdf.scrollY)
            toggle()
        }
        await("resume without delay", 600) { pdf.scrollY > paused }
        await("automatic stop", 9000) { !root.keepScreenOn }
        val elapsed = SystemClock.elapsedRealtime() - start - 400
        Log.i("PlaybackTest", "10s song active playback=${elapsed}ms")
        assertTrue("Active playback: ${elapsed}ms", elapsed in 9700L..10600L)
        assertEquals(1, pdf.firstVisiblePage)
    }

    @Test fun stylusOnlyEditsUndoAndReopen() = withScore { reopen ->
        assumeTrue(InputCapabilityUtils.shouldEnableAnnotationUi(context))
        ui {
            val ink = root.findViewById<InkCanvasView>(R.id.ink_canvas_view)
            val edit = root.findViewById<View>(R.id.btn_annotate)
            assertTrue(edit.isShown)
            toggle()
            edit.performClick()
            assertTrue(!root.keepScreenOn && ink.isEditingEnabled())
            assertTrue(!root.findViewById<View>(R.id.fab_auto_scroll).isEnabled)
            draw(ink, MotionEvent.TOOL_TYPE_FINGER)
            draw(ink, MotionEvent.TOOL_TYPE_STYLUS, last = MotionEvent.ACTION_CANCEL)
            assertTrue(ink.getStrokes().isEmpty())
            draw(ink, MotionEvent.TOOL_TYPE_STYLUS)
            assertEquals(1, ink.getStrokes().size)
            root.findViewById<View>(R.id.btn_tool_eraser).performClick()
            draw(ink, MotionEvent.TOOL_TYPE_STYLUS, miss = true)
            assertEquals("Eraser missed the diagonal", 1, ink.getStrokes().size)
            draw(ink, MotionEvent.TOOL_TYPE_STYLUS)
            assertTrue(ink.getStrokes().isEmpty())
            root.findViewById<View>(R.id.btn_undo).performClick()
            assertEquals(1, ink.getStrokes().size)
            root.findViewById<View>(R.id.btn_tool_rect).performClick()
            draw(ink, MotionEvent.TOOL_TYPE_STYLUS)
            assertEquals(1, ink.getShapes().size)
            root.findViewById<View>(R.id.btn_undo).performClick()
            assertTrue(ink.getShapes().isEmpty())
            root.findViewById<View>(R.id.btn_redo).performClick()
            assertEquals(1, ink.getShapes().size)
            root.findViewById<View>(R.id.btn_tool_select_lasso_fill).performClick()
            ink.addFreeformShapeFromLasso(listOf(
                android.graphics.PointF(800f, 400f), android.graphics.PointF(850f, 500f),
                android.graphics.PointF(900f, 400f)
            ), 0)
            root.findViewById<View>(R.id.btn_exit_annotation).performClick()
            assertTrue(!ink.isEditingEnabled() && root.findViewById<View>(R.id.fab_auto_scroll).isEnabled)
        }
        reopen()
        ui {
            val ink = root.findViewById<InkCanvasView>(R.id.ink_canvas_view)
            assertEquals(1, ink.getStrokes().size)
            assertEquals(listOf(ShapeType.RECTANGLE, ShapeType.FREEFORM), ink.getShapes().map { it.shapeType })
        }
    }

    private fun draw(ink: InkCanvasView, tool: Int, last: Int = MotionEvent.ACTION_UP, miss: Boolean = false) {
        val start = SystemClock.uptimeMillis()
        val props = MotionEvent.PointerProperties().apply { id = 0; toolType = tool }
        val source = if (tool == MotionEvent.TOOL_TYPE_STYLUS) InputDevice.SOURCE_STYLUS
            else InputDevice.SOURCE_TOUCHSCREEN
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, last).forEachIndexed { i, action ->
            val point = MotionEvent.PointerCoords().apply {
                x = ink.width * (if (miss) 0.4f else 0.4f + 0.1f * i)
                y = ink.height * (if (miss) 0.59f else 0.5f + 0.1f * i)
                pressure = 1f
            }
            val event = MotionEvent.obtain(start, start + i, action, 1, arrayOf(props), arrayOf(point),
                0, 0, 1f, 1f, 0, 0, source, 0)
            try { ink.dispatchTouchEvent(event) } finally { event.recycle() }
        }
    }
}
