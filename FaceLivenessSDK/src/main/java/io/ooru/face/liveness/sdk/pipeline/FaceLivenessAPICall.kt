package io.ooru.face.liveness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import com.google.mediapipe.tasks.core.TaskResult
import io.ooru.face.liveness.sdk.pipeline.alg.FaceLivenessAlgorithm
import io.ooru.face.liveness.sdk.pipeline.constants.Status
import java.util.concurrent.CountDownLatch

abstract class FaceLivenessAPICall<T>(val colored:Boolean = false,
                                      val retryCount:Int = 20,
                                      var startTime: Long? = null,
                                      var skipsCompleted : Boolean= true) {
    var currentRetryIndex: Int = 0
    var scoresMap: MutableMap<String, MutableList<Double>> = mutableMapOf()
    val algorithms: List<FaceLivenessAlgorithm> = listOf(
        FaceLivenessAlgorithm.LBPAnalyzer,
        FaceLivenessAlgorithm.GlintsAnalyzer,
        FaceLivenessAlgorithm.ReflectionsAnalyzer,
        FaceLivenessAlgorithm.ShadowAnalyzer,
        FaceLivenessAlgorithm.FlashAnalyzer
    )
    abstract fun process(taskResult: T?, imageBytes: ByteArray?, canvas: Canvas? = null, boundingBoxRect:RectF? = null,
                         context : Context?=null, previousStages: List<PipelineStage<TaskResult>>, resultsConsumer: (List<FaceLivenessResult>) -> Unit): Pair<Status, CountDownLatch?>
}