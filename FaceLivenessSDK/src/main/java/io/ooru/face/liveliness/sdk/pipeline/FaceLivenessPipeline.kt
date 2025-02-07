package io.ooru.face.liveliness.sdk.pipeline

import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageProxy
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper

class FaceLivenessPipeline(
    private val stages: List<PipelineStage>,
) {
    companion object {
        private const val THRESHOLD = 0.7
    }
    private var isEnded : Boolean = false
    private var currentStageIndex: Int = 0

    fun isEnded(): Boolean {
        return isEnded
    }

    fun feed(image: ImageProxy, cameraFacing: Int): Boolean {
        Log.d("FaceLivenessPipeline", "Feeding image to pipeline")
        if(isEnded) return false

        val stage = stages[currentStageIndex]

        val status = stage.execute(image, cameraFacing,
            previousStages = if (currentStageIndex == 0) listOf() else stages.subList(0, currentStageIndex - 1)
        )

        if(stage.status == Status.SUCCESS || stage.status == Status.ERROR) {
            currentStageIndex++
            if(currentStageIndex >= stages.size) {
                isEnded = true
                Log.d("FaceLivenessPipeline", "Pipeline ended")
                return false
            }
        }

        Log.d("FaceLivenessPipeline", "Stage $stage completed with status $status")
        return status != Status.ERROR
    }

    fun calculateFaceLivenessResult(): FaceResult {
        Log.d("FaceLivenessPipeline", "Calculating final score")
        if(!isEnded) {
            Log.d("FaceLivenessPipeline", "Pipeline not ended")
            throw Exception("Pipeline not ended")
        }
        var score = 0.0
        stages.forEach {
            if(it.status == Status.ERROR) {
                Log.d("FaceLivenessPipeline", "Error in stage $it")
                throw Exception(it.errorMessage)
            }
            if(it.status == Status.SUCCESS) {
                score += it.weightage * it.score
            }
            it.calculateResult()
        }
        // If any stage result is unknown, return Unknown
        if(stages.any { stage -> stage.faceResult == FaceResult.UNKNOWN }) {
            Log.d("FaceLivenessPipeline", "Unknown result in stages")
            return FaceResult.UNKNOWN
        }

        // Check if more than half stages detected fake face
        if(stages.filter { stage -> stage.faceResult == FaceResult.FAKE }.count() > Math.round(stages.size / 2f)) {
            Log.d("FaceLivenessPipeline", "More than half stages detected fake face")
            return  FaceResult.FAKE
        }

        Log.d("FaceLivenessPipeline", "Final score: $score")
        var reslut = if(score > THRESHOLD) FaceResult.GENUINE else FaceResult.FAKE
        Log.d("FaceLivenessPipeline", "Final result: $reslut")
        return reslut
    }

    fun setEnded() {
        isEnded = true
    }

    fun onFaceNotDetected() {
        stages[currentStageIndex].faceNotDetectedCallback?.let {
            stages[currentStageIndex].status = Status.ERROR
            stages[currentStageIndex].errorMessage = "Face not detected"
            stages[currentStageIndex].faceNotDetectedCallback?.invoke()
        }
    }

    fun onMultipleFacesDetected() {
        stages[currentStageIndex].multipleFaceDetectedCallback?.let {
            stages[currentStageIndex].status = Status.ERROR
            stages[currentStageIndex].errorMessage = "Multiple face detected"
            stages[currentStageIndex].multipleFaceDetectedCallback?.invoke()
        }
    }

    fun onError(error: String, errorCode: Int) {
        stages[currentStageIndex].onErrorCallback?. let {
            stages[currentStageIndex].status = Status.ERROR
            stages[currentStageIndex].errorMessage = error
            stages[currentStageIndex].onErrorCallback?.invoke(error, errorCode)
        }
    }
}

abstract class PipelineStage(val detectionType: FaceDetectionType,
                             val weightage: Double,
                             private val faceLandmarkerHelper: FaceLandmarkerHelper,
                             private val faceDetectorHelper: FaceDetectorHelper,
                             val threshold : Double = 0.5,
                             var faceNotDetectedCallback: (() -> Unit)? = null,
                             var multipleFaceDetectedCallback: (() -> Unit)? = null,
                             var onErrorCallback: ((error: String, errorCode: Int) -> Unit)? = null
) {

    var score: Double = 0.0
    var status: Status = Status.NOT_STARTED
    var errorMessage: String? = null
    var faceResult: FaceResult = FaceResult.UNKNOWN

    open fun execute(imageProxy: ImageProxy, cameraFacing: Int, previousStages: List<PipelineStage>): Status {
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
        return "PipelineStage(detectionType=$detectionType, weightage=$weightage, threshold=$threshold, score=$score, status=$status, errorMessage=$errorMessage, faceResult=$faceResult)"
    }

    fun calculateResult() {
        if(score > threshold) {
            faceResult = FaceResult.GENUINE
        } else {
            faceResult = FaceResult.FAKE
        }
    }
}


class GlintAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage(
    FaceDetectionType.KEYPOINTS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    THRESHOLD,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback
) {
    companion object {
        private const val THRESHOLD = 0.5
        private const val WEIGHTAGE = 0.3
    }

}

class ColorAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage(
    FaceDetectionType.KEYPOINTS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    THRESHOLD,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback
) {
    companion object {
        private const val THRESHOLD = 0.5
        private const val WEIGHTAGE = 0.15
    }

}

class ShadowAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage(
    FaceDetectionType.KEYPOINTS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    THRESHOLD,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback
) {
    companion object {
        private const val THRESHOLD = 0.5
        private const val WEIGHTAGE = 0.15
    }

}

class LBPAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage(
    FaceDetectionType.KEYPOINTS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    THRESHOLD,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback
) {
    companion object {
        private const val THRESHOLD = 0.5
        private const val WEIGHTAGE = 0.2
    }

}

class SmileAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage(
    FaceDetectionType.KEYPOINTS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    THRESHOLD,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback
) {
    companion object {
        private const val THRESHOLD = 0.5
        private const val WEIGHTAGE = 0.2
    }

}

class FaceDetector(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage(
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

}

sealed class FaceDetectionType {
    object KEYPOINTS_BASED : FaceDetectionType()
    object LANDMARKS_BASED : FaceDetectionType()
}

sealed class Status {
    object NOT_STARTED : Status()
    object IN_PROGRESS : Status()
    object SUCCESS : Status()
    object ERROR : Status()
}

sealed class FaceResult {
    object GENUINE : FaceResult()
    object FAKE : FaceResult()
    object UNKNOWN : FaceResult()
}
