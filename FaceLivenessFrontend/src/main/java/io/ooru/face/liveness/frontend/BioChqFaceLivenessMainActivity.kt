package io.ooru.face.liveness.frontend

import android.content.Intent
import android.os.Bundle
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
import io.ooru.face.liveness.frontend.databinding.ActivityMainBinding
import io.ooru.face.liveness.frontend.db.SettingsDBHelper
import java.io.File
import android.content.Context
import android.content.pm.PackageManager


class BioChqFaceLivenessMainActivity : AppCompatActivity() {
    private lateinit var activityMainBinding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private val exportViewModel= ExportViewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        activityMainBinding = ActivityMainBinding.inflate(layoutInflater)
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
        return when (item.itemId) {
            R.id.action_export -> {
                exportViewModel.exportTestResults(this, viewModel.exportImages)
                true
            }
            R.id.action_toggle_camera -> {
                viewModel.toggleCameraFacing()
                true
            }
            R.id.action_settings -> {
                // Show settings activity
                startActivity(Intent(this, SettingsActivity::class.java))
                true
            }
            else -> super.onOptionsItemSelected(item)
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
}