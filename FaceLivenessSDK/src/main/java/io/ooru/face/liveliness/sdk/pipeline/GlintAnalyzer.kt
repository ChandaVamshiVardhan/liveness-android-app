package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.util.Log
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType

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
    errorOnRetryLimit = false
) {
    companion object {
        private const val WEIGHTAGE = 0.3
    }

    override fun initAlgorithms(): List<FaceLivenessAlgorithm<in FaceDetectorResult>> {
        class GlintAnalyzerAlgorithim:FaceLivenessAlgorithm<FaceDetectorResult>(this.javaClass.simpleName,
            WEIGHTAGE
        ) {
            override fun process(taskResult: FaceDetectorResult, imageBytes: ByteArray?, canvas: Canvas?,  context : Context?, resultsConsumer: (List<FaceLivenessResult>) -> Unit) {
                val result = FaceLivenessResult(this.name)
                Log.d(this.name, "Processing detected face")

                return resultsConsumer(listOf(result))
            }
        }
        return listOf(GlintAnalyzerAlgorithim())
    }

}
