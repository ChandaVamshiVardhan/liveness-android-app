package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageProxy
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.components.containers.Category
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper

class FaceLivenessPipeline(
    private val stages: List<PipelineStage<in TaskResult>>,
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
        val previousStages = if (currentStageIndex == 0) listOf() else stages.subList(0, currentStageIndex - 1)

        if (previousStages.isNotEmpty()) {
            val previousStage = previousStages.last()
            if (previousStage.status != Status.SUCCESS) {
                stage.status = Status.ERROR
                stage.errorMessage = "Previous stage failed"
                return false
            }
        }

        if(stage.status != Status.SUCCESS && stage.status != Status.ERROR) {
            val status = stage.execute(
                image, cameraFacing,
                previousStages = previousStages
            )
            Log.d("FaceLivenessPipeline", "Stage $stage completed with status $status")
            return status != Status.ERROR
        }

        if(stage.status == Status.SUCCESS || stage.status == Status.ERROR) {
            currentStageIndex++
            if(currentStageIndex >= stages.size) {
                isEnded = true
                Log.d("FaceLivenessPipeline", "Pipeline ended")
                return false
            }
        }

        return true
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
        if(isEnded) return
        stages[currentStageIndex].faceNotDetectedCallback?.let {
            stages[currentStageIndex].status = Status.ERROR
            stages[currentStageIndex].errorMessage = "Face not detected"
            stages[currentStageIndex].faceNotDetectedCallback?.invoke()
        }
    }

    fun onMultipleFacesDetected() {
        if(isEnded) return
        stages[currentStageIndex].multipleFaceDetectedCallback?.let {
            stages[currentStageIndex].status = Status.ERROR
            stages[currentStageIndex].errorMessage = "Multiple face detected"
            stages[currentStageIndex].multipleFaceDetectedCallback?.invoke()
        }
    }

    fun onError(error: String, errorCode: Int) {
        if(isEnded) return
        stages[currentStageIndex].onErrorCallback?. let {
            stages[currentStageIndex].status = Status.ERROR
            stages[currentStageIndex].errorMessage = error
            stages[currentStageIndex].onErrorCallback?.invoke(error, errorCode)
        }
    }

    fun onFaceDetectedInBounds(taskResult: TaskResult, imageBytes: ByteArray?,canvas: Canvas? = null, context: Context? = null) {
        if(isEnded) return
        if(stages[currentStageIndex].detectionType == FaceDetectionType.LANDMARKS_BASED) {
            if(taskResult is FaceLandmarkerResult) {
                stages[currentStageIndex].onFaceDetectedInBounds(taskResult as FaceLandmarkerResult, imageBytes, canvas, context)
            }
        } else {
            if(taskResult is FaceDetectorResult) {
                stages[currentStageIndex].onFaceDetectedInBounds(taskResult as FaceDetectorResult, imageBytes, canvas, context)
            }
        }

        if(stages[currentStageIndex].status == Status.SUCCESS) {
            currentStageIndex++
            if(currentStageIndex >= stages.size) {
                isEnded = true
                Log.d("FaceLivenessPipeline", "Pipeline ended")
            }
        }
    }

    fun requiresDetectedImage():Boolean {
        if(isEnded) return false
        return stages[currentStageIndex].requiresDetectedImage
    }

    fun resetPaints() {
        //clear paints for all previous stages
        stages.forEach {
            it.clearPaints()
        }
    }
}

