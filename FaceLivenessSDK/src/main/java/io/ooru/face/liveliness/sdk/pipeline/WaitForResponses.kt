package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import android.view.View
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.pipeline.alg.FaceLivenessAlgorithm
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveliness.sdk.pipeline.constants.Status
import java.util.concurrent.CountDownLatch

class WaitForResponses(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((errorCode: Int, error: String) -> Unit)?
) : PipelineStage<FaceDetectorResult>(
    FaceDetectionType.NONE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback,
    errorOnRetryLimit = false,
) {
    override fun initApiCalls(): List<FaceLivenessAPICall<in FaceDetectorResult>> {
        class WaitForResponsesAlgorithm:FaceLivenessAPICall<FaceDetectorResult>(retryCount = -1) {
            private var waitingThread: Thread? = null
            private var allLatchesCompleted = false

            override fun process(taskResult: FaceDetectorResult?, imageBytes: ByteArray?, canvas: Canvas?, boundingBoxRect: RectF?, context : Context?, previousStages: List<PipelineStage<TaskResult>>, resultsConsumer: (List<FaceLivenessResult>) -> Unit): Pair<Status, CountDownLatch?> {
                val allLatches = previousStages.flatMap { it.latches }
                drawFinalisingState(canvas, "Relax and wait, finishing...")
                Log.d("WaitForResponses", "Waiting for all responses")

                if (allLatches.isNotEmpty() && !allLatchesCompleted) {
                    if (waitingThread == null) {
                        waitingThread = Thread {
                            allLatches.forEach { it.await() }
                            allLatchesCompleted = true
                        }
                        waitingThread?.start()
                    }
                    return Pair(Status.IN_PROGRESS, null)
                }

                return if (allLatchesCompleted) {
                    Pair(Status.SUCCESS, null)
                } else {
                    Pair(Status.IN_PROGRESS, null)
                }
            }
        }
        return listOf(WaitForResponsesAlgorithm())
    }

    fun drawFinalisingState(canvas: Canvas?, message: String) {
        //Show white color all over the screen and also show the text "Calculating Face Liveness Score" in the center of the screen
        val paint = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas?.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), paint)
        val textPaint = Paint().apply {
            color = Color.BLACK
            textSize = 60.0f
            textAlign = Paint.Align.CENTER
            textScaleX = 1.0f
        }
        canvas?.drawText(message, canvas.width / 2.0f, canvas.height / 2.0f, textPaint)

        // Invalidate the view to trigger a redraw
        (canvas as? View)?.invalidate()
    }
}