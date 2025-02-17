package io.ooru.face.liveliness.sdk.pipeline

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF

abstract class FaceLivenessAlgorithm<T>(
    val name: String,
    val weightage: Double,
) {
    var currentRetryIndex: Int = 0
    var scoresMap: MutableMap<String, MutableList<Double>> = mutableMapOf()
    abstract fun process(taskResult: T, imageBytes: ByteArray?, canvas: Canvas? = null, boundingBoxRect:RectF? = null,
                         context : Context?=null, resultsConsumer: (List<FaceLivenessResult>) -> Unit)
}