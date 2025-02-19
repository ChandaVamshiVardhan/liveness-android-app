package io.ooru.face.liveliness.sdk.pipeline.alg

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.util.Log
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import io.ooru.face.liveliness.sdk.R
import io.ooru.face.liveliness.sdk.helper.SpoofDetectionHelper
import io.ooru.face.liveliness.sdk.pipeline.FaceLivenessAPICall
import io.ooru.face.liveliness.sdk.pipeline.FaceLivenessResult
import io.ooru.face.liveliness.sdk.pipeline.constants.Status
import java.util.concurrent.CountDownLatch

class CombinedSpoofDetectorApiCall(
    private val color: Color?,
    private val spoofDetectionHelper: SpoofDetectionHelper,
    retryCount:Int = 5,
    private val skipFramesCountBeforeProcessing: Int = 0
) : FaceLivenessAPICall<FaceDetectorResult>(retryCount=retryCount) {
    private var currentFrameCount = 0

    override fun process(
        taskResult: FaceDetectorResult,
        imageBytes: ByteArray?,
        canvas: Canvas?,
        boundingBoxRect: RectF?,
        context: Context?,
        resultsConsumer: (List<FaceLivenessResult>) -> Unit
    ): Pair<Status, CountDownLatch?> {
        Log.d("CombinedSpoofDetectorApiCall", "Processing detected face")
        currentFrameCount++
        var colorSuffix = ""

        if(color != null) {
            //Show the this.color on the canvas with 90 % opacity all over the screen
            showColoredShape(canvas, boundingBoxRect)
            val (r,g,b) = color
            colorSuffix = "-Color:${r},${g},${b}"
        }

        if (currentFrameCount > skipFramesCountBeforeProcessing) {
            imageBytes?.let {
                val baseUrl = context?.getString(R.string.base_url)
                val latch = spoofDetectionHelper.detectSpoof(baseUrl, it, algorithms, color) { apiResults ->
                    val results = apiResults.map {
                        FaceLivenessAlgorithm.getAlgorithm(it.name)?.let { algorithm ->
                            val result = FaceLivenessResult("${algorithm.name}${colorSuffix}", algorithm.weightage)
                            result.threshold = it.threshold
                            if (it.score > result.score) {
                                result.score = it.score
                            }
                            result
                        }
                    }.filterNotNull()
                    resultsConsumer(results)
                }
                return Pair(Status.IN_PROGRESS, latch)
            }
        }
        return Pair(Status.IN_PROGRESS, null)
    }

    private fun showColoredShape(canvas: Canvas?, boundingBoxRect: RectF?) {
        if (canvas != null && boundingBoxRect != null && this@CombinedSpoofDetectorApiCall.color != null) {
            // Draw 90% opaque white background all over the screen
            val paint = Paint().apply {
                this.color = this@CombinedSpoofDetectorApiCall.color.colorCode
                this.style = Paint.Style.FILL
            }

            canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)

            // Clear the oval shape area
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            canvas.drawOval(boundingBoxRect, paint)
        }
    }
}
