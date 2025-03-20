package io.ooru.face.liveness.frontend.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.ooru.face.liveness.frontend.constant.Settings
import io.ooru.face.liveness.frontend.db.entity.Setting

class SettingsDBHelper(context: Context?) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(CREATE_TABLE)
        insertDefaultSettings(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_NAME)
        onCreate(db)
    }

    private fun insertDefaultSettings(db: SQLiteDatabase) {
        Settings.entries.toTypedArray()
            .forEach { prop ->
                doSaveSettings(
                    prop.property,
                    prop.defaultValue,
                    db
                )
            }
    }

    // Insert or update a setting
    fun saveSetting(property: String, value: String) {
        val db: SQLiteDatabase = this.getWritableDatabase()
        doSaveSettings(property, value, db)
        db.close()
    }

    fun getBooleanSetting(property: Settings): Boolean {
        return getSetting(property.property).toBoolean()
    }

    // Retrieve a setting by property
    fun getSetting(property: String): String? {
        val db: SQLiteDatabase = this.getReadableDatabase()
        val cursor: Cursor = db.query(
            TABLE_NAME, arrayOf(COLUMN_VALUE), COLUMN_PROPERTY + "=?",
            arrayOf(property), null, null, null
        )

        if (cursor != null && cursor.moveToFirst()) {
            val value = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_VALUE))
            cursor.close()
            db.close()
            return value
        }

        if (cursor != null) cursor.close()
        db.close()
        return null // Default value if not found
    }

    val allSettings: List<Setting>
        // Retrieve all settings
        get() {
            val settings: MutableList<Setting> = ArrayList<Setting>()
            val db: SQLiteDatabase = this.getReadableDatabase()

            val cursor: Cursor =
                db.query(TABLE_NAME, null, null, null, null, null, null)

            if (cursor.moveToFirst()) {
                do {
                    val setting: Setting = Setting(
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PROPERTY)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_VALUE))
                    )
                    settings.add(setting)
                } while (cursor.moveToNext())
            }

            //Insert default settings if not found in settings list into db
            Settings.entries.toTypedArray()
                .filter { prop ->
                    settings.stream().noneMatch { setting: Setting ->
                        setting.property.equals(prop.property)
                    }
                }
                .forEach { prop ->
                    doSaveSettings(
                        prop.property,
                        prop.defaultValue,
                        db
                    )
                    settings.add(Setting(prop.property, prop.defaultValue))
                }


            cursor.close()
            db.close()

            return settings
        }

    // Delete a setting by property
    fun deleteSetting(property: String) {
        val db: SQLiteDatabase = this.getWritableDatabase()
        db.delete(TABLE_NAME, COLUMN_PROPERTY + "=?", arrayOf(property))
        db.close()
    }

    companion object {
        // Database constants
        private const val DATABASE_NAME = "FaceLivenessSettingsDb"
        private const val DATABASE_VERSION = 1
        private const val TABLE_NAME = "FaceLivenessSettingsDb"

        // Table columns
        private const val COLUMN_PROPERTY = "property"
        private const val COLUMN_VALUE = "value"

        // Create table SQL
        private const val CREATE_TABLE = ("CREATE TABLE " + TABLE_NAME + " ("
                + COLUMN_PROPERTY + " TEXT PRIMARY KEY, "
                + COLUMN_VALUE + " TEXT)")

        private fun doSaveSettings(property: String, value: String, db: SQLiteDatabase) {
            val values: ContentValues = ContentValues()
            values.put(COLUMN_PROPERTY, property)
            values.put(COLUMN_VALUE, value)

            db.insertWithOnConflict(TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }
}
