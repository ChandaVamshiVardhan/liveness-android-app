package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import io.ooru.face.liveliness.sdk.R
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveliness.sdk.pipeline.constants.Status

class ColorAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((errorCode: Int, error: String) -> Unit)?
) : PipelineStage<FaceDetectorResult>(
    FaceDetectionType.KEYPOINTS_BASED,
    faceLandmarkerHelper,
    faceDetectorHelper,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback,
    requiresDetectedImage =true,
    errorOnRetryLimit = false,
    retryCount = RETRY_COUNT + SKIP_COUNT_OF_FRAMES_BEFORE_PROCESSING
) {
    companion object {
        private const val WEIGHTAGE = 0.15
        private const val RETRY_COUNT = 5
        private const val SKIP_COUNT_OF_FRAMES_BEFORE_PROCESSING = 2
    }

    override fun initAlgorithms(): List<FaceLivenessAlgorithm<in FaceDetectorResult>> {
        class ColorAnalyzerAlgorithim(val color: Color):FaceLivenessAlgorithm<FaceDetectorResult>(this.javaClass.simpleName + "-"+ color.javaClass.simpleName,
            WEIGHTAGE
        ) {
            var currentFrameCount = 0

            override fun process(taskResult: FaceDetectorResult, imageBytes: ByteArray?, canvas: Canvas?, boundingBoxRect: RectF?,  context : Context?, resultsConsumer: (List<FaceLivenessResult>) -> Unit) {
                val result = FaceLivenessResult(this.name, weightage)
                Log.d(this.name, "Processing detected face")
                currentFrameCount++
                //Show the this.color on the canvas with 90 % opacity all over the screen
                if(canvas != null && boundingBoxRect != null) {
                    // Draw 90% opaque white background all over the screen
                    val paint = Paint().apply {
                        color = when(this@ColorAnalyzerAlgorithim.color) {
                            is Color.Red -> 0xEFFF0000.toInt()
                            is Color.Green -> 0xEF00FF00.toInt()
                            is Color.Blue -> 0xEF0000FF.toInt()
                        }
                        style = Paint.Style.FILL
                    }

                    canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)

                    // Clear the oval shape area
                    paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
                    canvas.drawOval(boundingBoxRect, paint)
                }

                if (currentFrameCount > SKIP_COUNT_OF_FRAMES_BEFORE_PROCESSING) {
                    imageBytes?.let {

                        val baseUrl = context?.getString(R.string.base_url)
                        spoofDetectionHelper.detectSpoof(baseUrl, it) { apiResult ->
                            Log.d(this.javaClass.name + "-" + color.javaClass.simpleName, "Score: ${apiResult.score}), Threshold: ${apiResult.threshold}")
                            result.threshold = apiResult.threshold
                            if (apiResult.score > result.score) {
                                result.score = apiResult.score
                            }
                            if (apiResult.score > apiResult.threshold) {
                                result.status = Status.SUCCESS
                            }
                            resultsConsumer(listOf(result))
                        }
                    }
                } else {
                    resultsConsumer(listOf(result))
                }
            }
        }
        return listOf(
            ColorAnalyzerAlgorithim(Color.Red),
            ColorAnalyzerAlgorithim(Color.Green),
            ColorAnalyzerAlgorithim(Color.Blue)
            )
    }

    sealed class Color {
        object Red : Color()
        object Green : Color()
        object Blue : Color()
    }

}