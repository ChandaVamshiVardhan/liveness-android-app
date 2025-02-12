package io.ooru.face.liveliness.sdk.pipeline

import io.ooru.face.liveliness.sdk.pipeline.constants.FaceResult

class FaceLivenessResult (val algorithmName: String) {
    var score: Double = 0.0
    var threshold : Double = 0.5
    var faceResult: FaceResult = FaceResult.UNKNOWN
    var errorMessage: String? = null

    override fun toString(): String {
        return "FaceLivenessResult(score=$score, threshold=$threshold, faceResult=$faceResult)"
    }

}