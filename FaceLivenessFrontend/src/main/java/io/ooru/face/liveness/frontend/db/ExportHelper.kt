package io.ooru.face.liveness.frontend.db

import android.content.Context
import android.util.Log
import io.ooru.face.liveliness.sdk.helper.SqliteExporter
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ExportHelper {

    companion object {

        private val addedFiles = mutableSetOf<String>()


        fun exportTestResults(context: Context, exportImages : Boolean): File {
            val dbHelper = FaceLivenessResultDatabaseHelper(context)
            val db = dbHelper.readableDatabase
            val exportDir = File(context.getExternalFilesDir(null), "export")
            if (!exportDir.exists()) {
                exportDir.mkdirs()
            }

            val backupFolder = File(exportDir, "db")
            try {
                SqliteExporter.export(db, backupFolder)
            } catch (e: IOException) {
                Log.e("InitialFragment", "Failed to export database", e)
                throw e
            }
            var listOfFolders = listOf(backupFolder)
            if(exportImages) {
                val imagesDir = File(context.getExternalFilesDir(null), "face_liveness/detected_images")
                listOfFolders += imagesDir
                val debugImagesDir = File(context.getExternalFilesDir(null), "face_liveness/debug_images")
                listOfFolders += debugImagesDir
            }
            //fileName should be in the format face_liveness_export_<datet and imestamp in DDMMYY-HH.mm firnat>.zip
            val fileName = "face_liveness_export_${android.text.format.DateFormat.format("yyMMdd-HH.mm", Date())}.zip"
            val zipFile = File(exportDir, fileName)
            try {
                zipFiles(listOfFolders, zipFile)
                return zipFile
            } catch (e: IOException) {
                Log.e("InitialFragment", "Failed to create zip file", e)
                throw e
            }
        }

        private fun zipFiles(files: List<File>, zipFile: File) {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                files.forEach { file ->
                    if (file.isDirectory) {
                        file.listFiles()?.forEach { childFile ->
                            addFileToZip(childFile, zos, file.name + "/")
                        }
                    } else {
                        addFileToZip(file, zos, "")
                    }
                }
            }
        }

        private fun addFileToZip(file: File, zos: ZipOutputStream, parentDir: String) {
            if (file.isDirectory) {
                val files = file.listFiles()
                if (files != null) {
                    for (childFile in files) {
                        addFileToZip(childFile, zos, parentDir + file.name + "/")
                    }
                }
            } else {
                if(file.exists()) {
                    if (addedFiles.contains(file.absolutePath)) {
                        return
                    }
                    addedFiles.add(file.absolutePath)

                    FileInputStream(file).use { fis ->
                        val entryName = parentDir + file.name
                        val zipEntry = ZipEntry(entryName)
                        zos.putNextEntry(zipEntry)
                        fis.copyTo(zos)
                        zos.closeEntry()
                    }
                }
            }
        }

    }

}