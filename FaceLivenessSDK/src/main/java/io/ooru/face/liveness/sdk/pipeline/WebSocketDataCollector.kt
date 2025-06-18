package io.ooru.face.liveness.sdk.pipeline

import android.content.Context
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch

class WebSocketDataCollector(
    private val context: Context
) {
    private val baseUrl = "http://biosdk.credissuer.com:8001"
    private val wsBaseUrl = "ws://biosdk.credissuer.com:8001"
    private val client = OkHttpClient.Builder()
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    
    private var webSocket: WebSocket? = null
    private var sessionId: String? = null
    private var sessionEndTime: Long = 0
    private val sessionDurationMs: Long = 15000 // 15 seconds
    var isSessionActive = false
    
    private val emptyBody = "".toRequestBody("application/json".toMediaTypeOrNull())
    private val backgroundExecutor = Executors.newSingleThreadExecutor()
    private val sessionCompletionLatch = CountDownLatch(1)

    fun getSessionCompletionLatch(): CountDownLatch {
        return sessionCompletionLatch
    }

    fun startDataCollection(onComplete: () -> Unit) {
        if (isSessionActive) {
            Log.w("WebSocketDataCollector", "Session already active")
            return
        }

        Log.d("WebSocketDataCollector", "Starting data collection...")
        backgroundExecutor.execute {
            // Start Session - Step 1
            if (!startSession()) {
                Log.e("WebSocketDataCollector", "Failed to start session")
                onComplete()
                return@execute
            }

            sessionEndTime = System.currentTimeMillis() + sessionDurationMs
            isSessionActive = true
            Log.d("WebSocketDataCollector", "Session started, will end at: ${java.util.Date(sessionEndTime)}")
        }
    }

    fun processFrame(imageBytes: ByteArray) {
        if (!isSessionActive) {
            return
        }

        // Check if session duration has expired
        if (System.currentTimeMillis() >= sessionEndTime) {
            Log.d("WebSocketDataCollector", "Session duration expired (15 seconds), ending session")
            handleSessionEnd()
            return
        }

        try {
            // Send frame - Step 3
            val base64Frame = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
            webSocket?.send(base64Frame)
        } catch (e: Exception) {
            Log.e("WebSocketDataCollector", "Error sending frame", e)
            isSessionActive = false
            handleSessionEnd()
        }
    }

    private fun startSession(): Boolean {
        try {
            Log.d("WebSocketDataCollector", "Starting session with server...")
            val request = Request.Builder()
                .url("$baseUrl/start-session")
                .post(emptyBody)
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                Log.e("WebSocketDataCollector", "Failed to start session")
                return false
            }

            sessionId = JSONObject(response.body?.string()).getString("session_id")
            Log.d("WebSocketDataCollector", "[SESSION] Started with ID: $sessionId")
            
            // Initialize WebSocket - Step 2
            initializeWebSocket(sessionId!!)
            return true
        } catch (e: Exception) {
            Log.e("WebSocketDataCollector", "Error starting session", e)
            return false
        }
    }

    private fun initializeWebSocket(sessionId: String) {
        Log.d("WebSocketDataCollector", "[STEP 2] Connecting to WebSocket...")
        val wsEndpoint = "$wsBaseUrl/ws/process/$sessionId"
        
        val request = Request.Builder()
            .url(wsEndpoint)
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val result = JSONObject(text)
                    Log.d("WebSocketDataCollector", "Received: Liveness: ${result.optDouble("liveness_score")}% | " +
                            "Blink: ${result.optBoolean("blink_detected")} | FPS: ${result.optDouble("current_fps")}")
                } catch (e: Exception) {
                    Log.e("WebSocketDataCollector", "Error parsing response", e)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e("WebSocketDataCollector", "WebSocket failure: ${t.message}")
                isSessionActive = false
                // Don't try to send more messages after failure
                webSocket.close(1000, "Connection failed")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d("WebSocketDataCollector", "WebSocket closed: $code - $reason")
                isSessionActive = false
            }
        })
    }

    private fun checkSavedFiles() {
        try {
            val dirPath = File(context.getExternalFilesDir(null), "face_liveness/data")
            Log.d("WebSocketDataCollector", "Checking directory: ${dirPath.absolutePath}")
            Log.d("WebSocketDataCollector", "Directory exists: ${dirPath.exists()}")
            
            if (dirPath.exists()) {
                val files = dirPath.listFiles()
                Log.d("WebSocketDataCollector", "Number of files in directory: ${files?.size ?: 0}")
                files?.forEach { file ->
                    Log.d("WebSocketDataCollector", "File: ${file.name}, Size: ${file.length()} bytes, Last modified: ${file.lastModified()}")
                }
            }
        } catch (e: Exception) {
            Log.e("WebSocketDataCollector", "Error checking saved files", e)
        }
    }

    private fun handleSessionEnd() {
        if (!isSessionActive) {
            return
        }
        
        isSessionActive = false
        try {
            Log.d("WebSocketDataCollector", "Ending session after 15 seconds")
            // Step 4: Stop WebSocket
            webSocket?.close(1000, "Session complete")
            webSocket = null
        
            // Step 5: Get Excel Results and Frames
            backgroundExecutor.execute {
                try {
                    // First get Excel results
                    fetchAndSaveExcel()
                    
                    // Then download frames zip
                    downloadFramesZip()
                    
                    // Finally stop the session
                    stopSession()
                    
                    // Check saved files
                    checkSavedFiles()
                } catch (e: Exception) {
                    Log.e("WebSocketDataCollector", "Error in data collection", e)
                } finally {
                    // Signal session completion
                    sessionCompletionLatch.countDown()
                }
            }
        } catch (e: Exception) {
            Log.e("WebSocketDataCollector", "Error in handleSessionEnd", e)
            // Still try to fetch results even if WebSocket close fails
            backgroundExecutor.execute {
                try {
                    // First get Excel results
                    fetchAndSaveExcel()
                    
                    // Then download frames zip
                    downloadFramesZip()
                    
                    // Finally stop the session
                    stopSession()
                    
                    // Check saved files
                    checkSavedFiles()
                } catch (e: Exception) {
                    Log.e("WebSocketDataCollector", "Error in data collection", e)
                } finally {
                    // Signal session completion even on error
                    sessionCompletionLatch.countDown()
                }
            }
        }
    }

    private fun fetchAndSaveExcel() {
        var retryCount = 0
        val maxRetries = 30
        
        while (retryCount < maxRetries) {
            try {
                Log.d("WebSocketDataCollector", "[STEP 5] Polling for results... Attempt ${retryCount + 1}")
                val request = Request.Builder()
                    .url("$baseUrl/session/$sessionId/results")
                    .build()
                
                val response = client.newCall(request).execute()
                if (response.isSuccessful) {
                    // Save Excel file
                    val dirPath = File(context.getExternalFilesDir(null), "face_liveness/data")
                    Log.d("WebSocketDataCollector", "Creating directory at: ${dirPath.absolutePath}")
                    val dirCreated = dirPath.mkdirs()
                    Log.d("WebSocketDataCollector", "Directory created: $dirCreated")
                    
                    val file = File(dirPath, "results_${System.currentTimeMillis()}.xlsx")
                    Log.d("WebSocketDataCollector", "Saving Excel file to: ${file.absolutePath}")
                    FileOutputStream(file).use { fos ->
                        response.body?.bytes()?.let { bytes ->
                            fos.write(bytes)
                            Log.d("WebSocketDataCollector", "Excel file saved successfully, size: ${bytes.size} bytes")
                        }
                    }
                    
                    Log.d("WebSocketDataCollector", "[SAVED] Excel file: ${file.absolutePath}")
                    Log.d("WebSocketDataCollector", "File exists: ${file.exists()}, File size: ${file.length()} bytes")
                    return
                } else {
                    Log.e("WebSocketDataCollector", "Failed to fetch results: ${response.code}")
                }
            } catch (e: Exception) {
                Log.e("WebSocketDataCollector", "Error fetching results", e)
            }
            
            retryCount++
            Thread.sleep(2000)
        }
        throw IOException("Failed to fetch Excel results after $maxRetries attempts")
    }

    private fun downloadFramesZip() {
        try {
            Log.d("WebSocketDataCollector", "[STEP 5.1] Downloading frames zip...")
            val request = Request.Builder()
                .url("$baseUrl/session/$sessionId/frames")
                .build()
            
            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                // Save zip file
                val dirPath = File(context.getExternalFilesDir(null), "face_liveness/data")
                Log.d("WebSocketDataCollector", "Creating directory for zip at: ${dirPath.absolutePath}")
                val dirCreated = dirPath.mkdirs()
                Log.d("WebSocketDataCollector", "Directory created for zip: $dirCreated")
                
                val file = File(dirPath, "frames_${System.currentTimeMillis()}.zip")
                Log.d("WebSocketDataCollector", "Saving zip file to: ${file.absolutePath}")
                FileOutputStream(file).use { fos ->
                    response.body?.bytes()?.let { bytes ->
                        fos.write(bytes)
                        Log.d("WebSocketDataCollector", "Zip file saved successfully, size: ${bytes.size} bytes")
                    }
                }
                
                Log.d("WebSocketDataCollector", "[SAVED] Frames zip file: ${file.absolutePath}")
                Log.d("WebSocketDataCollector", "File exists: ${file.exists()}, File size: ${file.length()} bytes")
            } else {
                Log.e("WebSocketDataCollector", "Failed to download frames zip: ${response.code}")
            }
        } catch (e: Exception) {
            Log.e("WebSocketDataCollector", "Error downloading frames zip", e)
        }
    }

    private fun stopSession() {
        try {
            Log.d("WebSocketDataCollector", "[STEP 6] Stopping session...")
            val request = Request.Builder()
                .url("$baseUrl/stop-session/$sessionId")
                .post(emptyBody)
                .build()

            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                Log.d("WebSocketDataCollector", "Session stopped successfully")
            } else {
                Log.e("WebSocketDataCollector", "Failed to stop session: ${response.code}")
            }
        } catch (e: Exception) {
            Log.e("WebSocketDataCollector", "Error stopping session", e)
        } finally {
            sessionId = null
            webSocket = null
            isSessionActive = false
        }
    }

    fun cleanup() {
        backgroundExecutor.shutdown()
        try {
            if (!backgroundExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                backgroundExecutor.shutdownNow()
            }
        } catch (e: InterruptedException) {
            backgroundExecutor.shutdownNow()
        }
    }
}
