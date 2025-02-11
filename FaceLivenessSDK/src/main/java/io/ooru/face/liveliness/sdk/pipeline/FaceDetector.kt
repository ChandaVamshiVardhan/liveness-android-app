package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.util.Log
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveliness.sdk.pipeline.constants.Status


class FaceDetector(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((errorCode: Int, error: String) -> Unit)?
) : PipelineStage<FaceDetectorResult>(
    FaceDetectionType.KEYPOINTS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback
) {
    companion object {
        private const val WEIGHTAGE = 0.2
    }

    override fun initAlgorithms(): List<FaceLivenessAlgorithm<in FaceDetectorResult>> {
        class FaceDetectorAlgorithim:FaceLivenessAlgorithm<FaceDetectorResult>(this.javaClass.simpleName, WEIGHTAGE) {
            override fun process(taskResult: FaceDetectorResult, imageBytes: ByteArray?, canvas: Canvas?,  context : Context?): List<FaceLivenessResult> {
                val result = FaceLivenessResult(this@FaceDetectorAlgorithim)
                Log.d(this.name, "Processing detected face")
                //Set the score based on the detection result
                result.score =
                    taskResult.detections()
                        ?.firstOrNull()?.categories()?.get(0)?.score()?.toDouble().also { score ->
                            if (score == null) {
                                status = Status.ERROR
                                errorMessage = "Face detection score not found"
                                return listOf()
                            }
                        } ?: 0.0
                Log.d("FaceDetection", "Face detection score: $result.score" )
                status = Status.SUCCESS

                return listOf(result)
            }
        }
        return listOf(FaceDetectorAlgorithim())
    }

}