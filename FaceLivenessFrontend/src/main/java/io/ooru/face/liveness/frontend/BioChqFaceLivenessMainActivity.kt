package io.ooru.face.liveness.frontend

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.camera.core.CameraSelector
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.navigation.fragment.NavHostFragment
import io.ooru.face.liveness.frontend.constant.Settings
import io.ooru.face.liveness.frontend.databinding.ActivityFaceLivenessMainBinding
import io.ooru.face.liveness.frontend.db.SettingsDBHelper
import java.io.File
import android.content.Context
import android.content.pm.PackageManager
import java.util.concurrent.atomic.AtomicBoolean


class BioChqFaceLivenessMainActivity : AppCompatActivity() {
    private lateinit var activityMainBinding: ActivityFaceLivenessMainBinding
    private val viewModel: MainViewModel by viewModels()
    private val exportViewModel= ExportViewModel()
    
    // Flag to prevent multiple result calls (race condition protection)
    private val resultAlreadySet = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Read offline mode from intent extras
        val isOfflineMode = intent.getBooleanExtra("offline_mode", false)
        val faceImage = intent.getByteArrayExtra("face_image")
        val relayingPartyName = intent.getStringExtra("relayingPartyName") ?: "Unknown"
        
        Log.d("BioChqFaceLiveness", "═══════════════════════════════════════")
        Log.d("BioChqFaceLiveness", "🚀 FACE LIVENESS ACTIVITY STARTED")
        Log.d("BioChqFaceLiveness", "═══════════════════════════════════════")
        Log.d("BioChqFaceLiveness", "📋 Intent Extras:")
        Log.d("BioChqFaceLiveness", "   ├─ offline_mode: $isOfflineMode")
        Log.d("BioChqFaceLiveness", "   ├─ face_image size: ${faceImage?.size ?: 0} bytes")
        Log.d("BioChqFaceLiveness", "   └─ relayingPartyName: $relayingPartyName")
        
        // Store offline mode in viewModel so CameraFragment can access it
        viewModel.setOfflineMode(isOfflineMode)
        
        Log.d("BioChqFaceLiveness", "✅ Offline mode set in viewModel: $isOfflineMode")

        activityMainBinding = ActivityFaceLivenessMainBinding.inflate(layoutInflater)
        setContentView(activityMainBinding.root)

        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.fragment_container) as NavHostFragment
        val navController = navHostFragment.navController

        val toolbar: Toolbar = findViewById(R.id.toolbar)
        toolbar.setTitle("")
        setSupportActionBar(toolbar)

        // Observe cameraFacing LiveData
        viewModel.cameraFacing.observe(this) { facing ->
            updateToggleCameraActionBackground(facing)
        }

        exportViewModel.exportResult.observe(this) { zipFile ->
            zipFile?.let { shareFile(it) }
        }
    }

    private fun updateToggleCameraActionBackground(facing: Int) {
        val menuItem = findViewById<View>(R.id.action_toggle_camera)
        val colorResId = if (facing == CameraSelector.LENS_FACING_BACK) {
            R.color.back_camera_selected // Define this color in your colors.xml
        } else {
            R.color.front_camera_selected // Define this color in your colors.xml
        }
        menuItem?.setBackgroundColor(ContextCompat.getColor(this, colorResId))
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)

        // Update the background color of the menu item based on the current camera facing direction
        val facing = viewModel.cameraFacing.value ?: CameraSelector.LENS_FACING_FRONT
        updateToggleCameraActionBackground(facing)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        Log.d("BioChqFaceLiveness", "Menu item selected: ${item.itemId}, title: ${item.title}")
        return when (item.itemId) {
            R.id.action_export -> {
                Log.d("BioChqFaceLiveness", "Export action selected")
                exportViewModel.exportTestResults(this, viewModel.exportImages)
                true
            }
            R.id.action_toggle_camera -> {
                Log.d("BioChqFaceLiveness", "Toggle camera action selected")
                viewModel.toggleCameraFacing()
                true
            }
            R.id.action_settings -> {
                Log.d("BioChqFaceLiveness", "Settings action selected - launching face liveness settings")
                // Show face liveness settings activity (not the main app settings)
                try {
                    val intent = Intent(this, io.ooru.face.liveness.frontend.SettingsActivity::class.java)
                    Log.d("BioChqFaceLiveness", "Starting SettingsActivity: ${intent.component}")
                    startActivity(intent)
                    Log.d("BioChqFaceLiveness", "Successfully started face liveness SettingsActivity")
                } catch (e: Exception) {
                    Log.e("BioChqFaceLiveness", "Error starting face liveness SettingsActivity", e)
                }
                true
            }
            else -> {
                Log.d("BioChqFaceLiveness", "Unhandled menu item: ${item.itemId}")
                super.onOptionsItemSelected(item)
            }
        }
    }

    private fun shareFile(file: File) {
        getFileProviderAuthority(this)?.let {
            val uri = FileProvider.getUriForFile(this, it, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share Test Results"))
        }
    }

    override fun onResume() {
        super.onResume()
        applySettings()
    }

    private fun applySettings() {
        val dbHelper = SettingsDBHelper(this)
        val settings = dbHelper.allSettings

        settings.forEach { setting ->
            Settings.getSettingsFor(setting.property).ifPresent { prop ->
                prop.setter(viewModel, setting.value)
            }
        }
    }

    companion object {
        fun getFileProviderAuthority(context: Context): String? {
            val packageManager = context.packageManager
            val providers = packageManager.queryContentProviders(context.packageName, context.applicationInfo.uid, PackageManager.GET_META_DATA)
            providers?.forEach { providerInfo ->
                if (FileProvider::class.java.name == providerInfo.name) {
                    return providerInfo.authority
                }
            }
            return null
        }
    }

    /**
     * Thread-safe wrapper for setResult to prevent race conditions
     */
    fun safeSetResult(resultCode: Int) {
        if (resultAlreadySet.compareAndSet(false, true)) {
            Log.d("BioChqFaceLiveness", "Setting result: $resultCode")
            setResult(resultCode)
        } else {
            Log.w("BioChqFaceLiveness", "Attempted to set result $resultCode but result already set - ignoring")
        }
    }

    /**
     * Thread-safe wrapper for setResult with data to prevent race conditions
     */
    fun safeSetResult(resultCode: Int, data: Intent?) {
        if (resultAlreadySet.compareAndSet(false, true)) {
            Log.d("BioChqFaceLiveness", "Setting result: $resultCode with data")
            setResult(resultCode, data)
        } else {
            Log.w("BioChqFaceLiveness", "Attempted to set result $resultCode with data but result already set - ignoring")
        }
    }

    override fun onBackPressed() {
        // Only allow back press to set RESULT_CANCELED if no result has been set yet
        if (resultAlreadySet.compareAndSet(false, true)) {
            Log.d("BioChqFaceLiveness", "Back pressed - setting RESULT_CANCELED")
            setResult(RESULT_CANCELED)
        } else {
            Log.d("BioChqFaceLiveness", "Back pressed but result already set - not changing result")
        }
        super.onBackPressed()
        finish()
    }
}