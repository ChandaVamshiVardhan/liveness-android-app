package io.ooru.face.liveliness.sdk.pipeline


import android.content.Context
import android.graphics.Canvas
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
                                   var faceNotDetectedCallback: (() -> Unit)? = null,
                                   var multipleFaceDetectedCallback: (() -> Unit)? = null,
                                   var onErrorCallback: ((error: String, errorCode: Int) -> Unit)? = null,
                                   var requiresDetectedImage:Boolean = false

) {

    var score: Double = 0.0
    var threshold : Double = 0.5
    var status: Status = Status.NOT_STARTED
    var errorMessage: String? = null
    var faceResult: FaceResult = FaceResult.UNKNOWN
    val spoofDetectionHelper: SpoofDetectionHelper = SpoofDetectionHelper()

    open fun execute(imageProxy: ImageProxy, cameraFacing: Int, previousStages: List<PipelineStage<TaskResult>>): Status {
        Log.d("PipelineStage", "Executing stage ${previousStages.size} - $this")
        if(status == Status.SUCCESS || status == Status.ERROR) {
            Log.d("PipelineStage", "Stage already completed with status $status and result $faceResult")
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

    fun calculateResult() {
        if(score > threshold) {
            faceResult = FaceResult.GENUINE
        } else {
            faceResult = FaceResult.FAKE
        }
    }

    abstract fun onFaceDetectedInBounds(taskResult: T, imageBytes: ByteArray?, canvas: Canvas? = null,  context : Context?=null)
    open fun clearPaints() {
        //clear paints for this stage
    }
}