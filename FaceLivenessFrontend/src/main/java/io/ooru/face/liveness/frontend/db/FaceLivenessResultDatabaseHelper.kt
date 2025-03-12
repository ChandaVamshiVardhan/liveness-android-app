package io.ooru.face.liveness.frontend.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class FaceLivenessResultDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {


    companion object {
        private const val DATABASE_NAME = "face_liveness.db"
        private const val DATABASE_VERSION = 1
        const val TABLE_NAME = "FaceLivenessResults"
        const val COLUMN_ID = "id"
        const val COLUMN_ALGORITHM_NAME = "algorithmName"
        const val COLUMN_WEIGHTAGE = "weightage"
        const val COLUMN_SCORE = "score"
        const val COLUMN_THRESHOLD = "threshold"
        const val COLUMN_FACE_RESULT = "faceResult"
        const val COLUMN_ERROR_MESSAGE = "errorMessage"
        const val COLUMN_STATUS = "status"
        const val COLUMN_TIMESTAMP = "timestamp"
        const val COLUMN_TRANSACTION_ID = "transaction_id"
        const val COLUMN_IMAGE_FILE = "image_file_path"
        const val COLUMN_TEST_RESULT = "test_result"
        const val COLUMN_ADDITIONAL_INFO = "additional_info"

    }

    override fun onCreate(db: SQLiteDatabase) {
        val createTable = """
            CREATE TABLE $TABLE_NAME (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_ALGORITHM_NAME TEXT,
                $COLUMN_WEIGHTAGE REAL,
                $COLUMN_SCORE REAL,
                $COLUMN_THRESHOLD REAL,
                $COLUMN_FACE_RESULT TEXT,
                $COLUMN_ERROR_MESSAGE TEXT,
                $COLUMN_STATUS TEXT,
                $COLUMN_TIMESTAMP INTEGER,
                $COLUMN_TRANSACTION_ID TEXT,
                $COLUMN_IMAGE_FILE TEXT,
                $COLUMN_TEST_RESULT TEXT,
                $COLUMN_ADDITIONAL_INFO TEXT
            )
        """.trimIndent()
        db.execSQL(createTable)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_NAME")
        onCreate(db)
    }
}