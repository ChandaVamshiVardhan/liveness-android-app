package io.ooru.face.liveness.frontend

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import io.ooru.face.liveness.frontend.db.ExportHelper
import java.io.File

class ExportViewModel : ViewModel() {
        private val _exportResult = MutableLiveData<File?>()
        val exportResult: LiveData<File?> get() = _exportResult

        fun exportTestResults(context: Context, exportImages: Boolean) {
            // Perform the export in a background thread
            Thread {
                val zipFile = ExportHelper.exportTestResults(context, exportImages)
                _exportResult.postValue(zipFile)
            }.start()
        }
    }