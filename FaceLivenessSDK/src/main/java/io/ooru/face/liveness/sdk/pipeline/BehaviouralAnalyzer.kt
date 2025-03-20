package io.ooru.face.liveness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
import io.ooru.face.liveness.sdk.helper.FaceDetectorHelper
import com.google.mediapipe.tasks.core.TaskResult
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import io.ooru.face.liveness.sdk.helper.FaceLandmarkerHelper
import io.ooru.face.liveness.sdk.pipeline.alg.FaceLivenessAlgorithm
import io.ooru.face.liveness.sdk.pipeline.constants.FaceDetectionType
import io.ooru.face.liveness.sdk.pipeline.constants.FaceResult
import io.ooru.face.liveness.sdk.pipeline.constants.Status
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
        var weightage = 0.0
        var score= 0.0
        //If all stages having smile count greater than 0, then it is suspicious to be showing a smiling photo/video.
        //Then give score 0 and weightage
        if(previousStages.drop(1).all { it -> it.smileCount > 0 }) {
            score = 0.0
            weightage = FaceLivenessAlgorithm.SmileBehaviour.weightage
            val result = FaceLivenessResult(FaceLivenessAlgorithm.SmileBehaviour.name, weightage)
            result.score = score
            result.faceResult = FaceResult.FAKE
            result.status = Status.SUCCESS
            result.responseJson = getFaceActionsDetailsForStages(previousStages)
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
                result.responseJson = getFaceActionsDetailsForStages(previousStages)
                return result
            }
        }
        return null
    }

    fun getBlinkBehaviourResult(previousStages: List<PipelineStage<TaskResult>>): FaceLivenessResult? {
        var weightage = 0.0
        var score= 0.0
        //If atleast one blink is not detected and no eye movement to down, the
        //Then give score 0 and weightage
        if(previousStages.drop(1).none { it -> it.blinkCount > 0 } && previousStages.drop(1).none { it -> it.eyesMovedDownCount > 0 }) {
            score = 0.0
            weightage = FaceLivenessAlgorithm.BlinkBehaviour.weightage
            val result = FaceLivenessResult(FaceLivenessAlgorithm.BlinkBehaviour.name, weightage)
            result.score = score
            result.faceResult = FaceResult.FAKE
            result.status = Status.SUCCESS
            result.responseJson = getFaceActionsDetailsForStages(previousStages)
            return result
        }
        return null
    }

    fun getEyesMovementBehaviouralResult(previousStages: List<PipelineStage<TaskResult>>): FaceLivenessResult? {
        var weightage = 0.0
        var score= 0.0
        //If eyes moved in only one direction in all stages, the
        //Then give score 0 and weightage
        //Condition to check eyes moved to only one direction in all stages
        val stagesWithSomeEyesMovement = previousStages.drop(1).filter { it -> it.eyesMovedUpCount > 0 || it.eyesMovedDownCount > 0 || it.eyesLookInCount > 0 || it.eyesLookOutCount > 0 }

        val allStagesEyeUp = stagesWithSomeEyesMovement.all { it -> it.eyesMovedUpCount > 0 }
        val anyStagesEyeUp = stagesWithSomeEyesMovement.any { it -> it.eyesMovedUpCount > 0 }
        val allStagesEyeDown = stagesWithSomeEyesMovement.all { it -> it.eyesMovedDownCount > 0 }
        val anyStagesEyeDown = stagesWithSomeEyesMovement.any { it -> it.eyesMovedDownCount > 0 }
        val allStagesEyeIn = stagesWithSomeEyesMovement.all { it -> it.eyesLookInCount > 0 }
        val anyStagesEyeIn = stagesWithSomeEyesMovement.any { it -> it.eyesLookInCount > 0 }
        val allStagesEyeOut = stagesWithSomeEyesMovement.all { it -> it.eyesLookOutCount > 0 }
        val anyStagesEyeOut = stagesWithSomeEyesMovement.any { it -> it.eyesLookOutCount > 0 }

        if(stagesWithSomeEyesMovement.isEmpty() || (allStagesEyeUp && !(anyStagesEyeDown || anyStagesEyeIn || anyStagesEyeOut))
                    ||(allStagesEyeDown && !(anyStagesEyeUp || anyStagesEyeIn || anyStagesEyeOut))
                    ||(allStagesEyeIn && !(anyStagesEyeUp || anyStagesEyeDown || anyStagesEyeOut))
                    ||(allStagesEyeOut && !(anyStagesEyeUp || anyStagesEyeDown || anyStagesEyeIn))) {
            score = 0.0
            weightage = FaceLivenessAlgorithm.EyeMovementBehaviour.weightage
            val result = FaceLivenessResult(FaceLivenessAlgorithm.EyeMovementBehaviour.name, weightage)
            result.score = score
            result.faceResult = FaceResult.FAKE
            result.status = Status.SUCCESS
            result.responseJson = getFaceActionsDetailsForStages(previousStages)
            return result
        }
        val result = FaceLivenessResult(FaceLivenessAlgorithm.EyeMovementBehaviour.name, 0.0)
        result.responseJson = getFaceActionsDetailsForStages(previousStages)
        return result
    }

    private fun getFaceActionsDetailsForStages(previousStages: List<PipelineStage<TaskResult>>): JSONObject {
        //For each stages, collect the details such as eyes movement count, blink count, smile count, and each eye movement's min score and max score as a map and then convert it to JSONObject
        val faceActionsDetails = previousStages.associate {
            (it.javaClass.simpleName + it.getStageName()) to mapOf(
                "eyesMovedUpCount" to it.eyesMovedUpCount,
                "eyesMovedDownCount" to it.eyesMovedDownCount,
                "eyesLookInCount" to it.eyesLookInCount,
                "eyesLookOutCount" to it.eyesLookOutCount,
                "blinkCount" to it.blinkCount,
                "smileCount" to it.smileCount,
                "eyesMovedUpMinScore" to it.eyesMovedUpMinScore,
                "eyesMovedDownMinScore" to it.eyesMovedDownMinScore,
                "eyesLookInMinScore" to it.eyesLookInMinScore,
                "eyesLookOutMinScore" to it.eyesLookOutMinScore,
                "eyesMovedUpMaxScore" to it.eyesMovedUpMaxScore,
                "eyesMovedDownMaxScore" to it.eyesMovedDownMaxScore,
                "eyesLookInMaxScore" to it.eyesLookInMaxScore,
                "eyesLookOutMaxScore" to it.eyesLookOutMaxScore,
            )
        }
        val jsonObject = JSONObject(faceActionsDetails)
        return jsonObject
    }


}