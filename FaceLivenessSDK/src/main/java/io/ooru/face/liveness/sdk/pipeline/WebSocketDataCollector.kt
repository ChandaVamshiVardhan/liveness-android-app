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
import java.util.concurrent.atomic.AtomicBoolean
import android.os.Environment

class WebSocketDataCollector(
    private val context: Context,
    private val exportImages: Boolean = false
) {
    private val baseUrl = "http://biosdk.credissuer.com:8001"
    private val wsBaseUrl = "ws://biosdk.credissuer.com:8001"
    private val client = OkHttpClient.Builder()
        .readTimeout(30, TimeUnit.SECONDS)
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var sessionId: String? = null
    private var sessionEndTime: Long = 0
    private val sessionDurationMs: Long = 15000 // 15 seconds
    var isSessionActive = false

    private val emptyBody = "".toRequestBody("application/json".toMediaTypeOrNull())
    private val backgroundExecutor = Executors.newSingleThreadExecutor()
    private val sessionCompletionLatch = CountDownLatch(1)

    // Add timeout and cleanup controls
    private val webSocketTimeoutMs = 45000L // 45 seconds max timeout
    private var sessionStartTime = 0L
    private val isCleanedUp = AtomicBoolean(false)

    fun getSessionCompletionLatch(): CountDownLatch {
        return sessionCompletionLatch
    }

    fun startDataCollection(onComplete: () -> Unit) {
        if (isSessionActive) {
            Log.w("WebSocketDataCollector", "Session already active")
            return
        }

        Log.d("WebSocketDataCollector", "Starting data collection...")
        sessionStartTime = System.currentTimeMillis()

        backgroundExecutor.execute outerExecute@{
            try {
                // Start Session - Step 1
                if (!startSession()) {
                    Log.e("WebSocketDataCollector", "Failed to start session")
                    onComplete()
                    forceCompleteSession()
                    return@outerExecute
                }

                sessionEndTime = System.currentTimeMillis() + sessionDurationMs
                isSessionActive = true
                Log.d("WebSocketDataCollector", "Session started, will end at: ${java.util.Date(sessionEndTime)}")

                // Add a single safety timeout without Thread.sleep to avoid InterruptedException
                backgroundExecutor.execute timeoutExecute@{
                    val timeoutCheckInterval = 1000L // Check every second
                    var elapsedTime = 0L

                    while (isSessionActive && !isCleanedUp.get() && elapsedTime < webSocketTimeoutMs) {
                        try {
                            Thread.sleep(timeoutCheckInterval)
                            elapsedTime += timeoutCheckInterval
                        } catch (e: InterruptedException) {
                            Log.d("WebSocketDataCollector", "Timeout checker interrupted - exiting gracefully")
                            Thread.currentThread().interrupt()
                            return@timeoutExecute
                        }
                    }

                    if (isSessionActive && !isCleanedUp.get()) {
                        Log.w("WebSocketDataCollector", "⚠️ WEBSOCKET TIMEOUT - Force completing session after ${elapsedTime}ms")
                        forceCompleteSession()
                    }
                }

            } catch (e: Exception) {
                Log.e("WebSocketDataCollector", "Error in startDataCollection", e)
                forceCompleteSession()
            }
        }
    }

    fun processFrame(imageBytes: ByteArray) {
        if (!isSessionActive || isCleanedUp.get()) {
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
        return try {
            Log.d("WebSocketDataCollector", "Starting session with server...")
            val request = Request.Builder()
                .url("$baseUrl/start-session")
                .post(emptyBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.e("WebSocketDataCollector", "Failed to start session: ${response.code}")
                    return false
                }

                response.body?.string()?.let { responseBody ->
                    sessionId = JSONObject(responseBody).getString("session_id")
                    Log.d("WebSocketDataCollector", "[SESSION] Started with ID: $sessionId")

                    // Initialize WebSocket - Step 2
                    initializeWebSocket(sessionId!!)
                    return true
                } ?: run {
                    Log.e("WebSocketDataCollector", "Empty response body from start-session")
                    return false
                }
            }
        } catch (e: Exception) {
            Log.e("WebSocketDataCollector", "Error starting session", e)
            false
        }
    }

    private fun initializeWebSocket(sessionId: String) {
        try {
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
                    try {
                        webSocket.close(1000, "Connection failed")
                    } catch (e: Exception) {
                        Log.e("WebSocketDataCollector", "Error closing WebSocket after failure", e)
                    }
                    // Force complete session on WebSocket failure
                    forceCompleteSession()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    Log.d("WebSocketDataCollector", "WebSocket closed: $code - $reason")
                    isSessionActive = false
                }
            })
        } catch (e: Exception) {
            Log.e("WebSocketDataCollector", "Error initializing WebSocket", e)
            forceCompleteSession()
        }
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
        if (!isSessionActive || isCleanedUp.get()) {
            return
        }

        isSessionActive = false
        try {
            Log.d("WebSocketDataCollector", "Ending session after 15 seconds")
            // Step 4: Stop WebSocket
            webSocket?.close(1000, "Session complete")
            webSocket = null

            // Step 5: Get Results and Files
            backgroundExecutor.execute {
                var scoresFetched = false
                try {
                    // Always fetch scores first
                    fetchAndSaveExcel(maxRetries = 3, maxWaitTime = 5000L)
                    scoresFetched = true
                } catch (e: Exception) {
                    Log.e("WebSocketDataCollector", "Error fetching scores", e)
                }
                if (exportImages) {
                    try {
                        downloadFramesZip(timeout = 2000L)
                    } catch (e: Exception) {
                        Log.e("WebSocketDataCollector", "Error downloading frames zip", e)
                    }
                }
                // Always stop the session, even if file downloads fail
                try {
                    stopSession(timeout = 1000L)
                } catch (e: Exception) {
                    Log.e("WebSocketDataCollector", "Error stopping session", e)
                } finally {
                    // Always signal session completion
                    forceCompleteSession()
                }
            }
        } catch (e: Exception) {
            Log.e("WebSocketDataCollector", "Error in handleSessionEnd", e)
            // Always try to stop session if possible
            try { stopSession(timeout = 1000L) } catch (_: Exception) {}
            forceCompleteSession()
        }
    }

    private fun fetchAndSaveExcel(maxRetries: Int = 3, maxWaitTime: Long = 5000L) {
        var retryCount = 0
        val startTime = System.currentTimeMillis()

        while (retryCount < maxRetries && !isCleanedUp.get()) {
            // Check total time spent
            val elapsedTime = System.currentTimeMillis() - startTime
            if (elapsedTime >= maxWaitTime) {
                Log.w("WebSocketDataCollector", "⏰ Excel fetch timeout after "+elapsedTime+"ms - giving up for faster completion")
                return
            }

            try {
                Log.d("WebSocketDataCollector", "[STEP 5] Fast polling for results... Attempt "+(retryCount + 1)+"/"+maxRetries)
                val request = Request.Builder()
                    .url("$baseUrl/session/$sessionId/results")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val responseBody = response.body?.string()
                        if (responseBody != null) {
                            val json = JSONObject(responseBody)
                            val glintMovement = json.optJSONObject("Glint Movement")
                            val glintsCount = json.optJSONObject("Glints Count")
                            if (glintMovement != null) {
                                val movementScore = glintMovement.optDouble("movement_score", 0.0)
                                val movementThreshold = glintMovement.optDouble("Threshold", 0.0)
                                val result = FaceLivenessResult(
                                    io.ooru.face.liveness.sdk.pipeline.alg.FaceLivenessAlgorithm.GlintMovement.name,
                                    io.ooru.face.liveness.sdk.pipeline.alg.FaceLivenessAlgorithm.GlintMovement.weightage
                                )
                                result.score = movementScore
                                result.threshold = movementThreshold
                                Log.d("WebSocketDataCollector", "Glint Movement: score=$movementScore, threshold=$movementThreshold")
                            }
                            if (glintsCount != null) {
                                val otusScore = glintsCount.optDouble("otus_mean_glints_score", 0.0)
                                val otusThreshold = glintsCount.optDouble("Threshold", 0.0)
                                val result = FaceLivenessResult(
                                    io.ooru.face.liveness.sdk.pipeline.alg.FaceLivenessAlgorithm.GlintsCount.name,
                                    io.ooru.face.liveness.sdk.pipeline.alg.FaceLivenessAlgorithm.GlintsCount.weightage
                                )
                                result.score = otusScore
                                result.threshold = otusThreshold
                                Log.d("WebSocketDataCollector", "Glints Count: score=$otusScore, threshold=$otusThreshold")
                            }
                        }
                        if (exportImages) {
                            // Save Excel file (optional - for debugging only)
                            val dirPath = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "face_liveness")
                            dirPath.mkdirs()
                            val file = File(dirPath, "results_${System.currentTimeMillis()}.xlsx")
                            response.body?.bytes()?.let { bytes ->
                                FileOutputStream(file).use { fos ->
                                    fos.write(bytes)
                                    Log.d("WebSocketDataCollector", "✅ Excel file saved: ${bytes.size} bytes")
                                }
                            }
                        }
                        return
                    } else {
                        Log.d("WebSocketDataCollector", "Results not ready yet: ${response.code}")
                    }
                }
            } catch (e: Exception) {
                Log.d("WebSocketDataCollector", "Excel fetch attempt failed: ${e.message}")
            }

            retryCount++
            if (retryCount < maxRetries && !isCleanedUp.get()) {
                Thread.sleep(500) // Much faster: 500ms instead of 1000ms
            }
        }

        Log.d("WebSocketDataCollector", "⏩ Excel fetch completed (${retryCount} attempts)")
    }

    private fun downloadFramesZip(timeout: Long = 2000L) {
        if (!exportImages) return
        try {
            Log.d("WebSocketDataCollector", "[STEP 5.1] Fast frames download (${timeout}ms timeout)...")

            // Use a faster client for frames download
            val fastClient = OkHttpClient.Builder()
                .readTimeout(timeout, TimeUnit.MILLISECONDS)
                .connectTimeout(1000, TimeUnit.MILLISECONDS)
                .writeTimeout(1000, TimeUnit.MILLISECONDS)
                .build()

            val request = Request.Builder()
                .url("$baseUrl/session/$sessionId/frames")
                .build()

            fastClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val dirPath = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "face_liveness")
                    dirPath.mkdirs()
                    val file = File(dirPath, "frames_${System.currentTimeMillis()}.zip")

                    response.body?.bytes()?.let { bytes ->
                        FileOutputStream(file).use { fos ->
                            fos.write(bytes)
                            Log.d("WebSocketDataCollector", "✅ Frames zip saved: ${bytes.size} bytes")
                        }
                    }
                } else {
                    Log.d("WebSocketDataCollector", "Frames not available: ${response.code}")
                }
            }
        } catch (e: Exception) {
            Log.d("WebSocketDataCollector", "⏩ Frames download skipped: ${e.message}")
        }
    }

    private fun stopSession(timeout: Long = 1000L) {
        try {
            Log.d("WebSocketDataCollector", "[STEP 6] Fast session stop (${timeout}ms timeout)...")

            // Use a faster client for session stop
            val fastClient = OkHttpClient.Builder()
                .readTimeout(timeout, TimeUnit.MILLISECONDS)
                .connectTimeout(timeout, TimeUnit.MILLISECONDS)
                .writeTimeout(timeout, TimeUnit.MILLISECONDS)
                .build()

            val request = Request.Builder()
                .url("$baseUrl/stop-session/$sessionId")
                .post(emptyBody)
                .build()

            fastClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Log.d("WebSocketDataCollector", "✅ Session stopped successfully")
                } else {
                    Log.d("WebSocketDataCollector", "Session stop response: ${response.code}")
                }
            }
        } catch (e: Exception) {
            Log.d("WebSocketDataCollector", "Session stop completed with: ${e.message}")
        } finally {
            sessionId = null
            webSocket = null
            isSessionActive = false
        }
    }

    private fun forceCompleteSession() {
        if (isCleanedUp.compareAndSet(false, true)) {
            try {
                Log.d("WebSocketDataCollector", "🔄 Force completing session...")
                isSessionActive = false

                // Close WebSocket if still open
                webSocket?.let { ws ->
                    try {
                        ws.close(1000, "Force complete")
                    } catch (e: Exception) {
                        Log.e("WebSocketDataCollector", "Error closing WebSocket during force complete", e)
                    }
                }
                webSocket = null

                // Signal completion
                if (sessionCompletionLatch.count > 0) {
                    sessionCompletionLatch.countDown()
                    Log.d("WebSocketDataCollector", "✅ Session completion latch signaled")
                }
            } catch (e: Exception) {
                Log.e("WebSocketDataCollector", "Error in forceCompleteSession", e)
            }
        }
    }

    fun cleanup() {
        Log.d("WebSocketDataCollector", "🧹 Cleaning up WebSocketDataCollector...")

        // Force complete session if still active
        forceCompleteSession()

        // Shutdown executor
        try {
            backgroundExecutor.shutdown()
            if (!backgroundExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                Log.w("WebSocketDataCollector", "Executor did not terminate within 5 seconds, forcing shutdown")
                backgroundExecutor.shutdownNow()
            }
            Log.d("WebSocketDataCollector", "✅ Executor shutdown complete")
        } catch (e: InterruptedException) {
            Log.w("WebSocketDataCollector", "Interrupted during executor shutdown", e)
            backgroundExecutor.shutdownNow()
            Thread.currentThread().interrupt()
        } catch (e: Exception) {
            Log.e("WebSocketDataCollector", "Error during cleanup", e)
        }
    }
}
