package io.ooru.face.liveness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import android.view.View
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import io.ooru.face.liveness.sdk.helper.FaceDetectorHelper
import io.ooru.face.liveness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveness.sdk.pipeline.constants.Status
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class WaitForResponses(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((errorCode: Int, error: String) -> Unit)?,
    private val webSocketCollector: WebSocketDataCollector? = null
) : PipelineStage<FaceDetectorResult>(
    FaceDetectionType.NONE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback,
    errorOnRetryLimit = false,
) {
    override fun initApiCalls(): List<FaceLivenessAPICall<in FaceDetectorResult>> {
        class WaitForResponsesAlgorithm:FaceLivenessAPICall<FaceDetectorResult>(retryCount = -1) {
            private var waitingThread: Thread? = null
            private var allLatchesCompleted = false
            private val processStartTime = System.currentTimeMillis()
            private val maxWaitTime = 20000L // Reduced from 45s to 20s for faster completion

            override fun process(taskResult: FaceDetectorResult?, imageBytes: ByteArray?, canvas: Canvas?, boundingBoxRect: RectF?, context : Context?, previousStages: List<PipelineStage<TaskResult>>, resultsConsumer: (List<FaceLivenessResult>) -> Unit): Pair<Status, CountDownLatch?> {
                val allLatches = previousStages.flatMap { it.latches }
                drawFinalisingState(canvas, "Relax and wait, finishing...")
                
                val elapsedTime = System.currentTimeMillis() - processStartTime
                Log.d("WaitForResponses", "Waiting for all responses - elapsed: ${elapsedTime}ms, max: ${maxWaitTime}ms")

                // Check for timeout first
                if (elapsedTime >= maxWaitTime) {
                    Log.w("WaitForResponses", "⚠️ TIMEOUT REACHED - Force completing after ${elapsedTime}ms")
                    allLatchesCompleted = true
                    
                    // Force complete WebSocket session if it exists
                    try {
                        webSocketCollector?.cleanup()
                        Log.d("WaitForResponses", "✅ WebSocket collector cleaned up due to timeout")
                    } catch (e: Exception) {
                        Log.e("WaitForResponses", "Error cleaning up WebSocket collector", e)
                    }
                    
                    return Pair(Status.SUCCESS, null)
                }

                if ((allLatches.isNotEmpty() || webSocketCollector != null) && !allLatchesCompleted) {
                    if (waitingThread == null) {
                        Log.d("WaitForResponses", "Starting waiting thread for ${allLatches.size} latches and WebSocket")
                        waitingThread = Thread {
                            try {
                                // Wait for all pipeline stage latches with timeout
                                val latchWaitStartTime = System.currentTimeMillis()
                                Log.d("WaitForResponses", "Waiting for ${allLatches.size} pipeline latches...")
                                
                                for (latch in allLatches) {
                                    val remainingTime = maxWaitTime - (System.currentTimeMillis() - processStartTime)
                                    if (remainingTime > 0) {
                                        val latchCompleted = latch.await(remainingTime, TimeUnit.MILLISECONDS)
                                        if (!latchCompleted) {
                                            Log.w("WaitForResponses", "⚠️ Pipeline latch timeout after ${remainingTime}ms")
                                        }
                                    } else {
                                        Log.w("WaitForResponses", "⚠️ No time remaining for pipeline latch")
                                        return@Thread
                                    }
                                }
                                
                                val latchWaitTime = System.currentTimeMillis() - latchWaitStartTime
                                Log.d("WaitForResponses", "Pipeline latches completed in ${latchWaitTime}ms")
                                
                                // Wait for WebSocket session completion if available and time remaining
                                val remainingTime = maxWaitTime - (System.currentTimeMillis() - processStartTime)
                                if (webSocketCollector != null && remainingTime > 1000) { // At least 1 second remaining
                                    Log.d("WaitForResponses", "Waiting for WebSocket session with ${remainingTime}ms remaining...")
                                    val webSocketStartTime = System.currentTimeMillis()
                                    
                                    val webSocketCompleted = webSocketCollector.getSessionCompletionLatch().await(remainingTime, TimeUnit.MILLISECONDS)
                                    val webSocketWaitTime = System.currentTimeMillis() - webSocketStartTime
                                    
                                    if (webSocketCompleted) {
                                        Log.d("WaitForResponses", "✅ WebSocket session completed in ${webSocketWaitTime}ms")
                                    } else {
                                        Log.w("WaitForResponses", "⚠️ WebSocket session timeout after ${webSocketWaitTime}ms - force completing")
                                        // Force cleanup WebSocket if it times out
                                        try {
                                            webSocketCollector.cleanup()
                                            Log.d("WaitForResponses", "✅ WebSocket collector force cleaned up")
                                        } catch (e: Exception) {
                                            Log.e("WaitForResponses", "Error force cleaning up WebSocket collector", e)
                                        }
                                    }
                                } else if (webSocketCollector != null) {
                                    Log.w("WaitForResponses", "⚠️ Insufficient time remaining for WebSocket wait (${remainingTime}ms)")
                                    // Force cleanup since we don't have time to wait
                                    try {
                                        webSocketCollector.cleanup()
                                        Log.d("WaitForResponses", "✅ WebSocket collector force cleaned up due to insufficient time")
                                    } catch (e: Exception) {
                                        Log.e("WaitForResponses", "Error force cleaning up WebSocket collector", e)
                                    }
                                }
                                
                                allLatchesCompleted = true
                                val totalTime = System.currentTimeMillis() - processStartTime
                                Log.d("WaitForResponses", "✅ All waiting completed in ${totalTime}ms")
                                
                            } catch (e: InterruptedException) {
                                Log.w("WaitForResponses", "⚠️ Waiting thread interrupted", e)
                                Thread.currentThread().interrupt()
                                allLatchesCompleted = true
                            } catch (e: Exception) {
                                Log.e("WaitForResponses", "❌ Error in waiting thread", e)
                                allLatchesCompleted = true
                            }
                        }
                        waitingThread?.start()
                    }
                    
                    // Update progress display with more meaningful messages
                    val progressPercent = ((elapsedTime.toFloat() / maxWaitTime.toFloat()) * 100).toInt()
                    val clampedProgress = minOf(progressPercent, 99) // Cap at 99% to show we're still processing
                    
                    val message = when {
                        clampedProgress < 90 -> "Finishing... ${clampedProgress}%"
                        clampedProgress < 95 -> "Finalizing results... ${clampedProgress}%"
                        else -> "Almost done... ${clampedProgress}%"
                    }
                    
                    drawFinalisingState(canvas, message)
                    
                    return Pair(Status.IN_PROGRESS, null)
                }

                val totalElapsedTime = System.currentTimeMillis() - processStartTime
                Log.d("WaitForResponses", "✅ WaitForResponses completed successfully in ${totalElapsedTime}ms")
                return if (allLatchesCompleted) {
                    Pair(Status.SUCCESS, null)
                } else {
                    Pair(Status.IN_PROGRESS, null)
                }
            }
        }
        return listOf(WaitForResponsesAlgorithm())
    }

    fun drawFinalisingState(canvas: Canvas?, message: String) {
        //Show white color all over the screen and also show the text "Calculating Face Liveness Score" in the center of the screen
        val paint = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas?.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)
        val textPaint = Paint().apply {
            color = Color.BLACK
            textSize = 60.0f
            textAlign = Paint.Align.CENTER
            textScaleX = 1.0f
        }
        canvas?.drawText(message, canvas.width / 2.0f, canvas.height / 2.0f, textPaint)

        // Invalidate the view to trigger a redraw
        (canvas as? View)?.invalidate()
    }
}
