package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.Log
import androidx.camera.core.ImageProxy
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import io.ooru.face.liveliness.sdk.R
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceResult
import io.ooru.face.liveliness.sdk.pipeline.constants.Status

class FaceLivenessPipeline(
    val stages: List<PipelineStage<in TaskResult>>,
    val threshold: Double,
    private val resultConsumer: (FaceLivenessResult) -> Unit
) {

    private var isEnded : Boolean = false
    var currentStageIndex: Int = 0
        private set
    var finalResult: FaceLivenessResult? = null

    val progressBarPaint = Paint().apply {
        color = Color.rgb(42, 200, 42)
        style = Paint.Style.FILL
    }

    fun isEnded(): Boolean {
        return isEnded
    }

    fun feed(image: ImageProxy, cameraFacing: Int): Boolean {
        Log.d("FaceLivenessPipeline", "Feeding image to pipeline")
        if(isEnded || currentStageIndex >= stages.size) return false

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
        if (!isEnded) {
            Log.d("FaceLivenessPipeline", "Pipeline not ended")
            throw Exception("Pipeline not ended")
        }

        var totalScore = 0.0
        var totalWeightage = 0.0

        stages.forEach { stage ->
            if (stage.status == Status.ERROR) {
                Log.d("FaceLivenessPipeline", "Error in stage $stage")
                faceLivenessResult.status = Status.ERROR
                faceLivenessResult.errorMessage = stage.errorMessage
                return faceLivenessResult
            }
            if (stage.status == Status.SUCCESS) {
                stage.latches.forEach { latch ->
                    latch.await()
                }
                stage.calculateResult()
                totalScore += stage.results.sumOf { it.score * it.weightage }
                totalWeightage += stage.results.sumOf { it.weightage }
            }
        }

        faceLivenessResult.score = totalScore
        faceLivenessResult.threshold = this.threshold * totalWeightage

        // Determine the final face result
        faceLivenessResult.faceResult = if (totalScore >= faceLivenessResult.threshold) FaceResult.GENUINE else FaceResult.FAKE
        faceLivenessResult.status = Status.SUCCESS

        Log.d("FaceLivenessPipeline", "Final score: ${faceLivenessResult.score}")
        Log.d("FaceLivenessPipeline", "Final result: ${faceLivenessResult.faceResult}")
        return faceLivenessResult
    }

    fun setEnded() {
        isEnded = true
    }

    fun onFaceNotDetected() {
        if(isEnded) return
        if(!isCurrentStageEqualsTo(WaitForResponses::class.javaObjectType)) {
            stages[currentStageIndex].faceNotDetectedCallback?.let {
                stages[currentStageIndex].status = Status.ERROR
                stages[currentStageIndex].errorMessage = "Face not detected"
                stages[currentStageIndex].faceNotDetectedCallback?.invoke()

                currentStageIndex++
                isEnded = true
            }
        }

    }

    fun onMultipleFacesDetected() {
        if(isEnded) return
        if(!isCurrentStageEqualsTo(WaitForResponses::class.javaObjectType)) {
            stages[currentStageIndex].multipleFaceDetectedCallback?.let {
                stages[currentStageIndex].status = Status.ERROR
                stages[currentStageIndex].errorMessage = "Multiple face detected"
                stages[currentStageIndex].multipleFaceDetectedCallback?.invoke()
            }
            currentStageIndex++
            isEnded = true
        }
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
        taskResult: TaskResult?,
        imageBytes: ByteArray?,
        canvas: Canvas? = null,
        boundingBoxRect: RectF? = null,
        context: Context? = null,
        showDebuggingAnnotations: Boolean = false
    ) {
        if(isEnded || currentStageIndex >= stages.size) return
        val previousStages = if (currentStageIndex == 0) listOf() else stages.subList(0, currentStageIndex)
        if(stages[currentStageIndex].detectionType == FaceDetectionType.LANDMARKS_BASED) {
            if(taskResult is FaceLandmarkerResult) {
                stages[currentStageIndex].onFaceDetectedInBounds(taskResult as FaceLandmarkerResult, imageBytes, canvas, boundingBoxRect, context, previousStages)
            }
        } else if(stages[currentStageIndex].detectionType == FaceDetectionType.KEYPOINTS_BASED) {
            if(taskResult is FaceDetectorResult) {
                stages[currentStageIndex].onFaceDetectedInBounds(taskResult as FaceDetectorResult, imageBytes, canvas, boundingBoxRect, context, previousStages)
            }
        } else {
            stages[currentStageIndex].onFaceDetectedInBounds(null, null, canvas, null, null, previousStages)
        }
        var lastY = 0F
        if(showDebuggingAnnotations && canvas != null) {
            for (i in 0 until  currentStageIndex + 1) {
                lastY = stages[i].showDebuggingAnnotations(canvas, lastY)
            }
        }

        if(stages[currentStageIndex].status == Status.SUCCESS) {
            currentStageIndex++
            canvas?. let{ drawProgress(it, context!!, true) }
            if(currentStageIndex >= stages.size) {
                isEnded = true

                finish()
                if(showDebuggingAnnotations && canvas != null && finalResult != null) {
                    val lastStage = stages[stages.size - 1]
                    lastStage.printDebugResults(canvas, finalResult!!, lastY, lastStage.stageResultPaint)
                }
                Log.d("FaceLivenessPipeline", "Pipeline ended")
            }
        } else if(stages[currentStageIndex].status == Status.ERROR) {
            if(stages[currentStageIndex].errorOnRetryLimit) {
                throw Exception(stages[currentStageIndex].errorMessage)
            }
        } else {
            context?. let {canvas?. let{ drawProgress(it, context!!, !isCurrentStageEqualsTo(SmileAnalyzer::class.javaObjectType)) }}
        }
    }

    private fun <T>isCurrentStageEqualsTo(javaClass:Class<T>): Boolean {
        return currentStageIndex < stages.size && stages[currentStageIndex].javaClass.isAssignableFrom(javaClass)
    }

    private fun finish() {
        finalResult = calculateFaceLivenessResult()
        finalResult?. let {
            //Show toast of the result
            val res = if (it.status == Status.ERROR)
                it.errorMessage
            else
                it.faceResult

            Log.d("FaceLivenessPipeline", "Face Liveness Result: $res")
            resultConsumer(it)
        }
    }

    fun drawProgress(canvas: Canvas, context: Context, showProgressText:Boolean) {
        // Calculate total progress
        val totalStages = stages.size
        val progress = if(currentStageIndex < stages.size) {
            val totalAlgorithms = stages[currentStageIndex].getAlgorithmSize()
            ((currentStageIndex.toFloat() / totalStages) + (stages[currentStageIndex].currentAPICallIndex.toFloat() / (totalStages * totalAlgorithms))) * 100
        } else {
            100f
        }


        // Draw progress bar

        val progressBarWidth = canvas.width * (progress / 100)
        canvas.drawRect(0f, canvas.height - PROGRESS_BAR_HEIGHT, progressBarWidth, canvas.height.toFloat(), progressBarPaint)

        if(showProgressText) {
            if(!isCurrentStageEqualsTo(WaitForResponses::class.javaObjectType)) {
                val text = "Scanning... ${progress.toInt()}% Completed"
                drawTextWithBGAtBottom(text, canvas, context)
            } else {
                val text = "${progress.toInt()}% Completed"
                drawTextWithBGAtBottom(text, canvas, context)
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

    companion object {
        val PROGRESS_BAR_HEIGHT = 25f
        val TEXT_PADDING = 20
        val BOTTOM_PADDING = 120

        fun drawTextWithBGAtBottom (
            text: String,
            canvas: Canvas,
            context: Context
        ) {
            // Draw progress percentage text
            val textPaint = Paint().apply {
                color = Color.BLACK
                textSize = context.resources.getDimension(R.dimen.progress_font_size)
                textAlign = Paint.Align.RIGHT
            }

            val textBackground = Paint().apply {
                color = Color.WHITE
            }

            val textBounds = Rect()
            textPaint.getTextBounds(text, 0, text.length, textBounds)

            // Draw the text at the bottom center
            val textX = canvas.width.toFloat() / 2 + textBounds.width() / 2
            val textY =
                canvas.height.toFloat() - PROGRESS_BAR_HEIGHT - textBounds.height() - BOTTOM_PADDING

            // Draw the background rectangle around the textx and texy with padding
            val backgroundRect = RectF(
                textX - textBounds.width() - TEXT_PADDING,
                textY - textBounds.height() - TEXT_PADDING,
                textX + TEXT_PADDING,
                textY + TEXT_PADDING,
            )
            //Draw rounded rectangle
            canvas.drawRoundRect(backgroundRect, 10f, 10f, textBackground)

            canvas.drawText(text, textX, textY, textPaint)
        }

        fun <T>isStageEqualsTo(stage: PipelineStage<in TaskResult>, javaClass:Class<T>): Boolean {
            return stage.javaClass.isAssignableFrom(javaClass)
        }
    }
}






