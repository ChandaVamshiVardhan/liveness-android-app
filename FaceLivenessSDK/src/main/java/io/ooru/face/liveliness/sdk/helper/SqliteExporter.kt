package io.ooru.face.liveliness.sdk.helper

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.opencsv.CSVWriter
import java.io.File
import java.io.FileWriter
import java.io.IOException
import java.util.Base64

/**
 * Can export an sqlite databse into a csv file.
 *
 * The file has on the top dbVersion and on top of each table data the name of the table
 *
 * Inspired by
 * [...](https://stackoverflow.com/questions/31367270/exporting-sqlite-database-to-csv-file-in-android)
 * and some other SO threads as well.
 *
 */
class SqliteExporter() {
    companion object {
        @Throws(IOException::class)
        fun export(db: SQLiteDatabase, backupFolder: File) {
            if (!FileUtil.isExternalStorageWritable) {
                throw IOException("Cannot write to external storage")
            }
            val backupDir: File =
                FileUtil.createDirIfNotExist(backupFolder.absolutePath + "/" + File(db.getPath()).getName())
            val tables = getTablesOnDataBase(db)
            for (table in tables) {
                if (table == ANDROID_METADATA) {
                    continue
                }
                val fileName = createBackupFileName(table)
                val backupFile = File(backupDir, fileName)
                if(backupFile.exists()) {
                    backupFile.delete()
                }
                val success = backupFile.createNewFile()
                if (!success) {
                    throw IOException("Failed to create the backup file")
                }
                Log.d(TAG, "Started to fill the backup file in " + backupFile.absolutePath)
                val starTime = System.currentTimeMillis()
                writeCsv(backupFile, db, table)
                val endTime = System.currentTimeMillis()
                Log.d(TAG, "Creating backup took " + (endTime - starTime) + "ms.")
            }
        }


        private val TAG: String = SqliteExporter::class.java.simpleName

        const val DB_BACKUP_DB_VERSION_KEY: String = "dbVersion"
        const val DB_BACKUP_TABLE_NAME: String = "table"
        const val ANDROID_METADATA: String = "android_metadata"

        private fun createBackupFileName(table: String): String {
            return "$table.csv"
        }

        /**
         * Get all the table names we have in db
         *
         * @param db
         * @return
         */
        fun getTablesOnDataBase(db: SQLiteDatabase): List<String> {
            var c: Cursor? = null
            val tables: MutableList<String> = ArrayList()
            try {
                c = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null)
                if (c.moveToFirst()) {
                    while (!c.isAfterLast) {
                        tables.add(c.getString(0))
                        c.moveToNext()
                    }
                }
            } catch (throwable: Exception) {
                Log.e(TAG, "Could not get the table names from db", throwable)
            } finally {
                c?.close()
            }
            return tables
        }

        private fun writeCsv(backupFile: File, db: SQLiteDatabase, table: String) {
            var csvWrite: CSVWriter? = null
            var curCSV: Cursor? = null
            try {
                csvWrite = CSVWriter(FileWriter(backupFile))
                //writeSingleValue(csvWrite, DB_BACKUP_TABLE_NAME + "=" + table);
                curCSV = db.rawQuery("SELECT * FROM $table", null)
                csvWrite.writeNext(curCSV.columnNames)
                while (curCSV.moveToNext()) {
                    val columns = curCSV.columnCount
                    val columnArr = arrayOfNulls<String>(columns)
                    for (i in 0 until columns) {
                        if (curCSV.getType(i) == Cursor.FIELD_TYPE_BLOB) {
                            columnArr[i] = Base64.getEncoder().encodeToString(curCSV.getBlob(i))
                        } else {
                            columnArr[i] = curCSV.getString(i)
                        }
                    }
                    csvWrite.writeNext(columnArr)
                }
            } catch (sqlEx: Exception) {
                Log.e(TAG, sqlEx.message, sqlEx)
            } finally {
                if (csvWrite != null) {
                    try {
                        csvWrite.close()
                    } catch (e: IOException) {
                        e.printStackTrace()
                    }
                }
                curCSV?.close()
            }
        }

        private fun writeSingleValue(writer: CSVWriter, value: String) {
            writer.writeNext(arrayOf(value))
        }
    }

}