abstract class PipelineStage<in T>(val detectionType: FaceDetectionType,
                             val weightage: Double,
                             private val faceLandmarkerHelper: FaceLandmarkerHelper,
                             private val faceDetectorHelper: FaceDetectorHelper,
                             val threshold : Double = 0.5,
                             var faceNotDetectedCallback: (() -> Unit)? = null,
                             var multipleFaceDetectedCallback: (() -> Unit)? = null,
                             var onErrorCallback: ((error: String, errorCode: Int) -> Unit)? = null,
                             var requiresDetectedImage:Boolean = false

) {

    var score: Double = 0.0
    var status: Status = Status.NOT_STARTED
    var errorMessage: String? = null
    var faceResult: FaceResult = FaceResult.UNKNOWN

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
        return "PipelineStage(detectionType=$detectionType, weightage=$weightage, threshold=$threshold, score=$score, status=$status, errorMessage=$errorMessage, faceResult=$faceResult)"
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

class SmileAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage<FaceLandmarkerResult>(
    FaceDetectionType.LANDMARKS_BASED,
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
    private val smilePleaseText = Paint()

    init {
        initPaints()
    }

    private fun initPaints() {
        //initialize paints for this stage
        // Create a paint object to draw "Smile Please" test on the canvas in Blue colored text
        smilePleaseText.apply {
            color = Color.BLUE
            textSize = 100.0f
            textAlign = Paint.Align.CENTER
            textScaleX = 1.0f
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(5.0f, 5.0f, 5.0f, Color.BLACK)
        }
    }

    override fun clearPaints() {
        super.clearPaints()
        //clear paints for this stage
        smilePleaseText.reset()
    }


    override fun onFaceDetectedInBounds(taskResult: FaceLandmarkerResult, imageBytes: ByteArray?, canvas: Canvas?,  context : Context?) {
        Log.d(this.javaClass.name, "Processing detected face")
        //Set the score based on
        score = getSmileScore(taskResult)?.toDouble().also { score ->
            if (score == null) {
                status = Status.ERROR
                errorMessage = "Smile score not found"
                return
            }
        } ?: 0.0
        Log.d("SmileDetection", "Smile score: $score" )
        if(score > THRESHOLD) {
            status = Status.SUCCESS
            //Show a toast saying "Smile Detected"
            Toast.makeText(context, "Smile Detected", Toast.LENGTH_SHORT).show()
            //Clear the "Smile Please" text on the canvas if smile score is above threshold
            clearPaints();
        } else {
            status = Status.IN_PROGRESS
            //Show "Smile Please" text on the canvas if smile score is below threshold
            canvas?.drawText("Smile Please", canvas.width / 2.0f, canvas.height / 2.0f, smilePleaseText)
        }

    }

    private fun getSmileScore(faceLandmarkerResult: FaceLandmarkerResult? = null): Float? {
        if (faceLandmarkerResult != null && faceLandmarkerResult.faceBlendshapes().isPresent) {
            val faceBlendshapes = faceLandmarkerResult.faceBlendshapes().get()
            return calculateSmileProbability(faceBlendshapes[0])
        }
        return null
    }

    private fun calculateSmileProbability(faceBlendshapes: List<Category>): Float {
        val mouthSmileLeft = faceBlendshapes[44].score()
        val mouthSmileRight = faceBlendshapes[45].score()
        return (mouthSmileLeft + mouthSmileRight) / 2.0f
    }

}


class LBPAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage<FaceDetectorResult>(
    FaceDetectionType.KEYPOINTS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    THRESHOLD,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback,
    requiresDetectedImage =true
) {
    companion object {
        private const val THRESHOLD = 0.5
        private const val WEIGHTAGE = 0.2
    }

    override fun onFaceDetectedInBounds(taskResult: FaceDetectorResult, imageBytes: ByteArray?, canvas: Canvas?,  context : Context?) {
        Log.d(this.javaClass.name, "Processing detected face")
    }

}

class ShadowAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage<FaceDetectorResult>(
    FaceDetectionType.KEYPOINTS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    THRESHOLD,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback,
    requiresDetectedImage =true
) {
    companion object {
        private const val THRESHOLD = 0.5
        private const val WEIGHTAGE = 0.15
    }

    override fun onFaceDetectedInBounds(taskResult: FaceDetectorResult, imageBytes: ByteArray?, canvas: Canvas?,  context : Context?) {
        Log.d(this.javaClass.name, "Processing detected face")
    }

}

class ColorAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage<FaceDetectorResult>(
    FaceDetectionType.KEYPOINTS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    THRESHOLD,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback,
    requiresDetectedImage =true
) {
    companion object {
        private const val THRESHOLD = 0.5
        private const val WEIGHTAGE = 0.15
    }

    override fun onFaceDetectedInBounds(taskResult: FaceDetectorResult, imageBytes: ByteArray?, canvas: Canvas?,  context : Context?) {
        Log.d(this.javaClass.name, "Processing detected face")
    }

}

class GlintAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((error: String, errorCode: Int) -> Unit)?
) : PipelineStage<FaceDetectorResult>(
    FaceDetectionType.KEYPOINTS_BASED,
    WEIGHTAGE,
    faceLandmarkerHelper,
    faceDetectorHelper,
    THRESHOLD,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback,
    requiresDetectedImage =true
) {
    companion object {
        private const val THRESHOLD = 0.5
        private const val WEIGHTAGE = 0.3
    }

    override fun onFaceDetectedInBounds(taskResult: FaceDetectorResult, imageBytes: ByteArray?, canvas: Canvas?,  context : Context?) {
        Log.d(this.javaClass.name, "Processing detected face")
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
