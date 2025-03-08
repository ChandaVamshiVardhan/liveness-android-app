package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
import android.widget.Toast
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.components.containers.Category
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.pipeline.alg.FaceLivenessAlgorithm
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveliness.sdk.pipeline.constants.Status
import java.util.concurrent.CountDownLatch

class SmileAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((errorCode: Int, error: String) -> Unit)?,
    private val retryCount:Int = 50
) : PipelineStage<FaceLandmarkerResult>(
    FaceDetectionType.LANDMARKS_BASED,
    faceLandmarkerHelper,
    faceDetectorHelper,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback,
    errorOnRetryLimit = false,
) {
    companion object {
        private const val THRESHOLD = 0.5
    }
    private val smilePleaseText = Paint()

    init {
        initPaints()
    }

    private fun initPaints() {
        //initialize paints for this stage
        // Create a paint object to draw "Smile Please" test on the canvas in Blue colored text
        smilePleaseText.apply {
            color = Color.BLUE
            textSize = 100.0f
            textAlign = Paint.Align.CENTER
            textScaleX = 1.0f
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(5.0f, 5.0f, 5.0f, Color.BLACK)
        }
    }

    override fun clearPaints() {
        super.clearPaints()
        //clear paints for this stage
        smilePleaseText.reset()
    }


    override fun initApiCalls(): List<FaceLivenessAPICall<in FaceLandmarkerResult>> {
        class SmileAnalyzerAlgorithim:FaceLivenessAPICall<FaceLandmarkerResult>(
            retryCount = retryCount
        ) {
            override fun process(taskResult: FaceLandmarkerResult?, imageBytes: ByteArray?, canvas: Canvas?, boundingBoxRect: RectF?, context : Context?, previousStages: List<PipelineStage<TaskResult>>, resultsConsumer: (List<FaceLivenessResult>) -> Unit): Pair<Status, CountDownLatch?> {
                val name = FaceLivenessAlgorithm.SmileDetection.name
                val result = FaceLivenessResult(name, FaceLivenessAlgorithm.SmileDetection.weightage)
                Log.d(name, "Processing detected face")
                //Set the score based on
                result.score = getSmileScore(taskResult)?.toDouble().also { score ->
                    if (score == null) {
                        result.status = Status.ERROR
                        result.errorMessage = "Smile score not found"
                    }
                } ?: 0.0
                Log.d("SmileDetection", "Smile score: ${result.score}" )
                if(result.score > THRESHOLD) {
                    result.status = Status.SUCCESS
                    //Show a toast saying "Smile Detected"
                    //Toast.makeText(context, "Smile Detected", Toast.LENGTH_SHORT).show()
                    //Clear the "Smile Please" text on the canvas if smile score is above threshold
                } else {
                    result.status = Status.IN_PROGRESS
                    //Show "Smile Please" text on the canvas if smile score is below threshold
                    if(canvas != null && context != null) {
                        FaceLivenessPipeline.drawTextWithBGAtBottom(
                            "Smile Please",
                            canvas,
                            context
                        )
                    }
                }

                resultsConsumer(listOf(result))
                return Pair<Status, CountDownLatch?>(result.status, null)
            }
        }
        return listOf(SmileAnalyzerAlgorithim())
    }

    private fun getSmileScore(faceLandmarkerResult: FaceLandmarkerResult? = null): Float? {
        if (faceLandmarkerResult != null && faceLandmarkerResult.faceBlendshapes().isPresent) {
            val faceBlendshapes = faceLandmarkerResult.faceBlendshapes().get()
            return calculateSmileProbability(faceBlendshapes[0])
        }
        return null
    }

    private fun calculateSmileProbability(faceBlendshapes: List<Category>): Float {
        val mouthSmileLeft = faceBlendshapes[44].score()
        val mouthSmileRight = faceBlendshapes[45].score()
        return (mouthSmileLeft + mouthSmileRight) / 2.0f
    }

}