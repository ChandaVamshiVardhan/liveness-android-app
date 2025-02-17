package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.util.Log
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import io.ooru.face.liveliness.sdk.R
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveliness.sdk.pipeline.constants.Status

class GlintAnalyzer(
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
        private const val WEIGHTAGE = 0.3
        private const val RETRY_COUNT = 5
    }

    override fun initAlgorithms(): List<FaceLivenessAlgorithm<in FaceDetectorResult>> {
        class GlintAnalyzerAlgorithim:FaceLivenessAlgorithm<FaceDetectorResult>(this.javaClass.simpleName,
            WEIGHTAGE
        ) {
            override fun process(taskResult: FaceDetectorResult, imageBytes: ByteArray?, canvas: Canvas?, boundingBoxRect: RectF?, context : Context?, resultsConsumer: (List<FaceLivenessResult>) -> Unit) {
                Log.d(this.name, "Processing detected face")

                imageBytes?.let {
                    val baseUrl = context?.getString(R.string.base_url)
                    spoofDetectionHelper.analyseGlintsAndReflections(baseUrl, it) { apiResults ->
                        val results = apiResults.map {
                            val result = FaceLivenessResult(it.name, weightage)
                            Log.d(this.javaClass.name, "Score: ${it.score}, Threshold: ${it.threshold}")
                            result.threshold = it.threshold
                            if (it.score > result.score) {
                                result.score = it.score
                            }
                            if (it.score > it.threshold) {
                                result.status = Status.SUCCESS
                            }
                            result
                        }
                        resultsConsumer(results)
                    }
                }
            }
        }
        return listOf(GlintAnalyzerAlgorithim())
    }

}
