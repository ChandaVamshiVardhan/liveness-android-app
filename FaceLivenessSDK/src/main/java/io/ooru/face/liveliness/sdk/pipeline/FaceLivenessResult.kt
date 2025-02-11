package io.ooru.face.liveliness.sdk.pipeline

import io.ooru.face.liveliness.sdk.pipeline.constants.FaceResult

class FaceLivenessResult(
    val algorithm: FaceLivenessAlgorithm<*>
) {
    var score: Double = 0.0
    var threshold : Double = 0.5
    var faceResult: FaceResult = FaceResult.UNKNOWN
    var currentRetryIndex: Int = 0

    override fun toString(): String {
        return "FaceLivenessResult(score=$score, threshold=$threshold, faceResult=$faceResult, currentRetryIndex=$currentRetryIndex)"
    }

}