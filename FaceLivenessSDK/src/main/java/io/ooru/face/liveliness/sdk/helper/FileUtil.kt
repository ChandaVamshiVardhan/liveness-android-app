package io.ooru.face.liveliness.sdk.helper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class FileUtil(private val context: Context) {
    /**
     * Copies a file from the assets folder to the cache directory and returns the path.
     *
     * @param assetName Name of the asset file
     * @return Absolute path to the copied file
     * @throws IOException If an I/O error occurs
     */
    @Throws(IOException::class)
    fun copyAssetToCache(assetName: String): String {
        val assetManager = context.assets
        val files = assetManager.list(assetName)
        if (files == null || files.size == 0) {
            Log.i("oorubiometricsdk", "Loading file $assetName into cache..")

            val outFile = File(context.cacheDir, assetName)
            assetManager.open(assetName).use { `is` ->
                FileOutputStream(outFile).use { fos ->
                    val buffer = ByteArray(1024)
                    var length: Int
                    while ((`is`.read(buffer).also { length = it }) > 0) {
                        fos.write(buffer, 0, length)
                    }
                }
            }
            return outFile.absolutePath
        } else {
            Log.i("oorubiometricsdk", "Loading file " + assetName + " from cache: " + files[0])
            return files[0]
        }
    }

    // Helper to create a temp file URI for camera capture
    fun getTempFileUri(prefix: String, suffix: String?): Uri? {
        try {
            val tempFile = File.createTempFile(prefix, suffix, context.getExternalFilesDir(null))
            return Uri.fromFile(tempFile)
        } catch (e: Exception) {
            Log.e("oorubiometricsdk", "Failed to create temp file.", e)
            return null
        }
    }

    fun uriToBitmap(uri: Uri?): Bitmap? {
        try {
            return MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        } catch (e: IOException) {
            Log.e("oorubiometricsdk", "Failed to get Bitmap from URI.", e)
            return null
        }
    }

    fun saveImageToStorage(bitmap: Bitmap, folderName: String, fileName: String): String {
        val directory = File(context.filesDir, folderName)
        if (!directory.exists()) {
            directory.mkdirs()
        }
        val file = File(directory, fileName)
        try {
            FileOutputStream(file).use { fos ->
                bitmap.compress(COMPRESS_FORMAT, QUALITY, fos)
            }
        } catch (e: IOException) {
            Log.e("oorubiometricsdk", "Failed to save image to storage.", e)
        }
        return file.absolutePath
    }

    val appDir: String
        get() = context.filesDir.absolutePath

    val androidDeviceId: String
        get() = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        )


    companion object {
        const val QUALITY: Int = 100
        val COMPRESS_FORMAT: CompressFormat = CompressFormat.JPEG
        fun getRelativePathWithParent(filePath: String?): String? {
            if (filePath != null) {
                val file = File(filePath)
                return file.parentFile.name + "/" + file.name
            }
            return null
        }


        fun createDirIfNotExist(path: String): File {
            val dir = File(path)
            if (!dir.exists()) {
                dir.mkdirs()
            }
            return dir
        }

        val isExternalStorageWritable: Boolean
            /* Checks if external storage is available for read and write */
            get() {
                val state = Environment.getExternalStorageState()
                return Environment.MEDIA_MOUNTED == state
            }

        val isExternalStorageReadable: Boolean
            /* Checks if external storage is available to at least read */
            get() {
                val state = Environment.getExternalStorageState()
                return Environment.MEDIA_MOUNTED == state ||
                        Environment.MEDIA_MOUNTED_READ_ONLY == state
            }
    }
}
