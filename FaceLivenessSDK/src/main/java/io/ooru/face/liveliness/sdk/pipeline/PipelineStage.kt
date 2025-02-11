package io.ooru.face.liveliness.sdk.pipeline


import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageProxy
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.core.TaskResult
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.helper.SpoofDetectionHelper
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceResult
import io.ooru.face.liveliness.sdk.pipeline.constants.Status

abstract class PipelineStage<in T>(val detectionType: FaceDetectionType,
                                   val weightage: Double,
                                   private val faceLandmarkerHelper: FaceLandmarkerHelper,
                                   private val faceDetectorHelper: FaceDetectorHelper,
                                   val faceNotDetectedCallback: (() -> Unit)? = null,
                                   val multipleFaceDetectedCallback: (() -> Unit)? = null,
                                   val onErrorCallback: ((errorCode: Int, error: String) -> Unit)? = null,
                                   val requiresDetectedImage:Boolean = false,
                                   val retryCount : Int = 50,
                                   val errorOnRetryLimit: Boolean = true

) {

    private val algorithms: MutableList<FaceLivenessAlgorithm<in T>> = mutableListOf()
    private val stageResultPaint = Paint()

    val results:List<FaceLivenessResult> = mutableListOf()
    val spoofDetectionHelper: SpoofDetectionHelper = SpoofDetectionHelper()

    var status: Status = Status.NOT_STARTED
    var errorMessage: String? = null


    init {
        stageResultPaint.apply {
            color = Color.RED
            textSize = 50f
            textAlign = Paint.Align.LEFT
        }

        algorithms. addAll(initAlgorithms())
    }

    abstract fun initAlgorithms(): List<FaceLivenessAlgorithm<in T>>

    open fun execute(imageProxy: ImageProxy, cameraFacing: Int, previousStages: List<PipelineStage<TaskResult>>): Status {
        Log.d("PipelineStage", "Executing stage ${previousStages.size} - $this")
        if(status == Status.SUCCESS || status == Status.ERROR) {
            Log.d("PipelineStage", "Stage already completed with status $status")
            return status
        }
        try {
            if (previousStages.isNotEmpty()) {
                val previousStage = previousStages.last()
                if (previousStage.status != Status.SUCCESS) {
                    status = Status.ERROR
                    errorMessage = "Previous stage failed"
                    Log.d("PipelineStage", "Previous stage failed")
                    return status
                }
            }

            status = Status.IN_PROGRESS
            if (detectionType == FaceDetectionType.LANDMARKS_BASED) {
                Log.d("PipelineStage", "Detecting landmarks")
                faceLandmarkerHelper.detectLiveStream(
                    imageProxy = imageProxy,
                    isFrontCamera = cameraFacing == CameraSelector.LENS_FACING_FRONT
                )
            } else {
                Log.d("PipelineStage", "Detecting keypoints")
                faceDetectorHelper.detectLivestreamFrame(
                    imageProxy = imageProxy,
                    isFrontCamera = cameraFacing == CameraSelector.LENS_FACING_FRONT
                )
            }


        } catch (e: Exception) {
            status = Status.ERROR
            errorMessage = e.message
            return status
        }

        return status
    }

    override fun toString(): String {
        return "${this.javaClass.simpleName}(detectionType=$detectionType, weightage=$weightage, threshold=$threshold, score=$score, status=$status, errorMessage=$errorMessage, faceResult=$faceResult)"
    }

    fun onFaceDetectedInBounds(taskResult: T, imageBytes: ByteArray?, canvas: Canvas? = null,  context : Context?=null) {
        handleFaceDetectedInBounds(taskResult, imageBytes, canvas, context)
        if(status == Status.IN_PROGRESS) {
            currentRetryIndex++
            if(currentRetryIndex >= retryCount ) {
                if(errorOnRetryLimit) {
                    status = Status.ERROR
                    errorMessage = "Waiting time limit reached"
                } else {
                    status = Status.SUCCESS
                }
            }
        }
    }

    fun showDebuggingAnnotations(canvas: Canvas, lastY : Float = 0F): Float {
        var currentY = lastY

        canvas.let {
            // Draw stage name
            currentY = currentY + 50f
            it.drawText(this.javaClass.simpleName, 10f, lastY + 50f, stageResultPaint)

            if(status == Status.SUCCESS) {
                // Draw score and result
                val result = if (score > threshold) "Real" else "Fake"

                currentY = currentY + 50f
                it.drawText("Score: $score", 20f, currentY, stageResultPaint)
                currentY = currentY + 50f
                it.drawText("Result: $result", 20f, currentY, stageResultPaint)
            } else if (status == Status.ERROR) {
                // Draw error message
                currentY = currentY + 50f
                it.drawText("Error: $errorMessage", 20f, currentY, stageResultPaint)
            } else {
                // Draw status
                currentY = currentY + 50f
                it.drawText("Status: $status", 20f, currentY, stageResultPaint)
                currentY = currentY + 50f
                it.drawText("Score: $score", 20f, currentY, stageResultPaint)

            }
        }
        return currentY
    }
    open fun clearPaints() {
        //clear paints for this stage
        stageResultPaint.reset()
    }

    fun score(): Double {
        // Check the results count is same as the number of algorithms
        if (results.size != algorithms.size) {
            throw IllegalStateException("Results count is not same as the number of algorithms")
        }
        // Calculate the score by multiplying the score of each algorithm with its weightage and summing them up
        return results.mapIndexed { index, result -> result.score * algorithms[index].weightage }
            .sum()
    }

}