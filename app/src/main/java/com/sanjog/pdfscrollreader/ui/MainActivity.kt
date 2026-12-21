package com.sanjog.pdfscrollreader.ui

import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import com.sanjog.pdfscrollreader.R
import com.sanjog.pdfscrollreader.databinding.ActivityMainBinding
import com.sanjog.pdfscrollreader.ui.fragment.FilePickerFragment
import com.sanjog.pdfscrollreader.ui.fragment.PdfViewerFragment
import com.sanjog.pdfscrollreader.ui.fragment.SetlistDetailFragment
import com.sanjog.pdfscrollreader.ui.fragment.SetlistFragment
import com.sanjog.pdfscrollreader.util.SaftUtil

class MainActivity : AppCompatActivity(), 
    FilePickerFragment.FilePickerListener,
    SetlistFragment.SetlistListener,
    SetlistDetailFragment.SetlistDetailListener {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        // Use a more transparent toolbar for the empty state
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // Only apply top padding to the toolbar container to allow content to flow behind
            binding.toolbar.updatePadding(top = systemBars.top)
            insets
        }

        // Enable true fullscreen immersive mode for the entire app
        setImmersiveMode(true)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, FilePickerFragment())
                .commit()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (supportFragmentManager.backStackEntryCount > 0) {
                    supportFragmentManager.popBackStack()
                    binding.toolbar.subtitle = "Tap folder to open PDF"
                    
                    // Restore app toolbar visibility when leaving PDF viewer
                    binding.toolbar.visibility = View.VISIBLE
                    (binding.toolbar.parent as? View)?.visibility = View.VISIBLE
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })
    }

    override fun onPdfSelected(uri: Uri, allowTemporaryAccess: Boolean) {
        showPdf(uri, allowTemporaryAccess = allowTemporaryAccess)
    }

    override fun onSetlistSelected(setlist: com.sanjog.pdfscrollreader.data.model.Setlist) {
        val fragment = SetlistDetailFragment.newInstance(setlist.id)
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack("setlist_detail")
            .commit()
    }

    override fun onEntrySelected(entry: com.sanjog.pdfscrollreader.data.model.SetlistEntry, setlist: com.sanjog.pdfscrollreader.data.model.Setlist) {
        showPdf(Uri.parse(entry.pdfUri), setlistId = setlist.id, entryId = entry.id)
    }

    fun showSetlists() {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, SetlistFragment())
            .addToBackStack("setlists")
            .commit()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_export -> {
                val fragment = supportFragmentManager.findFragmentById(R.id.fragment_container) as? PdfViewerFragment
                fragment?.triggerExport()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun showPdf(
        uri: Uri,
        setlistId: String? = null,
        entryId: String? = null,
        allowTemporaryAccess: Boolean = false
    ) {
        val hasPersistentAccess = SaftUtil.hasPersistedReadPermission(this, uri)
        if (!hasPersistentAccess && !allowTemporaryAccess) {
            Toast.makeText(
                this,
                "Access to this saved PDF has expired. Import or open it again to restore access.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        if (hasPersistentAccess) {
            try {
                com.sanjog.pdfscrollreader.data.repository.RecentlyOpenedRepository(this).recordOpen(uri)
                com.sanjog.pdfscrollreader.data.repository.PdfLibraryRepository(this).recordOpened(uri)
            } catch (exception: Exception) {
                Log.w("MainActivity", "Could not update PDF library history", exception)
            }
        } else {
            Toast.makeText(
                this,
                "This PDF is available for this session only; Android did not grant saved access.",
                Toast.LENGTH_LONG
            ).show()
        }

        binding.toolbar.subtitle = null
        
        // Hide app toolbar for PDF viewer
        binding.toolbar.visibility = View.GONE
        (binding.toolbar.parent as? View)?.visibility = View.GONE
        
        val fragment = PdfViewerFragment.newInstance(uri, setlistId, entryId)
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .addToBackStack("pdf_viewer")
            .commit()
    }

    /**
     * Toggle true fullscreen immersive mode for system bars.
     */
    fun setImmersiveMode(enabled: Boolean) {
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        if (enabled) {
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            insetsController.show(WindowInsetsCompat.Type.systemBars())
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        }
    }
}
