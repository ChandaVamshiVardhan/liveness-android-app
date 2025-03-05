package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.util.Log
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.pipeline.alg.FaceLivenessAlgorithm
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveliness.sdk.pipeline.constants.Status
import java.util.concurrent.CountDownLatch


class FaceDetector(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((errorCode: Int, error: String) -> Unit)?
) : PipelineStage<FaceDetectorResult>(
    FaceDetectionType.KEYPOINTS_BASED,
    faceLandmarkerHelper,
    faceDetectorHelper,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback
) {
    override fun initApiCalls(): List<FaceLivenessAPICall<in FaceDetectorResult>> {
        class FaceDetectorAlgorithim:FaceLivenessAPICall<FaceDetectorResult>() {
            override fun process(taskResult: FaceDetectorResult?, imageBytes: ByteArray?, canvas: Canvas?, boundingBoxRect: RectF?, context : Context?, previousStages: List<PipelineStage<TaskResult>>, resultsConsumer: (List<FaceLivenessResult>) -> Unit): Pair<Status, CountDownLatch?> {
                val name = FaceLivenessAlgorithm.FaceDetection.name
                val result = FaceLivenessResult(name, FaceLivenessAlgorithm.FaceDetection.weightage)
                Log.d(name, "Processing detected face")
                //Set the score based on the detection result
                result.score =
                    taskResult?.detections()
                        ?.firstOrNull()?.categories()?.get(0)?.score()?.toDouble().also { score ->
                            if (score == null) {
                                result.status = Status.ERROR
                                result.errorMessage = "Face detection score not found"
                            } else {
                                result.status = Status.SUCCESS
                            }
                        } ?: 0.0
                Log.d("FaceDetection", "Face detection score: $result.score" )
                resultsConsumer(listOf(result))
                return Pair<Status, CountDownLatch?>(result.status, null)
            }
        }
        return listOf(FaceDetectorAlgorithim())
    }

}