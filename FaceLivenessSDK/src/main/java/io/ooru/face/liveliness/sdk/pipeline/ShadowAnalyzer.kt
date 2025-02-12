package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.util.Log
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import io.ooru.face.liveliness.sdk.R
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveliness.sdk.pipeline.constants.Status

class ShadowAnalyzer(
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
    retryCount = RETRY_COUNT
) {
    companion object {
        private const val WEIGHTAGE = 0.15
        private const val RETRY_COUNT = 10
    }

    override fun initAlgorithms(): List<FaceLivenessAlgorithm<in FaceDetectorResult>> {
        class ShadowAnalyzerAlgorithim:FaceLivenessAlgorithm<FaceDetectorResult>(this.javaClass.simpleName,
            WEIGHTAGE
        ) {
            override fun process(taskResult: FaceDetectorResult, imageBytes: ByteArray?, canvas: Canvas?,  context : Context?, resultsConsumer: (List<FaceLivenessResult>) -> Unit) {
                val result = FaceLivenessResult(this.name)
                Log.d(this.name, "Processing detected face")

                imageBytes?.let {
                    val baseUrl = context?.getString(R.string.base_url)
                    spoofDetectionHelper.analysFaceShaddow(baseUrl, it) { score, threshold ->
                        Log.d(this.javaClass.name, "Score: $score, Threshold: $threshold")
                        result.threshold = threshold
                        if (score > result.score) {
                            result.score = score
                        }
                        if (score > threshold) {
                            result.status = Status.SUCCESS
                        }
                    }
                }
                return resultsConsumer(listOf(result))
            }
        }
        return listOf(ShadowAnalyzerAlgorithim())
    }

}