package io.ooru.face.liveliness.sdk.pipeline

import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageProxy
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper

class FaceLivenessPipeline(
    private val stages: List<PipelineStage>,
) {
    private var isEnded : Boolean = false
    private var currentStageIndex: Int = 0

    fun isEnded(): Boolean {
        return isEnded
    }

    fun feed(image: ImageProxy, cameraFacing: Int): Boolean {
        if(isEnded) return false

        val stage = stages[currentStageIndex]

        val status = stage.execute(image, cameraFacing,
            previousStages = if (currentStageIndex == 0) listOf() else stages.subList(0, currentStageIndex - 1)
        )

        if(stage.status == STATUS.SUCCESS || stage.status == STATUS.ERROR) {
            currentStageIndex++
            if(currentStageIndex >= stages.size) {
                isEnded = true
                return false
            }
        }

        return status != STATUS.ERROR
    }

    fun calculateFinalScore(): Double {
        if(!isEnded) {
            throw Exception("Pipeline not ended")
        }
        var score = 0.0
        stages.forEach {
            if(it.status == STATUS.ERROR) {
                throw Exception(it.errorMessage)
            }
            if(it.status == STATUS.SUCCESS) {
                score += it.weightage * it.score
            }
        }
        return score
    }

    fun setEnded() {
        isEnded = true
    }
}

abstract class PipelineStage(val detectionType: FACE_DETECTION_TYPE,
                             val weightage: Double,
                             private val faceLandmarkerHelper: FaceLandmarkerHelper,
                             private val faceDetectorHelper: FaceDetectorHelper,
                             val threshold : Double = 0.5) {
    var score: Double = 0.0
    var status: STATUS = STATUS.NOT_STARTED
    var errorMessage: String? = null

    open fun execute(imageProxy: ImageProxy, cameraFacing: Int, previousStages: List<PipelineStage>): STATUS {
        Log.d("PipelineStage", "Executing stage $this")
        if(status == STATUS.SUCCESS || status == STATUS.ERROR) {
            Log.d("PipelineStage", "Stage already completed")
            return status
        }
        try {
            if (previousStages.isNotEmpty()) {
                val previousStage = previousStages.last()
                if (previousStage.status != STATUS.SUCCESS) {
                    status = STATUS.ERROR
                    errorMessage = "Previous stage failed"
                    Log.d("PipelineStage", "Previous stage failed")
                    return status
                }
            }

            status = STATUS.IN_PROGRESS
            if (detectionType == FACE_DETECTION_TYPE.LANDMARKS_BASED) {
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
            status = STATUS.ERROR
            errorMessage = e.message
            return status
        }

        return status
    }
}

class GlintAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper
) : PipelineStage(
    FACE_DETECTION_TYPE.KEYPOINTS_BASED,
    0.3,
    faceLandmarkerHelper,
    faceDetectorHelper
) {

}

class ColorAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper
) : PipelineStage(
    FACE_DETECTION_TYPE.KEYPOINTS_BASED,
    0.15,
    faceLandmarkerHelper,
    faceDetectorHelper
) {

}

class ShadowAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper
) : PipelineStage(
    FACE_DETECTION_TYPE.KEYPOINTS_BASED,
    0.15,
    faceLandmarkerHelper,
    faceDetectorHelper
) {

}

class LBPAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper
) : PipelineStage(
    FACE_DETECTION_TYPE.KEYPOINTS_BASED,
    0.2,
    faceLandmarkerHelper,
    faceDetectorHelper
) {

}

class SmileAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper
) : PipelineStage(
    FACE_DETECTION_TYPE.KEYPOINTS_BASED,
    0.2,
    faceLandmarkerHelper,
    faceDetectorHelper
) {

}

class FaceDetector(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper
) : PipelineStage(
    FACE_DETECTION_TYPE.KEYPOINTS_BASED,
    0.2,
    faceLandmarkerHelper,
    faceDetectorHelper
) {

}

sealed class FACE_DETECTION_TYPE {
    object KEYPOINTS_BASED : FACE_DETECTION_TYPE()
    object LANDMARKS_BASED : FACE_DETECTION_TYPE()
}

sealed class STATUS {
    object NOT_STARTED : STATUS()
    object IN_PROGRESS : STATUS()
    object SUCCESS : STATUS()
    object ERROR : STATUS()
}
