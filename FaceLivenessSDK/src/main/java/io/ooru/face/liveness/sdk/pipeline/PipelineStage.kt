package io.ooru.face.liveness.sdk.pipeline


import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageProxy
import io.ooru.face.liveness.sdk.helper.FaceDetectorHelper
import com.google.mediapipe.tasks.components.containers.Category
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import io.ooru.face.liveness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveness.sdk.helper.SpoofDetectionHelper
import io.ooru.face.liveness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveness.sdk.pipeline.constants.FaceResult
import io.ooru.face.liveness.sdk.pipeline.constants.Status
import java.util.concurrent.CountDownLatch

abstract class PipelineStage<in T>(val detectionType: FaceDetectionType,
                                   private val faceLandmarkerHelper: FaceLandmarkerHelper,
                                   private val faceDetectorHelper: FaceDetectorHelper,
                                   val faceNotDetectedCallback: (() -> Unit)? = null,
                                   val multipleFaceDetectedCallback: (() -> Unit)? = null,
                                   val onErrorCallback: ((errorCode: Int, error: String) -> Unit)? = null,
                                   val requiresDetectedImage:Boolean = false,
                                   val errorOnRetryLimit: Boolean = true

) {
    companion object {
        const val SMILE_THRESHOLD = 0.5
        const val BLINK_THRESHOLD = 0.5
        const val EYES_MOVE_UP_THRESHOLD = 0.1
        const val EYES_MOVE_DOWN_THRESHOLD = 0.2
        const val EYES_LOOK_IN_THRESHOLD = 0.1
        const val EYES_LOOK_OUT_THRESHOLD = 0.1

        fun calculateSmileProbability(faceBlendshapes: List<Category>): Float {
            val mouthSmileLeft = faceBlendshapes[44].score()
            val mouthSmileRight = faceBlendshapes[45].score()
            return (mouthSmileLeft + mouthSmileRight) / 2.0f
        }

        fun calculateBlinkProbability(faceBlendshapes: List<Category>): Float {
            val mouthSmileLeft = faceBlendshapes[9].score()
            val mouthSmileRight = faceBlendshapes[10].score()
            return (mouthSmileLeft + mouthSmileRight) / 2.0f
        }

        fun calculateEyesMoveUpProbability(faceBlendshapes: List<Category>): Float {
            val left = faceBlendshapes[17].score()
            val right = faceBlendshapes[18].score()
            return (left + right) / 2.0f
        }

        fun calculateEyesMoveDownProbability(faceBlendshapes: List<Category>): Float {
            val left = faceBlendshapes[11].score()
            val right = faceBlendshapes[12].score()
            return (left + right) / 2.0f
        }

        fun calculateEyesLookInProbability(faceBlendshapes: List<Category>): Float {
            val left = faceBlendshapes[13].score()
            val right = faceBlendshapes[14].score()
            return (left + right) / 2.0f
        }

        fun calculateEyesLookOutProbability(faceBlendshapes: List<Category>): Float {
            val left = faceBlendshapes[15].score()
            val right = faceBlendshapes[16].score()
            return (left + right) / 2.0f
        }
    }
    val latches: MutableList<CountDownLatch> = mutableListOf()
    var currentInprogressResults: List<FaceLivenessResult>? = null

    val spoofDetectionHelper: SpoofDetectionHelper = SpoofDetectionHelper()
    var results:MutableList<FaceLivenessResult> = mutableListOf()

    var status: Status = Status.NOT_STARTED
    var errorMessage: String? = null
    var currentAPICallIndex = 0
    var stageResultPaint = Paint()

    var smileCount = 0
    var blinkCount = 0
    var eyesMovedUpCount = 0
    var eyesMovedDownCount = 0
    var eyesLookInCount = 0
    var eyesLookOutCount = 0

    var eyesMovedUpMinScore:Float = 1.0F
    var eyesMovedDownMinScore:Float = 1.0F
    var eyesLookInMinScore:Float = 1.0F
    var eyesLookOutMinScore:Float = 1.0F

    var eyesMovedUpMaxScore:Float = 0.0F
    var eyesMovedDownMaxScore:Float = 0.0F
    var eyesLookInMaxScore:Float = 0.0F
    var eyesLookOutMaxScore:Float = 0.0F

    private val apiCalls by lazy { initApiCalls() }


    init {
        stageResultPaint.apply {
            color =  Color.rgb(200, 42, 42)
            textSize = 50f
            textAlign = Paint.Align.LEFT
        }

    }

    abstract fun initApiCalls(): List<FaceLivenessAPICall<in T>>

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
        return "${this.getStageName()}(status=$status, errorMessage=$errorMessage)"
    }

    open fun getStageName(): String {
        return this.javaClass.simpleName
    }

    fun onFaceDetectedInBounds(taskResult: T?, imageBytes: ByteArray?, canvas: Canvas? = null, boundingBoxRect: RectF?, context : Context?=null,previousStages: List<PipelineStage<TaskResult>>) {
        if (currentAPICallIndex < apiCalls.size) {
            val apiCall = apiCalls[currentAPICallIndex]
            if(taskResult is FaceLandmarkerResult) {
                fetchFaceLandmarksBlendShapes(taskResult)
            }
            val (status, latch) = apiCall.process(
                taskResult,
                imageBytes,
                canvas,
                boundingBoxRect,
                context,
                previousStages
            ) { results ->
                currentInprogressResults = null
                val successResults = results.filter { it.status == Status.SUCCESS }
                val inProgressResults = results.filter { it.status == Status.IN_PROGRESS }
                if (successResults.isNotEmpty()) {
                    successResults.forEach { successResult ->
                        if (apiCall.scoresMap.containsKey(successResult.algorithmName).not()) {
                            apiCall.scoresMap.put(successResult.algorithmName, mutableListOf())
                        }
                        apiCall.scoresMap.get(successResult.algorithmName)!!
                            .add(successResult.score)
                        successResult.score =
                            reduceToSingleScore(apiCall.scoresMap.get(successResult.algorithmName)!!)
                    }

                    this.results.addAll(results)

                } else if (inProgressResults.isNotEmpty()) {
                    inProgressResults.forEach { inProgressResult ->
                        if (apiCall.scoresMap.containsKey(inProgressResult.algorithmName)
                                .not()
                        ) {
                            apiCall.scoresMap.put(
                                inProgressResult.algorithmName,
                                mutableListOf()
                            )
                        }
                        apiCall.scoresMap.get(inProgressResult.algorithmName)!!
                            .add(inProgressResult.score)
                        inProgressResult.score =
                            reduceToSingleScore(apiCall.scoresMap.get(inProgressResult.algorithmName)!!)
                    }

                    currentInprogressResults = inProgressResults
                    if (apiCall.retryCount != -1) {
                        if (apiCall.currentRetryIndex >= apiCall.retryCount) {
                            if (!errorOnRetryLimit) {
                                // Continuing with whatever score we have
                                inProgressResults.forEach { it.status = Status.SUCCESS }
                                this.results.addAll(inProgressResults)
                            }
                        }
                    }
                }

                val errorResult = results.firstOrNull { it.status == Status.ERROR }
                if (errorResult != null) {
                    status = Status.ERROR
                    errorMessage = errorResult.errorMessage
                }
            }

            if (status == Status.SUCCESS) {
                currentAPICallIndex++
                this.status = Status.SUCCESS
            } else if (status == Status.IN_PROGRESS) {
                if (apiCall.retryCount != -1 && apiCall.skipsCompleted) {
                    apiCall.currentRetryIndex++
                    if (apiCall.currentRetryIndex >= apiCall.retryCount) {
                        if (errorOnRetryLimit) {
                            this.status = Status.ERROR
                            errorMessage = "Waiting time limit reached"
                        } else {
                            // Continuing with whatever score we have
                            currentAPICallIndex++
                        }
                    }
                }
            }
            if (status == Status.ERROR) {
                this.status = Status.ERROR
                errorMessage = "Error in ${apiCall.javaClass.simpleName}"
            }
            latch?.let { latches.add(it) }


        } else {
            status = Status.SUCCESS
        }
    }
    fun fetchFaceLandmarksBlendShapes(faceLandmarkerResult: FaceLandmarkerResult) {
        if (faceLandmarkerResult.faceBlendshapes().isPresent) {
            val faceBlendshapes = faceLandmarkerResult.faceBlendshapes().get()
            val smileScore =  calculateSmileProbability(faceBlendshapes[0])
            if(smileScore > SMILE_THRESHOLD) {
                smileCount += 1
            }
            val blinkScore = calculateBlinkProbability(faceBlendshapes[0])
            if(blinkScore > BLINK_THRESHOLD) {
                blinkCount += 1
            }

            val eyesMovedUpScore = calculateEyesMoveUpProbability(faceBlendshapes[0])
            if(eyesMovedUpScore < eyesMovedUpMinScore) {
                eyesMovedUpMinScore = eyesMovedUpScore
            }
            if(eyesMovedUpScore > eyesMovedUpMaxScore) {
                eyesMovedUpMaxScore = eyesMovedUpScore
            }
            if(eyesMovedUpScore > EYES_MOVE_UP_THRESHOLD) {
                eyesMovedUpCount += 1
            }

            val eyesMovedDownScore = calculateEyesMoveDownProbability(faceBlendshapes[0])
            if(eyesMovedDownScore < eyesMovedDownMinScore) {
                eyesMovedDownMinScore = eyesMovedDownScore
            }
            if(eyesMovedDownScore > eyesMovedDownMaxScore) {
                eyesMovedDownMaxScore = eyesMovedDownScore
            }
            if((eyesMovedDownScore - eyesMovedDownMinScore) > EYES_MOVE_DOWN_THRESHOLD) {
                eyesMovedDownCount += 1
            }

            val eyesMovedLookInScore = calculateEyesLookInProbability(faceBlendshapes[0])
            if(eyesMovedLookInScore < eyesLookInMinScore) {
                eyesLookInMinScore = eyesMovedLookInScore
            }
            if(eyesMovedLookInScore > eyesLookInMaxScore) {
                eyesLookInMaxScore = eyesMovedLookInScore
            }
            if(eyesMovedLookInScore > EYES_LOOK_IN_THRESHOLD) {
                eyesLookInCount += 1
            }

            val eyesLookOutScore = calculateEyesLookOutProbability(faceBlendshapes[0])
            if(eyesLookOutScore < eyesLookOutMinScore) {
                eyesLookOutMinScore = eyesLookOutScore
            }
            if(eyesLookOutScore > eyesLookOutMaxScore) {
                eyesLookOutMaxScore = eyesLookOutScore
            }
            if(eyesLookOutScore > EYES_LOOK_OUT_THRESHOLD) {
                eyesLookOutCount += 1
            }
        }
    }

    private fun reduceToSingleScore(scores: List<Double>): Double {
        //Find the mean of all scores
        return scores.max()
    }

    fun showDebuggingAnnotations(canvas: Canvas, lastY : Float = 0F): Float {
        var currentY = lastY
        canvas.let {
            results.forEach { result ->
                currentY = printDebugResults(it, result, currentY)
            }
            currentInprogressResults?. forEach {
                currentY = printDebugResults(canvas, it, currentY)
            }
        }

        return currentY
    }

    open fun clearPaints() {
        //clear paints for this stage
        stageResultPaint.reset()
    }

    fun score(): Double {
        // Calculate the score by multiplying the score of each algorithm with its weightage and summing them up
        return results.map{ result -> result.score * result.weightage }
            .sum()
    }

    fun getAlgorithmSize(): Int {
        return apiCalls.size
    }

    private fun printDebugResults(
        it: Canvas,
        result: FaceLivenessResult,
        lastY: Float
    ): Float {
        return printDebugResults(it, result, lastY, stageResultPaint)
    }

    fun printDebugResults(
        it: Canvas,
        result: FaceLivenessResult,
        lastY: Float,
        stageResultPaint: Paint
    ): Float {
        // Draw stage name
        var currentY = lastY + 50f
        it.drawText(result.algorithmName, 10f, lastY + 50f, stageResultPaint)
        val livenessResult = if (result.score > result.threshold) "Real" else "Fake"

        if (result.status == Status.SUCCESS) {
            // Draw score and result
            currentY = currentY + 50f
            it.drawText("Score: ${result.score}", 20f, currentY, stageResultPaint)
            currentY = currentY + 50f
            it.drawText("Result: $livenessResult", 20f, currentY, stageResultPaint)
        } else if (result.status == Status.ERROR) {
            // Draw error message
            currentY = currentY + 50f
            it.drawText("Error: $errorMessage", 20f, currentY, stageResultPaint)
        } else {
            // Draw status
            currentY = currentY + 50f
            it.drawText("Status: ${result.status}", 20f, currentY, stageResultPaint)
            currentY = currentY + 50f
            it.drawText("Score: ${result.score}", 20f, currentY, stageResultPaint)
        }
        return currentY
    }

    fun calculateResult() {
        //Remove the results that have lesser score than the score of another result that has the same algorithm name
        // Group results by algorithm name and select the one with the highest score for each group
        val filteredResults = results.groupBy { it.algorithmName }
            .map { (_, group) -> group.maxByOrNull { it.score }!! }
        results = filteredResults.toMutableList()
        results.forEach {
            if (it.score >= it.threshold) {
                it.faceResult = FaceResult.GENUINE
            } else {
                it.faceResult = FaceResult.FAKE
            }
        }
    }

}