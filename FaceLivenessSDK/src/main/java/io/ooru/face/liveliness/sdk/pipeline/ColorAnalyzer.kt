package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.util.Log
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType

class ColorAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((errorCode: Int, error: String) -> Unit)?
) : PipelineStage<FaceDetectorResult>(
    FaceDetectionType.KEYPOINTS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback,
    requiresDetectedImage =true,
    errorOnRetryLimit = false
) {
    companion object {
        private const val WEIGHTAGE = 0.15
    }

    override fun initAlgorithms(): List<FaceLivenessAlgorithm<in FaceDetectorResult>> {
        class ColorAnalyzerAlgorithim:FaceLivenessAlgorithm<FaceDetectorResult>(this.javaClass.simpleName,
            WEIGHTAGE
        ) {
            override fun process(taskResult: FaceDetectorResult, imageBytes: ByteArray?, canvas: Canvas?,  context : Context?): List<FaceLivenessResult> {
                val result = FaceLivenessResult(this)
                Log.d(this.name, "Processing detected face")

                return listOf(result)
            }
        }
        return listOf(ColorAnalyzerAlgorithim())
    }

}