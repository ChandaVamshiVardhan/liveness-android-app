package io.ooru.face.liveliness.sdk.pipeline


import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
                                   private val faceLandmarkerHelper: FaceLandmarkerHelper,
                                   private val faceDetectorHelper: FaceDetectorHelper,
                                   val faceNotDetectedCallback: (() -> Unit)? = null,
                                   val multipleFaceDetectedCallback: (() -> Unit)? = null,
                                   val onErrorCallback: ((errorCode: Int, error: String) -> Unit)? = null,
                                   val requiresDetectedImage:Boolean = false,
                                   val retryCount : Int = 50,
                                   val errorOnRetryLimit: Boolean = true

) {
    var currentInprogressResults: List<FaceLivenessResult>? = null
    private val algorithms: MutableList<FaceLivenessAlgorithm<in T>> = mutableListOf()

    val spoofDetectionHelper: SpoofDetectionHelper = SpoofDetectionHelper()
    val results:MutableList<FaceLivenessResult> = mutableListOf()

    var status: Status = Status.NOT_STARTED
    var errorMessage: String? = null
    var currentAlgorithimIndex = 0
    var stageResultPaint = Paint()

    init {
        stageResultPaint.apply {
            color =  Color.rgb(200, 42, 42)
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
        return "${this.javaClass.simpleName}(detectionType=$detectionType, status=$status, errorMessage=$errorMessage)"
    }

    fun onFaceDetectedInBounds(taskResult: T, imageBytes: ByteArray?, canvas: Canvas? = null, boundingBoxRect: RectF?, context : Context?=null) {
        if (currentAlgorithimIndex < algorithms.size) {
            val algorithm = algorithms[currentAlgorithimIndex]
            algorithm.process(taskResult, imageBytes, canvas,boundingBoxRect, context){results ->
                currentInprogressResults = null
                val successResults = results.filter { it.status == Status.SUCCESS }
                val inProgressResults = results.filter { it.status == Status.IN_PROGRESS }
                if(successResults.isNotEmpty()) {
                    successResults.forEach {successResult ->
                        if(algorithm.scoresMap.containsKey(successResult.algorithmName).not()) {
                            algorithm.scoresMap.put(successResult.algorithmName, mutableListOf())
                        }
                        algorithm.scoresMap.get(successResult.algorithmName)!!.add(successResult.score)
                        successResult.score = reduceToSingleScore(algorithm.scoresMap.get(successResult.algorithmName)!!)
                    }

                    this.results.addAll(results)
                    currentAlgorithimIndex++
                } else if(inProgressResults.isNotEmpty()) {
                    inProgressResults.forEach{inProgressResult ->
                        if(algorithm.scoresMap.containsKey(inProgressResult.algorithmName).not()) {
                            algorithm.scoresMap.put(inProgressResult.algorithmName, mutableListOf())
                        }
                        algorithm.scoresMap.get(inProgressResult.algorithmName)!!.add(inProgressResult.score)
                        inProgressResult.score = reduceToSingleScore(algorithm.scoresMap.get(inProgressResult.algorithmName)!!)
                    }

                    currentInprogressResults = inProgressResults
                    algorithm.currentRetryIndex++
                    if(algorithm.currentRetryIndex >= retryCount ) {
                        if(errorOnRetryLimit) {
                            status = Status.ERROR
                            errorMessage = "Waiting time limit reached"
                        } else {
                            // Continuing with whatever score we have
                            this.results.addAll(inProgressResults)
                            inProgressResults.forEach{it.status = Status.SUCCESS}
                            currentAlgorithimIndex++
                        }
                    }
                }

                val errorResult = results.firstOrNull { it.status == Status.ERROR }
                if(errorResult != null) {
                    status = Status.ERROR
                    errorMessage = errorResult.errorMessage
                }
            }
        } else {
            if(status == Status.IN_PROGRESS) {
                if(results.all{it.status == Status.SUCCESS}) {
                    status = Status.SUCCESS
                } else {
                    status = Status.ERROR
                    errorMessage = "One or more algorithms failed"
                }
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
        return algorithms.size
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
       results.forEach {
           if(it.score > it.threshold) {
               it.faceResult = FaceResult.GENUINE
           } else {
               it.faceResult = FaceResult.FAKE
           }
       }
    }
}