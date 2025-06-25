package io.ooru.face.liveness.frontend.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log

class AuthenticationTransactionDatabaseHelper internal constructor(context: Context) : SQLiteOpenHelper(
    context, // Use standard app context instead of device protected storage
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    init {
        // Log both standard and device protected paths for debugging
        Log.d("DatabaseLocation", "Standard database path: ${context.getDatabasePath(DATABASE_NAME)}")
        Log.d("DatabaseLocation", "Device protected path: ${context.createDeviceProtectedStorageContext().getDatabasePath(DATABASE_NAME)}")
    }

    companion object {
        private const val DATABASE_NAME = "auth_transaction.db" // Consistent name
        private const val DATABASE_VERSION = 4 // Updated to handle existing databases
        const val TABLE_NAME = "AuthenticationTransaction"
        const val COLUMN_ID = "id"
        const val COLUMN_TRANSACTION_ID = "transaction_id"
        const val COLUMN_CLAIM_JSON = "claim_json"
        const val COLUMN_APPLICATION_INFO_JSON = "application_info_json"
        const val COLUMN_RELYING_PARTY_ID = "relying_party_id"
        const val COLUMN_AUTH_MODES = "auth_modes"
        const val COLUMN_ONLINE_OFFLINE = "online_offline"
        const val COLUMN_LIVENESS_ALGORITHMS = "liveness_algorithms"
        const val COLUMN_TIMESTAMP = "timestamp"
        const val COLUMN_LATITUDE = "latitude"
        const val COLUMN_LONGITUDE = "longitude"
        const val COLUMN_ALTITUDE = "altitude"
        const val COLUMN_VERIFICATION_STATUS = "verification_status" // New column

        @Volatile
        private var instance: AuthenticationTransactionDatabaseHelper? = null

        fun getInstance(context: Context): AuthenticationTransactionDatabaseHelper {
            return instance ?: synchronized(this) {
                instance ?: AuthenticationTransactionDatabaseHelper(context).also { instance = it }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        Log.d("AuthDB", "Creating database tables")
        val createTable = """
            CREATE TABLE $TABLE_NAME (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_TRANSACTION_ID TEXT,
                $COLUMN_CLAIM_JSON TEXT,
                $COLUMN_APPLICATION_INFO_JSON TEXT,
                $COLUMN_RELYING_PARTY_ID TEXT,
                $COLUMN_AUTH_MODES TEXT,
                $COLUMN_ONLINE_OFFLINE TEXT,
                $COLUMN_LIVENESS_ALGORITHMS TEXT,
                $COLUMN_TIMESTAMP INTEGER,
                $COLUMN_LATITUDE REAL,
                $COLUMN_LONGITUDE REAL,
                $COLUMN_ALTITUDE REAL,
                $COLUMN_VERIFICATION_STATUS TEXT
            )
        """.trimIndent()
        try {
            db.execSQL(createTable)
            Log.d("AuthDB", "Successfully created database tables")
        } catch (e: Exception) {
            Log.e("AuthDB", "Error creating database tables", e)
            throw e
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        Log.d("AuthDB", "Upgrading database from version $oldVersion to $newVersion")
        if (oldVersion < 2) {
            try {
                // Add new verification_status column to existing table
                db.execSQL("ALTER TABLE $TABLE_NAME ADD COLUMN $COLUMN_VERIFICATION_STATUS TEXT")
                Log.d("AuthDB", "Successfully added verification_status column")
            } catch (e: Exception) {
                Log.e("AuthDB", "Error upgrading database", e)
                // If alter table fails, recreate the table
                db.execSQL("DROP TABLE IF EXISTS $TABLE_NAME")
                onCreate(db)
            }
        }
    }

    // Insert a new authentication transaction
    fun insertAuthenticationTransaction(
        transactionId: String?,
        claimJson: String?,
        applicationInfoJson: String?,
        relyingPartyId: String?,
        authModes: String?,
        onlineOffline: String?,
        livenessAlgorithms: String?,
        timestamp: Long?,
        latitude: Double?,
        longitude: Double?,
        altitude: Double?,
        verificationStatus: String?
    ): Long {
        Log.d("AuthDB", "Starting insert for transaction: $transactionId")
        Log.d("AuthDB", "Auth modes: $authModes, Online/Offline: $onlineOffline")
        Log.d("AuthDB", "Liveness algorithms: $livenessAlgorithms")
        Log.d("AuthDB", "Verification status: $verificationStatus")
        
        val db = writableDatabase
        val values = android.content.ContentValues().apply {
            put(COLUMN_TRANSACTION_ID, transactionId)
            put(COLUMN_CLAIM_JSON, claimJson)
            put(COLUMN_APPLICATION_INFO_JSON, applicationInfoJson)
            put(COLUMN_RELYING_PARTY_ID, relyingPartyId)
            put(COLUMN_AUTH_MODES, authModes)
            put(COLUMN_ONLINE_OFFLINE, onlineOffline)
            put(COLUMN_LIVENESS_ALGORITHMS, livenessAlgorithms)
            put(COLUMN_TIMESTAMP, timestamp)
            put(COLUMN_LATITUDE, latitude)
            put(COLUMN_LONGITUDE, longitude)
            put(COLUMN_ALTITUDE, altitude)
            put(COLUMN_VERIFICATION_STATUS, verificationStatus)
        }
        
        val rowId = try {
            val id = db.insert(TABLE_NAME, null, values)
            Log.d("AuthDB", "Successfully inserted transaction: $transactionId, rowId: $id")
            id
        } catch (e: Exception) {
            Log.e("AuthDB", "Error inserting transaction: $transactionId", e)
            -1
        }
        
        return rowId
    }

    // Update an existing authentication transaction by transactionId
    fun updateAuthenticationTransaction(
        transactionId: String,
        claimJson: String?,
        applicationInfoJson: String?,
        relyingPartyId: String?,
        authModes: String?,
        onlineOffline: String?,
        livenessAlgorithms: String?,
        timestamp: Long?,
        latitude: Double?,
        longitude: Double?,
        altitude: Double?
    ): Int {
        val db = writableDatabase
        val values = android.content.ContentValues().apply {
            put(COLUMN_CLAIM_JSON, claimJson)
            put(COLUMN_APPLICATION_INFO_JSON, applicationInfoJson)
            put(COLUMN_RELYING_PARTY_ID, relyingPartyId)
            put(COLUMN_AUTH_MODES, authModes)
            put(COLUMN_ONLINE_OFFLINE, onlineOffline)
            put(COLUMN_LIVENESS_ALGORITHMS, livenessAlgorithms)
            put(COLUMN_TIMESTAMP, timestamp)
            put(COLUMN_LATITUDE, latitude)
            put(COLUMN_LONGITUDE, longitude)
            put(COLUMN_ALTITUDE, altitude)
        }
        val rows = db.update(TABLE_NAME, values, "$COLUMN_TRANSACTION_ID = ?", arrayOf(transactionId))
        Log.d("AuthDB", "Updated transaction: $transactionId, rows affected: $rows")
        return rows
    }

    // Fetch completed verification transactions for upload (both positive and negative results)
    fun getSuccessfulTransactions(): List<AuthenticationTransactionData> {
        val transactions = mutableListOf<AuthenticationTransactionData>()
        val db = readableDatabase
        
        // Get all transactions where verification was completed (both pass and fail results)
        val cursor = db.query(
            TABLE_NAME,
            null,
            "$COLUMN_VERIFICATION_STATUS IS NOT NULL AND $COLUMN_VERIFICATION_STATUS != ? AND $COLUMN_VERIFICATION_STATUS != ?",
            arrayOf("", "PENDING"), // Exclude empty/null and pending statuses
            null,
            null,
            "$COLUMN_TIMESTAMP DESC"
        )
        
        cursor.use {
            while (it.moveToNext()) {
                val transaction = AuthenticationTransactionData(
                    transactionId = it.getString(it.getColumnIndexOrThrow(COLUMN_TRANSACTION_ID)) ?: "",
                    claimJson = it.getString(it.getColumnIndexOrThrow(COLUMN_CLAIM_JSON)) ?: "",
                    applicationInfoJson = it.getString(it.getColumnIndexOrThrow(COLUMN_APPLICATION_INFO_JSON)) ?: "",
                    relyingPartyId = it.getString(it.getColumnIndexOrThrow(COLUMN_RELYING_PARTY_ID)) ?: "",
                    authModes = it.getString(it.getColumnIndexOrThrow(COLUMN_AUTH_MODES)) ?: "",
                    onlineOffline = it.getString(it.getColumnIndexOrThrow(COLUMN_ONLINE_OFFLINE)) ?: "",
                    livenessAlgorithms = it.getString(it.getColumnIndexOrThrow(COLUMN_LIVENESS_ALGORITHMS)) ?: "",
                    timestamp = it.getLong(it.getColumnIndexOrThrow(COLUMN_TIMESTAMP)),
                    latitude = it.getDouble(it.getColumnIndexOrThrow(COLUMN_LATITUDE)),
                    longitude = it.getDouble(it.getColumnIndexOrThrow(COLUMN_LONGITUDE)),
                    altitude = it.getDouble(it.getColumnIndexOrThrow(COLUMN_ALTITUDE))
                )
                transactions.add(transaction)
            }
        }
        
        Log.d("AuthDB", "Retrieved ${transactions.size} successful transactions for upload")
        return transactions
    }

    // NEW: Fetch transactions created after a specific timestamp for incremental sync
    fun getTransactionsAfterTimestamp(lastSyncTimestamp: Long): List<AuthenticationTransactionData> {
        val transactions = mutableListOf<AuthenticationTransactionData>()
        val db = readableDatabase
        
        Log.d("AuthDB", "Fetching transactions after timestamp: $lastSyncTimestamp")
        
        // Get all completed transactions created after the last sync timestamp
        val cursor = db.query(
            TABLE_NAME,
            null,
            "$COLUMN_VERIFICATION_STATUS IS NOT NULL AND $COLUMN_VERIFICATION_STATUS != ? AND $COLUMN_VERIFICATION_STATUS != ? AND $COLUMN_TIMESTAMP > ?",
            arrayOf("", "PENDING", lastSyncTimestamp.toString()),
            null,
            null,
            "$COLUMN_TIMESTAMP DESC"
        )
        
        cursor.use {
            while (it.moveToNext()) {
                val transaction = AuthenticationTransactionData(
                    transactionId = it.getString(it.getColumnIndexOrThrow(COLUMN_TRANSACTION_ID)) ?: "",
                    claimJson = it.getString(it.getColumnIndexOrThrow(COLUMN_CLAIM_JSON)) ?: "",
                    applicationInfoJson = it.getString(it.getColumnIndexOrThrow(COLUMN_APPLICATION_INFO_JSON)) ?: "",
                    relyingPartyId = it.getString(it.getColumnIndexOrThrow(COLUMN_RELYING_PARTY_ID)) ?: "",
                    authModes = it.getString(it.getColumnIndexOrThrow(COLUMN_AUTH_MODES)) ?: "",
                    onlineOffline = it.getString(it.getColumnIndexOrThrow(COLUMN_ONLINE_OFFLINE)) ?: "",
                    livenessAlgorithms = it.getString(it.getColumnIndexOrThrow(COLUMN_LIVENESS_ALGORITHMS)) ?: "",
                    timestamp = it.getLong(it.getColumnIndexOrThrow(COLUMN_TIMESTAMP)),
                    latitude = it.getDouble(it.getColumnIndexOrThrow(COLUMN_LATITUDE)),
                    longitude = it.getDouble(it.getColumnIndexOrThrow(COLUMN_LONGITUDE)),
                    altitude = it.getDouble(it.getColumnIndexOrThrow(COLUMN_ALTITUDE))
                )
                transactions.add(transaction)
            }
        }
        
        Log.d("AuthDB", "Retrieved ${transactions.size} new transactions since last sync")
        return transactions
    }

    // NEW: Get count of transactions after timestamp for UI display
    fun getNewTransactionCount(lastSyncTimestamp: Long): Int {
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_NAME WHERE $COLUMN_VERIFICATION_STATUS IS NOT NULL AND $COLUMN_VERIFICATION_STATUS != ? AND $COLUMN_VERIFICATION_STATUS != ? AND $COLUMN_TIMESTAMP > ?",
            arrayOf("", "PENDING", lastSyncTimestamp.toString())
        )
        
        var count = 0
        cursor.use {
            if (it.moveToFirst()) {
                count = it.getInt(0)
            }
        }
        
        Log.d("AuthDB", "Found $count new transactions since last sync")
        return count
    }

    // Get all transactions (for GET request verification)
    fun getAllTransactions(): List<AuthenticationTransactionData> {
        val transactions = mutableListOf<AuthenticationTransactionData>()
        val db = readableDatabase
        
        val cursor = db.query(
            TABLE_NAME,
            null,
            null,
            null,
            null,
            null,
            "$COLUMN_TIMESTAMP DESC"
        )
        
        cursor.use {
            while (it.moveToNext()) {
                val transaction = AuthenticationTransactionData(
                    transactionId = it.getString(it.getColumnIndexOrThrow(COLUMN_TRANSACTION_ID)) ?: "",
                    claimJson = it.getString(it.getColumnIndexOrThrow(COLUMN_CLAIM_JSON)) ?: "",
                    applicationInfoJson = it.getString(it.getColumnIndexOrThrow(COLUMN_APPLICATION_INFO_JSON)) ?: "",
                    relyingPartyId = it.getString(it.getColumnIndexOrThrow(COLUMN_RELYING_PARTY_ID)) ?: "",
                    authModes = it.getString(it.getColumnIndexOrThrow(COLUMN_AUTH_MODES)) ?: "",
                    onlineOffline = it.getString(it.getColumnIndexOrThrow(COLUMN_ONLINE_OFFLINE)) ?: "",
                    livenessAlgorithms = it.getString(it.getColumnIndexOrThrow(COLUMN_LIVENESS_ALGORITHMS)) ?: "",
                    timestamp = it.getLong(it.getColumnIndexOrThrow(COLUMN_TIMESTAMP)),
                    latitude = it.getDouble(it.getColumnIndexOrThrow(COLUMN_LATITUDE)),
                    longitude = it.getDouble(it.getColumnIndexOrThrow(COLUMN_LONGITUDE)),
                    altitude = it.getDouble(it.getColumnIndexOrThrow(COLUMN_ALTITUDE))
                )
                transactions.add(transaction)
            }
        }
        
        Log.d("AuthDB", "Retrieved ${transactions.size} total transactions")
        return transactions
    }
}

// Data class for transaction data
data class AuthenticationTransactionData(
    val transactionId: String,
    val claimJson: String,
    val applicationInfoJson: String,
    val relyingPartyId: String,
    val authModes: String,
    val onlineOffline: String,
    val livenessAlgorithms: String,
    val timestamp: Long,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double
) 