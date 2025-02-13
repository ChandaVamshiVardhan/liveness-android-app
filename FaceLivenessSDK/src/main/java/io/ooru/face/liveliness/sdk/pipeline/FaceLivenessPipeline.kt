package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import androidx.appcompat.app.AlertDialog
import androidx.camera.core.ImageProxy
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceResult
import io.ooru.face.liveliness.sdk.pipeline.constants.Status

class FaceLivenessPipeline(
    private val stages: List<PipelineStage<in TaskResult>>,
) {
    companion object {
        private const val THRESHOLD = 0.7
    }
    private var isEnded : Boolean = false
    private var currentStageIndex: Int = 0

    val progressBarPaint = Paint().apply {
        color = Color.rgb(42, 200, 42)
        style = Paint.Style.FILL
    }

    // Draw progress percentage text
    val textPaint = Paint().apply {
        color = Color.BLACK
        textSize = 40f
        textAlign = Paint.Align.RIGHT
    }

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
                return false
            }
        }

        return true
    }

    fun calculateFaceLivenessResult(): FaceLivenessResult {
        val faceLivenessResult = FaceLivenessResult("Face Liveness Result", 1.0)
        Log.d("FaceLivenessPipeline", "Calculating final score")
        if(!isEnded) {
            Log.d("FaceLivenessPipeline", "Pipeline not ended")
            throw Exception("Pipeline not ended")
        }
        stages.forEach {
            if(it.status == Status.ERROR) {
                Log.d("FaceLivenessPipeline", "Error in stage $it")
                faceLivenessResult.status = Status.ERROR
                faceLivenessResult.errorMessage = it.errorMessage
                return faceLivenessResult
            }
            if(it.status == Status.SUCCESS) {
                it.calculateResult()
                faceLivenessResult.score += it.score()
            }
        }
        // If any stage result is unknown, return Unknown
        if(stages.any { stage -> stage.results.any{ it.faceResult == FaceResult.UNKNOWN} }) {
            Log.d("FaceLivenessPipeline", "Unknown result in stages")
            faceLivenessResult.faceResult = FaceResult.UNKNOWN
            return faceLivenessResult
        } else {
            // Check if more than half stages detected fake face
            if (stages.flatMap { stage -> stage.results.filter { it.faceResult == FaceResult.FAKE } }
                    .count() > Math.round(stages.size / 2f)) {
                Log.d("FaceLivenessPipeline", "More than half stages detected fake face")
                faceLivenessResult.faceResult = FaceResult.FAKE
                faceLivenessResult.status = Status.SUCCESS
            }
        }

        Log.d("FaceLivenessPipeline", "Final score: ${faceLivenessResult.score}")
        faceLivenessResult.faceResult = if(faceLivenessResult.score > THRESHOLD) FaceResult.GENUINE else FaceResult.FAKE
        faceLivenessResult.status = Status.SUCCESS
        Log.d("FaceLivenessPipeline", "Final result: ${faceLivenessResult.faceResult}")
        return faceLivenessResult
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
        currentStageIndex++
        isEnded = true
    }

    fun onMultipleFacesDetected() {
        if(isEnded) return
        stages[currentStageIndex].multipleFaceDetectedCallback?.let {
            stages[currentStageIndex].status = Status.ERROR
            stages[currentStageIndex].errorMessage = "Multiple face detected"
            stages[currentStageIndex].multipleFaceDetectedCallback?.invoke()
        }
        currentStageIndex++
        isEnded = true
    }

    fun onError(errorCode: Int, error: String) {
        if(isEnded) return
        stages[currentStageIndex].onErrorCallback?. let {
            stages[currentStageIndex].status = Status.ERROR
            stages[currentStageIndex].errorMessage = error
            stages[currentStageIndex].onErrorCallback?.invoke(errorCode, error)
        }
        currentStageIndex++
        isEnded = true
    }

    fun onFaceDetectedInBounds(
        taskResult: TaskResult,
        imageBytes: ByteArray?,
        canvas: Canvas? = null,
        context: Context? = null,
        showDebuggingAnnotations: Boolean = false
    ) {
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
        var lastY = 0F
        if(showDebuggingAnnotations && canvas != null) {
            for (i in 0 until  currentStageIndex + 1) {
                lastY = stages[i].showDebuggingAnnotations(canvas, lastY)
            }
        }

        if(stages[currentStageIndex].status == Status.SUCCESS) {
            currentStageIndex++
            canvas?. let{ drawProgress(it) }
            if(currentStageIndex >= stages.size) {
                isEnded = true
                val finalResult = calculateFaceLivenessResult()
                if(showDebuggingAnnotations && canvas != null) {
                    val lastStage = stages[stages.size - 1]
                    lastStage.printDebugResults(canvas, finalResult, lastY, lastStage.stageResultPaint)
                }
                //Show toast of the result
                val res = if(finalResult.status == Status.ERROR)
                    finalResult.errorMessage
                else
                    finalResult.faceResult

                // Show a message dialog of the result on on click of OK, it should exit the app
                context?.let {
                    AlertDialog.Builder(context)
                        .setTitle("Face Liveness Result")
                        .setMessage("Face Liveness Result: ${res}")
                        .setPositiveButton("OK") { dialog, which ->
                            dialog.dismiss()
                            System.exit(0)
                        }
                        .show()
                }
                Log.d("FaceLivenessPipeline", "Pipeline ended")
            }
        } else if(stages[currentStageIndex].status == Status.ERROR) {
            if(stages[currentStageIndex].errorOnRetryLimit) {
                throw Exception(stages[currentStageIndex].errorMessage)
            }
        } else {
            canvas?. let{ drawProgress(it) }
        }
    }

    fun drawProgress(canvas: Canvas) {
        // Calculate total progress
        val totalStages = stages.size
        val progress = if(currentStageIndex < stages.size) {
            val totalAlgorithms = stages[currentStageIndex].getAlgorithmSize()
            ((currentStageIndex.toFloat() / totalStages) + (stages[currentStageIndex].currentAlgorithimIndex.toFloat() / (totalStages * totalAlgorithms))) * 100
        } else {
            100f
        }

        // Draw progress bar
        val progressBarHeight = 50f
        val progressBarWidth = canvas.width * (progress / 100)

        canvas.drawRect(0f, canvas.height - progressBarHeight, progressBarWidth, canvas.height.toFloat(), progressBarPaint)
        canvas.drawText("${progress.toInt()}%", canvas.width.toFloat(), canvas.height - 10f, textPaint)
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






