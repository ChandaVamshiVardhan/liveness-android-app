package io.ooru.face.liveness.sdk.pipeline.alg

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.util.Log
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import io.ooru.face.liveness.sdk.R
import io.ooru.face.liveness.sdk.helper.SpoofDetectionHelper
import io.ooru.face.liveness.sdk.pipeline.FaceLivenessAPICall
import io.ooru.face.liveness.sdk.pipeline.FaceLivenessResult
import io.ooru.face.liveness.sdk.pipeline.PipelineStage
import io.ooru.face.liveness.sdk.pipeline.constants.Status
import java.util.concurrent.CountDownLatch

class CombinedSpoofDetectorApiCall(
    private val color: Color?,
    private val spoofDetectionHelper: SpoofDetectionHelper,
    retryCount:Int = 5,
    private val skipFramesDurationBeforeProcessingMilliSeconds: Int = 0,
    private val showColorInsideOval: Boolean = false,
    private val getDebugImages: Boolean = false,
    private val concurrentAPICalls: Boolean = false
) : FaceLivenessAPICall<FaceLandmarkerResult>(
    retryCount=retryCount,
    skipsCompleted=false
) {

    override fun process(
        taskResult: FaceLandmarkerResult?,
        imageBytes: ByteArray?,
        canvas: Canvas?,
        boundingBoxRect: RectF?,
        context: Context?,
        previousStages: List<PipelineStage<TaskResult>>,
        resultsConsumer: (List<FaceLivenessResult>) -> Unit
    ): Pair<Status, CountDownLatch?> {
        Log.d("CombinedSpoofDetectorApiCall", "Processing detected face")
        var colorSuffix = ""

        if(color != null) {
            //Show the this.color on the canvas with 90 % opacity all over the screen
            showColoredShape(canvas, boundingBoxRect)

            colorSuffix = "-${color.toString()}"
        }
        if(startTime != null) {
            skipsCompleted =
                (System.currentTimeMillis() - startTime!!) > skipFramesDurationBeforeProcessingMilliSeconds
            if (skipsCompleted) {
                imageBytes?.let {
                    val baseUrl = context?.getString(R.string.base_url)
                    // Filter out algorithms with weightage == 0.0
                    val filteredAlgorithms = algorithms.filter { it.weightage > 0.0 }
                    val latch = spoofDetectionHelper.detectSpoof(baseUrl, it, filteredAlgorithms, color, getDebugImages) { apiResults ->
                        val results = apiResults.map {
                            FaceLivenessAlgorithm.getAlgorithm(it.name)?.let { algorithm ->
                                val result = FaceLivenessResult("${algorithm.name}${colorSuffix}", algorithm.weightage)
                                result.threshold = it.threshold
                                if (it.score > result.score) {
                                    result.score = it.score
                                }

                                result.responseJson = it.responseBody
                                result
                            }
                        }.filterNotNull()
                        resultsConsumer(results)
                    }
                    if(!concurrentAPICalls) {
                        latch.await()
                    }
                    return Pair(Status.IN_PROGRESS, latch)
                }
            }
        } else {
            startTime = System.currentTimeMillis()
        }



        return Pair(Status.IN_PROGRESS, null)
    }

    private fun showColoredShape(canvas: Canvas?, boundingBoxRect: RectF?) {
        if (canvas != null && boundingBoxRect != null && this@CombinedSpoofDetectorApiCall.color != null) {
            // Draw the color outside the oval
            val paint = Paint().apply {
                this.color = this@CombinedSpoofDetectorApiCall.color.colorCode
                this.style = Paint.Style.FILL
            }
            canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)

            if (showColorInsideOval) {
                // Draw the same color with 50% transparency inside the oval
                paint.color = getTransparentColor(this@CombinedSpoofDetectorApiCall.color.colorCode, 0.5)
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.XOR)
            } else {
                // Clear the oval shape area
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            }

            canvas.drawOval(boundingBoxRect, paint)
        }
    }
    private fun getTransparentColor(color: Int, transparencyRatio:Double): Int {
        val alpha = (color shr 24) and 0xFF // Extract alpha
        val newAlpha = (alpha * transparencyRatio).toInt() // Reduce alpha to 90%
        return (newAlpha shl 24) or (color and 0x00FFFFFF) // Reconstruct color
    }
}
