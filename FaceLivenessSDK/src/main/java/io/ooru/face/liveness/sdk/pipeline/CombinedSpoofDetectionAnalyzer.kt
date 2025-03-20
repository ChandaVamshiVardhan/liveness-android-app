package io.ooru.face.liveness.sdk.pipeline

import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import io.ooru.face.liveness.sdk.helper.FaceDetectorHelper
import io.ooru.face.liveness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveness.sdk.pipeline.alg.Color
import io.ooru.face.liveness.sdk.pipeline.alg.CombinedSpoofDetectorApiCall
import io.ooru.face.liveness.sdk.pipeline.constants.FaceDetectionType

class CombinedSpoofDetectionAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((errorCode: Int, error: String) -> Unit)?,
    private val colorBased: Boolean = false,
    private val showColorInsideOval: Boolean = false,
    private val getDebugImages: Boolean = false,
    private val apiCallsRetryCount:Int = RETRY_COUNT,
    private val skipFramesDurationBeforeProcessingMilliSeconds: Int = SKIP_COUNT_OF_FRAMES_BEFORE_PROCESSING,
    private val concurrentAPICalls: Boolean = false
) : PipelineStage<FaceLandmarkerResult>(
    FaceDetectionType.LANDMARKS_BASED,
    faceLandmarkerHelper,
    faceDetectorHelper,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback,
    requiresDetectedImage =true,
    errorOnRetryLimit = false
) {
    companion object {
        private const val RETRY_COUNT = 5
        const val SKIP_COUNT_OF_FRAMES_BEFORE_PROCESSING = 1
    }

    override fun initApiCalls(): List<FaceLivenessAPICall<in FaceLandmarkerResult>> {
        if(colorBased) {
            return Color.values().map { color ->
                CombinedSpoofDetectorApiCall(
                    color = color,
                    spoofDetectionHelper = spoofDetectionHelper,
                    retryCount = apiCallsRetryCount,
                    skipFramesDurationBeforeProcessingMilliSeconds = skipFramesDurationBeforeProcessingMilliSeconds,
                    showColorInsideOval = showColorInsideOval,
                    getDebugImages = getDebugImages,
                    concurrentAPICalls = concurrentAPICalls
                )
            }
        } else {
            return listOf(
                CombinedSpoofDetectorApiCall(
                    color = null,
                    spoofDetectionHelper = spoofDetectionHelper,
                    retryCount = apiCallsRetryCount,
                    skipFramesDurationBeforeProcessingMilliSeconds = skipFramesDurationBeforeProcessingMilliSeconds,
                    getDebugImages = getDebugImages,
                    concurrentAPICalls = concurrentAPICalls
                )
            )
        }
    }

}
