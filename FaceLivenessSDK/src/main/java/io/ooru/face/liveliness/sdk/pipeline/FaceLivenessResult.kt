package io.ooru.face.liveliness.sdk.pipeline

import io.ooru.face.liveliness.sdk.pipeline.constants.FaceResult
import io.ooru.face.liveliness.sdk.pipeline.constants.Status
import org.json.JSONObject

class FaceLivenessResult (val algorithmName: String, var weightage: Double) {
    var score: Double = 0.0
    var threshold : Double = 0.5
    var faceResult: FaceResult = FaceResult.UNKNOWN
    var errorMessage: String? = null
    var status: Status = Status.IN_PROGRESS
    var timestamp: Long = System.currentTimeMillis()
    var testResult: String? = null
    var responseJson: JSONObject? = null

    override fun toString(): String {
        return "FaceLivenessResult(score=$score, threshold=$threshold, faceResult=$faceResult), weightage=$weightage, algorithmName=$algorithmName, errorMessage=$errorMessage, status=$status"
    }

}