package io.ooru.face.liveliness.sdk.pipeline

import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.pipeline.alg.Color
import io.ooru.face.liveliness.sdk.pipeline.alg.CombinedSpoofDetectorApiCall
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType

class CombinedSpoofDetectionAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((errorCode: Int, error: String) -> Unit)?,
    private val colorBased: Boolean = false,
    private val showColorInsideOval: Boolean = false,
    private val getDebugImages: Boolean = false
) : PipelineStage<FaceDetectorResult>(
    FaceDetectionType.KEYPOINTS_BASED,
    faceLandmarkerHelper,
    faceDetectorHelper,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback,
    requiresDetectedImage =true,
    errorOnRetryLimit = false,
) {
    companion object {
        private const val RETRY_COUNT = 5
        private const val SKIP_COUNT_OF_FRAMES_BEFORE_PROCESSING = 1
    }

    override fun initApiCalls(): List<FaceLivenessAPICall<in FaceDetectorResult>> {
        if(colorBased) {
            return Color.values().map { color ->
                CombinedSpoofDetectorApiCall(
                    color = color,
                    spoofDetectionHelper = spoofDetectionHelper,
                    retryCount = RETRY_COUNT + SKIP_COUNT_OF_FRAMES_BEFORE_PROCESSING,
                    skipFramesCountBeforeProcessing = SKIP_COUNT_OF_FRAMES_BEFORE_PROCESSING,
                    showColorInsideOval = showColorInsideOval,
                    getDebugImages = getDebugImages
                )
            }
        } else {
            return listOf(
                CombinedSpoofDetectorApiCall(
                    color = null,
                    spoofDetectionHelper = spoofDetectionHelper,
                    skipFramesCountBeforeProcessing = 0,
                    getDebugImages = getDebugImages
                )
            )
        }
    }

}
