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
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage<FaceDetectorResult>(
    FaceDetectionType.KEYPOINTS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    THRESHOLD,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback
) {
    companion object {
        private const val THRESHOLD = 0.5
        private const val WEIGHTAGE = 0.2
    }

    override fun onFaceDetectedInBounds(taskResult: FaceDetectorResult, imageBytes: ByteArray?, canvas: Canvas?,  context : Context?) {
        Log.d(this.javaClass.name, "Processing detected face")
        //Set the score based on the detection result
        score =
            taskResult.detections()
                ?.firstOrNull()?.categories()?.get(0)?.score()?.toDouble().also { score ->
                if (score == null) {
                    status = Status.ERROR
                    errorMessage = "Face detection score not found"
                    return
                }
            } ?: 0.0
        Log.d("FaceDetection", "Face detection score: $score" )
        status = Status.SUCCESS
    }

}