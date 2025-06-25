package io.ooru.face.liveness.frontend.repository

import android.content.Context
import android.util.Log
import io.ooru.face.liveness.frontend.api.ApiResult
import io.ooru.face.liveness.frontend.db.AuthenticationTransactionDatabaseHelper
import io.ooru.face.liveness.frontend.db.AuthenticationTransactionData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TransactionUploadRepository(private val context: Context) {
    
    private val dbHelper = AuthenticationTransactionDatabaseHelper.getInstance(context)
    private val sharedPreferences = context.getSharedPreferences("sync_prefs", Context.MODE_PRIVATE)
    
    companion object {
        private const val LAST_SYNC_TIMESTAMP_KEY = "last_sync_timestamp"
    }
    
    suspend fun uploadTransactions(): ApiResult<String> = withContext(Dispatchers.IO) {
        try {
            val lastSyncTimestamp = getLastSyncTimestamp()
            val transactions = dbHelper.getTransactionsAfterTimestamp(lastSyncTimestamp)
            
            if (transactions.isEmpty()) {
                return@withContext ApiResult.Success("No new transactions to upload")
            }
            
            Log.d("TransactionUpload", "Uploading ${transactions.size} transactions")
            
            // Simulate upload process (replace with actual API call)
            // For now, just mark as successful
            updateLastSyncTimestamp(System.currentTimeMillis())
            
            ApiResult.Success("Successfully uploaded ${transactions.size} transactions")
        } catch (e: Exception) {
            Log.e("TransactionUpload", "Error uploading transactions", e)
            ApiResult.Error(e)
        }
    }
    
    fun getTransactionCount(): Int {
        val lastSyncTimestamp = getLastSyncTimestamp()
        return dbHelper.getNewTransactionCount(lastSyncTimestamp)
    }
    
    fun getSyncInfo(): SyncInfo {
        val lastSyncTimestamp = getLastSyncTimestamp()
        val newTransactionCount = dbHelper.getNewTransactionCount(lastSyncTimestamp)
        val lastSyncDate = if (lastSyncTimestamp > 0) {
            java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                .format(java.util.Date(lastSyncTimestamp))
        } else {
            "Never"
        }
        
        return SyncInfo(lastSyncDate, newTransactionCount)
    }
    
    fun resetSyncHistory() {
        sharedPreferences.edit().remove(LAST_SYNC_TIMESTAMP_KEY).apply()
        Log.d("TransactionUpload", "Sync history reset")
    }
    
    private fun getLastSyncTimestamp(): Long {
        return sharedPreferences.getLong(LAST_SYNC_TIMESTAMP_KEY, 0)
    }
    
    private fun updateLastSyncTimestamp(timestamp: Long) {
        sharedPreferences.edit().putLong(LAST_SYNC_TIMESTAMP_KEY, timestamp).apply()
        Log.d("TransactionUpload", "Updated last sync timestamp: $timestamp")
    }
}

data class SyncInfo(
    val lastSyncDate: String,
    val newTransactionCount: Int
) 