package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
import com.google.mediapipe.examples.facedetection.FaceDetectorHelper
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import io.ooru.face.liveliness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveliness.sdk.pipeline.alg.FaceLivenessAlgorithm
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveliness.sdk.pipeline.constants.FaceResult
import io.ooru.face.liveliness.sdk.pipeline.constants.Status
import org.json.JSONObject
import java.util.concurrent.CountDownLatch

class BehaviouralAnalyzer(
    faceLandmarkerHelper: FaceLandmarkerHelper,
    faceDetectorHelper: FaceDetectorHelper,
    faceNotDetectedCallback: (() -> Unit)?,
    multipleFaceDetectedCallback: (() -> Unit)?,
    onErrorCallback : ((errorCode: Int, error: String) -> Unit)?,
    private val retryCount:Int = 50
) : PipelineStage<FaceLandmarkerResult>(
    FaceDetectionType.LANDMARKS_BASED,
    faceLandmarkerHelper,
    faceDetectorHelper,
    faceNotDetectedCallback = faceNotDetectedCallback,
    multipleFaceDetectedCallback = multipleFaceDetectedCallback,
    onErrorCallback = onErrorCallback,
    errorOnRetryLimit = false,
) {
    companion object {
        private const val THRESHOLD = 0.5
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


    override fun initApiCalls(): List<FaceLivenessAPICall<in FaceLandmarkerResult>> {
        class BehaviourAnalyzerAlgorithim:FaceLivenessAPICall<FaceLandmarkerResult>(
            retryCount = retryCount
        ) {
            override fun process(taskResult: FaceLandmarkerResult?, imageBytes: ByteArray?, canvas: Canvas?, boundingBoxRect: RectF?, context : Context?, previousStages: List<PipelineStage<TaskResult>>, resultsConsumer: (List<FaceLivenessResult>) -> Unit): Pair<Status, CountDownLatch?> {
                Log.d("BehaviourAnalyzerAlgorithim", "Processing detected face")
                val results = mutableListOf<FaceLivenessResult?>()
                results.add(getSmileBehaviourResult(previousStages))
                results.add(getBlinkBehaviourResult(previousStages))
                results.add(getEyesMovementBehaviouralResult(previousStages))
                resultsConsumer(results.filterNotNull())
                return Pair<Status, CountDownLatch?>(Status.SUCCESS, null)
            }
        }
        return listOf(BehaviourAnalyzerAlgorithim())
    }

    fun getSmileBehaviourResult(previousStages: List<PipelineStage<TaskResult>>): FaceLivenessResult? {
        var weightage = 0.0;
        var score= 0.0;
        //If all stages having smile count greater than 0, then it is suspicious to be showing a smiling photo/video.
        //Then give score 0 and weightage
        if(previousStages.drop(1).all { it -> it.smileCount > 0 }) {
            score = 0.0
            weightage = FaceLivenessAlgorithm.SmileBehaviour.weightage
            val result = FaceLivenessResult(FaceLivenessAlgorithm.SmileBehaviour.name, weightage)
            result.score = score
            result.faceResult = FaceResult.FAKE
            result.status = Status.SUCCESS
            // Get a map of all stage names and their smile counts
            val smileCountsMap = previousStages.drop(1).associate { it.javaClass.simpleName to it.smileCount }
            result.responseJson = JSONObject(smileCountsMap)
            return result
        }
        val smileStage = previousStages.find { it -> FaceLivenessPipeline.isStageEqualsTo(it, SmileAnalyzer::class.javaObjectType) }
        //If no smile at smile analyzer stage, it is mostly a fake
        if(smileStage != null) {
            if((smileStage.results.size == 0 || smileStage.results[0].score < SMILE_THRESHOLD) && smileStage.smileCount == 0) {
                score = 0.0
                weightage = FaceLivenessAlgorithm.SmileBehaviour.weightage
                val result = FaceLivenessResult(FaceLivenessAlgorithm.SmileBehaviour.name, weightage)
                result.score = score
                result.faceResult = FaceResult.FAKE
                result.status = Status.SUCCESS
                // Get a map of all stage names and their smile counts
                val smileCountsMap = previousStages.associate { it.javaClass.simpleName to it.smileCount }
                result.responseJson = JSONObject(smileCountsMap)
                return result
            }
        }
        return null
    }

    fun getBlinkBehaviourResult(previousStages: List<PipelineStage<TaskResult>>): FaceLivenessResult? {
        var weightage = 0.0;
        var score= 0.0;
        //If atleast one blink is not detected and no eye movement to down, the
        //Then give score 0 and weightage
        if(previousStages.drop(1).none { it -> it.blinkCount > 0 } && previousStages.drop(1).none { it -> it.eyesMovedDownCount > 0 }) {
            score = 0.0
            weightage = FaceLivenessAlgorithm.BlinkBehaviour.weightage
            val result = FaceLivenessResult(FaceLivenessAlgorithm.BlinkBehaviour.name, weightage)
            result.score = score
            result.faceResult = FaceResult.FAKE
            result.status = Status.SUCCESS
            // Get a map of all stage names and their smile counts
            val blinkCountsMap = previousStages.associate { it.javaClass.simpleName to it.blinkCount }
            result.responseJson = JSONObject(blinkCountsMap)
            return result
        }
        return null
    }

    fun getEyesMovementBehaviouralResult(previousStages: List<PipelineStage<TaskResult>>): FaceLivenessResult? {
        var weightage = 0.0;
        var score= 0.0;
        //If atleast one eyes move down not detected, the
        //Then give score 0 and weightage
        if(previousStages.drop(1).none { it -> it.eyesMovedDownCount > 0 }) {
            score = 0.0
            weightage = FaceLivenessAlgorithm.EyeMovementBehaviour.weightage
            val result = FaceLivenessResult(FaceLivenessAlgorithm.EyeMovementBehaviour.name, weightage)
            result.score = score
            result.faceResult = FaceResult.FAKE
            result.status = Status.SUCCESS
            // Get a map of all stage names and their smile counts
            val eyesMoveDownCountsMap = previousStages.associate { it.javaClass.simpleName to it.eyesMovedDownCount }
            result.responseJson = JSONObject(eyesMoveDownCountsMap)
            return result
        }

        //If eyes moved down in all stages without looking above, the
        //Then give score 0 and weightage
        if(previousStages.drop(1).all { it -> it.eyesMovedDownCount > 0 }) {
            score = 0.0
            weightage = FaceLivenessAlgorithm.EyeMovementBehaviour.weightage
            val result = FaceLivenessResult(FaceLivenessAlgorithm.EyeMovementBehaviour.name, weightage)
            result.score = score
            result.faceResult = FaceResult.FAKE
            result.status = Status.SUCCESS
            // Get a map of all stage names and their smile counts
            val eyesMoveDownCountsMap = previousStages.associate { it.javaClass.simpleName to it.eyesMovedDownCount }
            result.responseJson = JSONObject(eyesMoveDownCountsMap)
            return result
        }
        return null
    }


}